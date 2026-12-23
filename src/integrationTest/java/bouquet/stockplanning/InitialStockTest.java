package bouquet.stockplanning;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.stockplanning.StockLot.Origin;
import bouquet.stockplanning.calculation.DayForecast.Remaining;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("使い始めの在庫の登録（US1.5、BR13.1 から BR13.3、BR20.1）")
class InitialStockTest extends StockOperationCase {

  private static InitialStock stock(String item, LocalDate arrival, Integer quantity) {
    return new InitialStock(item, arrival, quantity, null);
  }

  @Test
  @DisplayName("入荷分と増減の記録を 1 件ずつ、同じ処理で作り、期限は入荷日 + 品質維持可能日数にする")
  void registersLotAndChange() {
    var recorded = planning.registerInitialStock(SATO, stock("BA001", TODAY, 100)).value();

    var lot = recorded.lot();
    assertThat(lot.origin()).isEqualTo(Origin.INITIAL);
    assertThat(lot.purchaseNumber()).isNull();
    assertThat(lot.expiryDate()).isEqualTo(TODAY.plusDays(3));
    assertThat(List.of(lot.receivedQuantity(), lot.remainingQuantity(), lot.version()))
        .containsExactly(100, 100, 1);
    assertThat(changesOf(lot.lotId())).containsExactly("initial 100 0 100 2026-04-01 sato null");
    assertThat(recorded.change().kind()).isEqualTo(StockChange.Kind.INITIAL);
    assertThat(countChanges()).isEqualTo(1);
  }

  @Test
  @DisplayName("操作の記録に、担当者の ID、単品コード、入荷分の番号、前と後の本数だけを残す")
  void logsWithoutPersonalInformation() {
    var lot = planning.registerInitialStock(SATO, stock("BA001", TODAY, 100)).value().lot();

    var entry = operations().getFirst();
    assertThat(operations()).hasSize(1);
    assertThat(entry.operationKind()).isEqualTo("stock.initial-registered");
    assertThat(entry.staffId()).isEqualTo("sato");
    assertThat(entry.targetId()).isEqualTo(lot.lotId());
    assertThat(entry.content()).contains("BA001", lot.lotId(), "0 本", "100 本");
  }

  @Test
  @DisplayName("入荷日が昨日以前でも、今日の行から「1 日前の入荷分」として数える（BR13.2）")
  void countsPastArrivalFromToday() {
    planning.registerInitialStock(SATO, stock("BA001", TODAY.minusDays(1), 40)).value();

    var first =
        planning.getForecast(List.of("BA001"), TODAY, 2).value().getFirst().days().getFirst();

    assertThat(first.lots()).containsExactly(new Remaining(TODAY.minusDays(1), 40));
  }

  @Test
  @DisplayName("今日は日本時間で決まる。協定世界時で 31 日の 15 時 30 分は、日本時間の 4 月 1 日 0 時 30 分")
  void usesJapanDate() {
    clock.set("2026-03-31T15:30:00Z");

    var recorded = planning.registerInitialStock(SATO, stock("BA001", TODAY, 5)).value();

    assertThat(recorded.change().businessDate()).isEqualTo(TODAY);
    clock.set("2026-03-31T14:59:00Z");
    assertThat(fieldsOf(planning.registerInitialStock(SATO, stock("BA001", TODAY, 5))))
        .containsExactly("arrivalDate");
  }

  @Test
  @DisplayName("明日の入荷日、本数 0、本数なし、日付なし、ない単品は断り、何も残さない（BR13.1）")
  void rejectsInvalidInput() {
    var future = planning.registerInitialStock(SATO, stock("BA001", TODAY.plusDays(1), 5));
    assertThat(reasonOf(future)).isEqualTo("invalid-input");
    assertThat(messagesOf(future)).containsExactly("入荷日は今日以前の日を入れてください。");

    assertThat(messagesOf(planning.registerInitialStock(SATO, stock("BA001", TODAY, 0))))
        .containsExactly("本数は 1 以上を入れてください。");
    assertThat(fieldsOf(planning.registerInitialStock(SATO, stock("BA001", TODAY, null))))
        .containsExactly("quantity");
    assertThat(fieldsOf(planning.registerInitialStock(SATO, stock("BA001", null, 5))))
        .containsExactly("arrivalDate");
    assertThat(fieldsOf(planning.registerInitialStock(SATO, stock("NONE", TODAY, 5))))
        .containsExactly("itemCode");
    assertThat(fieldsOf(planning.registerInitialStock(SATO, stock("NONE", TODAY.plusDays(1), 0))))
        .containsExactly("itemCode", "arrivalDate", "quantity");

    assertThat(countChanges()).isZero();
    assertThat(operations()).isEmpty();
    assertThat(planning.getItemCounts("BA001").stock()).isZero();
  }
}
