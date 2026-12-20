package com.bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.BouquetRegistration.Line;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.catalog.screen.ItemView;
import com.bouquet.catalog.screen.ProductToChange;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** 単品と花束の検査、同じ名前、修正、販売状態の切り替えの決まりを確かめます（BR13.1〜BR16.1、NFR5.16、NFR5.17、NFR11.9）。 */
@Tag("u3")
class ProductRulesTest extends DatabaseTest {

  private static final String ON_SALE = "ON_SALE";
  private static final String STOPPED = "STOPPED";

  @Autowired private CatalogScreen catalog;
  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  private SessionToken staff;

  @BeforeEach
  void すべての役割のスタッフがログインする() {
    staff = testAccounts.loggedInStaff(Role.values());
  }

  // ---- 検査（登録と修正で同じ） ----

  static Stream<Arguments> 単品の誤り() {
    return Stream.of(
        Arguments.of(
            item("", "", "", "", ""),
            List.of(
                error("name", FieldReason.EMPTY),
                error("shelfLifeDays", FieldReason.EMPTY),
                error("purchaseUnit", FieldReason.EMPTY),
                error("leadTimeDays", FieldReason.EMPTY),
                error("supplierName", FieldReason.EMPTY))),
        Arguments.of(
            item("花".repeat(101), "0", "0", "-1", "花".repeat(101)),
            List.of(
                error("name", FieldReason.TOO_LONG, "101"),
                error("shelfLifeDays", FieldReason.OUT_OF_RANGE),
                error("purchaseUnit", FieldReason.OUT_OF_RANGE),
                error("leadTimeDays", FieldReason.OUT_OF_RANGE),
                error("supplierName", FieldReason.TOO_LONG, "101"))),
        Arguments.of(
            item("赤\u0007バラ", "366", "10000", "366", "A\n生花"),
            List.of(
                error("name", FieldReason.FORMAT),
                error("shelfLifeDays", FieldReason.OUT_OF_RANGE, "365"),
                error("purchaseUnit", FieldReason.OUT_OF_RANGE, "9999"),
                error("leadTimeDays", FieldReason.OUT_OF_RANGE, "365"),
                error("supplierName", FieldReason.FORMAT))),
        Arguments.of(
            item("赤\u0007".repeat(60), "1.5", "五", "abc", "A 生花"),
            List.of(
                error("name", FieldReason.TOO_LONG, "120"),
                error("shelfLifeDays", FieldReason.FORMAT),
                error("purchaseUnit", FieldReason.FORMAT),
                error("leadTimeDays", FieldReason.FORMAT))));
  }

  @ParameterizedTest
  @MethodSource("単品の誤り")
  void 単品の誤りは_登録でも修正でも_一度にすべて返し_何も保存しない(ItemRegistration input, List<FieldError> errors) {
    long itemId = shop.item("ひまわり");
    List<String> before = rowsOf("catalog.item");

    assertThat(catalog.registerItem(staff, input)).isEqualTo(Result.invalid(errors));
    assertThat(catalog.changeItem(staff, id(itemId), "1", input)).isEqualTo(Result.invalid(errors));

    assertThat(rowsOf("catalog.item")).isEqualTo(before);
  }

  @ParameterizedTest
  @CsvSource({"1, 1, 0", "365, 9999, 365"})
  void 単品の数は_範囲の両端まで登録も修正もできる(String shelfLife, String unit, String leadTime) {
    ItemRegistration input = item("花".repeat(100), shelfLife, unit, leadTime, "花".repeat(100));
    ItemView saved = valueOf(catalog.registerItem(staff, input));

    assertThat(valueOf(catalog.changeItem(staff, id(saved.itemId()), "1", input))).isEqualTo(saved);
    assertThat(saved.leadTimeDays()).isEqualTo(Integer.parseInt(leadTime));
  }

