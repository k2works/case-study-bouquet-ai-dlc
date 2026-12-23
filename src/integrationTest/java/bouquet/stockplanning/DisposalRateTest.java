package bouquet.stockplanning;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Refusal;
import bouquet.stockplanning.Correction.Reason;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("廃棄率の集計（US8.2、BR16.1 から BR16.4、NFR15.4）")
class DisposalRateTest extends StockOperationCase {
  private static final LocalDate FROM = LocalDate.of(2026, 3, 25);
  private static final LocalDate TO = LocalDate.of(2026, 3, 31);

  private static void disposeOn(String instant, StockLot lot, int quantity) {
    clock.set(instant);
    var now = current(lot.lotId());
    planning.disposeLot(SATO, new Disposal(lot.lotId(), quantity, now.version(), null)).value();
  }

  private static RateRow item(DisposalRateReport report, String code) {
    return report.items().stream()
        .filter(one -> code.equals(one.itemCode()))
        .findFirst()
        .orElseThrow();
  }

  @Test
  @DisplayName("期間の入荷本数と廃棄本数から、全体と単品ごとの率を、小数 1 桁で返す（BR16.1）")
  void ratesByItemAndTotal() {
    var ba = purchased("BA001", LocalDate.of(2026, 3, 27), 200);
    var ka = purchased("KA001", LocalDate.of(2026, 3, 28), 30);
    disposeOn("2026-03-29T03:00:00Z", ba, 15);
    disposeOn("2026-03-29T04:00:00Z", ka, 10);

    var report = planning.getDisposalRates(FROM, TO).value();

    assertThat(item(report, "BA001").receivedQuantity()).isEqualTo(200);
    assertThat(item(report, "BA001").disposedQuantity()).isEqualTo(15);
    assertThat(item(report, "BA001").rate()).isEqualByComparingTo(new BigDecimal("7.5"));
    assertThat(item(report, "KA001").rate()).isEqualByComparingTo(new BigDecimal("33.3"));
    assertThat(report.total().receivedQuantity()).isEqualTo(230);
    assertThat(report.total().disposedQuantity()).isEqualTo(25);
    assertThat(report.total().rate()).isEqualByComparingTo(new BigDecimal("10.9"));
    assertThat(report.items()).extracting(RateRow::itemCode).containsExactly("BA001", "KA001");
    assertThat(item(report, "BA001").name()).isEqualTo("花 BA001");
    assertThat(report.from()).isEqualTo(FROM);
  }

  @Test
  @DisplayName("入荷が 0 本なら、率は空にして、廃棄本数は示す（BR16.2）")
  void hasNoRateWithoutReceipts() {
    var old = purchased("BA001", LocalDate.of(2026, 3, 20), 100);
    disposeOn("2026-03-29T03:00:00Z", old, 10);

    var report = planning.getDisposalRates(FROM, TO).value();

    assertThat(report.total().receivedQuantity()).isZero();
    assertThat(report.total().disposedQuantity()).isEqualTo(10);
    assertThat(report.total().rate()).isNull();
    assertThat(item(report, "BA001").rate()).isNull();
    assertThat(planning.getDisposalRates(FROM.minusDays(30), FROM.minusDays(25)).value().items())
        .isEmpty();
  }

  @Test
  @DisplayName("期間より前に入荷した分の廃棄も、記録した日が期間の中なら数え、率が 100% を超えることがある")
  void countsOlderLotsDisposedInPeriod() {
    purchased("BA001", LocalDate.of(2026, 3, 26), 10);
    var old = purchased("BA001", LocalDate.of(2026, 3, 20), 100);
    disposeOn("2026-03-29T03:00:00Z", old, 25);

    var row = item(planning.getDisposalRates(FROM, TO).value(), "BA001");

    assertThat(row.receivedQuantity()).isEqualTo(10);
    assertThat(row.disposedQuantity()).isEqualTo(25);
    assertThat(row.rate()).isEqualByComparingTo(new BigDecimal("250.0"));
  }

  @Test
  @DisplayName("使い始めに登録した在庫は、入荷にも廃棄にも含めず、数え違いは含めない。傷みで減らした分は含める（BR16.3、BR16.4）")
  void excludesInitialStockAndMiscount() {
    var initial =
        planning
            .registerInitialStock(
                SATO, new InitialStock("BA001", LocalDate.of(2026, 3, 26), 50, null))
            .value()
            .lot();
    disposeOn("2026-03-29T03:00:00Z", initial, 20);
    var lot = purchased("BA001", LocalDate.of(2026, 3, 26), 100);
    clock.set("2026-03-29T05:00:00Z");
    planning.correctLot(SATO, new Correction(lot.lotId(), 90, Reason.MISCOUNTED, 1, null)).value();
    planning.correctLot(SATO, new Correction(lot.lotId(), 80, Reason.DAMAGED, 2, null)).value();

    var row = item(planning.getDisposalRates(FROM, TO).value(), "BA001");

    assertThat(row.receivedQuantity()).isEqualTo(100);
    assertThat(row.disposedQuantity()).isEqualTo(10);
    assertThat(row.rate()).isEqualByComparingTo(new BigDecimal("10.0"));
  }

  @Test
  @DisplayName("期間の両端の日を含み、前の日と次の日は含めない")
  void includesBothEndsOfPeriod() {
    purchased("BA001", FROM.minusDays(1), 1000);
    purchased("BA001", FROM, 10);
    purchased("BA001", TO, 20);
    purchased("BA001", TO.plusDays(1), 2000);
    var lot = purchased("BA001", FROM.minusDays(5), 500);
    disposeOn("2026-03-24T14:59:00Z", lot, 1);
    disposeOn("2026-03-24T15:00:00Z", lot, 2);
    disposeOn("2026-03-31T14:59:00Z", lot, 4);
    disposeOn("2026-03-31T15:00:00Z", lot, 8);

    var row = item(planning.getDisposalRates(FROM, TO).value(), "BA001");

    assertThat(row.receivedQuantity()).isEqualTo(30);
    assertThat(row.disposedQuantity()).isEqualTo(2 + 4);
  }

  @Test
  @DisplayName("1 日だけの期間も集計でき、始めが終わりより後なら断る")
  void validatesPeriod() {
    assertThat(planning.getDisposalRates(TO, TO).isDone()).isTrue();

    var backwards = planning.getDisposalRates(TO, FROM);
    assertThat(reasonOf(backwards)).isEqualTo(Refusal.INVALID_INPUT);
    assertThat(messagesOf(backwards)).containsExactly("期間の始めは、終わりより前の日にしてください。");
    assertThat(fieldsOf(planning.getDisposalRates(null, TO))).containsExactly("from");
    assertThat(fieldsOf(planning.getDisposalRates(FROM, null))).containsExactly("to");
  }
}
