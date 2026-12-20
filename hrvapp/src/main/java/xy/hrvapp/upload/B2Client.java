package xy.hrvapp.upload;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import okhttp3.Call;
import okhttp3.Credentials;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

final class B2Client {
  private static final String AUTHORIZE = "b2_authorize_account";
  private static final String LIST = "b2_list_file_names";
  private static final String GET_UPLOAD_URL = "b2_get_upload_url";
  private static final String UPLOAD = "b2_upload_file";
  private static final String AUTHORIZE_URL = "https://api.backblazeb2.com/b2api/v3/" + AUTHORIZE;
  private static final String API_PATH = "b2api/v2/";
  private static final MediaType JSON = MediaType.get("application/json");
  private static final String HEX = "0123456789ABCDEF";

  private final OkHttpClient http;
  private final B2Credentials credentials;
  private final Guard guard;
  private volatile Call activeCall;
  private Session session;
  private UploadTarget target;
  private String prefix;

  B2Client(OkHttpClient http, B2Credentials credentials, Guard guard) {
    this.http = http;
    this.credentials = credentials;
    this.guard = guard;
  }

  String prefix() throws IOException {
    return session().prefix();
  }

  Map<String, Long> listSizes(Set<String> names) throws IOException {
    Map<String, Long> sizes = new HashMap<>();
    String cursor = null;
    do {
      String start = cursor;
      JSONObject page = accountCall(LIST, auth -> {
        JSONObject body = new JSONObject();
        body.put("bucketId", auth.bucketId());
        body.put("maxFileCount", 1000);
        if (!auth.prefix().isEmpty())
          body.put("prefix", auth.prefix());
        if (start != null)
          body.put("startFileName", start);
        return apiRequest(auth, LIST).post(RequestBody.create(body.toString(), JSON)).build();
      });
      try {
        JSONArray files = page.getJSONArray("files");
        for (int i = 0; i < files.length(); i++) {
          JSONObject file = files.getJSONObject(i);
          String name = file.getString("fileName");
          if (names.contains(name))
            sizes.put(name, file.getLong("contentLength"));
        }
        cursor = page.isNull("nextFileName") ? null : page.getString("nextFileName");
        if (cursor != null && cursor.equals(start))
          throw new IOException("B2 file listing did not advance");
      } catch (JSONException e) {
        throw malformed(LIST);
      }
    } while (cursor != null && sizes.size() < names.size());
    return sizes;
  }

  void upload(String name, String sha1, RequestBody body) throws IOException {
    for (int attempt = 0; ; attempt++) {
      UploadTarget upload = uploadTarget();
      Request request = new Request.Builder().url(upload.url())
          .header("Authorization", upload.token())
          .header("X-Bz-File-Name", encodeName(name))
          .header("X-Bz-Content-Sha1", sha1)
          .post(body).build();
      try {
        exchange(UPLOAD, request);
        return;
      } catch (HttpFailure e) {
        target = null;
        if (e.status != 401 || attempt != 0)
          throw e;
      }
    }
  }

  private UploadTarget uploadTarget() throws IOException {
    if (target == null) {
      JSONObject result = accountCall(GET_UPLOAD_URL, auth -> apiRequest(auth, GET_UPLOAD_URL)
          .url(apiUrl(auth, GET_UPLOAD_URL).newBuilder().addQueryParameter("bucketId", auth.bucketId()).build())
          .build());
      try {
        target = new UploadTarget(https(result.getString("uploadUrl")), result.getString("authorizationToken"));
      } catch (JSONException e) {
        throw malformed(GET_UPLOAD_URL);
      }
    }
    return target;
  }

  private JSONObject accountCall(String operation, AccountRequest request) throws IOException {
    for (int attempt = 0; ; attempt++) {
      Session auth = session();
      try {
        return exchange(operation, request.build(auth));
      } catch (HttpFailure e) {
        session = null;
        target = null;
        if (e.status != 401 || attempt != 0)
          throw e;
      } catch (JSONException e) {
        throw malformed(operation);
      }
    }
  }

