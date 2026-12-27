package bouquet.privacy;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** 印と 1 日 1 回の処理の記録が使う、平らな JSON（文字、数、真偽、null だけ）の書き方と読み方。外の部品に頼らない。 */
final class FlatJson {
  private static final String VALUE = "(?:\"(?:[^\"\\\\]|\\\\.)*\"|-?[0-9]+|true|false|null)";
  private static final Pattern OBJECT =
      Pattern.compile(
          "\\{\\s*(?:\"[A-Za-z]+\"\\s*:\\s*"
              + VALUE
              + "(?:\\s*,\\s*\"[A-Za-z]+\"\\s*:\\s*"
              + VALUE
              + ")*)?\\s*\\}");
  private static final Pattern PAIR = Pattern.compile("\"([A-Za-z]+)\"\\s*:\\s*(" + VALUE + ")");

  private FlatJson() {}

  /** 平らな JSON に書く。値は String、Number、Boolean、null。 */
  static String write(Map<String, Object> values) {
    var text = new StringBuilder("{");
    var first = true;
    for (var entry : values.entrySet()) {
      if (!first) {
        text.append(',');
      }
      first = false;
      text.append('"').append(entry.getKey()).append("\":");
      var value = entry.getValue();
      if (value == null) {
        text.append("null");
      } else if (value instanceof String string) {
        text.append('"').append(string.replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
      } else {
        text.append(value);
      }
    }
    return text.append('}').toString();
  }

  /** 読む。形が違えば空。値は、文字なら引用符を外した文字、それ以外は書かれたままの文字。null は含めない。 */
  static Optional<Map<String, String>> read(String text) {
    var trimmed = text.strip();
    if (!OBJECT.matcher(trimmed).matches()) {
      return Optional.empty();
    }
    var values = new HashMap<String, String>();
    var matcher = PAIR.matcher(trimmed);
    while (matcher.find()) {
      var raw = matcher.group(2);
      if (raw.equals("null")) {
        continue;
      }
      var value =
          raw.startsWith("\"")
              ? raw.substring(1, raw.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\")
              : raw;
      if (values.put(matcher.group(1), value) != null) {
        return Optional.empty();
      }
    }
    return Optional.of(values);
  }

  static Map<String, Object> ordered() {
    return new LinkedHashMap<>();
  }
}
