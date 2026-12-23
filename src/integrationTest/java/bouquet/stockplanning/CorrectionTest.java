package bouquet.stockplanning;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Conflict;
import bouquet.shared.Refusal;
import bouquet.stockplanning.Correction.Reason;
import bouquet.testing.Together;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("在庫数の修正（US4.6、BR15.1 から BR15.6、BR20.1、NFR8.4）")
class CorrectionTest extends StockOperationCase {

  private static Correction correct(StockLot lot, Integer quantity, Reason reason) {
    return new Correction(lot.lotId(), quantity, reason, lot.version(), null);
  }

  @Test
  @DisplayName("数え違いは、増やしても減らしてもよく、入荷した本数は変えない（BR15.2）")
  void correctsMiscount() {
    var lot = purchased("BA001", TODAY, 100);

    var up = planning.correctLot(SATO, correct(lot, 120, Reason.MISCOUNTED)).value();
    var down = planning.correctLot(SATO, correct(up.lot(), 95, Reason.MISCOUNTED)).value();

    assertThat(up.lot().remainingQuantity()).isEqualTo(120);
    assertThat(up.lot().receivedQuantity()).isEqualTo(100);
    assertThat(down.lot().remainingQuantity()).isEqualTo(95);
    assertThat(down.lot().version()).isEqualTo(3);
    assertThat(changesOf(lot.lotId()))
        .containsExactly(
            "received 100 0 100 2026-04-01 sato null",
            "miscounted 20 100 120 2026-04-01 sato null",
            "miscounted -25 120 95 2026-04-01 sato null");
  }

  @Test
  @DisplayName("傷みは、減らすときだけ。0 本まで減らせる")
  void correctsDamageDownOnly() {
    var lot = purchased("BA001", TODAY, 100);

    var damaged = planning.correctLot(TANAKA, correct(lot, 0, Reason.DAMAGED)).value();

    assertThat(damaged.lot().remainingQuantity()).isZero();
    assertThat(damaged.change().kind()).isEqualTo(StockChange.Kind.DAMAGED);
    assertThat(changesOf(lot.lotId()).getLast())
        .isEqualTo("damaged -100 100 0 2026-04-01 tanaka null");
  }

  @Test
  @DisplayName("理由なし、傷みで増やす、本数が同じ、負の本数、本数なしは、何も変えずに断る（BR15.1）")
  void rejectsInvalidCorrections() {
    var lot = purchased("BA001", TODAY, 100);
    var before = changesOf(lot.lotId());

    assertThat(messagesOf(planning.correctLot(SATO, correct(lot, 90, null))))
        .containsExactly("理由を選んでください。");
    assertThat(messagesOf(planning.correctLot(SATO, correct(lot, 101, Reason.DAMAGED))))
        .containsExactly("傷みで増やすことはできません。");
    assertThat(messagesOf(planning.correctLot(SATO, correct(lot, 100, Reason.MISCOUNTED))))
        .containsExactly("本数が変わっていません。");
    assertThat(messagesOf(planning.correctLot(SATO, correct(lot, 100, Reason.DAMAGED))))
        .containsExactly("本数が変わっていません。");
    assertThat(fieldsOf(planning.correctLot(SATO, correct(lot, -1, Reason.MISCOUNTED))))
        .containsExactly("quantity");
    assertThat(fieldsOf(planning.correctLot(SATO, correct(lot, null, Reason.MISCOUNTED))))
        .containsExactly("quantity");
    assertThat(fieldsOf(planning.correctLot(SATO, correct(lot, null, null))))
        .containsExactly("quantity", "reason");
    assertThat(reasonOf(planning.correctLot(SATO, correct(lot, 90, null))))
        .isEqualTo(Refusal.INVALID_INPUT);

    assertThat(changesOf(lot.lotId())).isEqualTo(before);
    assertThat(current(lot.lotId())).isEqualTo(lot);
    assertThat(operations()).isEmpty();
  }

  @Test
  @DisplayName("ない入荷分は not-found で断る")
  void rejectsUnknownLot() {
    var result = planning.correctLot(SATO, new Correction("none", 1, Reason.MISCOUNTED, 1, null));

    assertThat(reasonOf(result)).isEqualTo(Refusal.NOT_FOUND);
  }

  @Test
  @DisplayName("前と後の本数、理由、担当者を、増減と操作の記録に残す（BR15.4、BR20.1）")
  void recordsBeforeAfterReasonAndStaff() {
    var lot = purchased("BA001", TODAY, 100);

    planning.correctLot(TANAKA, correct(lot, 80, Reason.DAMAGED)).value();

    var entry = operations().getFirst();
    assertThat(entry.operationKind()).isEqualTo("stock.corrected");
    assertThat(entry.staffId()).isEqualTo("tanaka");
    assertThat(entry.content()).contains("BA001", lot.lotId(), "100 本", "80 本", "傷み");
    assertThat(changesOf(lot.lotId()).getLast())
        .isEqualTo("damaged -20 100 80 2026-04-01 tanaka null");
  }

  @Test
  @DisplayName("2 人が同じ版を読んで直すと、先の人だけが通り、後の人は先の人の名前と今の本数で断られる")
  void rejectsSecondOfTwoPeople() {
    var lot = purchased("BA001", TODAY, 100);

    planning.correctLot(SATO, correct(lot, 60, Reason.MISCOUNTED)).value();
    var second = planning.correctLot(TANAKA, correct(lot, 70, Reason.MISCOUNTED));

    assertThat(reasonOf(second)).isEqualTo(Refusal.CHANGED_BY_OTHER);
    var conflict = (Conflict) second.refusal().details();
    assertThat(conflict.changedBy()).isEqualTo("sato");
    assertThat(((StockLot) conflict.currentValue()).remainingQuantity()).isEqualTo(60);
    assertThat(current(lot.lotId()).remainingQuantity()).isEqualTo(60);
  }

  @Test
  @DisplayName("同時に直しても、版が合った 1 件だけが通り、増減の記録も 1 件だけ増える")
  void letsOnlyOneConcurrentCorrectionThrough() {
    var lot = purchased("BA001", TODAY, 100);

    var results =
        Together.run(
            8,
            i ->
                planning.correctLot(
                    i % 2 == 0 ? SATO : TANAKA, correct(lot, 50 + i, Reason.MISCOUNTED)));

    var done = results.stream().filter(one -> ((bouquet.shared.Result<?>) one).isDone()).count();
    assertThat(done).isEqualTo(1);
    assertThat(changesOf(lot.lotId())).hasSize(2);
    assertThat(current(lot.lotId()).version()).isEqualTo(2);
  }

  @Test
  @DisplayName("廃棄を間違えたら、在庫数の修正で戻せる。どちらの記録も残り、合計は残りと合う（BR14.4）")
  void restoresDisposalByCorrection() {
    var lot = purchased("BA001", TODAY, 100);
    var disposed = planning.disposeLot(SATO, new Disposal(lot.lotId(), 30, 1, null)).value();

    planning.correctLot(SATO, correct(disposed.lot(), 100, Reason.MISCOUNTED)).value();

    assertThat(changesOf(lot.lotId())).hasSize(3);
    assertThat(current(lot.lotId()).remainingQuantity()).isEqualTo(100);
    assertThat(
            database
                .asOwner()
                .sql("SELECT sum(quantity) FROM stock_change WHERE lot_id = :id")
                .param("id", lot.lotId())
                .query(Integer.class)
                .single())
        .isEqualTo(100);
    assertThat(List.of(operations().size())).containsExactly(2);
  }
}
