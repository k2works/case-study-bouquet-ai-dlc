package com.bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 選べる届け日の範囲を確かめます（BR17.1、BR17.5、NFR8.31、NFR8.32）。 */
@Tag("u4")
class DeliveryWindowTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);

  @Test
  void 最短は花材がそろう日の翌日で_最長は今日から_90_日後になる() {
    DeliveryWindow window = DeliveryWindow.of(TODAY.plusDays(3), TODAY);

    assertThat(window.earliest()).isEqualTo(LocalDate.of(2026, 12, 25));
    assertThat(window.latest()).isEqualTo(LocalDate.of(2027, 3, 21));
    assertThat(window.isEmpty()).isFalse();
  }

  @Test
  void 両端の日は範囲に含み_その前後の日は含まない() {
    DeliveryWindow window = DeliveryWindow.of(TODAY.plusDays(3), TODAY);

    assertThat(window.check("deliveryDate", window.earliest())).isEmpty();
    assertThat(window.check("deliveryDate", window.latest())).isEmpty();
    assertThat(window.check("deliveryDate", window.earliest().minusDays(1)))
        .contains(new FieldError("deliveryDate", null, FieldReason.TOO_EARLY, "2026-12-25"));
    assertThat(window.check("deliveryDate", window.latest().plusDays(1)))
        .contains(new FieldError("deliveryDate", null, FieldReason.TOO_LATE, "2027-03-21"));
  }

  @Test
  void 最短と最長が同じ日なら_その日だけを選べる() {
    DeliveryWindow window = DeliveryWindow.of(TODAY.plusDays(89), TODAY);

    assertThat(window.earliest()).isEqualTo(window.latest());
    assertThat(window.isEmpty()).isFalse();
    assertThat(window.check("deliveryDate", window.latest())).isEmpty();
  }

  @Test
  void 最短が最長より後なら範囲は空で_どの日も_早すぎるとして断る() {
    DeliveryWindow window = DeliveryWindow.of(TODAY.plusDays(90), TODAY);

    assertThat(window.isEmpty()).isTrue();
    for (LocalDate date :
        new LocalDate[] {TODAY, window.latest(), window.earliest(), TODAY.plusDays(200)}) {
      Optional<FieldError> error = window.check("deliveryDate", date);
      assertThat(error).map(FieldError::reason).contains(FieldReason.TOO_EARLY);
      assertThat(error).map(FieldError::detail).contains(window.earliest().toString());
    }
  }

  @Test
  void 日が変わると_範囲も一日ずれる() {
    DeliveryWindow today = DeliveryWindow.of(TODAY.plusDays(2), TODAY);
    DeliveryWindow tomorrow = DeliveryWindow.of(TODAY.plusDays(1).plusDays(2), TODAY.plusDays(1));

    assertThat(tomorrow.earliest()).isEqualTo(today.earliest().plusDays(1));
    assertThat(tomorrow.latest()).isEqualTo(today.latest().plusDays(1));
  }
}
