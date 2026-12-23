package bouquet.stockplanning;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.stockplanning.Correction.Reason;
import bouquet.testing.Together;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("送信の印による二重の送信の防ぎ方と、同時の操作（NFR7.7、NFR7.8）")
class SubmissionKeyTest extends StockOperationCase {

  @Test
  @DisplayName("同じ印の廃棄の 2 回目は、何も変えず、1 回目の内容を添えて「すでに記録しました」と断られる")
  void ignoresSecondDisposal() {
    var lot = purchased("BA001", TODAY, 100);
    var first = planning.disposeLot(SATO, new Disposal(lot.lotId(), 30, 1, "key-d")).value();

    var second = planning.disposeLot(SATO, new Disposal(lot.lotId(), 30, 1, "key-d"));

    assertThat(reasonOf(second)).isEqualTo(StockMovements.DUPLICATE_SUBMISSION);
    var shown = (Recorded) second.refusal().details();
    assertThat(shown.change()).isEqualTo(first.change());
    assertThat(shown.lot().itemCode()).isEqualTo("BA001");
    assertThat(current(lot.lotId()).remainingQuantity()).isEqualTo(70);
    assertThat(changesOf(lot.lotId())).hasSize(2);
    assertThat(changesOf(lot.lotId()).getLast()).endsWith("key-d");
    assertThat(operations()).hasSize(1);
  }

  @Test
  @DisplayName("同じ印の修正と使い始めの登録も、2 回目は何も変えない")
  void ignoresSecondCorrectionAndInitialStock() {
    var lot = purchased("BA001", TODAY, 100);
    planning
        .correctLot(SATO, new Correction(lot.lotId(), 90, Reason.MISCOUNTED, 1, "key-c"))
        .value();
    var secondCorrection =
        planning.correctLot(SATO, new Correction(lot.lotId(), 90, Reason.MISCOUNTED, 1, "key-c"));
    var input = new InitialStock("KA001", TODAY, 20, "key-i");
    planning.registerInitialStock(SATO, input).value();
    var secondInitial = planning.registerInitialStock(SATO, input);

    assertThat(reasonOf(secondCorrection)).isEqualTo(StockMovements.DUPLICATE_SUBMISSION);
    assertThat(reasonOf(secondInitial)).isEqualTo(StockMovements.DUPLICATE_SUBMISSION);
    assertThat(planning.getItemCounts("KA001").stock()).isEqualTo(20);
    assertThat(current(lot.lotId()).remainingQuantity()).isEqualTo(90);
    assertThat(countChanges()).isEqualTo(3);
  }

  @Test
  @DisplayName("印は 100 文字まで。超えた印は、3 つの操作のどれも invalid-input で断り、何も変えない（NFR3.14）")
  void refusesTooLongKey() {
    var lot = purchased("BA001", TODAY, 100);
    var tooLong = "k".repeat(StockMovements.MAX_KEY_LENGTH + 1);

    var disposal = planning.disposeLot(SATO, new Disposal(lot.lotId(), 1, 1, tooLong));
    var correction =
        planning.correctLot(SATO, new Correction(lot.lotId(), 90, Reason.MISCOUNTED, 1, tooLong));
    var initial =
        planning.registerInitialStock(SATO, new InitialStock("KA001", TODAY, 20, tooLong));
    var longest =
        planning.disposeLot(
            SATO, new Disposal(lot.lotId(), 1, 1, "k".repeat(StockMovements.MAX_KEY_LENGTH)));

    assertThat(reasonOf(disposal)).isEqualTo(Refusal.INVALID_INPUT);
    assertThat(reasonOf(correction)).isEqualTo(Refusal.INVALID_INPUT);
    assertThat(reasonOf(initial)).isEqualTo(Refusal.INVALID_INPUT);
    assertThat(longest.isDone()).isTrue();
    assertThat(countChanges()).isEqualTo(2);
  }

