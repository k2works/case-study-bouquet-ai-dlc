package com.bouquet.staffconsole;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 在庫推移のグラフの縦の幅と目盛りを、機能設計の例と境目で確かめます（BR39.3）。 */
@Tag("u9")
class ChartScaleTest {

  private static ChartScale of(Integer... balances) {
    return ChartScale.of(List.of(balances));
  }

  private static void assertScale(ChartScale scale, int top, int bottom, int step) {
    assertThat(scale.top()).isEqualTo(top);
    assertThat(scale.bottom()).isEqualTo(bottom);
    assertThat(scale.step()).isEqualTo(step);
  }

  @Test
  void 最大_35_最小_0_は_上端_40_下端_0_間隔_10() {
    assertScale(of(35, 20, 0, 12), 40, 0, 10);
  }

  @Test
  void 最大_40_最小_マイナス_6_は_上端_40_下端_マイナス_10_間隔_10() {
    assertScale(of(40, 3, -6), 40, -10, 10);
  }

  @Test
  void 最大_4_最小_マイナス_6_は_上端_4_下端_マイナス_6_間隔_2() {
    assertScale(of(4, -6, 0), 4, -6, 2);
  }

  @Test
  void すべて_0_は_上端_5_下端_0_間隔_5() {
    assertScale(of(0, 0, 0), 5, 0, 5);
  }

  @Test
  void すべてマイナスは_0_を含めて_上端_0_下端_マイナス_30_間隔_10() {
    assertScale(of(-2, -10, -26), 0, -30, 10);
  }

  @Test
  void 区間がちょうど_5_つならその間隔を使い_6_つになるなら次の間隔にする() {
    assertScale(of(50, 0), 50, 0, 10);
    assertScale(of(60, 0), 60, 0, 20);
  }

  @Test
  void 範囲が間隔の途中で終わるときは_上端を切り上げ_下端を切り下げる() {
    assertScale(of(41, -1), 60, -20, 20);
    assertScale(of(1, -1), 1, -1, 1);
  }

  @Test
  void 目盛りの数値は_下端から上端まで_間隔の倍数で並ぶ() {
    ChartScale scale = of(40, 3, -6);

    assertThat(scale.ticks()).containsExactly(-10, 0, 10, 20, 30, 40);
    assertThat(scale.ticks()).allSatisfy(tick -> assertThat(tick % scale.step()).isZero());
  }

  @Test
  void 値が空でも_すべて_0_と同じに崩れない() {
    assertScale(ChartScale.of(List.of()), 5, 0, 5);
  }

  @Test
  void 桁の大きい値では_間隔を_1_2_5_に_10_の冪を掛けた値で決める() {
    assertScale(of(12345, -300), 15000, -5000, 5000);
    assertThat(of(99999, 0).step()).isEqualTo(20000);
  }
}
