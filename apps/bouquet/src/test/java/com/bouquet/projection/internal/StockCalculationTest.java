package com.bouquet.projection.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.projection.internal.ProjectionInput.Arrival;
import com.bouquet.projection.internal.ProjectionInput.Lot;
import com.bouquet.projection.internal.ProjectionInput.Outbound;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 在庫推移の計算を、データベースなしで、渡す値だけで確かめます（BR28.1〜BR28.5、ADR-001）。 */
@Tag("u6")
class StockCalculationTest {

  private static final LocalDate FAR = LocalDate.parse("2027-12-31");

  private static LocalDate d(String text) {
    return LocalDate.parse("2026-" + text);
  }

  private static Lot lot(int quantity, LocalDate usableUntil) {
    return new Lot(quantity, usableUntil);
  }

  private static Arrival arrival(String on, int quantity, LocalDate usableUntil) {
    return new Arrival(d(on), quantity, usableUntil);
  }

  private static Outbound out(String on, int quantity) {
    return new Outbound(d(on), quantity);
  }

  private static Projection project(
      String today,
      String countedOn,
      List<Lot> lots,
      List<Arrival> arrivals,
      List<Outbound> outbound) {
    return StockCalculation.project(
        new ProjectionInput(d(today), d(countedOn), lots, arrivals, outbound));
  }

