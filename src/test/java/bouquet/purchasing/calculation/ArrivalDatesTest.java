package bouquet.purchasing.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u4")
@DisplayName("入荷予定日と入荷した日の確かめ（BR21.4、BR24.2、BR25.1）")
class ArrivalDatesTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);

  @Test
  @DisplayName("最短は今日 + リードタイム。上限は今日 + 90 日で、最短がそれより後なら最短")
  void decidesEarliestAndLatest() {
    assertThat(ArrivalDates.earliest(TODAY, 2)).isEqualTo(LocalDate.of(2026, 4, 3));
    assertThat(ArrivalDates.latest(TODAY, 2)).isEqualTo(TODAY.plusDays(90));
    assertThat(ArrivalDates.earliest(TODAY, 365)).isEqualTo(TODAY.plusDays(365));
    assertThat(ArrivalDates.latest(TODAY, 365)).isEqualTo(TODAY.plusDays(365));
  }

  @Test
  @DisplayName("入荷予定日は、最短の日と今日 + 90 日の当日を通し、最短の前日と 91 日目を断る")
  void checksExpectedDateAtBoundaries() {
    assertThat(ArrivalDates.checkExpected(TODAY.plusDays(2), TODAY, 2)).isEmpty();
    assertThat(ArrivalDates.checkExpected(TODAY.plusDays(90), TODAY, 2)).isEmpty();

    var early = ArrivalDates.checkExpected(TODAY.plusDays(1), TODAY, 2);
    assertThat(early).extracting(Problem::field).containsExactly("expectedArrivalDate");
    assertThat(early.getFirst().message()).isEqualTo("入荷予定日は 4 月 3 日以降にしてください。");

    var late = ArrivalDates.checkExpected(TODAY.plusDays(91), TODAY, 2);
    assertThat(late.getFirst().message())
        .startsWith("入荷予定日は 6 月 30 日までにしてください。")
        .contains("90 日先まで");
  }

  @Test
  @DisplayName("リードタイムが 90 日を超える単品は、最短の日までは受け付け、その翌日は断る")
  void acceptsEarliestWhenLeadTimeExceedsLimit() {
    assertThat(ArrivalDates.checkExpected(TODAY.plusDays(365), TODAY, 365)).isEmpty();
    assertThat(ArrivalDates.checkExpected(TODAY.plusDays(366), TODAY, 365)).isNotEmpty();
    assertThat(ArrivalDates.checkExpected(TODAY.plusDays(364), TODAY, 365)).isNotEmpty();
  }

  @Test
  @DisplayName("入荷予定日が空なら断る")
  void rejectsMissingExpectedDate() {
    assertThat(ArrivalDates.checkExpected(null, TODAY, 2))
        .extracting(Problem::field)
        .containsExactly("expectedArrivalDate");
  }

  @Test
  @DisplayName("入荷予定日の変更は、未入荷なら今日から、入荷待ちなら今日 + リードタイムから")
  void checksChangeByState() {
    assertThat(ArrivalDates.checkChange(TODAY, TODAY, 2, true)).isEmpty();
    assertThat(ArrivalDates.checkChange(TODAY.minusDays(1), TODAY, 2, true)).isNotEmpty();
    assertThat(ArrivalDates.checkChange(TODAY.plusDays(2), TODAY, 2, false)).isEmpty();
    assertThat(ArrivalDates.checkChange(TODAY.plusDays(1), TODAY, 2, false)).isNotEmpty();
    assertThat(ArrivalDates.checkChange(TODAY.plusDays(91), TODAY, 2, true)).isNotEmpty();
    assertThat(ArrivalDates.checkChange(TODAY.plusDays(90), TODAY, 2, true)).isEmpty();
  }

  @Test
  @DisplayName("入荷した日は、発注を記録した日と今日の当日を通し、前日と翌日を断る")
  void checksReceivedDateAtBoundaries() {
    var ordered = LocalDate.of(2026, 4, 1);
    var today = LocalDate.of(2026, 4, 5);

    assertThat(ArrivalDates.checkReceived(today, ordered, today)).isEmpty();
    assertThat(ArrivalDates.checkReceived(ordered, ordered, today)).isEmpty();
    var future = ArrivalDates.checkReceived(today.plusDays(1), ordered, today);
    assertThat(future.getFirst().message()).isEqualTo("入荷した日は今日以前の日を入れてください。");
    var before = ArrivalDates.checkReceived(ordered.minusDays(1), ordered, today);
    assertThat(before.getFirst().message()).isEqualTo("入荷した日は発注を記録した 4 月 1 日以降にしてください。");
    assertThat(ArrivalDates.checkReceived(null, ordered, today))
        .extracting(Problem::field)
        .containsExactly("receivedDate");
  }

  @Test
  @DisplayName("入荷した本数は、1 と 100000 を通し、0 と 100001 と空を断る")
  void checksReceivedQuantity() {
    assertThat(ArrivalDates.checkReceivedQuantity(1)).isEmpty();
    assertThat(ArrivalDates.checkReceivedQuantity(100_000)).isEmpty();
    assertThat(ArrivalDates.checkReceivedQuantity(0).getFirst().message())
        .isEqualTo("入荷した本数は 1 以上の整数を入れてください。");
    assertThat(ArrivalDates.checkReceivedQuantity(null)).isNotEmpty();
    assertThat(ArrivalDates.checkReceivedQuantity(100_001).getFirst().message())
        .isEqualTo("入荷した本数は 100000 本までです。");
  }
}
