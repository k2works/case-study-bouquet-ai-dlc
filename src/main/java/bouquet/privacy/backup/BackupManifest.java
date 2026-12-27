package bouquet.privacy.backup;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 控えの一覧（控えの名前に .json を足したファイル）。個人情報を持たない。
 *
 * @param name 控えの名前
 * @param kind 種類（daily、manual、upgrade、before-restore）
 * @param createdAt 作った時刻（UTC、ISO 8601）
 * @param createdOn 作った日（日本時間）
 * @param appVersion 版の名前
 * @param schemaVersion 表の変更の番号
 * @param orderCount 受注の件数
 * @param stockLotCount 入荷分の件数
 * @param stockRemainingTotal 入荷分の残りの本数の合計
 * @param purchaseOrderCount 発注の件数
 * @param purchaseQuantityTotal 発注の本数の合計
 * @param checksum 検査用の値（sha256: と 64 文字）
 * @param sizeBytes 大きさ
 */
public record BackupManifest(
    String name,
    String kind,
    String createdAt,
    String createdOn,
    String appVersion,
    int schemaVersion,
    long orderCount,
    long stockLotCount,
    long stockRemainingTotal,
    long purchaseOrderCount,
    long purchaseQuantityTotal,
    String checksum,
    long sizeBytes) {
  private static final String VALUE = "(\"(?:[^\"\\\\]|\\\\.)*\"|-?[0-9]+)";
  private static final Pattern PAIR = Pattern.compile("\"([A-Za-z]+)\"\\s*:\\s*" + VALUE);

  /** 一覧の内容を、1 行の JSON にする。 */
  public String toJson() {
    var values = new LinkedHashMap<String, Object>();
    values.put("v", 1);
    values.put("name", name);
    values.put("kind", kind);
    values.put("createdAt", createdAt);
    values.put("createdOn", createdOn);
    values.put("appVersion", appVersion);
    values.put("schemaVersion", schemaVersion);
    values.put("orderCount", orderCount);
    values.put("stockLotCount", stockLotCount);
    values.put("stockRemainingTotal", stockRemainingTotal);
    values.put("purchaseOrderCount", purchaseOrderCount);
    values.put("purchaseQuantityTotal", purchaseQuantityTotal);
    values.put("checksum", checksum);
    values.put("sizeBytes", sizeBytes);
    var text = new StringBuilder("{");
    var first = true;
    for (var entry : values.entrySet()) {
      text.append(first ? "" : ",").append('"').append(entry.getKey()).append("\":");
      first = false;
      var value = entry.getValue();
      if (value instanceof String string) {
        text.append('"').append(string.replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
      } else {
        text.append(value);
      }
    }
    return text.append("}\n").toString();
  }

  /** 読む。形が違う、足りない項目がある、版が 1 でないときは空。 */
  public static Optional<BackupManifest> parse(String json) {
    var values = new HashMap<String, String>();
    var matcher = PAIR.matcher(json);
    while (matcher.find()) {
      var raw = matcher.group(2);
      values.put(
          matcher.group(1),
          raw.startsWith("\"")
              ? raw.substring(1, raw.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\")
              : raw);
    }
    try {
      if (!"1".equals(values.get("v"))) {
        return Optional.empty();
      }
      return Optional.of(
          new BackupManifest(
              required(values, "name"),
              required(values, "kind"),
              required(values, "createdAt"),
              required(values, "createdOn"),
              required(values, "appVersion"),
              Integer.parseInt(required(values, "schemaVersion")),
              Long.parseLong(required(values, "orderCount")),
              Long.parseLong(required(values, "stockLotCount")),
              Long.parseLong(required(values, "stockRemainingTotal")),
              Long.parseLong(required(values, "purchaseOrderCount")),
              Long.parseLong(required(values, "purchaseQuantityTotal")),
              required(values, "checksum"),
              Long.parseLong(required(values, "sizeBytes"))));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  private static String required(HashMap<String, String> values, String key) {
    var value = values.get(key);
    if (value == null) {
      throw new IllegalArgumentException(key);
    }
    return value;
  }
}
