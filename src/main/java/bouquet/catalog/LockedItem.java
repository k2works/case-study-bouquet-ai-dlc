package bouquet.catalog;

/** まとまりが終わるまで押さえた単品。 */
public record LockedItem(String itemCode, int shelfLifeDays, boolean isActive) {}
