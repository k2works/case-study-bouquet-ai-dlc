package bouquet.catalog;

import org.jspecify.annotations.Nullable;

/** 単品の、入れられる項目。形をそろえた後の値を渡す。整数として読めなかった数は null とする。 */
public record ItemInput(
    String name,
    String supplierId,
    @Nullable Integer shelfLifeDays,
    @Nullable Integer leadTimeDays,
    @Nullable Integer purchaseUnit) {}
