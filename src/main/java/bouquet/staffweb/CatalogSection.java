package bouquet.staffweb;

import bouquet.catalog.CatalogKind;
import org.jspecify.annotations.Nullable;

/** 基本情報（S8）のうち、停止と削除ができる種類ごとの場所。 */
enum CatalogSection {
  PRODUCT(CatalogKind.PRODUCT, "/basic-info/products", Failure.PRODUCT_NOT_FOUND),
  ITEM(CatalogKind.ITEM, "/basic-info/items", Failure.ITEM_NOT_FOUND),
  SUPPLIER(CatalogKind.SUPPLIER, "/basic-info/suppliers", Failure.SUPPLIER_NOT_FOUND);

  /** 停止、解除、削除の入口に共通の場所。 */
  static final String ONE = "/basic-info/{list:products|items|suppliers}/{code}";

  private final CatalogKind kind;
  private final String path;
  private final Failure notFound;

  CatalogSection(CatalogKind kind, String path, Failure notFound) {
    this.kind = kind;
    this.path = path;
    this.notFound = notFound;
  }

  static CatalogSection of(String list) {
    return switch (list) {
      case "products" -> PRODUCT;
      case "items" -> ITEM;
      case "suppliers" -> SUPPLIER;
      default -> throw new FailureException(Failure.NOT_FOUND);
    };
  }

  CatalogKind kind() {
    return kind;
  }

  Failure notFound() {
    return notFound;
  }

  ListPlace place(@Nullable String stopped) {
    return ListPlace.of(path, stopped);
  }

  /** 1 つの対象の画面の場所。後に /edit などを付ける。 */
  String pathOf(String code) {
    return path + "/" + BasicInfoPages.encode(code);
  }
}
