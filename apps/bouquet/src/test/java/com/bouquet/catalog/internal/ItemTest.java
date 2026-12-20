package com.bouquet.catalog.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 日数の計算を確かめます（BR3.4、BR3.5）。 */
@Tag("u1")
class ItemTest {

  @ParameterizedTest
  @CsvSource({
    "2026-12-18, 5, 2026-12-23",
    "2026-12-28, 5, 2027-01-02",
    "2028-02-28, 1, 2028-02-29"
  })
  void 使える最後の日は_入荷日に品質維持日数を足した日である(LocalDate arrivedOn, int shelfLifeDays, LocalDate expected) {
    assertThat(item(shelfLifeDays, 2).usableUntil(arrivedOn)).isEqualTo(expected);
  }

  @Test
  void 入荷日は_発注日にリードタイムを足した日で_0_日なら当日である() {
    LocalDate orderedOn = LocalDate.of(2026, 12, 30);

    assertThat(item(5, 3).arrivesOn(orderedOn)).isEqualTo(LocalDate.of(2027, 1, 2));
    assertThat(item(5, 0).arrivesOn(orderedOn)).isEqualTo(orderedOn);
  }

  private static Item item(int shelfLifeDays, int leadTimeDays) {
    return Item.unsaved("赤バラ", shelfLifeDays, 10, leadTimeDays, "A 生花");
  }
}
