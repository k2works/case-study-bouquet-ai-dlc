package com.bouquet.catalog.internal;

import com.bouquet.shared.InputCheck;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * 番号 5 の表の変更（V5）の決まりに合わない商品です（NFR8.22）。
 *
 * @param spaced 名前の前後に空白がある商品
 * @param sameNames 前後の空白を除くと同じ名前になる商品の、まとまり
 * @param repeatedLines 1 つの花束に同じ単品がある行の、まとまり
 */
record CatalogProblems(
    List<Product> spaced, List<List<Product>> sameNames, List<List<Line>> repeatedLines) {

  static CatalogProblems in(List<Product> products, List<Line> lines) {
    return new CatalogProblems(
        products.stream()
            .filter(product -> !product.name().equals(product.strippedName()))
            .toList(),
        repeated(
            products.stream()
                .collect(
                    Collectors.groupingBy(
                        product -> product.kind() + product.strippedName(),
                        TreeMap::new,
                        Collectors.toList()))
                .values()),
        repeated(
            lines.stream()
                .collect(
                    Collectors.groupingBy(
                        line -> List.of(line.bouquet(), line.item()),
                        LinkedHashMap::new,
                        Collectors.toList()))
                .values()));
  }

  private static <T> List<List<T>> repeated(Collection<List<T>> groups) {
    return groups.stream().filter(group -> group.size() > 1).toList();
  }

  int count() {
    return spaced.size() + sameNames.size() + repeatedLines.size();
  }

  /** 名前を直す操作で直せる商品かどうかです。 */
  boolean isAboutNameOf(Product product) {
    return spaced.contains(product)
        || sameNames.stream().anyMatch(group -> group.contains(product));
  }

  /** 画面に出す行です。 */
  List<String> texts() {
    List<String> texts = new ArrayList<>();
    addSection(texts, "名前の前後に空白がある商品", spaced.stream().map(Product::spaceText).toList());
    addSection(
        texts,
        "前後の空白を除くと同じ名前になる商品",
        sameNames.stream()
            .map(group -> group.stream().map(Product::text).collect(Collectors.joining("、")))
            .toList());
    addSection(
        texts,
        "1 つの花束に同じ単品がある行",
        repeatedLines.stream()
            .map(group ->
                group.getFirst().bouquet().text()
                    + " "
                    + group.getFirst().item().text()
                    + " "
                    + group.stream()
                        .map(line -> "%d 行目（数量 %d）".formatted(line.number(), line.quantity()))
                        .collect(Collectors.joining("、")))
            .toList());
    return texts;
  }

  private static void addSection(List<String> texts, String title, List<String> rows) {
    if (!rows.isEmpty()) {
      texts.add(title);
      rows.forEach(row -> texts.add("  " + row));
    }
  }

  /** 商品の種類です。 */
  enum Kind {
    ITEM("単品"),
    BOUQUET("花束");

    private final String label;

    Kind(String label) {
      this.label = label;
    }

    String label() {
      return label;
    }
  }

  /** 単品か花束 1 つです。 */
  record Product(Kind kind, long id, String name) {

    String strippedName() {
      return InputCheck.strip(name);
    }

    String text() {
      return "%s %d「%s」".formatted(kind.label(), id, visible(name));
    }

    private String spaceText() {
      int start = name.length() - InputCheck.strip(name + "|").length() + 1;
      if (start == name.length()) {
        return text() + " すべて：" + codes(name);
      }
      int end = start + strippedName().length();
      return text()
          + (start > 0 ? " 前：" + codes(name.substring(0, start)) : "")
          + (end < name.length() ? " 後ろ：" + codes(name.substring(end)) : "");
    }

    private static String codes(String spaces) {
      return spaces
          .chars()
          .mapToObj(character -> "U+%04X".formatted(character))
          .collect(Collectors.joining(" "));
    }

    /** 改行などの、見えない文字で表示がくずれないようにします。 */
    static String visible(String name) {
      return name.replaceAll("[\\p{Cntrl}\\u2028\\u2029]", "\uFFFD");
    }
  }

  /**
   * 花束で使う単品の 1 行です。
   *
   * @param number 1 からの行の番号
   */
  record Line(Product bouquet, int number, Product item, int quantity) {

    String text() {
      return "%d 行目 %s %d".formatted(number, Product.visible(item.name()), quantity);
    }
  }
}
