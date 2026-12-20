package xy.hrvapp.upload;

import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import okhttp3.Credentials;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import static org.junit.Assert.*;
import org.json.JSONException;

public final class HiveUploadTest {
  private static final String HOUR = "hrv/source=watch/date=2026-12-20/hour=10/";
  private static final String PREFIX = "devices/test/";
  private static final String PART = HOUR + "part.parquet";
  private static final String NAME = PREFIX + PART;
  private static final B2Credentials KEY = new B2Credentials("test-bucket", "key-id", "fake-secret");
  private static final B2Client.Guard ALLOWED = () -> {
  };
  private static final String ABC_SHA1 = "a9993e364706816aba3e25717850c26c9cd0d89d";
  @Rule
  public final TemporaryFolder temp = new TemporaryFolder();
  private final ArrayDeque<Step> steps = new ArrayDeque<>();

  @Test
  public void uploadsOnlyMissingAndDifferentSizesAcrossListingPages() throws Exception {
    Path root = temp.newFolder().toPath();
    write(root, PART, "abc");
    write(root, HOUR + "equal.parquet", "different contents with the same size");
    write(root, HOUR + "m + ä.parquet", "abc");
    write(root, HOUR + ".export-temp.tmp", "ignore");
    authorize("account", "test-bucket");
    steps.add(request -> {
      JSONObject body = checkList(request, "account");
      assertFalse(body.has("startFileName"));
      return ok(request, "{\"files\":[{\"fileName\":\"" + PREFIX + HOUR + "equal.parquet\",\"contentLength\":37}],\"nextFileName\":\"next\"}");
    });
    steps.add(request -> {
      assertEquals("next", checkList(request, "account").optString("startFileName"));
      return page(request, "{\"fileName\":\"" + NAME + "\",\"contentLength\":2}" + ",{\"fileName\":\"" + PREFIX + "remote-only.parquet\",\"contentLength\":15}");
    });
    uploadUrl("account", "upload");
    receive("upload", "devices%2Ftest%2Fhrv%2Fsource%3Dwatch%2Fdate%3D2026-12-20%2Fhour%3D10%2Fm%20%2B%20%C3%A4.parquet", 200);
    receive("upload", B2Client.encodeName(NAME), 200);
    assertEquals(2, HiveUpload.sync(root, client(), ALLOWED));
    assertTrue(steps.isEmpty());
  }

  @Test
  public void refreshesAccountAndUploadTokensOnUnauthorized() throws Exception {
    Path root = temp.newFolder().toPath();
    write(root, PART, "abc");
    authorize("expired-account", "test-bucket");
    steps.add(request -> {
      checkList(request, "expired-account");
      return response(request, 401, "{}");
    });
    authorize("new-account", "test-bucket");
    steps.add(request -> {
      checkList(request, "new-account");
      return page(request, "");
    });
    uploadUrl("new-account", "expired-upload");
    receive("expired-upload", B2Client.encodeName(NAME), 401);
    uploadUrl("new-account", "new-upload");
    receive("new-upload", B2Client.encodeName(NAME), 200);
    assertEquals(1, HiveUpload.sync(root, client(), ALLOWED));
    assertTrue(steps.isEmpty());
  }

  @Test
  public void retriesByRelistingAfterAnUncertainServerFailure() throws Exception {
    Path root = temp.newFolder().toPath();
    write(root, PART, "abc");
    authorize("account", "test-bucket");
    steps.add(request -> page(request, ""));
    uploadUrl("account", "upload");
    receive("upload", B2Client.encodeName(NAME), 503);
    assertTrue(assertThrows(B2Client.HttpFailure.class, () -> HiveUpload.sync(root, client(), ALLOWED)).retryable());
    assertTrue(steps.isEmpty());
    authorize("fresh-account", "test-bucket");
    steps.add(request -> {
      checkList(request, "fresh-account");
      return page(request, "{\"fileName\":\"" + NAME + "\",\"contentLength\":3}");
    });
    assertEquals(0, HiveUpload.sync(root, client(), ALLOWED));
    assertTrue(steps.isEmpty());
  }