  private static ProjectionDay on(Projection projection, String date) {
    return projection.days().stream()
        .filter(day -> day.date().equals(d(date)))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void 数えた在庫と入荷予定から_日別の在庫予定数を求める_AC4_4_1() {
    Projection projection =
        project(
            "12-21",
            "12-21",
            List.of(lot(30, FAR)),
            List.of(arrival("12-22", 20, FAR)),
            List.of(out("12-21", 10), out("12-22", 5)));

    assertThat(on(projection, "12-21").balance()).isEqualTo(20);
    assertThat(on(projection, "12-22").balance()).isEqualTo(35);
    assertThat(projection.openingBalance()).isEqualTo(30);
    assertThat(on(projection, "12-22").inbound()).isEqualTo(20);
    assertThat(on(projection, "12-22").outbound()).isEqualTo(5);
  }

  @Test
  void 使える最後の日の終わりに残った在庫は_廃棄になる_AC4_5_1() {
    Projection projection =
        project(
            "12-21",
            "12-21",
            List.of(lot(30, d("12-23"))),
            List.of(arrival("12-22", 20, d("12-27"))),
            List.of(out("12-21", 10), out("12-22", 5), out("12-23", 8)));

    ProjectionDay day = on(projection, "12-23");
    assertThat(day.waste()).isEqualTo(7);
    assertThat(day.balance()).isEqualTo(20);
  }

  @Test
  void 使い切る予定なら_廃棄は_0_AC4_5_3() {
    Projection projection =
        project("12-21", "12-21", List.of(lot(8, d("12-23"))), List.of(), List.of(out("12-23", 8)));

    assertThat(on(projection, "12-23").waste()).isZero();
    assertThat(on(projection, "12-23").balance()).isZero();
  }

  @Test
  void 出庫は_使える最後の日が近い在庫から引く_BR28_3() {
    Projection projection =
        project(
            "12-21",
            "12-21",
            List.of(lot(10, FAR), lot(10, d("12-22"))),
            List.of(),
            List.of(out("12-21", 5), out("12-22", 5)));

    assertThat(on(projection, "12-22").waste()).isZero();
    assertThat(on(projection, "12-22").balance()).isEqualTo(10);
  }

  @Test
  void 出庫が在庫を上回ると_マイナスで不足になる_AC4_6_1() {
    Projection projection =
        project("12-23", "12-23", List.of(lot(20, FAR)), List.of(), List.of(out("12-24", 26)));

    assertThat(on(projection, "12-23").balance()).isEqualTo(20);
    assertThat(on(projection, "12-24").balance()).isEqualTo(-6);
    assertThat(on(projection, "12-24").shortage()).isEqualTo(6);
  }

  @Test
  void 次の入荷は_まず持ち越した不足に充てる_AC4_6_2() {
    Projection projection =
        project(
            "12-23",
            "12-23",
            List.of(lot(20, FAR)),
            List.of(arrival("12-25", 10, FAR)),
            List.of(out("12-24", 26)));

    assertThat(on(projection, "12-25").balance()).isEqualTo(4);
    assertThat(on(projection, "12-25").shortage()).isZero();
  }

  @Test
  void 出庫がちょうど在庫と同じなら_0_で不足ではない_AC4_6_3() {
    Projection projection =
        project("12-23", "12-23", List.of(lot(20, FAR)), List.of(), List.of(out("12-24", 20)));

    assertThat(on(projection, "12-24").balance()).isZero();
    assertThat(on(projection, "12-24").shortage()).isZero();
  }

  @Test
  void 数えた日が今日なら_入荷と出庫をその日に入れる_AC4_2_6() {
    Projection projection =
        project(
            "12-21",
            "12-21",
            List.of(lot(30, FAR)),
            List.of(arrival("12-21", 20, FAR)),
            List.of(out("12-21", 10)));

    assertThat(on(projection, "12-21").balance()).isEqualTo(40);
  }

  @Test
  void 在庫が_0_本なら_0_から始まる_AC4_1_6() {
    Projection projection = project("12-21", "12-21", List.of(), List.of(), List.of());

    assertThat(projection.openingBalance()).isZero();
    assertThat(projection.days()).allSatisfy(day -> assertThat(day.balance()).isZero());
  }

  @Test
  void 数えた日が今日でないとき_今日の前日までの結果が最初の値になる_AC4_4_5() {
    Projection projection =
        project("12-21", "12-20", List.of(lot(30, FAR)), List.of(), List.of(out("12-20", 5)));

    assertThat(projection.openingBalance()).isEqualTo(25);
    assertThat(projection.days().getFirst().date()).isEqualTo(d("12-21"));
    assertThat(projection.days().getFirst().balance()).isEqualTo(25);
  }

  @Test
  void 数えた日の時点で使える最後の日を過ぎた行は_数えた日の廃棄になり_出庫から引かない_BR28_4() {
    Projection projection =
        project(
            "12-21",
            "12-21",
            List.of(lot(6, d("12-20")), lot(10, FAR)),
            List.of(),
            List.of(out("12-21", 4)));

    ProjectionDay day = on(projection, "12-21");
    assertThat(day.waste()).isEqualTo(6);
    assertThat(day.balance()).isEqualTo(6);
  }

  @Test
  void 数量_0_の行は_結果に影響しない() {
    Projection projection =
        project(
            "12-21",
            "12-21",
            List.of(lot(0, d("12-20")), lot(0, FAR), lot(5, FAR)),
            List.of(),
            List.of());

    assertThat(on(projection, "12-21").waste()).isZero();
    assertThat(on(projection, "12-21").balance()).isEqualTo(5);
  }

  @Test
  void 出庫予定がない日は_0_として扱う() {
    Projection projection = project("12-21", "12-21", List.of(lot(9, FAR)), List.of(), List.of());

    assertThat(projection.days())
        .allSatisfy(day -> {
          assertThat(day.outbound()).isZero();
          assertThat(day.balance()).isEqualTo(9);
        });
  }

  @Test
  void 不足が続くと_さらに積み上がり_廃棄は出ない_BR28_5() {
    Projection projection =
        project(
            "12-21",
            "12-21",
            List.of(lot(2, d("12-22"))),
            List.of(),
            List.of(out("12-21", 5), out("12-22", 3)));

    assertThat(on(projection, "12-21").shortage()).isEqualTo(3);
    assertThat(on(projection, "12-22").balance()).isEqualTo(-6);
    assertThat(on(projection, "12-22").shortage()).isEqualTo(6);
    assertThat(projection.days()).allSatisfy(day -> assertThat(day.waste()).isZero());
  }

  @Test
  void 入荷で不足がちょうど_0_になる日は_不足ではない() {
    Projection projection =
        project(
            "12-21",
            "12-21",
            List.of(lot(4, FAR)),
            List.of(arrival("12-23", 6, FAR)),
            List.of(out("12-22", 10)));

    assertThat(on(projection, "12-22").balance()).isEqualTo(-6);
    assertThat(on(projection, "12-23").balance()).isZero();
    assertThat(on(projection, "12-23").shortage()).isZero();
  }

  @Test
  void 入荷が不足を超える日は_残りが手持ちになり_その日の出庫は入荷から引く() {
    Projection projection =
        project(
            "12-21",
            "12-21",
            List.of(lot(4, FAR)),
            List.of(arrival("12-23", 10, FAR)),
            List.of(out("12-22", 10), out("12-23", 3)));

    assertThat(on(projection, "12-23").balance()).isEqualTo(1);
    assertThat(on(projection, "12-23").waste()).isZero();
  }

  @Test
  void 入荷した日に使える最後の日が来る在庫は_その日の終わりに廃棄になる() {
    Projection projection =
        project(
            "12-21",
            "12-21",
            List.of(),
            List.of(arrival("12-22", 5, d("12-22"))),
            List.of(out("12-22", 2)));

    assertThat(on(projection, "12-22").waste()).isEqualTo(3);
    assertThat(on(projection, "12-22").balance()).isZero();
  }

  @Test
  void 表に出すのは今日から_14_日分で_日付の順に並ぶ_BR28_1() {
    Projection projection = project("12-21", "12-18", List.of(lot(1, FAR)), List.of(), List.of());

    assertThat(projection.days()).hasSize(14);
    assertThat(projection.days().getFirst().date()).isEqualTo(d("12-21"));
    assertThat(projection.days().getLast().date()).isEqualTo(d("01-03").plusYears(1));
  }

  @Test
  void 同じ入力を_2_回渡すと_同じ結果になる_NFR8_50() {
    ProjectionInput input =
        new ProjectionInput(
            d("12-21"),
            d("12-19"),
            List.of(lot(30, d("12-23")), lot(5, FAR)),
            List.of(arrival("12-22", 20, d("12-27"))),
            List.of(out("12-21", 10), out("12-24", 90)));

    assertThat(StockCalculation.project(input)).isEqualTo(StockCalculation.project(input));
  }

  @Test
  void 数えた日が_2_年前でも_14_日分を返し_走査は日数に比例する_NFR1_35() {
    LocalDate twoYearsAgo = d("12-21").minusYears(2);
    ProjectionInput input =
        new ProjectionInput(
            d("12-21"), twoYearsAgo, List.of(lot(30, FAR)), List.of(), List.of(out("12-21", 1)));

    Projection projection = StockCalculation.project(input);

    assertThat(projection.days()).hasSize(14);
    assertThat(projection.daysScanned()).isEqualTo(731 + 13);
    assertThat(projection.daysScanned())
        .isGreaterThan(StockCalculation.project(near()).daysScanned());
  }

  @Test
  void 計算だけの時間は_14_日前でも_1_年前でも_2_年前でも_0_1_秒以内_NFR1_35() {
    for (int daysBack : new int[] {0, 14, 365, 731}) {
      LocalDate countedOn = d("12-21").minusDays(daysBack);
      List<Outbound> outbound =
          java.util.stream.IntStream.range(0, daysBack + 14)
              .mapToObj(n -> new Outbound(countedOn.plusDays(n), 10))
              .toList();
      List<Arrival> arrivals =
          java.util.stream.IntStream.range(0, 50)
              .mapToObj(n -> new Arrival(d("12-21").plusDays(n % 14), 5, FAR))
              .toList();
      List<Lot> lots =
          java.util.stream.IntStream.range(0, 50).mapToObj(n -> new Lot(10, d("12-25"))).toList();
      ProjectionInput input = new ProjectionInput(d("12-21"), countedOn, lots, arrivals, outbound);
      for (int warm = 0; warm < 20; warm++) {
        StockCalculation.project(input);
      }
      long[] nanos = new long[50];
      for (int i = 0; i < nanos.length; i++) {
        long start = System.nanoTime();
        StockCalculation.project(input);
        nanos[i] = System.nanoTime() - start;
      }
      java.util.Arrays.sort(nanos);
      double p95 = nanos[47] / 1_000_000.0;
      System.out.printf("速さ | 計算だけ（%d 日前に数えた） | 95 番目 %.2f ms%n", daysBack, p95);

      assertThat(p95).as(daysBack + " 日前の計算（ミリ秒）").isLessThanOrEqualTo(100.0);
    }
  }

  private static ProjectionInput near() {
    return new ProjectionInput(d("12-21"), d("12-21"), List.of(), List.of(), List.of());
  }

  @Test
  void 数えた日がない_または今日より後なら_表を作らない_BR28_6() {
    ProjectionInput never = new ProjectionInput(d("12-21"), null, List.of(), List.of(), List.of());
    ProjectionInput future =
        new ProjectionInput(d("12-21"), d("12-22"), List.of(), List.of(), List.of());

    assertThat(StockCalculation.project(never).days()).isEmpty();
    assertThat(StockCalculation.project(future).days()).isEmpty();
  }

  @Test
  void 計算の部分は_標準のクラスだけを_import_する_ADR_001() throws Exception {
    for (String name :
        List.of("StockCalculation", "ProjectionInput", "ProjectionDay", "Projection")) {
      String source =
          java.nio.file.Files.readString(
              java.nio.file.Path.of(
                  "src/main/java/com/bouquet/projection/internal/" + name + ".java"));
      assertThat(source.lines().filter(line -> line.startsWith("import ")))
          .allSatisfy(line -> assertThat(line).matches("import (static )?java\\..*;"));
    }
  }
}
