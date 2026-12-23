package bouquet.catalog;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * 商品。変えるための読み取りで、読んだときの版を持つ。
 *
 * @param photo 付いている写真の番号。なければ null
 * @param photoDescription 写真の説明。写真がないか、空なら null（BR9.4）
 */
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
    implements CatalogRecord {

  /**
   * 初めて登録する商品。範囲を確かめた後の値を受け取る。
   *
   * @param photoId 保存した後に付いている写真の番号。なければ null
   */
  static ProductRecord first(
      String productCode,
      ProductInput input,
      @Nullable String photoId,
      String staffId,
      Instant now) {
    var photoDescription = input.photo().description();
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
        photoId,
        photoId == null || photoDescription.isEmpty() ? null : photoDescription,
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
        && recipe.equals(other.recipe)
        && Objects.equals(photo, other.photo)
        && Objects.equals(photoDescription, other.photoDescription);
  }

  /** 構成にある単品のコード。 */
  Set<String> itemCodes() {
    return recipe.stream().map(RecipeLine::itemCode).collect(Collectors.toUnmodifiableSet());
  }

  /** ほかの部品に見せる形（K4）。 */
  Product toProduct() {
    return new Product(
        productCode,
        name,
        description,
        priceIncludingTax,
        recipe,
        photo,
        photoDescription,
        isActive);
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