  @Test
  public void hashesAndUploadsTheSameSnapshotDuringAtomicReplacement() throws Exception {
    Path root = temp.newFolder().toPath();
    Path part = write(root, PART, "abc");
    authorize("account", "test-bucket");
    steps.add(request -> page(request, ""));
    uploadUrl("account", "upload");
    steps.add(request -> {
      Path replacement = write(root, "replacement.tmp", "updated");
      Files.move(replacement, part, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      checkUpload(request, "upload", B2Client.encodeName(NAME));
      return ok(request, "{}");
    });
    assertEquals(1, HiveUpload.sync(root, client(), ALLOWED));
    assertEquals("updated", Files.readString(part));
    assertTrue(steps.isEmpty());
  }

  @Test
  public void doesNotContactB2ForAnEmptyHive() throws Exception {
    assertEquals(0, HiveUpload.sync(temp.newFolder().toPath(), client(), ALLOWED));
  }

  @Test
  public void doesNotUseAnApplicationKeyForAnotherBucket() throws Exception {
    Path root = temp.newFolder().toPath();
    write(root, PART, "abc");
    authorize("account", "other-bucket");
    assertThrows(B2Client.ConfigurationFailure.class, () -> HiveUpload.sync(root, client(), ALLOWED));
    assertTrue(steps.isEmpty());
  }

  @Test
  public void readsLocalEnvWithoutPrintingSecrets() throws IOException {
    Path env = temp.newFile("b2-credentials.env").toPath();
    Files.writeString(env, "bucket:\r\ntest-bucket\r\nkeyID:\r\nkey-id\r\nkeyName:\r\nexample\r\napplicationKey:\r\nfake-secret\r\n");
    B2Credentials parsed = B2Credentials.read(env);
    assertEquals(KEY, parsed);
    assertFalse(parsed.toString().contains("fake-secret"));
    assertThrows(IllegalArgumentException.class, () -> B2Credentials.parse("bucket:\nkeyID:\nkey-id\napplicationKey:\nfake-secret"));
  }

  @Test
  public void rejectsOversizedCredentialFile() throws IOException {
    Path env = temp.newFile("oversized.env").toPath();
    Files.writeString(env, "#".repeat(8193));
    assertThrows(IllegalArgumentException.class, () -> B2Credentials.read(env));
  }

  private B2Client client() {
    OkHttpClient http = new OkHttpClient.Builder().addInterceptor(chain -> {
      assertFalse("Unexpected request for " + chain.request().url(), steps.isEmpty());
      return steps.remove().respond(chain.request());
    }).build();
    return new B2Client(http, KEY, ALLOWED);
  }

  private void authorize(String token, String bucket) {
    steps.add(request -> {
      assertEquals("https://api.backblazeb2.com/b2api/v3/b2_authorize_account", request.url().toString());
      assertEquals(Credentials.basic("key-id", "fake-secret"), request.header("Authorization"));
      return ok(request, "{\"authorizationToken\":\"" + token + "\",\"apiInfo\":{\"storageApi\":{" + "\"apiUrl\":\"https://api001.backblazeb2.com\",\"bucketId\":\"bucket-id\",\"bucketName\":\"" + bucket + "\",\"namePrefix\":\"" + PREFIX + "\"}}}");
    });
  }

  private void uploadUrl(String account, String token) {
    steps.add(request -> {
      assertEquals("GET", request.method());
      assertEquals("https://api001.backblazeb2.com/b2api/v2/b2_get_upload_url?bucketId=bucket-id", request.url().toString());
      assertEquals(account, request.header("Authorization"));
      return ok(request, "{\"uploadUrl\":\"https://pod001.backblaze.com/upload\",\"authorizationToken\":\"" + token + "\"}");
    });
  }

  private void receive(String token, String encodedName, int status) {
    steps.add(request -> {
      checkUpload(request, token, encodedName);
      return response(request, status, "{}");
    });
  }

  private static void checkUpload(Request request, String token, String encodedName) throws IOException {
    assertEquals("POST", request.method());
    assertEquals("https://pod001.backblaze.com/upload", request.url().toString());
    assertEquals(token, request.header("Authorization"));
    assertEquals(encodedName, request.header("X-Bz-File-Name"));
    assertEquals(ABC_SHA1, request.header("X-Bz-Content-Sha1"));
    assertEquals("application/vnd.apache.parquet", request.body().contentType().toString());
    assertEquals(3L, request.body().contentLength());
    Buffer sink = new Buffer();
    request.body().writeTo(sink);
    assertEquals("abc", sink.readUtf8());
  }

  private static Path write(Path root, String name, String content) throws IOException {
    Path file = root.resolve(name);
    Files.createDirectories(file.getParent());
    return Files.writeString(file, content);
  }

  private static JSONObject checkList(Request request, String token) throws IOException {
    assertEquals("POST", request.method());
    assertEquals("https://api001.backblazeb2.com/b2api/v2/b2_list_file_names", request.url().toString());
    assertEquals(token, request.header("Authorization"));
    Buffer sink = new Buffer();
    request.body().writeTo(sink);
    JSONObject body;
    try {
      body = new JSONObject(sink.readUtf8());
    } catch (JSONException e) {
      throw new AssertionError(e);
    }
    assertEquals("bucket-id", body.optString("bucketId"));
    assertEquals(PREFIX, body.optString("prefix"));
    return body;
  }

  private static Response page(Request request, String files) {
    return ok(request, "{\"files\":[" + files + "],\"nextFileName\":null}");
  }

  private static Response ok(Request request, String json) {
    return response(request, 200, json);
  }

  private static Response response(Request request, int code, String json) {
    return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("Test response").body(ResponseBody.create(json, MediaType.get("application/json"))).build();
  }

  @FunctionalInterface
  private interface Step {

    Response respond(Request request) throws IOException;
  }
}
