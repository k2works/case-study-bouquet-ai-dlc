package bouquet.catalog;

import java.time.Instant;

/** 版と、最後に変えた人を持つ基本情報。 */
sealed interface Versioned permits SupplierRecord, ItemRecord, ProductRecord {
  int version();

  String updatedBy();

  Instant updatedAt();
}
