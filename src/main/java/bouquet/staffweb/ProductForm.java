package bouquet.staffweb;

import bouquet.catalog.PhotoFile;
import bouquet.catalog.PhotoInput;
import bouquet.catalog.ProductInput;
import bouquet.catalog.ProductRecord;
import bouquet.shared.InputNormalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.util.MultiValueMap;

/** 商品のフォームに入れた文字。整数として読めない値も、直せるようにそのまま残す。選んだ写真は残せない。 */
public record ProductForm(
    String productCode,
    String name,
    String description,
    String priceIncludingTax,
    List<Line> lines,
    Photo photo) {
  private static final Line BLANK = new Line("", "");
  static final ProductForm EMPTY =
      new ProductForm("", "", "", "", List.of(BLANK), new Photo("", "", false));

  /** 構成の 1 行。 */
  public record Line(String itemCode, String quantity) {}

  /**
   * 写真の欄。
   *
   * @param readId 画面を開いたときに付いていた写真の番号。なければ空
   * @param isRemoved 「写真を外す」を選んだか
   */
  public record Photo(String readId, String description, boolean isRemoved) {
    private static final Pattern ID = Pattern.compile("[0-9a-f]{32}");

    /** 画面の場所に使うため、番号の形でない値は捨てる。 */
    static Photo read(MultiValueMap<String, String> values) {
      var id = first(values, "readPhoto");
      return new Photo(
          ID.matcher(id).matches() ? id : "",
          first(values, "photoDescription"),
          first(values, "removePhoto").equals("true"));
    }
  }

  static ProductForm of(ProductRecord product) {
    return new ProductForm(
        product.productCode(),
        product.name(),
        product.description(),
        String.valueOf(product.priceIncludingTax()),
        product.recipe().stream()
            .map(line -> new Line(line.itemCode(), String.valueOf(line.quantity())))
            .toList(),
        new Photo(
            Objects.requireNonNullElse(product.photo(), ""),
            Objects.requireNonNullElse(product.photoDescription(), ""),
            false));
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
        List.copyOf(lines),
        Photo.read(values));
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
    return new ProductForm(
        productCode, name, description, priceIncludingTax, List.copyOf(changed), photo);
  }

  /**
   * @param file 新しく選んだ写真。選んでいなければ null
   */
  ProductInput toInput(@Nullable PhotoFile file) {
    return new ProductInput(
        InputNormalizer.text(name),
        InputNormalizer.text(description),
        InputNormalizer.integer(priceIncludingTax),
        lines.stream()
            .map(line ->
                new ProductInput.Line(
                    InputNormalizer.code(line.itemCode()),
                    InputNormalizer.integer(line.quantity())))
            .toList(),
        new PhotoInput(InputNormalizer.text(photo.description()), photo.isRemoved(), file));
  }
}