  @Test
  void 花束の欄と行の誤りは_登録でも修正でも_画面の行の番号で_一度にすべて返す() {
    long bouquetId = shop.bouquet("春の花束", 3000);
    String rose = id(shop.item("赤バラ"));
    BouquetRegistration input =
        bouquet(
            " ",
            "10000000",
            "SOLD",
            new Line("", ""),
            new Line(rose, "0"),
            new Line(null, "3"),
            new Line(" ", "\u3000"),
            new Line(rose, ""),
            new Line("999", "10000"),
            new Line("abc", "x"));
    Result<?> expected =
        Result.invalid(
            List.of(
                error("name", FieldReason.EMPTY),
                error("price", FieldReason.OUT_OF_RANGE, "9999999"),
                error("saleStatus", FieldReason.FORMAT),
                rowError(1, "quantity", FieldReason.OUT_OF_RANGE, null),
                rowError(2, "itemId", FieldReason.EMPTY, null),
                rowError(4, "quantity", FieldReason.EMPTY, null),
                rowError(5, "quantity", FieldReason.OUT_OF_RANGE, "9999"),
                rowError(6, "itemId", FieldReason.FORMAT, null),
                rowError(6, "quantity", FieldReason.FORMAT, null),
                rowError(4, "itemId", FieldReason.DUPLICATE, "赤バラ"),
                rowError(5, "itemId", FieldReason.FORMAT, null)));

    assertThat(catalog.registerBouquet(staff, input)).isEqualTo(expected);
    assertThat(catalog.changeBouquet(staff, id(bouquetId), "1", input)).isEqualTo(expected);
    assertThat(countOf("catalog.bouquet")).isEqualTo(1);
  }

  @ParameterizedTest
  @ValueSource(strings = {"1", "9999999"})
  void 価格は範囲の両端まで_登録も修正もできる(String price) {
    BouquetRegistration input = bouquet("春の花束", price, ON_SALE, line(shop.item("赤バラ"), "9999"));
    BouquetSnapshot saved = valueOf(catalog.registerBouquet(staff, input));

    assertThat(saved.price()).isEqualTo(Integer.parseInt(price));
    assertThat(valueOf(catalog.changeBouquet(staff, id(saved.bouquetId()), "1", input)))
        .isEqualTo(saved);
  }

  @Test
  void 使う単品が_1_行もなければ_登録でも修正でも断る() {
    long bouquetId = shop.bouquet("春の花束", 3000);
    BouquetRegistration input = bouquet("夏の花束", "3000", ON_SALE, new Line("", ""));
    Result<?> expected = Result.invalid(List.of(error("composition", FieldReason.EMPTY)));

    assertThat(catalog.registerBouquet(staff, input)).isEqualTo(expected);
    assertThat(catalog.changeBouquet(staff, id(bouquetId), "1", input)).isEqualTo(expected);
  }

  @Test
  void 使う単品は_空の行を除いて_50_行までである() {
    List<Line> lines = new ArrayList<>(List.of(new Line("", "")));
    IntStream.rangeClosed(1, 50).forEach(number -> lines.add(line(shop.item("単品 " + number), "1")));

    BouquetSnapshot saved =
        valueOf(
            catalog.registerBouquet(staff, new BouquetRegistration("春の花束", "1", ON_SALE, lines)));
    assertThat(saved.composition()).hasSize(50);

    lines.add(new Line("x", "x"));
    BouquetRegistration tooMany = new BouquetRegistration("夏の花束", "1", ON_SALE, lines);
    Result<?> expected = Result.invalid(List.of(error("composition", FieldReason.TOO_LONG, "51")));
    assertThat(catalog.registerBouquet(staff, tooMany)).isEqualTo(expected);
    assertThat(catalog.changeBouquet(staff, id(saved.bouquetId()), "1", tooMany))
        .isEqualTo(expected);
  }

  // ---- 同じ名前 ----

