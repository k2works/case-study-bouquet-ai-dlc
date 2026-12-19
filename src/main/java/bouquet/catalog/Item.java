package bouquet.catalog;

/** 単品（K4 の getItems）。ほかの部品が見るためのもの。 */
public record Item(
    String itemCode,
    String name,
    String supplierId,
    String supplierName,
    String supplierContact,
    int shelfLifeDays,
    int leadTimeDays,
    int purchaseUnit,
    boolean isActive) {}
