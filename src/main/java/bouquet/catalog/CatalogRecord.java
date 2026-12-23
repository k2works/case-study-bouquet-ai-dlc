package bouquet.catalog;

/** 停止と削除ができる基本情報。 */
public sealed interface CatalogRecord extends Versioned
    permits SupplierRecord, ItemRecord, ProductRecord {
  String name();

  /** 停止していないか。 */
  boolean isActive();

  /** 一度でも使われたか。使われたものは削除できない（BR8.7）。 */
  boolean isUsed();
}
