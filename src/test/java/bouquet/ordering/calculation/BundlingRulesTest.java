package bouquet.ordering.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("結束と出荷の決まり（BR40.1、BR40.3、BR40.5、BR42.1、BR42.3）")
class BundlingRulesTest {
  private static final LocalDate TODAY = LocalDate.parse("2026-04-10");

  private static List<String> numbers(int count) {
    return IntStream.rangeClosed(1, count).mapToObj(n -> "O%06d".formatted(n)).toList();
  }

  @Test
  @DisplayName("選んだ件数は 1 件から上限まで。0 件と上限 + 1 は断る")
  void checksTargetCount() {
    assertThat(BundlingRules.checkTargets(numbers(1))).isNull();
    assertThat(BundlingRules.checkTargets(numbers(BundlingRules.MAX_TARGETS))).isNull();
    assertThat(BundlingRules.checkTargets(List.of())).isNotNull();
    assertThat(BundlingRules.checkTargets(numbers(BundlingRules.MAX_TARGETS + 1)))
        .contains(String.valueOf(BundlingRules.MAX_TARGETS));
  }

  @Test
  @DisplayName("出荷の 1 回の件数は、結束より多い 100 件まで（出荷の区切りの表示と同じ）。101 件は断り、形と重なりも断る")
  void checksShipTargetCount() {
    assertThat(BundlingRules.MAX_SHIP_TARGETS).isEqualTo(100);
    assertThat(BundlingRules.checkShipTargets(numbers(1))).isNull();
    assertThat(BundlingRules.checkShipTargets(numbers(BundlingRules.MAX_TARGETS + 1))).isNull();
    assertThat(BundlingRules.checkShipTargets(numbers(BundlingRules.MAX_SHIP_TARGETS))).isNull();
    assertThat(BundlingRules.checkShipTargets(List.of())).isNotNull();
    assertThat(BundlingRules.checkShipTargets(numbers(BundlingRules.MAX_SHIP_TARGETS + 1)))
        .contains("出荷", String.valueOf(BundlingRules.MAX_SHIP_TARGETS));
    assertThat(BundlingRules.checkShipTargets(List.of("X1"))).isNotNull();
    assertThat(BundlingRules.checkShipTargets(List.of("O000001", "O000001"))).isNotNull();
  }

  @Test
  @DisplayName("注文番号の形と、重なりを断る")
  void checksFormAndDuplicates() {
    assertThat(BundlingRules.checkTargets(List.of("X1"))).isNotNull();
    assertThat(BundlingRules.checkTargets(List.of("O000001", "O000001"))).isNotNull();
  }

  @Test
  @DisplayName("結束の条件: 受付済みで出荷日が今日。過ぎた日と先の日は分ける")
  void decidesBundleOutcome() {
    assertThat(BundlingRules.bundleOutcome("accepted", TODAY, TODAY)).isEqualTo(BundleOutcome.OK);
    assertThat(BundlingRules.bundleOutcome("accepted", TODAY, TODAY.minusDays(1)))
        .isEqualTo(BundleOutcome.DATE_PASSED);
    assertThat(BundlingRules.bundleOutcome("accepted", TODAY, TODAY.plusDays(1)))
        .isEqualTo(BundleOutcome.NOT_YET);
    assertThat(BundlingRules.bundleOutcome("bundled", TODAY, TODAY))
        .isEqualTo(BundleOutcome.NOT_ACCEPTED);
    assertThat(BundlingRules.refusalOf(BundleOutcome.DATE_PASSED)).isEqualTo("date-passed");
    assertThat(BundlingRules.refusalOf(BundleOutcome.NOT_YET)).isEqualTo("not-yet");
    assertThat(BundlingRules.refusalOf(BundleOutcome.NOT_ACCEPTED))
        .isEqualTo("transition-not-allowed");
    assertThat(BundlingRules.refusalOf(BundleOutcome.OK)).isNull();
  }

  @Test
  @DisplayName("結束の条件は、状態の移り変わりの表と同じ答えになる")
  void agreesWithStateTable() {
    for (var status : OrderStates.ALL) {
      for (var shift = -1; shift <= 1; shift++) {
        var ship = TODAY.plusDays(shift);
        assertThat(BundlingRules.bundleOutcome(status, TODAY, ship) == BundleOutcome.OK)
            .isEqualTo(OrderStates.canMove(status, OrderStates.BUNDLED, TODAY, ship));
        assertThat(BundlingRules.couldNotShipOutcome(status, TODAY, ship) == BundleOutcome.OK)
            .isEqualTo(OrderStates.canMove(status, OrderStates.COULD_NOT_SHIP, TODAY, ship));
      }
    }
  }

  @Test
  @DisplayName("出荷できずの条件: 受付済みで出荷日が今日以前。明日以降は not-yet")
  void decidesCouldNotShipOutcome() {
    assertThat(BundlingRules.couldNotShipOutcome("accepted", TODAY, TODAY.minusDays(3)))
        .isEqualTo(BundleOutcome.OK);
    assertThat(BundlingRules.couldNotShipOutcome("accepted", TODAY, TODAY.plusDays(1)))
        .isEqualTo(BundleOutcome.NOT_YET);
    assertThat(BundlingRules.couldNotShipOutcome("bundled", TODAY, TODAY))
        .isEqualTo(BundleOutcome.NOT_ACCEPTED);
  }

  @Test
  @DisplayName("月の範囲: 既定は過去 12 か月。始めが終わりより後、未来の月、長すぎる範囲は断る")
  void checksMonthRange() {
    var now = YearMonth.from(TODAY);
    assertThat(BundlingRules.defaultFrom(TODAY)).isEqualTo(now.minusMonths(11));
    assertThat(BundlingRules.checkMonths(now.minusMonths(11), now, TODAY)).isNull();
    assertThat(BundlingRules.checkMonths(now, now.minusMonths(1), TODAY)).isNotNull();
    assertThat(BundlingRules.checkMonths(now, now.plusMonths(1), TODAY)).isNotNull();
    assertThat(BundlingRules.checkMonths(now.minusMonths(60), now, TODAY)).isNotNull();
  }

  @Test
  @DisplayName("月の文字列は、01 から 12 の月だけを読む")
  void parsesMonth() {
    assertThat(BundlingRules.parseMonth("2026-04")).isEqualTo(YearMonth.of(2026, 4));
    assertThat(BundlingRules.parseMonth("2026-13")).isNull();
    assertThat(BundlingRules.parseMonth("2026-00")).isNull();
    assertThat(BundlingRules.parseMonth("abc")).isNull();
  }

  @Test
  @DisplayName("日付の境目: 23:59 と 0:00 で今日が変わると、結束の答えが変わる")
  void changesAtMidnight() {
    var ship = LocalDate.parse("2026-04-10");
    assertThat(BundlingRules.bundleOutcome("accepted", LocalDate.parse("2026-04-10"), ship))
        .isEqualTo(BundleOutcome.OK);
    assertThat(BundlingRules.bundleOutcome("accepted", LocalDate.parse("2026-04-11"), ship))
        .isEqualTo(BundleOutcome.DATE_PASSED);
  }
}
