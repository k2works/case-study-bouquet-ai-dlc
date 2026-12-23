package bouquet.stockplanning;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Conflict;
import bouquet.shared.Refusal;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("廃棄の記録（US8.1、BR14.1 から BR14.4、BR15.5、BR15.6、BR20.1、NFR15.4）")
class DisposalTest extends StockOperationCase {

  private static Disposal dispose(StockLot lot, Integer quantity) {
    return new Disposal(lot.lotId(), quantity, lot.version(), null);
  }

  @Test
  @DisplayName("残りから本数を引き、版を上げ、廃棄の増減を 1 件残す。日付は記録した日で、選べない")
  void disposesPartOfLot() {
    var lot = purchased("BA001", TODAY, 100);

    var recorded = planning.disposeLot(TANAKA, dispose(lot, 30)).value();

    assertThat(recorded.lot().remainingQuantity()).isEqualTo(70);
    assertThat(recorded.lot().version()).isEqualTo(2);
    assertThat(recorded.lot().receivedQuantity()).isEqualTo(100);
    assertThat(changesOf(lot.lotId()))
        .containsExactly(
            "received 100 0 100 2026-04-01 sato null",
            "disposed -30 100 70 2026-04-01 tanaka null");
    assertThat(current(lot.lotId()).remainingQuantity()).isEqualTo(70);
  }

  @Test
  @DisplayName("記録の日付は、日本時間の日の境目で分かれる（23 時 59 分と 0 時 0 分）")
  void splitsDateAtJapanMidnight() {
    var lot = purchased("BA001", TODAY.minusDays(1), 100);

    clock.set("2026-04-01T14:59:00Z");
    var before = planning.disposeLot(SATO, dispose(lot, 1)).value();
    clock.set("2026-04-01T15:00:00Z");
    var after = planning.disposeLot(SATO, dispose(before.lot(), 1)).value();

    assertThat(before.change().businessDate()).isEqualTo(TODAY);
    assertThat(after.change().businessDate()).isEqualTo(TODAY.plusDays(1));
  }

  @Test
  @DisplayName("残りちょうどの本数は捨てられ、残りは 0 になる。期限の当日の入荷分も捨てられる")
  void disposesAllRemaining() {
    var lot = purchased("BA001", TODAY.minusDays(3), 40);

    var recorded = planning.disposeLot(SATO, dispose(lot, 40)).value();

    assertThat(recorded.lot().remainingQuantity()).isZero();
    assertThat(planning.listExpiredLots(1).items()).isEmpty();
  }

  @Test
  @DisplayName("残りより多い本数、0 本、負の本数、本数なしは、何も変えずに断る。残りを示す（BR14.1）")
  void rejectsInvalidQuantity() {
    var lot = purchased("BA001", TODAY, 90);
    var before = changesOf(lot.lotId());

    var tooMany = planning.disposeLot(SATO, dispose(lot, 91));
    assertThat(reasonOf(tooMany)).isEqualTo(Refusal.INVALID_INPUT);
    assertThat(messagesOf(tooMany)).containsExactly("残りは 90 本です。");
    assertThat(fieldsOf(tooMany)).containsExactly("quantity");
    for (var quantity : new Integer[] {0, -3, null}) {
      var result = planning.disposeLot(SATO, dispose(lot, quantity));
      assertThat(messagesOf(result)).containsExactly("本数は 1 以上を入れてください。");
    }

    assertThat(changesOf(lot.lotId())).isEqualTo(before);
    assertThat(current(lot.lotId())).isEqualTo(lot);
    assertThat(operations()).isEmpty();
  }

  @Test
  @DisplayName("ない入荷分は not-found で断る")
  void rejectsUnknownLot() {
    var result = planning.disposeLot(SATO, new Disposal("none", 1, 1, null));

    assertThat(reasonOf(result)).isEqualTo(Refusal.NOT_FOUND);
  }

