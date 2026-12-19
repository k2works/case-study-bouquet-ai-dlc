package com.example.bouquet.staffui;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.staffui.ArrivalPane.Kind;
import com.example.bouquet.staffui.ArrivalPane.Line;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

@Tag("u2")
@DisplayName("S4 の 2 つの枠の状態")
class StockPanesTest {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T08:50:00+09:00");
  private static final LocalDate TODAY = NOW.toLocalDate();
  private static final ArrivalInput PAST = new ArrivalInput("a", "2026-12-18", "15");
  private static final ArrivalInput COMING = new ArrivalInput("b", "2026-12-23", "20");
  private static final ArrivalInput ADDED = new ArrivalInput("", "2026-12-24", "5");

  @Test
  @DisplayName("開いた枠は、今の入力も、開いたときの値も、保存済みの内容になる。未入力の在庫は、空の行が 1 つになる")
  void opensWithSavedContent() {
    assertThat(ArrivalPane.of(plan(3, PAST, COMING)))
        .isEqualTo(new ArrivalPane("3", List.of(PAST, COMING), List.of(PAST, COMING), false));
    LotInput lot = new LotInput("2026-12-18", "40");
    assertThat(StockPane.of(Optional.of(stock(2))))
        .isEqualTo(new StockPane("2", List.of(lot), List.of(lot), false));
    LotInput empty = new LotInput("", "");
    assertThat(StockPane.of(Optional.empty()))
        .isEqualTo(new StockPane("0", List.of(empty), List.of(empty), false));
  }

  @Test
  @DisplayName("送られた枠を、文字のまま読む。行の欄の数が合わなければ、足りない欄を空として扱う（SD9）")
  void readsSentFields() {
    MultiValueMap<String, String> sent = new LinkedMultiValueMap<>();
    sent.addAll("arrivalId", List.of("a", ""));
    sent.addAll("expectedOn", List.of("2026-12-18", "x"));
    sent.add("arrivalQuantity", "15");
    sent.add("arrivalVersion", "目印");
    sent.add("arrivalConflicted", "true");
    sent.add("openedArrivalId", "a");
    sent.add("openedExpectedOn", "2026-12-18");
    sent.add("openedArrivalQuantity", "15");
    sent.add("version", "7");
    sent.add("arrivedOn", "2026-12-18");
    sent.addAll("quantity", List.of("1,000", "2"));
    sent.add("openedArrivedOn", "2026-12-17");

    assertThat(ArrivalPane.read(sent))
        .isEqualTo(
            new ArrivalPane(
                "目印", List.of(PAST, new ArrivalInput("", "x", "")), List.of(PAST), true));
    assertThat(StockPane.read(sent))
        .isEqualTo(
            new StockPane(
                "7",
                List.of(new LotInput("2026-12-18", "1,000"), new LotInput("", "2")),
                List.of(new LotInput("2026-12-17", "")),
                false));
  }

  @Test
  @DisplayName("先の変更を知らせている間だけ、版の番号を今の内容にそろえ、入力は残す（BR12.2）")
  void alignsVersionWhileConflicted() {
    ArrivalPane arrivals = new ArrivalPane("1", List.of(COMING, ADDED), List.of(COMING), false);
    StockPane stock = new StockPane("1", List.of(), List.of(), false);

    assertThat(arrivals.alignedTo(plan(5))).isEqualTo(arrivals);
    assertThat(arrivals.afterConflict().alignedTo(plan(5)))
        .isEqualTo(new ArrivalPane("5", List.of(COMING, ADDED), List.of(COMING), true));
    assertThat(stock.alignedTo(Optional.of(stock(5)))).isEqualTo(stock);
    assertThat(stock.afterConflict().alignedTo(Optional.of(stock(5))))
        .isEqualTo(new StockPane("5", List.of(), List.of(), true));
    assertThat(stock.afterConflict().alignedTo(Optional.empty()).version()).isEqualTo("0");
  }

  @Test
  @DisplayName("今の内容にない番号の行は、先の変更を知らせている間だけ、印を付けて保存に渡さない。印には、開いたときの日と本数を示す（BR12.3）")
  void marksGoneRows() {
    ArrivalInput edited = new ArrivalInput("a", "", "x");
    ArrivalPane pane =
        new ArrivalPane("1", List.of(ADDED, edited, COMING), List.of(PAST, COMING), false);
    ArrivalPlanView current = plan(2, COMING);

    assertThat(pane.positionsToSave(current)).containsExactly(0, 1, 2);
    assertThat(pane.lines(current, TODAY)).extracting(Line::kind).containsOnly(Kind.EDITABLE);

    ArrivalPane conflicted = pane.afterConflict();
    assertThat(conflicted.positionsToSave(current)).containsExactly(0, 2);
    assertThat(conflicted.lines(current, TODAY))
        .containsExactly(
            new Line(ADDED, Kind.EDITABLE, "12/24", "5"),
            new Line(edited, Kind.GONE, "12/18", "15"),
            new Line(COMING, Kind.EDITABLE, "12/23", "20"));
  }

  @Test
  @DisplayName("日を過ぎた予定は、直していなければ確認待ちとして文字で示す。今日の予定、新しい行、直した行は欄のまま（BR10.4、BR10.5）")
  void showsAwaitingRows() {
    ArrivalInput today = new ArrivalInput("t", TODAY.toString(), "1");
    ArrivalInput changed = new ArrivalInput("c", "2026-12-18", "99");
    ArrivalInput addedPast = new ArrivalInput("", "2026-12-18", "15");
    ArrivalPane pane =
        new ArrivalPane(
            "1",
            List.of(PAST, today, changed, addedPast),
            List.of(PAST, today, new ArrivalInput("c", "2026-12-18", "9")),
            false);

    assertThat(pane.lines(plan(1, PAST, today), TODAY))
        .extracting(Line::kind)
        .containsExactly(Kind.AWAITING, Kind.EDITABLE, Kind.EDITABLE, Kind.EDITABLE);
  }

  @Test
  @DisplayName("書き換えられた値が日付として読めなくても、文字のまま示す（SD9）")
  void keepsUnreadableDates() {
    ArrivalInput broken = new ArrivalInput("z", "目印", "x");
    ArrivalPane pane = new ArrivalPane("1", List.of(broken), List.of(broken), true);

    assertThat(pane.lines(plan(1), TODAY)).containsExactly(new Line(broken, Kind.GONE, "目印", "x"));
  }

  private static ArrivalPlanView plan(int version, ArrivalInput... rows) {
    return new ArrivalPlanView(
        "m",
        List.of(rows).stream()
            .map(row ->
                new ArrivalPlanView.Arrival(
                    row.arrivalId(),
                    LocalDate.parse(row.expectedOn()),
                    Integer.parseInt(row.quantity())))
            .toList(),
        Optional.of(NOW),
        version);
  }

  private static StockView stock(int version) {
    return new StockView(
        "m", List.of(new StockView.Lot(LocalDate.parse("2026-12-18"), 40)), NOW, version);
  }
}
