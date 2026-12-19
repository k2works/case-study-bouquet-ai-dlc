package bouquet.catalog;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** 商品（K4 の getProducts）。ほかの部品が見るためのもの。 */
public record Product(
    String productCode,
    String name,
    String description,
    int priceIncludingTax,
    List<RecipeLine> recipe,
    @Nullable String photo,
    @Nullable String photoDescription,
    boolean isActive) {}
