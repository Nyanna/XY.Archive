package xy.hrvapp.upload;

import java.util.HashMap;
import java.util.Map;

record B2Credentials(String bucket, String keyId, String applicationKey) {
  static B2Credentials parse(String text) {
    Map<String, String> values = new HashMap<>();
    String pending = null;
    for (String line : text.split("\\r?\\n")) {
      line = line.trim();
      if (line.isEmpty() || line.startsWith("#"))
        continue;
      if (pending != null) {
        if (line.indexOf(':') >= 0 || values.put(pending, line) != null)
          throw invalid();
        pending = null;
        continue;
      }
      int separator = line.indexOf(':');
      if (separator <= 0)
        throw invalid();
      String key = line.substring(0, separator).trim();
      switch (key) {
        case "bucket", "keyID", "keyName", "applicationKey" -> { }
        default -> throw invalid();
      }
      String value = line.substring(separator + 1).trim();
      if (value.isEmpty())
        pending = key;
      else if (values.put(key, value) != null)
        throw invalid();
    }
    if (pending != null || !values.containsKey("bucket") || !values.containsKey("keyID") || !values.containsKey("applicationKey"))
      throw invalid();
    return new B2Credentials(values.get("bucket"), values.get("keyID"), values.get("applicationKey"));
  }

  private static IllegalArgumentException invalid() {
    return new IllegalArgumentException("Invalid managed B2 credentials");
  }

  @Override
  public String toString() {
    return "B2Credentials[redacted]";
  }
}