  private Session session() throws IOException {
    if (session != null)
      return session;
    JSONObject result = exchange(AUTHORIZE, new Request.Builder().url(AUTHORIZE_URL)
        .header("Authorization", Credentials.basic(credentials.keyId(), credentials.applicationKey())).build());
    try {
      JSONObject api = result.getJSONObject("apiInfo").getJSONObject("storageApi");
      if (api.isNull("bucketId") || !credentials.bucket().equals(api.optString("bucketName")))
        throw new ConfigurationFailure("B2 application key must be restricted to the configured bucket");
      String authorizedPrefix = api.isNull("namePrefix") ? "" : api.getString("namePrefix");
      if (prefix != null && !prefix.equals(authorizedPrefix))
        throw new ConfigurationFailure("B2 application key's name prefix changed during synchronization");
      prefix = authorizedPrefix;
      session = new Session(https(api.getString("apiUrl")), result.getString("authorizationToken"), api.getString("bucketId"), prefix);
      return session;
    } catch (JSONException e) {
      throw malformed(AUTHORIZE);
    }
  }

  private JSONObject exchange(String operation, Request request) throws IOException {
    Call call = http.newCall(request);
    activeCall = call;
    try {
      guard.check();
      try (Response response = call.execute()) {
        if (!response.isSuccessful())
          throw new HttpFailure(operation, response.code());
        if (response.body() == null)
          throw malformed(operation);
        return new JSONObject(response.body().string());
      } catch (JSONException e) {
        throw malformed(operation);
      }
    } finally {
      activeCall = null;
    }
  }

  void cancel() {
    Call call = activeCall;
    if (call != null)
      call.cancel();
  }

  private static Request.Builder apiRequest(Session auth, String operation) {
    return new Request.Builder().url(apiUrl(auth, operation)).header("Authorization", auth.token());
  }

  private static HttpUrl apiUrl(Session auth, String operation) {
    return auth.url().newBuilder().addPathSegments(API_PATH + operation).build();
  }

  private static HttpUrl https(String value) throws IOException {
    HttpUrl url = HttpUrl.parse(value);
    if (url == null || !url.isHttps())
      throw new IOException("Invalid B2 HTTPS endpoint");
    return url;
  }

  private static IOException malformed(String operation) {
    return new IOException("Invalid response for " + operation);
  }

  static String encodeName(String name) {
    StringBuilder encoded = new StringBuilder();
    for (byte utf8 : name.getBytes(StandardCharsets.UTF_8)) {
      int value = utf8 & 0xff;
      if (value >= 'a' && value <= 'z' || value >= 'A' && value <= 'Z' || value >= '0' && value <= '9'
          || value == '-' || value == '_' || value == '.' || value == '~') {
        encoded.append((char) value);
      } else {
        encoded.append('%').append(HEX.charAt(value >>> 4)).append(HEX.charAt(value & 15));
      }
    }
    return encoded.toString();
  }

  @FunctionalInterface interface Guard {
    void check() throws IOException;
  }

  @FunctionalInterface private interface AccountRequest {
    Request build(Session auth) throws JSONException;
  }

  private record Session(HttpUrl url, String token, String bucketId, String prefix) { }
  private record UploadTarget(HttpUrl url, String token) { }

  static final class ConfigurationFailure extends IOException {
    ConfigurationFailure(String message) {
      super(message);
    }
  }

  static final class HttpFailure extends IOException {
    private final String operation;
    private final int status;

    HttpFailure(String operation, int status) {
      super(operation + " returned HTTP " + status);
      this.operation = operation;
      this.status = status;
    }

    boolean retryable() {
      return status == 408 || status == 429 || status >= 500 || (status == 401 && !AUTHORIZE.equals(operation));
    }
  }
}
