package com.example.bouquet.inventoryprojection.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 本数は、要件と機能の設計の表の値をそのまま書く。表にない 6 日目と 7 日目は、手で計算した値にする。 */
@Tag("u6")
@DisplayName("1 つの花材の見込みの計算")
class MaterialForecastTest {

  @Test
  @DisplayName("計算の例 1：古い入荷分から使い、使える最後の日を過ぎた 10 本が 12/23 の廃棄になる（AC4.5.1、BR14.1 から BR14.4）")
  void example1Discard() {
    MaterialFacts rose =
        new MaterialFacts(
            5,
            stock(day(19), lot(17, 30)),
            List.of(lot(21, 20)),
            Map.of(day(19), 10L, day(20), 5L, day(21), 5L));

    MaterialForecast forecast = rose.forecast(new Period(day(19), 7));

    assertThat(table(forecast))
        .containsExactly(
            "日付 19 20 21 22 23 24 25",
            "廃棄 0 0 0 0 10 0 0",
            "入荷 0 0 20 0 0 0 0",
            "出庫 10 5 5 0 0 0 0",
            "見込み 20 15 30 30 20 20 20",
            "不足 0 0 0 0 0 0 0");
    // 今日に数えたので、期限切れも確認待ちもなく、入力は古くない
    assertThat(marks(forecast)).containsExactly("期限切れ 0");
    // 現在の在庫は機能の設計の表のとおり。予定は 12/21 入荷で、品質維持日数 5 日なので 12/26 まで
    assertThat(lots(forecast)).containsExactly("現在の在庫 17 30 本 22 まで", "入荷予定 21 20 本 26 まで");
  }

  @Test
  @DisplayName("計算の例 2：足りない本数を次の日に持ち越し、次の入荷から先に引く（BR14.5）")
  void example2Shortage() {
    MaterialFacts gypsophila =
        new MaterialFacts(
            7,
            stock(day(19), lot(18, 4)),
            List.of(lot(22, 10)),
            Map.of(day(19), 2L, day(20), 3L, day(21), 3L));

    MaterialForecast forecast = gypsophila.forecast(new Period(day(19), 7));

    assertThat(table(forecast))
        .containsExactly(
            "日付 19 20 21 22 23 24 25",
            "廃棄 0 0 0 0 0 0 0",
            "入荷 0 0 0 10 0 0 0",
            "出庫 2 3 3 0 0 0 0",
            "見込み 2 0 0 6 6 6 6",
            "不足 0 1 4 0 0 0 0");
    assertThat(marks(forecast)).containsExactly("期限切れ 0");
    // 現在の在庫は機能の設計の表のとおり。予定は 12/22 入荷で、品質維持日数 7 日なので 12/29 まで
    assertThat(lots(forecast)).containsExactly("現在の在庫 18 4 本 25 まで", "入荷予定 22 10 本 29 まで");
  }

  @Test
  @DisplayName("計算の例 3：入力日から始め、入力日より前の出庫は引かず、日を過ぎた入荷予定は足さない（AC4.3.4、AC4.6.1、AC4.6.2）")
  void example3StaleInput() {
    MaterialFacts tulip =
        new MaterialFacts(
            5,
            stock(day(18), lot(16, 40)),
            List.of(lot(19, 15)),
            Map.of(day(17), 6L, day(18), 5L, day(19), 5L, day(21), 5L));

    MaterialForecast forecast = tulip.forecast(new Period(day(20), 7));

    assertThat(table(forecast))
        .containsExactly(
            "日付 20 21 22 23 24 25 26",
            "廃棄 0 0 25 0 0 0 0",
            "入荷 0 0 0 0 0 0 0",
            "出庫 0 5 0 0 0 0 0",
            "見込み 30 25 0 0 0 0 0",
            "不足 0 0 0 0 0 0 0");
    assertThat(marks(forecast)).containsExactly("期限切れ 0", "確認待ち 15 本（19）", "入力が古い");
    assertThat(lots(forecast)).containsExactly("現在の在庫 16 30 本 21 まで");
  }

