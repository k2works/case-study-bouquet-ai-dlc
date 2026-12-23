package bouquet.purchasing;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.purchasing.calculation.ShortageGap;
import bouquet.purchasing.calculation.ShortageQuery;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u4")
@DisplayName("余りと廃棄の見込み、取り消しと日付変更の影響、入荷の前後の不足の比べ（US4.7、BR23.4、BR25.2、BR28、BR24.5）")
class PurchasePreviewTest extends PurchaseCase {
  private static final LocalDate DAY5 = TODAY.plusDays(5);

  private static void use(String id, String itemCode, LocalDate date, int quantity) {
    database
        .asOwner()
        .sql(
            "INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)"
                + " VALUES (:id, :id, :item, :date, :quantity)")
        .param("id", id)
        .param("item", itemCode)
        .param("date", date)
        .param("quantity", quantity)
        .update();
  }

  private static void longLife(String itemCode) {
    database
        .asOwner()
        .sql("UPDATE item SET shelf_life_days = 30 WHERE item_code = :code")
        .param("code", itemCode)
        .update();
  }

  private static int plannedRows() {
    return count("planned_arrival") + count("purchase_order") + count("stock_lot");
  }

  // ---- 発注の前の余りと廃棄の見込み ----

  @Test
  @DisplayName("余りは、切り上げた本数か人が変えた本数から必要な本数を引いて決まり、0 のときは「余りなし」。何も保存しない")
  void surplus() {
    var rounded = purchasing.preview("BA001", 120, null, DAY5).value();
    var changed = purchasing.preview("BA001", 120, 300, DAY5).value();
    var exact = purchasing.preview("BA001", 200, null, DAY5).value();

    assertThat(rounded.orderedQuantity()).isEqualTo(200);
    assertThat(rounded.surplus()).isEqualTo(80);
    assertThat(rounded.surplusText()).isEqualTo("余り 80 本");
    assertThat(changed.surplus()).isEqualTo(180);
    assertThat(exact.surplusText()).isEqualTo("余りなし");
    assertThat(plannedRows()).isZero();
  }

  @Test
  @DisplayName("単品と必要な本数が確かでないうちと、入荷予定日が範囲外のうちは、余りも見込みも示さず断る")
  void noPreviewForInvalidInput() {
    assertThat(purchasing.preview("NONE", 120, null, DAY5).isDone()).isFalse();
    assertThat(purchasing.preview("BA001", 0, null, DAY5).isDone()).isFalse();
    assertThat(purchasing.preview("BA001", 120, null, TODAY).isDone()).isFalse();
    assertThat(purchasing.preview("BA001", 120, null, null).isDone()).isFalse();
  }

  @Test
  @DisplayName("廃棄が増える見込みなら、増減と日付、本数を示し、増えないときは増減が 0")
  void wasteForecast() {
    var wasted = purchasing.preview("BA001", 120, null, DAY5).value().waste();
    use("U1", "BA001", DAY5.plusDays(1), 200);
    var used = purchasing.preview("BA001", 120, null, DAY5).value().waste();

    assertThat(wasted.isAvailable()).isTrue();
    assertThat(wasted.change()).isEqualTo(200);
    assertThat(wasted.increased()).extracting(ShortageGap::quantity).containsExactly(200);
    assertThat(used.change()).isZero();
    assertThat(used.increased()).isEmpty();
  }

  @Test
  @DisplayName("廃棄が増えても、記録は止まらない")
  void wasteDoesNotBlockRecording() {
    assertThat(purchasing.record(SATO, purchase("BA001", 120, DAY5, 1)).isDone()).isTrue();
  }

  // ---- 取り消しと日付変更の影響 ----

  @Test
  @DisplayName("取り消すと新しく生じる不足の日付と本数を、何も保存せずに示す")
  void cancelImpact() {
    longLife("BA001");
    use("U1", "BA001", TODAY.plusDays(10), 100);
    var order = recorded("BA001", 100, DAY5, 1);
    var before = plannedRows();

    var impact = purchasing.cancelImpact(order.purchaseNumber()).value();

    assertThat(impact.isAvailable()).isTrue();
    assertThat(impact.newShortages()).containsExactly(new ShortageGap(TODAY.plusDays(10), 100));
    assertThat(impact.order().purchaseNumber()).isEqualTo("P000001");
    assertThat(plannedRows()).isEqualTo(before);
    assertThat(purchasing.cancelImpact("P000099").isDone()).isFalse();
  }

  @Test
  @DisplayName("入荷予定日を遅らせたために新しく生じる不足を示す。入荷予定は二重に数えない")
  void arrivalImpact() {
    longLife("BA001");
    use("U1", "BA001", TODAY.plusDays(10), 100);
    var order = recorded("BA001", 100, DAY5, 1);

    var later = purchasing.arrivalImpact(order.purchaseNumber(), TODAY.plusDays(12)).value();
    var same = purchasing.arrivalImpact(order.purchaseNumber(), TODAY.plusDays(8)).value();

    assertThat(later.newShortages()).containsExactly(new ShortageGap(TODAY.plusDays(10), 100));
    assertThat(same.newShortages()).isEmpty();
  }

  // ---- 入荷の前後の不足の比べ ----

  @Test
  @DisplayName("入荷の前の不足を運び、後の不足と比べて、新しく生じた不足と増えた不足を示す。もとからあった不足は示さない")
  void comparesShortages() {
    longLife("BA001");
    use("U1", "BA001", TODAY.plusDays(10), 150);
    var order = recorded("BA001", 100, DAY5, 1);
    var before = purchasing.shortagesOf("BA001");
    assertThat(before).containsExactly(new ShortageGap(TODAY.plusDays(10), 50));
    var pairs = ShortageQuery.encode(before);

    purchasing.receive(SATO, new NewReceipt(order.purchaseNumber(), 1, TODAY, 60, key(2)));
    var comparison = purchasing.compare("BA001", "BA001", pairs, pairs.length() + 20);

    assertThat(comparison.isComparable()).isTrue();
    assertThat(comparison.added()).containsExactly(new ShortageGap(TODAY.plusDays(10), 40));
  }

  @Test
  @DisplayName("予定どおりの本数なら、もとからあった不足を新しいとして示さない")
  void originalShortagesAreNotNew() {
    longLife("BA001");
    use("U1", "BA001", TODAY.plusDays(10), 150);
    var order = recorded("BA001", 100, DAY5, 1);
    var pairs = ShortageQuery.encode(purchasing.shortagesOf("BA001"));

    purchasing.receive(SATO, new NewReceipt(order.purchaseNumber(), 1, TODAY, 100, key(2)));

    assertThat(purchasing.compare("BA001", "BA001", pairs, 40).added()).isEmpty();
  }

  @Test
  @DisplayName("クエリがない、形が外れている、単品コードが違うときは「比べられません」とし、確定には影響しない")
  void skipsComparison() {
    assertThat(purchasing.compare("BA001", null, null, 0).reason()).isEqualTo("missing");
    assertThat(purchasing.compare("BA001", "BA001", "zzz", 10).reason()).isEqualTo("invalid");
    assertThat(purchasing.compare("BA001", "KA001", "20260410:5", 30).reason())
        .isEqualTo("invalid");
    assertThat(purchasing.compare("BA001", "BA001", "20260410:5", 30).isComparable()).isTrue();
    assertThat(purchasing.compare("BA001", null, null, 0).isComparable()).isFalse();
  }
}
