package bouquet.catalog;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** 商品。変えるための読み取りで、読んだときの版を持つ。写真の 2 つの項目は、U2 が入れるまで空とする。 */
public record ProductRecord(
    String productCode,
    String name,
    String description,
    int priceIncludingTax,
    List<RecipeLine> recipe,
    @Nullable String photo,
    @Nullable String photoDescription,
    boolean isActive,
    boolean isUsed,
    int version,
    String updatedBy,
    Instant updatedAt)
    implements Versioned {

  /** 初めて登録する商品。範囲を確かめた後の値を受け取る。 */
  static ProductRecord first(String productCode, ProductInput input, String staffId, Instant now) {
    var recipe =
        input.recipe().stream()
            .map(line -> new RecipeLine(line.itemCode(), Objects.requireNonNull(line.quantity())))
            .toList();
    return new ProductRecord(
        productCode,
        input.name(),
        input.description(),
        Objects.requireNonNull(input.priceIncludingTax()),
        recipe,
        null,
        null,
        true,
        false,
        1,
        staffId,
        now);
  }

  boolean hasSameValues(ProductRecord other) {
    return name.equals(other.name)
        && description.equals(other.description)
        && priceIncludingTax == other.priceIncludingTax
        && recipe.equals(other.recipe);
  }

  ProductRecord withRecipe(List<RecipeLine> lines) {
    return new ProductRecord(
        productCode,
        name,
        description,
        priceIncludingTax,
        List.copyOf(lines),
        photo,
        photoDescription,
        isActive,
        isUsed,
        version,
        updatedBy,
        updatedAt);
  }
}
