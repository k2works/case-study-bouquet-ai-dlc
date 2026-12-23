package bouquet.catalog;

import java.time.Instant;

/** 版と、最後に変えた人を持つもの。 */
public sealed interface Versioned permits CatalogRecord, ShopContact {
  int version();

  String updatedBy();

  Instant updatedAt();
}
