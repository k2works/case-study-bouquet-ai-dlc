package com.example.bouquet.ordering.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 受注を取り消せるかの決め方（BR43.1、RD73、NFR14.13、AC7.1.1、AC7.1.3）。時計を読まず、渡した今日の日付で決める。 */
@Tag("u9")
@DisplayName("取り消せるか")
class CancellationTest {

  private static final LocalDate SHIPPING = LocalDate.parse("2026-12-21");

  @Test
  @DisplayName("受け付けた受注は、今日が出荷日の前日なら取り消せ、当日、翌日、30 日後なら期限を過ぎている")
  void decidesByShippingDate() {
    assertThat(Cancellation.of("accepted", SHIPPING, SHIPPING.minusDays(1)))
        .isEqualTo(Cancellation.POSSIBLE);
    assertThat(Cancellation.of("accepted", SHIPPING, SHIPPING)).isEqualTo(Cancellation.TOO_LATE);
    assertThat(Cancellation.of("accepted", SHIPPING, SHIPPING.plusDays(1)))
        .isEqualTo(Cancellation.TOO_LATE);
    assertThat(Cancellation.of("accepted", SHIPPING, SHIPPING.plusDays(30)))
        .isEqualTo(Cancellation.TOO_LATE);
  }

  @Test
  @DisplayName("出荷日の 30 日前の受け付けた受注も取り消せる")
  void allowsFarAhead() {
    assertThat(Cancellation.of("accepted", SHIPPING, SHIPPING.minusDays(30)))
        .isEqualTo(Cancellation.POSSIBLE);
  }

  @Test
  @DisplayName("取り消した受注は、出荷日の前でも後でも、取り消してある")
  void keepsCancelledOrders() {
    for (LocalDate today :
        new LocalDate[] {SHIPPING.minusDays(1), SHIPPING, SHIPPING.plusDays(1)}) {
      assertThat(Cancellation.of("cancelled", SHIPPING, today))
          .isEqualTo(Cancellation.ALREADY_CANCELLED);
    }
  }

  @Test
  @DisplayName("出荷日 1/1 の受注は、12/31 なら取り消せ、1/1 なら期限を過ぎている（年をまたぐ）")
  void crossesTheYear() {
    LocalDate newYear = LocalDate.parse("2027-01-01");

    assertThat(Cancellation.of("accepted", newYear, LocalDate.parse("2026-12-31")))
        .isEqualTo(Cancellation.POSSIBLE);
    assertThat(Cancellation.of("accepted", newYear, newYear)).isEqualTo(Cancellation.TOO_LATE);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "ACCEPTED", "x"})
  @DisplayName("知らない状態の文字は、取り消せることにせず、故障として断る")
  void refusesUnknownStatus(String status) {
    assertThatThrownBy(() -> Cancellation.of(status, SHIPPING, SHIPPING.minusDays(1)))
        .isInstanceOf(IllegalStateException.class);
  }
}
