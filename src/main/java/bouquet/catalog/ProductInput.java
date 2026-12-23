package bouquet.catalog;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** 商品の、入れられる項目。形をそろえた後の値を渡す。整数として読めなかった数は null とする。 */
public record ProductInput(
    String name,
    String description,
    @Nullable Integer priceIncludingTax,
    List<Line> recipe,
    PhotoInput photo) {

  /** 写真のない商品。 */
  public ProductInput(
      String name, String description, @Nullable Integer priceIncludingTax, List<Line> recipe) {
    this(name, description, priceIncludingTax, recipe, PhotoInput.NONE);
  }

  /** 構成の 1 行。 */
  public record Line(String itemCode, @Nullable Integer quantity) {}
}