  @Test
  @DisplayName("計算の例 4：例 3 の予定を「入荷した」で在庫に移すと、確認待ちが消え、見込みと内訳に入る（BR14.2）")
  void example4AfterReceiving() {
    MaterialFacts tulip =
        new MaterialFacts(
            5,
            stock(day(18), lot(16, 40), lot(19, 15)),
            List.of(),
            Map.of(day(17), 6L, day(18), 5L, day(19), 5L, day(21), 5L));

    MaterialForecast forecast = tulip.forecast(new Period(day(20), 7));

    assertThat(table(forecast))
        .containsExactly(
            "日付 20 21 22 23 24 25 26",
            "廃棄 0 0 25 0 0 15 0",
            "入荷 0 0 0 0 0 0 0",
            "出庫 0 5 0 0 0 0 0",
            "見込み 45 40 15 15 15 0 0",
            "不足 0 0 0 0 0 0 0");
    assertThat(marks(forecast)).containsExactly("期限切れ 0", "入力が古い");
    assertThat(lots(forecast)).containsExactly("現在の在庫 16 30 本 21 まで", "現在の在庫 19 15 本 24 まで");
  }

  @Test
  @DisplayName("計算の例 5：昨日までの不足も今日に持ち越し、次の入荷で埋める（BR14.5）")
  void example5ShortageBeforeToday() {
    MaterialFacts material =
        new MaterialFacts(
            5,
            stock(day(18), lot(16, 4)),
            List.of(lot(21, 10)),
            Map.of(day(18), 3L, day(19), 3L, day(20), 1L));

    MaterialForecast forecast = material.forecast(new Period(day(20), 3));

    assertThat(table(forecast))
        .containsExactly(
            "日付 20 21 22", "廃棄 0 0 0", "入荷 0 10 0", "出庫 1 0 0", "見込み 0 7 7", "不足 3 0 0");
    // 12/16 入荷の 4 本は 12/21 まで使えるが、昨日までに使い切っているので、期限切れにはならない
    assertThat(marks(forecast)).containsExactly("期限切れ 0", "入力が古い");
    assertThat(lots(forecast)).containsExactly("入荷予定 21 10 本 26 まで");
  }

  @Test
  @DisplayName("今日の入荷日で「入荷した」を押した分は、昨日までの不足を引く前の本数で、現在の在庫に入る（BR15.4）")
  void showsStockArrivingTodayAsItIs() {
    MaterialFacts material =
        new MaterialFacts(
            5,
            stock(day(18), lot(16, 4), lot(20, 10)),
            List.of(),
            Map.of(day(18), 3L, day(19), 3L, day(20), 1L));

    MaterialForecast forecast = material.forecast(new Period(day(20), 2));

    assertThat(table(forecast))
        .containsExactly("日付 20 21", "廃棄 0 0", "入荷 0 0", "出庫 1 0", "見込み 7 7", "不足 0 0");
    assertThat(lots(forecast)).containsExactly("現在の在庫 20 10 本 25 まで");
  }

  @Test
  @DisplayName("廃棄の境目 1：使える最後の日の次の日が昨日なら、期限切れになり、内訳に入らない（BR15.1）")
  void expiresBeforeToday() {
    MaterialForecast forecast = withoutDemand(day(18), lot(13, 8));

    assertThat(table(forecast))
        .containsExactly("日付 20 21", "廃棄 0 0", "入荷 0 0", "出庫 0 0", "見込み 0 0", "不足 0 0");
    assertThat(marks(forecast)).containsExactly("期限切れ 8", "入力が古い");
    assertThat(lots(forecast)).isEmpty();
  }

  @Test
  @DisplayName("廃棄の境目 2：使える最後の日の次の日が今日なら、今日の廃棄になり、内訳には残る（BR15.1、BR15.4）")
  void discardsToday() {
    MaterialForecast forecast = withoutDemand(day(18), lot(14, 8));

    assertThat(table(forecast))
        .containsExactly("日付 20 21", "廃棄 8 0", "入荷 0 0", "出庫 0 0", "見込み 0 0", "不足 0 0");
    assertThat(marks(forecast)).containsExactly("期限切れ 0", "入力が古い");
    assertThat(lots(forecast)).containsExactly("現在の在庫 14 8 本 19 まで");
  }

