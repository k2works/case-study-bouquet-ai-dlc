package bouquet.catalog;

import java.time.Instant;
import java.util.Objects;

/** 単品。変えるための読み取りで、読んだときの版を持つ。 */
public record ItemRecord(
    String itemCode,
    String name,
    String supplierId,
    int shelfLifeDays,
    int leadTimeDays,
    int purchaseUnit,
    boolean isActive,
    boolean isUsed,
    int version,
    String updatedBy,
    Instant updatedAt)
    implements CatalogRecord {

  /** 初めて登録する単品。範囲を確かめた後の値を受け取る。 */
  static ItemRecord first(String itemCode, ItemInput input, String staffId, Instant now) {
    return new ItemRecord(
        itemCode,
        input.name(),
        input.supplierId(),
        Objects.requireNonNull(input.shelfLifeDays()),
        Objects.requireNonNull(input.leadTimeDays()),
        Objects.requireNonNull(input.purchaseUnit()),
        true,
        false,
        1,
        staffId,
        now);
  }

  boolean hasSameValues(ItemRecord other) {
    return name.equals(other.name)
        && supplierId.equals(other.supplierId)
        && shelfLifeDays == other.shelfLifeDays
        && leadTimeDays == other.leadTimeDays
        && purchaseUnit == other.purchaseUnit;
  }
}
