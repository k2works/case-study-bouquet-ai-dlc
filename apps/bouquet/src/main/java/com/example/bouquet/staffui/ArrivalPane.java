package com.example.bouquet.staffui;

import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.shared.InputText;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;
import org.springframework.util.MultiValueMap;

/**
 * S4 の「入荷予定」の枠（RD12）。
 *
 * @param version 覚えた版の番号。届いた文字のまま
 * @param rows 今の入力
 * @param opened 画面を開いたときの行。見せ方だけに使う（SD9）
 * @param conflicted 先の変更を知らせている途中か
 */
record ArrivalPane(
    String version, List<ArrivalInput> rows, List<ArrivalInput> opened, boolean conflicted) {

  /** 保存済みの内容を入れた枠。 */
  static ArrivalPane of(ArrivalPlanView plan) {
    List<ArrivalInput> rows =
        plan.arrivals().stream()
            .map(arrival ->
                new ArrivalInput(
                    arrival.arrivalId(),
                    arrival.expectedOn().toString(),
                    String.valueOf(arrival.quantity())))
            .toList();
    return new ArrivalPane(String.valueOf(plan.version()), rows, rows, false);
  }

  /** 画面から送られた枠。 */
  static ArrivalPane read(MultiValueMap<String, String> sent) {
    return new ArrivalPane(
        Objects.requireNonNullElse(sent.getFirst("arrivalVersion"), ""),
        readRows(sent, List.of("arrivalId", "expectedOn", "arrivalQuantity")),
        readRows(sent, List.of("openedArrivalId", "openedExpectedOn", "openedArrivalQuantity")),
        "true".equals(sent.getFirst("arrivalConflicted")));
  }

  private static List<ArrivalInput> readRows(
      MultiValueMap<String, String> sent, List<String> names) {
    return SentRows.read(sent, names).stream()
        .map(row -> new ArrivalInput(row.get(0), row.get(1), row.get(2)))
        .toList();
  }

  /** 先の変更を知らせる枠にする。入力は残す。 */
  ArrivalPane afterConflict() {
    return new ArrivalPane(version, rows, opened, true);
  }

  /** 在庫に移した予定の行を外し、新しい版の番号にする。ほかの行の入力は残す（BR13.2）。 */
  ArrivalPane without(String arrivalId, ArrivalPlanView saved) {
    return new ArrivalPane(
        String.valueOf(saved.version()),
        rowsWithout(rows, arrivalId),
        rowsWithout(opened, arrivalId),
        conflicted);
  }

  private static List<ArrivalInput> rowsWithout(List<ArrivalInput> rows, String arrivalId) {
    return rows.stream().filter(row -> !row.arrivalId().equals(arrivalId)).toList();
  }

  /** 今の内容に読み直す。先に変わっていて、保存前の入力があるときは、入力を残して先の変更を知らせる（W13）。 */
  ArrivalPane reread(ArrivalPlanView current) {
    if (version.equals(String.valueOf(current.version()))) {
      return this;
    }
    return conflicted || !rows.equals(opened) ? afterConflict() : of(current);
  }

  /** 先の変更を知らせている間は、版の番号を、並べて示す今の内容のものにそろえる。 */
  ArrivalPane alignedTo(ArrivalPlanView current) {
    return conflicted
        ? new ArrivalPane(String.valueOf(current.version()), rows, opened, true)
        : this;
  }

  /** 保存に渡す行の位置。先の変更を知らせている間は、もうない行を除く（BR12.3）。 */
  List<Integer> positionsToSave(ArrivalPlanView current) {
    return IntStream.range(0, rows.size())
        .filter(position -> !isGone(rows.get(position), current))
        .boxed()
        .toList();
  }

  /** 行ごとの示し方を決める。 */
  List<Line> lines(ArrivalPlanView current, LocalDate today) {
    return rows.stream().map(row -> line(row, current, today)).toList();
  }

  private Line line(ArrivalInput row, ArrivalPlanView current, LocalDate today) {
    ArrivalInput shown = openedRow(row).orElse(row);
    Optional<LocalDate> date = InputText.date(shown.expectedOn());
    String dateText = date.map(DateTexts::date).orElse(shown.expectedOn());
    return new Line(
        row, kind(row, current, date.filter(today::isAfter)), dateText, shown.quantity());
  }

  private Kind kind(ArrivalInput row, ArrivalPlanView current, Optional<LocalDate> pastDate) {
    if (isGone(row, current)) {
      return Kind.GONE;
    }
    boolean unchanged = openedRow(row).filter(row::equals).isPresent();
    return unchanged && pastDate.isPresent() ? Kind.AWAITING : Kind.EDITABLE;
  }

  private boolean isGone(ArrivalInput row, ArrivalPlanView current) {
    return conflicted
        && !row.arrivalId().isEmpty()
        && current.arrivals().stream()
            .noneMatch(arrival -> arrival.arrivalId().equals(row.arrivalId()));
  }

  /** 画面を開いたときの、同じ予定の行。新しい行にはない。 */
  private Optional<ArrivalInput> openedRow(ArrivalInput row) {
    return opened.stream()
        .filter(_ -> !row.arrivalId().isEmpty())
        .filter(before -> before.arrivalId().equals(row.arrivalId()))
        .findFirst();
  }

  /**
   * 示す行。
   *
   * @param input 今の入力
   * @param kind 示し方
   * @param date 文字で示すときの日。画面を開いたときの値
   * @param quantity 文字で示すときの本数。画面を開いたときの値
   */
  record Line(ArrivalInput input, Kind kind, String date, String quantity) {}

  /** 行の示し方。 */
  enum Kind {
    /** 欄で直せる。 */
    EDITABLE,
    /** 日を過ぎ、入荷の確認を待っている。文字で示す（BR10.5）。 */
    AWAITING,
    /** もう在庫に移されたか、消されている。保存しない（BR12.3）。 */
    GONE
  }
}
