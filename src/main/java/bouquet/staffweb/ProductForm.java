package bouquet.staffweb;

import bouquet.catalog.ProductInput;
import bouquet.catalog.ProductRecord;
import bouquet.shared.InputNormalizer;
import java.util.ArrayList;
import java.util.List;
import org.springframework.util.MultiValueMap;

/** 商品のフォームに入れた文字。整数として読めない値も、直せるようにそのまま残す。 */
public record ProductForm(
    String productCode,
    String name,
    String description,
    String priceIncludingTax,
    List<Line> lines) {
  private static final Line BLANK = new Line("", "");
  static final ProductForm EMPTY = new ProductForm("", "", "", "", List.of(BLANK));

  /** 構成の 1 行。 */
  public record Line(String itemCode, String quantity) {}

  static ProductForm of(ProductRecord product) {
    return new ProductForm(
        product.productCode(),
        product.name(),
        product.description(),
        String.valueOf(product.priceIncludingTax()),
        product.recipe().stream()
            .map(line -> new Line(line.itemCode(), String.valueOf(line.quantity())))
            .toList());
  }

  /** 同じ名前の値を、送られた順のまま読む。構成の行は、単品と本数を順に組にする。 */
  static ProductForm read(MultiValueMap<String, String> values) {
    var items = values.getOrDefault("recipeItem", List.of());
    var quantities = values.getOrDefault("recipeQuantity", List.of());
    var lines = new ArrayList<Line>();
    for (var i = 0; i < items.size(); i++) {
      lines.add(new Line(items.get(i), i < quantities.size() ? quantities.get(i) : ""));
    }
    return new ProductForm(
        first(values, "productCode"),
        first(values, "name"),
        first(values, "description"),
        first(values, "priceIncludingTax"),
        List.copyOf(lines));
  }

  private static String first(MultiValueMap<String, String> values, String name) {
    var value = values.getFirst(name);
    return value == null ? "" : value;
  }

  ProductForm withNewLine() {
    var changed = new ArrayList<>(lines);
    changed.add(BLANK);
    return withLines(changed);
  }

  /** その番号の行を外す。ない番号なら、そのまま返す。 */
  ProductForm withoutLine(int index) {
    var changed = new ArrayList<>(lines);
    if (index >= 0 && index < changed.size()) {
      changed.remove(index);
    }
    return withLines(changed);
  }

  private ProductForm withLines(List<Line> changed) {
    return new ProductForm(productCode, name, description, priceIncludingTax, List.copyOf(changed));
  }

  ProductInput toInput() {
    return new ProductInput(
        InputNormalizer.text(name),
        InputNormalizer.text(description),
        InputNormalizer.integer(priceIncludingTax),
        lines.stream()
            .map(line ->
                new ProductInput.Line(
                    InputNormalizer.code(line.itemCode()),
                    InputNormalizer.integer(line.quantity())))
            .toList());
  }
}