  @Test
  @DisplayName("読んだ後に先に変わっていたら、何も変えず、だれがいつ変えたかと今の入荷分を返す（BR15.6）")
  void rejectsChangedLot() {
    var lot = purchased("BA001", TODAY, 100);
    planning.disposeLot(SATO, dispose(lot, 10)).value();

    var result = planning.disposeLot(TANAKA, dispose(lot, 5));

    assertThat(reasonOf(result)).isEqualTo(Refusal.CHANGED_BY_OTHER);
    var conflict = (Conflict) result.refusal().details();
    assertThat(conflict.changedBy()).isEqualTo("sato");
    assertThat(conflict.changedAt()).isNotNull();
    assertThat(((StockLot) conflict.currentValue()).remainingQuantity()).isEqualTo(90);
    assertThat(current(lot.lotId()).remainingQuantity()).isEqualTo(90);
    assertThat(changesOf(lot.lotId())).hasSize(2);
  }

  @Test
  @DisplayName("廃棄は、取り消す呼び出しを持たない。間違えたら、在庫数の修正で戻す（BR14.4）")
  void hasNoUndo() {
    var names =
        Arrays.stream(StockPlanning.class.getDeclaredMethods())
            .filter(method -> Modifier.isPublic(method.getModifiers()))
            .map(method -> method.getName().toLowerCase(java.util.Locale.ROOT))
            .toList();

    assertThat(names).noneMatch(name -> name.contains("undo") || name.contains("cancel"));
    assertThat(names).noneMatch(name -> name.contains("revert") || name.contains("restore"));
  }

  @Test
  @DisplayName("操作の記録に、担当者の ID、単品コード、入荷分の番号、前と後の本数を残す（BR20.1）")
  void logsDisposal() {
    var lot = purchased("BA001", TODAY, 100);

    planning.disposeLot(TANAKA, dispose(lot, 30)).value();

    var entry = operations().getFirst();
    assertThat(entry.operationKind()).isEqualTo("stock.disposed");
    assertThat(entry.staffId()).isEqualTo("tanaka");
    assertThat(entry.targetId()).isEqualTo(lot.lotId());
    assertThat(entry.content()).contains("BA001", lot.lotId(), "100 本", "70 本", "廃棄");
  }

  @Test
  @DisplayName("期限が来た入荷分は、過ぎたものを先に、次に入荷日の古い順に、50 件ずつ返す。残りのないものは返さない（BR14.2）")
  void listsExpiredLots() {
    var overdue = purchased("BA001", TODAY.minusDays(5), 10);
    var dueToday = purchased("KA001", TODAY.minusDays(5), 20);
    var overdueNewer = purchased("BA001", TODAY.minusDays(4), 7);
    purchased("BA001", TODAY, 50);
    var empty = purchased("BA001", TODAY.minusDays(6), 5);
    planning.disposeLot(SATO, dispose(empty, 5)).value();

    var page = planning.listExpiredLots(1);

    assertThat(page.total()).isEqualTo(3);
    assertThat(planning.countExpiredLots()).isEqualTo(3);
    assertThat(page.items())
        .extracting(one -> one.lot().lotId())
        .containsExactly(overdue.lotId(), overdueNewer.lotId(), dueToday.lotId());
    assertThat(page.items()).extracting(ExpiredLot::isOverdue).containsExactly(true, true, false);
    assertThat(page.items().getFirst().itemName()).isEqualTo("花 BA001");
  }

  @Test
  @DisplayName("期限が今日の入荷分は「期限が来た」ものに入り、過ぎたとは区別される")
  void distinguishesDueTodayFromOverdue() {
    purchased("BA001", TODAY.minusDays(3), 10);
    purchased("BA001", TODAY.minusDays(4), 10);

    var items = planning.listExpiredLots(1).items();

    assertThat(items).extracting(ExpiredLot::isOverdue).containsExactly(true, false);
  }

  @Test
  @DisplayName("52 件あれば、1 ページ目は 50 件、2 ページ目は 2 件で、ない番号のページは最後を返す")
  void pagesExpiredLots() {
    for (var i = 0; i < 52; i++) {
      purchased("BA001", TODAY.minusDays(10), 1);
    }

    assertThat(planning.listExpiredLots(1).items()).hasSize(50);
    assertThat(planning.listExpiredLots(2).items()).hasSize(2);
    assertThat(planning.listExpiredLots(9).items()).hasSize(2);
    assertThat(planning.listExpiredLots(1).total()).isEqualTo(52);
  }
}
