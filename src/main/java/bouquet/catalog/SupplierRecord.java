package bouquet.catalog;

import java.time.Instant;

/** 仕入先。変えるための読み取りで、読んだときの版を持つ。 */
public record SupplierRecord(
    String supplierId,
    String name,
    String contact,
    boolean isActive,
    boolean isUsed,
    int version,
    String updatedBy,
    Instant updatedAt)
    implements CatalogRecord {

  /** 初めて登録する仕入先。 */
  static SupplierRecord first(String supplierId, SupplierInput input, String staffId, Instant now) {
    return new SupplierRecord(
        supplierId, input.name(), input.contact(), true, false, 1, staffId, now);
  }

  boolean hasSameValues(SupplierInput input) {
    return name.equals(input.name()) && contact.equals(input.contact());
  }
}