  @Test
  @DisplayName("廃棄の境目 3：もう使えない分を今日の在庫に入力したら、期限切れではなく、今日の廃棄になる（BR14.3）")
  void discardsUnusableStockCountedToday() {
    MaterialForecast forecast = withoutDemand(day(20), lot(13, 8));

    assertThat(table(forecast))
        .containsExactly("日付 20 21", "廃棄 8 0", "入荷 0 0", "出庫 0 0", "見込み 0 0", "不足 0 0");
    assertThat(marks(forecast)).containsExactly("期限切れ 0");
    assertThat(lots(forecast)).containsExactly("現在の在庫 13 8 本 18 まで");
  }

  @Test
  @DisplayName("古い入荷分から使うので、使い切った分は廃棄にならず、新しい分だけが後で廃棄になる（AC4.5.2、AC4.5.3）")
  void discardsOnlyWhatIsLeft() {
    MaterialFacts rose =
        new MaterialFacts(
            5, stock(day(19), lot(19, 10), lot(17, 10)), List.of(), Map.of(day(19), 10L));

    assertThat(table(rose.forecast(new Period(day(19), 7))))
        .containsExactly(
            "日付 19 20 21 22 23 24 25",
            "廃棄 0 0 0 0 0 0 10",
            "入荷 0 0 0 0 0 0 0",
            "出庫 10 0 0 0 0 0 0",
            "見込み 10 10 10 10 10 10 0",
            "不足 0 0 0 0 0 0 0");
  }

  @Test
  @DisplayName("品質維持日数を 5 日から 4 日に変えると、すでにある入荷分の廃棄も 1 日早くなる（AC4.5.5）")
  void usesCurrentShelfLife() {
    MaterialFacts rose =
        new MaterialFacts(
            4,
            stock(day(19), lot(17, 30)),
            List.of(lot(21, 20)),
            Map.of(day(19), 10L, day(20), 5L, day(21), 5L));

    assertThat(table(rose.forecast(new Period(day(19), 5))))
        .containsExactly(
            "日付 19 20 21 22 23",
            "廃棄 0 0 0 10 0",
            "入荷 0 0 20 0 0",
            "出庫 10 5 5 0 0",
            "見込み 20 15 30 20 20",
            "不足 0 0 0 0 0");
  }

  @Test
  @DisplayName("日を過ぎた入荷予定は、早い日から 1 行ずつ確認待ちにし、0 本の予定は示さない。今日の予定は見込みに足す（BR15.2）")
  void listsUnconfirmedArrivals() {
    MaterialFacts material =
        new MaterialFacts(
            5,
            stock(day(20), lot(20, 5)),
            List.of(lot(20, 7), lot(19, 3), lot(18, 0), lot(19, 4), lot(17, 2)),
            Map.of());

    MaterialForecast forecast = material.forecast(new Period(day(20), 2));

    assertThat(marks(forecast))
        .containsExactly("期限切れ 0", "確認待ち 2 本（17）", "確認待ち 3 本（19）", "確認待ち 4 本（19）");
    assertThat(table(forecast))
        .containsExactly("日付 20 21", "廃棄 0 0", "入荷 7 0", "出庫 0 0", "見込み 12 12", "不足 0 0");
  }

  @Test
  @DisplayName("内訳は入荷日の早い順で、同じ日は現在の在庫が先。同じ日の予定は合わせ、0 本の日と期間の外は入れない（BR15.4、BR15.5）")
  void listsLotsByArrivalDate() {
    MaterialFacts material =
        new MaterialFacts(
            5,
            stock(day(20), lot(20, 5), lot(19, 0), lot(18, 6)),
            List.of(lot(22, 0), lot(21, 1), lot(20, 7), lot(21, 2), lot(23, 9)),
            Map.of());

    assertThat(lots(material.forecast(new Period(day(20), 3))))
        .containsExactly(
            "現在の在庫 18 6 本 23 まで", "現在の在庫 20 5 本 25 まで", "入荷予定 20 7 本 25 まで", "入荷予定 21 3 本 26 まで");
  }