  @Test
  void 同じ名前の単品は_前後の空白が違っても断り_自分の名前のままなら直せる() {
    long rose = shop.item("赤バラ");
    long sunflower = shop.item("ひまわり");
    ItemRegistration sameName = item("\u3000赤バラ ", "0", "10", "2", "A 生花");
    Result<?> expected =
        Result.invalid(
            List.of(
                error("name", FieldReason.DUPLICATE),
                error("shelfLifeDays", FieldReason.OUT_OF_RANGE)));

    assertThat(catalog.registerItem(staff, sameName)).isEqualTo(expected);
    assertThat(catalog.changeItem(staff, id(sunflower), "1", sameName)).isEqualTo(expected);
    assertThat(catalog.changeItem(staff, id(rose), "1", item("赤バラ", "7", "20", "0", "B 園芸")))
        .isEqualTo(Result.ok(new ItemView(rose, "赤バラ", 7, 20, 0, "B 園芸")));
    assertThat(catalog.registerItem(staff, item("赤ﾊﾞﾗ", "5", "10", "2", "A 生花")))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 販売停止の花束と同じ名前も断り_自分の名前のままなら直せる() {
    long stopped = shop.bouquet("春の花束", 3000);
    long other = shop.bouquet("夏の花束", 3000);
    valueOf(catalog.changeSaleStatus(staff, id(stopped), STOPPED));
    Line line = line(shop.item("赤バラ"), "10");
    Result<?> expected = Result.invalid(List.of(error("name", FieldReason.DUPLICATE)));

    assertThat(catalog.registerBouquet(staff, bouquet("春の花束 ", "1", ON_SALE, line)))
        .isEqualTo(expected);
    assertThat(catalog.changeBouquet(staff, id(other), "1", bouquet("春の花束", "1", ON_SALE, line)))
        .isEqualTo(expected);
    assertThat(catalog.changeBouquet(staff, id(stopped), "2", bouquet("春の花束", "1", STOPPED, line)))
        .isInstanceOf(Result.Ok.class);
  }

  // ---- 修正 ----

  @Test
  void 単品を直すと_今の内容と更新の回数が変わり_使っている花束にも新しい名前が出る() {
    long bouquetId = shop.bouquet("春の花束", 3000);
    long itemId = itemOf(bouquetId);

    valueOf(catalog.changeItem(staff, id(itemId), "1", item(" 白バラ ", "1", "2", "3", "B 園芸")));

    assertThat(catalog.itemToChange(staff, id(itemId)))
        .isEqualTo(
            Result.ok(new ProductToChange<>(new ItemView(itemId, "白バラ", 1, 2, 3, "B 園芸"), 2)));
    assertThat(valueOf(catalog.onSaleBouquets()).getFirst().composition().getFirst().itemName())
        .isEqualTo("白バラ");
  }

  @Test
  void 花束を直すと_5_つの内容がまとめて変わる() {
    long bouquetId = shop.bouquet("春の花束", 3000);
    long rose = shop.item("赤バラ");
    long sunflower = shop.item("ひまわり");

    BouquetSnapshot saved =
        valueOf(
            catalog.changeBouquet(
                staff,
                id(bouquetId),
                "1",
                bouquet("夏の花束", "4000", STOPPED, line(sunflower, "3"), line(rose, "5"))));

    assertThat(saved)
        .isEqualTo(
            new BouquetSnapshot(
                bouquetId,
                "夏の花束",
                4000,
                SaleStatus.STOPPED,
                List.of(
                    new BouquetSnapshot.Component(sunflower, "ひまわり", 3),
                    new BouquetSnapshot.Component(rose, "赤バラ", 5))));
    assertThat(catalog.bouquetToChange(staff, id(bouquetId)))
        .isEqualTo(Result.ok(new ProductToChange<>(saved, 2)));
    assertThat(catalog.bouquets(staff)).isEqualTo(Result.ok(List.of(saved)));
  }

  @Test
  void 販売停止として登録した花束は_スタッフの一覧だけに出る() {
    BouquetSnapshot saved =
        valueOf(
            catalog.registerBouquet(
                staff, bouquet("春の花束", "3000", STOPPED, line(shop.item("赤バラ"), "1"))));

    assertThat(saved.saleStatus()).isEqualTo(SaleStatus.STOPPED);
    assertThat(catalog.onSaleBouquets()).isEqualTo(Result.ok(List.of()));
    assertThat(catalog.bouquets(staff)).isEqualTo(Result.ok(List.of(saved)));
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"999", "0", "-1", "abc", "", "1 or 1=1", "99999999999999999999"})
  void ない番号と壊れた番号は_見つからないとして断る(String id) {
    shop.bouquet("春の花束", 3000);
    Result<?> notFound = Result.refused(RefusalReason.NOT_FOUND);

    assertThat(catalog.itemToChange(staff, id)).isEqualTo(notFound);
    assertThat(catalog.bouquetToChange(staff, id)).isEqualTo(notFound);
    // 更新の回数と入力も誤っているが、先に調べる番号で断る
    assertThat(catalog.changeItem(staff, id, "x", item("", "", "", "", ""))).isEqualTo(notFound);
    assertThat(catalog.changeBouquet(staff, id, "x", bouquet("", "", ""))).isEqualTo(notFound);
    assertThat(catalog.changeSaleStatus(staff, id, STOPPED)).isEqualTo(notFound);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"2", "0", "-1", "", "x", "1.0", "99999999999"})
  void 更新の回数が違うか壊れていれば_入力を調べる前に_先に更新されたとして断る(String revision) {
    long bouquetId = shop.bouquet("春の花束", 3000);
    long itemId = itemOf(bouquetId);
    List<String> before = rows();
    Result<?> alreadyUpdated = Result.refused(RefusalReason.ALREADY_UPDATED);

    assertThat(catalog.changeItem(staff, id(itemId), revision, item("", "", "", "", "")))
        .isEqualTo(alreadyUpdated);
    assertThat(catalog.changeBouquet(staff, id(bouquetId), revision, bouquet("", "", "")))
        .isEqualTo(alreadyUpdated);
    assertThat(rows()).isEqualTo(before);
  }

  // ---- 販売状態の切り替え ----

  @Test
  void 販売を止めると商品一覧から消え_戻すとまた出る_変わらない切り替えでは何も変えない() {
    long bouquetId = shop.bouquet("春の花束", 3000);

    assertThat(catalog.changeSaleStatus(staff, id(bouquetId), STOPPED))
        .isEqualTo(Result.ok(SaleStatus.STOPPED));
    assertThat(catalog.onSaleBouquets()).isEqualTo(Result.ok(List.of()));
    assertThat(revisionOf(bouquetId)).isEqualTo(2);

    assertThat(catalog.changeSaleStatus(staff, id(bouquetId), STOPPED))
        .isEqualTo(Result.ok(SaleStatus.STOPPED));
    assertThat(revisionOf(bouquetId)).isEqualTo(2);

    assertThat(catalog.changeSaleStatus(staff, id(bouquetId), ON_SALE))
        .isEqualTo(Result.ok(SaleStatus.ON_SALE));
    assertThat(valueOf(catalog.onSaleBouquets()))
        .extracting(BouquetSnapshot::name)
        .containsExactly("春の花束");
    assertThat(revisionOf(bouquetId)).isEqualTo(3);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "SOLD", "stopped"})
  void 知らない販売状態には切り替えられない(String saleStatus) {
    long bouquetId = shop.bouquet("春の花束", 3000);

    assertThat(catalog.changeSaleStatus(staff, id(bouquetId), saleStatus))
        .isEqualTo(Result.invalid(List.of(error("saleStatus", FieldReason.FORMAT))));
    assertThat(revisionOf(bouquetId)).isEqualTo(1);
  }

  private int revisionOf(long bouquetId) {
    return jdbc.queryForObject(
        "select revision from catalog.bouquet where bouquet_id = ?", Integer.class, bouquetId);
  }

  private long itemOf(long bouquetId) {
    return jdbc.queryForObject(
        "select item_id from catalog.bouquet_component where bouquet_id = ?",
        Long.class,
        bouquetId);
  }

  private List<String> rows() {
    return Stream.of("catalog.item", "catalog.bouquet", "catalog.bouquet_component")
        .flatMap(table -> rowsOf(table).stream())
        .toList();
  }

  private List<String> rowsOf(String table) {
    return jdbc.queryForList(
        "select t::text as line from %s t order by line".formatted(table), String.class);
  }

  private static String id(long id) {
    return String.valueOf(id);
  }

  private static Line line(long itemId, String quantity) {
    return new Line(id(itemId), quantity);
  }

  private static ItemRegistration item(
      String name, String shelfLife, String unit, String leadTime, String supplier) {
    return new ItemRegistration(name, shelfLife, unit, leadTime, supplier);
  }

  private static BouquetRegistration bouquet(
      String name, String price, String saleStatus, Line... lines) {
    return new BouquetRegistration(name, price, saleStatus, List.of(lines));
  }

  private static FieldError error(String field, FieldReason reason) {
    return new FieldError(field, reason);
  }

  private static FieldError error(String field, FieldReason reason, String detail) {
    return new FieldError(field, null, reason, detail);
  }

  private static FieldError rowError(int row, String field, FieldReason reason, String detail) {
    return new FieldError(field, row, reason, detail);
  }

  private static <T> T valueOf(Result<T> result) {
    assertThat(result).isInstanceOf(Result.Ok.class);
    return ((Result.Ok<T>) result).value();
  }
}
