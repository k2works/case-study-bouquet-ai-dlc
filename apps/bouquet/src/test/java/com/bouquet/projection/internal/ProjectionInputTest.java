package com.bouquet.projection.internal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.inventory.parts.ArrivalQuantity;
import com.bouquet.inventory.parts.LotQuantity;
import com.bouquet.inventory.parts.StockReading;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** C3 から使える最後の日が一部の入荷日で返らなかったときに、原因の分かる故障になることを確かめます。 */
@Tag("u6")
class ProjectionInputTest {

  @Test
  void 使える最後の日が欠けた入荷日があると_その日付を示す故障になる() {
    LocalDate today = LocalDate.parse("2026-12-21");
    LocalDate known = LocalDate.parse("2026-12-19");
    LocalDate missing = LocalDate.parse("2026-12-22");
    StockReading stock =
        new StockReading(
            today, List.of(new LotQuantity(known, 5)), List.of(new ArrivalQuantity(missing, 3)));

    assertThatThrownBy(() ->
            ProjectionScreenService.inputOf(
                today, stock, Map.of(known, LocalDate.parse("2026-12-24")), List.of()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("2026-12-22");
  }
}