  @Test
  @DisplayName("在庫が未入力なら、出庫予定と確認待ちだけを返し、ほかの本数は 0 でも埋めない（BR15.6、AC4.4.4）")
  void calculatesNothingWithoutStock() {
    MaterialFacts gerbera =
        new MaterialFacts(
            6, Optional.empty(), List.of(lot(18, 3), lot(21, 10)), Map.of(day(21), 5L));

    MaterialForecast forecast = gerbera.forecast(new Period(day(20), 3));

    assertThat(table(forecast))
        .containsExactly(
            "日付 20 21 22", "廃棄 - - -", "入荷 - - -", "出庫 0 5 0", "見込み - - -", "不足 - - -");
    assertThat(marks(forecast)).containsExactly("期限切れ -", "確認待ち 3 本（18）");
    assertThat(lots(forecast)).isEmpty();
  }

  @Test
  @DisplayName("0 本と入力した在庫は、未入力と違って計算する。出庫予定があれば不足になる（BR6.4）")
  void calculatesFromZeroStock() {
    Period period = new Period(day(20), 3);

    assertThat(table(new MaterialFacts(5, stock(day(20)), List.of(), Map.of()).forecast(period)))
        .contains("見込み 0 0 0", "不足 0 0 0");
    assertThat(
            table(
                new MaterialFacts(5, stock(day(20), lot(20, 0)), List.of(), Map.of(day(21), 5L))
                    .forecast(period)))
        .contains("見込み 0 0 0", "不足 0 5 5");
  }

  @Test
  @DisplayName("ちょうど使い切る日は、0 本で、不足も廃棄もない")
  void reachesZeroWithoutShortage() {
    MaterialFacts material =
        new MaterialFacts(
            1, stock(day(20), lot(20, 5)), List.of(), Map.of(day(20), 5L, day(22), 1L));

    assertThat(table(material.forecast(new Period(day(20), 3))))
        .contains("廃棄 0 0 0", "見込み 0 0 0", "不足 0 0 1");
  }

  @Test
  @DisplayName("PC の時計を戻して入力日が先の日になったら、その前の日までは、出庫も廃棄も引かない（RD17）")
  void waitsForCountedDateAhead() {
    MaterialFacts material =
        new MaterialFacts(
            1,
            stock(day(22), lot(19, 30), lot(22, 10)),
            List.of(),
            Map.of(day(20), 4L, day(21), 4L, day(22), 4L));

    MaterialForecast forecast = material.forecast(new Period(day(20), 4));

    assertThat(table(forecast))
        .containsExactly(
            "日付 20 21 22 23",
            "廃棄 0 0 30 0",
            "入荷 0 0 0 0",
            "出庫 4 4 4 0",
            "見込み 40 40 6 6",
            "不足 0 0 0 0");
    assertThat(marks(forecast)).containsExactly("期限切れ 0", "入力が古い");
  }

  @Test
  @DisplayName("日付が変わると、今日の廃棄は期限切れに、今日の入荷予定は確認待ちに、今日の入力は古い入力に、今日の列は次の日になる（NFR14.6）")
  void movesEveryBoundaryAtMidnight() {
    MaterialFacts material =
        new MaterialFacts(
            5, stock(day(20), lot(14, 8), lot(20, 9)), List.of(lot(20, 10)), Map.of(day(20), 2L));

    MaterialForecast before = material.forecast(new Period(day(20), 2));
    MaterialForecast after = material.forecast(new Period(day(21), 2));

    assertThat(table(before))
        .containsExactly("日付 20 21", "廃棄 8 0", "入荷 10 0", "出庫 2 0", "見込み 17 17", "不足 0 0");
    assertThat(marks(before)).containsExactly("期限切れ 0");
    assertThat(table(after))
        .containsExactly("日付 21 22", "廃棄 0 0", "入荷 0 0", "出庫 0 0", "見込み 7 7", "不足 0 0");
    assertThat(marks(after)).containsExactly("期限切れ 8", "確認待ち 10 本（20）", "入力が古い");
  }

  @Test
  @DisplayName("年末をまたいでも日を飛ばさず、廃棄の日と使える最後の日が正しい（NFR14.7）")
  void crossesNewYear() {
    LocalDate yearEnd = LocalDate.parse("2026-12-30");
    LocalDate newYear = LocalDate.parse("2027-01-01");
    MaterialFacts material =
        new MaterialFacts(3, stock(yearEnd, new Lot(yearEnd, 10)), List.of(), Map.of(newYear, 4L));

    for (int days : new int[] {7, 30}) {
      MaterialForecast forecast = material.forecast(new Period(yearEnd, days));

      assertThat(forecast.days())
          .extracting(DayForecast::date)
          .containsExactlyElementsOf(yearEnd.datesUntil(yearEnd.plusDays(days)).toList());
      assertThat(table(forecast).get(1)).startsWith("廃棄 0 0 0 0 6 0");
      assertThat(table(forecast).get(4)).startsWith("見込み 10 10 6 6 0 0");
      assertThat(lots(forecast)).containsExactly("現在の在庫 30 10 本 2 まで");
    }
  }

