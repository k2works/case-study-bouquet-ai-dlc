package com.bouquet.catalog.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.catalog.parts.BouquetForOrder;
import com.bouquet.catalog.parts.CatalogParts;
import com.bouquet.catalog.parts.OrderingTerms;
import com.bouquet.catalog.parts.UsablePeriod;
import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.catalog.screen.ItemView;
import com.bouquet.shared.Entrance;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

/** 単品と花束の登録と、部品用の 3 つの入口を確かめます（BR3.1〜BR3.5）。操作者の確認だけを、いつも通す実装に替えます。 */
@Tag("u1")
class CatalogRulesTest extends DatabaseTest {

  private static final SessionToken TOKEN = new SessionToken("test");
  private static final OperatorCheck ALWAYS_PASS =
      (token, requirement) ->
          Result.ok(new Operator(OperatorKind.STAFF, 1, "例 花子", Set.of(Role.values())));

  @Autowired private Entrance entrance;
  @Autowired private ProductCheck check;
  @Autowired private ItemRepository items;
  @Autowired private BouquetRepository bouquets;
  @Autowired private CatalogReader reader;
  @Autowired private CatalogParts parts;

  @Autowired private ProductLock lock;

  private CatalogScreen catalog;

  @BeforeEach
  void 操作者の確認を替える() {
    catalog = new CatalogScreenService(entrance, ALWAYS_PASS, check, lock, items, bouquets, reader);
  }

  @Test
  void 単品を登録すると_同じ値で一覧に出る() {
    ItemView rose = valueOf(catalog.registerItem(TOKEN, item(" 赤バラ ", "5", "10", "2", "A 生花")));

    assertThat(rose).isEqualTo(new ItemView(rose.itemId(), "赤バラ", 5, 10, 2, "A 生花"));
    assertThat(valueOf(catalog.items(TOKEN))).containsExactly(rose);
  }

  @Test
  void 引用符や命令のような名前も_文字としてそのまま保存する() {
    String name = "'); drop table catalog.item; -- <script>";

    assertThat(valueOf(catalog.registerItem(TOKEN, item(name, "5", "10", "2", "A 生花"))).name())
        .isEqualTo(name);
    assertThat(valueOf(catalog.items(TOKEN))).hasSize(1);
  }

  @ParameterizedTest
  @CsvSource({
    "shelfLifeDays, 0, 10, 2,", "shelfLifeDays, 366, 10, 2, 365",
    "purchaseUnit, 5, 0, 2,", "purchaseUnit, 5, 10000, 2, 9999",
    "leadTimeDays, 5, 10, -1,", "leadTimeDays, 5, 10, 366, 365"
  })
  void 単品の数が範囲の外なら断り_何も保存しない(
      String field, String shelfLife, String purchaseUnit, String leadTime, String exceededMax) {
    assertThat(catalog.registerItem(TOKEN, item("赤バラ", shelfLife, purchaseUnit, leadTime, "A 生花")))
        .isEqualTo(
            Result.invalid(
                List.of(new FieldError(field, null, FieldReason.OUT_OF_RANGE, exceededMax))));
    assertThat(countOf("catalog.item")).isZero();
  }

