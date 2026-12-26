package bouquet.ordering;

/** 結束の整合のずれ 1 件（確認用の命令が数える。BR44.3）。 */
public record BundlingGap(String orderNumber, String kind) {
  public static final String RECORD_MISSING = "bundle-record-missing";
  public static final String QUANTITY_MISMATCH = "bundle-quantity-mismatch";
  public static final String RECORD_ORPHAN = "bundle-record-orphan";
  public static final String PLANNED_USE_LEFT = "planned-use-left";
}