  @Test
  @DisplayName("2028 年の 2/29 も 1 日として数える（NFR14.7）")
  void countsLeapDay() {
    LocalDate counted = LocalDate.parse("2028-02-27");
    MaterialFacts material =
        new MaterialFacts(
            2,
            stock(counted, new Lot(counted, 10)),
            List.of(new Lot(LocalDate.parse("2028-02-29"), 5)),
            Map.of());

    for (int days : new int[] {7, 30}) {
      List<String> table = table(material.forecast(new Period(counted.plusDays(1), days)));

      assertThat(table.get(0)).startsWith("日付 28 29 1 2 3 4 5");
      assertThat(table.get(1)).startsWith("廃棄 0 0 10 0 5 0 0");
      assertThat(table.get(4)).startsWith("見込み 10 15 5 5 0 0 0");
    }
  }

  /** 品質維持日数 5 日、今日は 12/20、出庫も入荷予定もない花材の 2 日間。 */
  private static MaterialForecast withoutDemand(LocalDate countedOn, Lot... lots) {
    return new MaterialFacts(5, stock(countedOn, lots), List.of(), Map.of())
        .forecast(new Period(day(20), 2));
  }

  /** 花材名の下と、最後の入力の列に示すもの。 */
  private static List<String> marks(MaterialForecast forecast) {
    List<String> marks = new ArrayList<>();
    marks.add("期限切れ " + text(forecast.expired()));
    for (Lot lot : forecast.unconfirmed()) {
      marks.add("確認待ち %d 本（%d）".formatted(lot.quantity(), lot.arrivedOn().getDayOfMonth()));
    }
    if (forecast.stale()) {
      marks.add("入力が古い");
    }
    return marks;
  }

  /** 内訳の入荷分。 */
  private static List<String> lots(MaterialForecast forecast) {
    return forecast.lots().stream()
        .map(lot ->
            "%s %d %d 本 %d まで"
                .formatted(
                    lot.planned() ? "入荷予定" : "現在の在庫",
                    lot.arrivedOn().getDayOfMonth(),
                    lot.quantity(),
                    lot.lastUsableDate().getDayOfMonth()))
        .toList();
  }

  private static Optional<EnteredStock> stock(LocalDate countedOn, Lot... lots) {
    return Optional.of(new EnteredStock(at(countedOn), List.of(lots)));
  }

  private static OffsetDateTime at(LocalDate date) {
    return date.atTime(8, 50).atOffset(ZoneOffset.ofHours(9));
  }

  private static Lot lot(int dayOfMonth, long quantity) {
    return new Lot(day(dayOfMonth), quantity);
  }

  private static LocalDate day(int dayOfMonth) {
    return LocalDate.of(2026, 12, dayOfMonth);
  }

  /** 要件の表と同じ向きに、項目ごとに、日の順に並べる。 */
  private static List<String> table(MaterialForecast forecast) {
    return List.of(
        row("日付", forecast, day -> day.date().getDayOfMonth()),
        row("廃棄", forecast, day -> text(day.discard())),
        row("入荷", forecast, day -> text(day.arrival())),
        row("出庫", forecast, DayForecast::demand),
        row("見込み", forecast, day -> text(day.available())),
        row("不足", forecast, day -> text(day.shortage())));
  }

  private static String row(
      String name, MaterialForecast forecast, Function<DayForecast, Object> figure) {
    return forecast.days().stream()
        .map(day -> String.valueOf(figure.apply(day)))
        .collect(Collectors.joining(" ", name + " ", ""));
  }

  /** 値がないことを、0 と見分ける。 */
  private static String text(OptionalLong quantity) {
    return quantity.isPresent() ? String.valueOf(quantity.getAsLong()) : "-";
  }
}