  @ParameterizedTest
  @CsvSource({"1, 1, 0", "365, 9999, 365"})
  void 単品の数は範囲の両端まで登録できる(String shelfLife, String purchaseUnit, String leadTime) {
    assertThat(catalog.registerItem(TOKEN, item("赤バラ", shelfLife, purchaseUnit, leadTime, "A 生花")))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 単品の誤りをすべて返す() {
    assertThat(catalog.registerItem(TOKEN, item("", "abc", null, "1.5", "花".repeat(101))))
        .isEqualTo(
            Result.invalid(
                List.of(
                    new FieldError("name", FieldReason.EMPTY),
                    new FieldError("shelfLifeDays", FieldReason.FORMAT),
                    new FieldError("purchaseUnit", FieldReason.EMPTY),
                    new FieldError("leadTimeDays", FieldReason.FORMAT),
                    new FieldError("supplierName", null, FieldReason.TOO_LONG, "101"))));
  }

  @Test
  void 花束を登録すると_販売中になり_商品一覧に出る() {
    long rose = saveItem("赤バラ", 2);
    long babysBreath = saveItem("カスミソウ", 3);

    BouquetSnapshot saved =
        valueOf(
            catalog.registerBouquet(
                TOKEN, bouquet("記念日のバラ", "5000", line(rose, "10"), line(babysBreath, "3"))));

    assertThat(saved)
        .isEqualTo(
            new BouquetSnapshot(
                saved.bouquetId(),
                "記念日のバラ",
                5000,
                SaleStatus.ON_SALE,
                List.of(
                    new BouquetSnapshot.Component(rose, "赤バラ", 10),
                    new BouquetSnapshot.Component(babysBreath, "カスミソウ", 3))));
    assertThat(valueOf(catalog.onSaleBouquets())).containsExactly(saved);
  }

  @Test
  void 単品のない花束は登録できない() {
    assertThat(catalog.registerBouquet(TOKEN, bouquet("記念日のバラ", "5000")))
        .isEqualTo(Result.invalid(List.of(new FieldError("composition", FieldReason.EMPTY))));
    assertThat(countOf("catalog.bouquet")).isZero();
  }

  @Test
  void 花束の誤りを_行の番号を付けてすべて返す() {
    long rose = saveItem("赤バラ", 2);

    assertThat(
            catalog.registerBouquet(
                TOKEN,
                bouquet(
                    "",
                    "0",
                    line(rose, "0"),
                    new BouquetRegistration.Line("", "1"),
                    line(999, "1"),
                    new BouquetRegistration.Line("abc", "x"))))
        .isEqualTo(
            Result.invalid(
                List.of(
                    new FieldError("name", FieldReason.EMPTY),
                    new FieldError("price", FieldReason.OUT_OF_RANGE),
                    new FieldError("quantity", 0, FieldReason.OUT_OF_RANGE, null),
                    new FieldError("itemId", 1, FieldReason.EMPTY, null),
                    new FieldError("itemId", 3, FieldReason.FORMAT, null),
                    new FieldError("quantity", 3, FieldReason.FORMAT, null),
                    new FieldError("itemId", 2, FieldReason.FORMAT, null))));
    assertThat(countOf("catalog.bouquet")).isZero();
  }

  @Test
  void 花束の単品の行は_50_行までである() {
    List<BouquetRegistration.Line> lines =
        IntStream.rangeClosed(1, 51)
            .mapToObj(number -> line(saveItem("単品 " + number, 2), "1"))
            .toList();

    assertThat(
            catalog.registerBouquet(
                TOKEN, new BouquetRegistration("多い", "1", "ON_SALE", lines.subList(0, 50))))
        .isInstanceOf(Result.Ok.class);
    assertThat(
            catalog.registerBouquet(TOKEN, new BouquetRegistration("多すぎる", "1", "ON_SALE", lines)))
        .isEqualTo(
            Result.invalid(
                List.of(new FieldError("composition", null, FieldReason.TOO_LONG, "51"))));
  }

  @Test
  void 注文する花束の内容と_花材がそろう日を読める() {
    BouquetSnapshot saved = saveBouquet();
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED'");

    BouquetForOrder found =
        valueOf(parts.bouquetForOrder(saved.bouquetId(), LocalDate.of(2026, 12, 21)));

    assertThat(found.bouquet().saleStatus()).isEqualTo(SaleStatus.STOPPED);
    assertThat(found.bouquet().composition()).isEqualTo(saved.composition());
    assertThat(found.materialsArriveOn()).isEqualTo(LocalDate.of(2026, 12, 24));
  }

  @Test
  void 入荷日ごとに_使える最後の日を読める() {
    long rose = saveItem("赤バラ", 2);

    assertThat(
            parts.usableUntil(
                rose, List.of(LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 22))))
        .isEqualTo(
            Result.ok(
                List.of(
                    new UsablePeriod(LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 23)),
                    new UsablePeriod(LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 27)))));
  }

  @Test
  void 発注の条件を読める() {
    long rose = saveItem("赤バラ", 2);

    assertThat(parts.orderingTerms(rose, LocalDate.of(2026, 12, 21)))
        .isEqualTo(Result.ok(new OrderingTerms("赤バラ", 10, 2, LocalDate.of(2026, 12, 23))));
  }

  @Test
  void ない花束と単品は_見つからないとして断る() {
    LocalDate today = LocalDate.of(2026, 12, 21);

    assertThat(parts.bouquetForOrder(999, today))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(parts.usableUntil(999, List.of(today)))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(parts.orderingTerms(999, today)).isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
  }

  private BouquetSnapshot saveBouquet() {
    return valueOf(
        catalog.registerBouquet(
            TOKEN,
            bouquet(
                "記念日のバラ",
                "5000",
                line(saveItem("赤バラ", 2), "10"),
                line(saveItem("カスミソウ", 3), "3"))));
  }

  private long saveItem(String name, int leadTimeDays) {
    return items.save(Item.unsaved(name, 5, 10, leadTimeDays, "A 生花")).itemId();
  }

  private static ItemRegistration item(
      String name, String shelfLife, String purchaseUnit, String leadTime, String supplier) {
    return new ItemRegistration(name, shelfLife, purchaseUnit, leadTime, supplier);
  }

  private static BouquetRegistration bouquet(
      String name, String price, BouquetRegistration.Line... composition) {
    return new BouquetRegistration(name, price, "ON_SALE", List.of(composition));
  }

  private static BouquetRegistration.Line line(long itemId, String quantity) {
    return new BouquetRegistration.Line(String.valueOf(itemId), quantity);
  }

  private static <T> T valueOf(Result<T> result) {
    assertThat(result).isInstanceOf(Result.Ok.class);
    return ((Result.Ok<T>) result).value();
  }
}
