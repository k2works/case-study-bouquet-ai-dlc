package bouquet.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u6")
@DisplayName("届け日の変更の画面が場所に残す項目（NFR3.27、NFR4.11）")
class SafeLocationDeliveryChangeTest {
  @Test
  @DisplayName("newDate は実在する日付だけ残り、実在しない日付と形の外れは捨てる")
  void keepsOnlyRealDates() {
    assertThat(SafeLocation.of("/orders/O000001", "newDate=2026-04-14"))
        .isEqualTo("/orders/O000001?newDate=2026-04-14");
    assertThat(SafeLocation.of("/orders/O000001", "newDate=2026-02-30"))
        .isEqualTo("/orders/O000001");
    assertThat(SafeLocation.of("/orders/O000001", "newDate=2026-4-14&newDate=abc"))
        .isEqualTo("/orders/O000001");
  }

  @Test
  @DisplayName("changed と cancelled は true か false だけ残る")
  void keepsFlags() {
    assertThat(SafeLocation.of("/orders/O000001", "changed=true&cancelled=false"))
        .isEqualTo("/orders/O000001?changed=true&cancelled=false");
    assertThat(SafeLocation.of("/orders/O000001", "changed=yes&cancelled=1"))
        .isEqualTo("/orders/O000001");
  }

  @Test
  @DisplayName("残す名前の一覧に、3 つの名前が入っている")
  void listsTheNames() {
    assertThat(SafeLocation.keptNames()).contains("newDate", "changed", "cancelled");
  }
}