  @Test
  @DisplayName("印がない送信と、空の印の送信は、何回でも通る。印がなければ、版が 2 回目を断る")
  void treatsMissingAndBlankKeysAsNoKey() {
    var lot = purchased("BA001", TODAY, 100);
    planning.disposeLot(SATO, new Disposal(lot.lotId(), 1, 1, null)).value();
    planning.disposeLot(SATO, new Disposal(lot.lotId(), 1, 2, "")).value();
    planning.disposeLot(SATO, new Disposal(lot.lotId(), 1, 3, " ")).value();

    var stale = planning.disposeLot(SATO, new Disposal(lot.lotId(), 1, 3, null));

    assertThat(reasonOf(stale)).isEqualTo(Refusal.CHANGED_BY_OTHER);
    assertThat(current(lot.lotId()).remainingQuantity()).isEqualTo(97);
    assertThat(
            database
                .asOwner()
                .sql("SELECT count(*) FROM stock_change WHERE submission_key IS NOT NULL")
                .query(Integer.class)
                .single())
        .isZero();
  }

  @Test
  @DisplayName("同じ印を同時に 2 つ送ると、片方だけが通り、増減は 1 件だけ増える")
  void letsOnlyOneOfTwoSimultaneousSubmissionsThrough() {
    var lot = purchased("BA001", TODAY, 100);

    var results =
        Together.run(
            2,
            i ->
                planning.disposeLot(
                    i == 0 ? SATO : TANAKA, new Disposal(lot.lotId(), 10, 1, "key-t")));

    assertThat(results.stream().filter(one -> ((Result<?>) one).isDone())).hasSize(1);
    var refused =
        results.stream()
            .map(one -> (Result<?>) one)
            .filter(one -> !one.isDone())
            .findFirst()
            .orElseThrow();
    assertThat(reasonOf(refused))
        .isIn(StockMovements.DUPLICATE_SUBMISSION, Refusal.CHANGED_BY_OTHER);
    assertThat(current(lot.lotId()).remainingQuantity()).isEqualTo(90);
    assertThat(changesOf(lot.lotId())).hasSize(2);
  }

  @Test
  @DisplayName("同じ入荷分に、同じ版で廃棄を 50 回同時に送ると、1 件だけが通り、残りは負にならない")
  void letsOneOfFiftyWithSameVersionThrough() {
    var lot = purchased("BA001", TODAY, 100);

    var results =
        Together.run(
            50, i -> planning.disposeLot(SATO, new Disposal(lot.lotId(), 3, 1, "key-" + i)));

    var done = results.stream().filter(one -> ((Result<?>) one).isDone()).count();
    assertThat(done).isEqualTo(1);
    assertThat(current(lot.lotId()).remainingQuantity()).isEqualTo(97);
    assertThat(
            results.stream()
                .map(one -> (Result<?>) one)
                .filter(one -> !one.isDone())
                .map(one -> one.refusal().reason()))
        .containsOnly(Refusal.CHANGED_BY_OTHER);
  }

  @Test
  @DisplayName("50 回の同時の廃棄が、読み直しながら続けても、受け付けた本数の合計は元の残りを超えず、残りは負にならない（NFR7.7）")
  void neverGoesNegativeUnderFiftyConcurrentDisposals() {
    var lot = purchased("BA001", TODAY, 100);
    var accepted = new AtomicInteger();

    var results =
        Together.run(
            50,
            i -> {
              for (var attempt = 0; attempt < 400; attempt++) {
                var now = current(lot.lotId());
                var result =
                    planning.disposeLot(
                        SATO,
                        new Disposal(lot.lotId(), 3, now.version(), "retry-" + i + "-" + attempt));
                if (result.isDone()) {
                  accepted.incrementAndGet();
                  return result;
                }
                if (result.refusal().reason().equals(Refusal.INVALID_INPUT)) {
                  return result;
                }
              }
              return Result.refused("gave-up");
            });

    var remaining = current(lot.lotId()).remainingQuantity();
    assertThat(remaining).isGreaterThanOrEqualTo(0);
    assertThat(accepted.get() * 3).isLessThanOrEqualTo(100);
    assertThat(remaining).isEqualTo(100 - accepted.get() * 3);
    assertThat(accepted.get()).isEqualTo(33);
    assertThat(changesOf(lot.lotId())).hasSize(1 + 33);
    assertThat(results).hasSize(50);
    assertThat(countChanges()).isEqualTo(34);
  }
}
