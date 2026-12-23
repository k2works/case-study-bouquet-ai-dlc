package bouquet.catalog;

import java.util.Locale;

/** 基本情報の種類（K4 の markUsed）。 */
public enum CatalogKind {
  SUPPLIER("仕入先"),
  ITEM("単品"),
  PRODUCT("商品");

  private final String label;

  CatalogKind(String label) {
    this.label = label;
  }

  /** 画面と操作の記録に示す名前。 */
  public String label() {
    return label;
  }

  /** 操作の記録に残す、対象の種類。 */
  String code() {
    return name().toLowerCase(Locale.ROOT);
  }
}
