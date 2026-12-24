package bouquet.catalog;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * まとまりが終わるまで押さえた商品（K4 の lockProduct）。{@link Product} と同じ項目に、使われた印を足したもの。
 *
 * @param isUsed 使われた印。付いていれば共有の押さえで足りる
 */
public record LockedProduct(
    String productCode,
    String name,
    String description,
    int priceIncludingTax,
    List<RecipeLine> recipe,
    @Nullable String photo,
    @Nullable String photoDescription,
    boolean isActive,
    boolean isUsed) {}
