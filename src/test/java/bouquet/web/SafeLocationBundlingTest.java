package bouquet.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("結束と出荷の画面が場所に残す項目（NFR3.41、NFR3.27）")
class SafeLocationBundlingTest {
  @Test
  @DisplayName("shipDate は実在する日付だけ残る")
  void keepsOnlyRealShipDates() {
    assertThat(SafeLocation.of("/bundling", "shipDate=2026-04-14"))
        .isEqualTo("/bundling?shipDate=2026-04-14");
    assertThat(SafeLocation.of("/bundling", "shipDate=2026-02-30")).isEqualTo("/bundling");
    assertThat(SafeLocation.of("/bundling", "shipDate=2026-4-14")).isEqualTo("/bundling");
  }

  @Test
  @DisplayName("月の範囲は形だけ残し、件数は数だけ、完了の印は true か false だけ残る")
  void keepsMonthsCountsAndFlags() {
    assertThat(
            SafeLocation.of("/bundling/could-not-ship-counts", "fromMonth=2026-01&toMonth=2026-04"))
        .isEqualTo("/bundling/could-not-ship-counts?fromMonth=2026-01&toMonth=2026-04");
    assertThat(SafeLocation.of("/bundling/could-not-ship-counts", "fromMonth=2026-1"))
        .isEqualTo("/bundling/could-not-ship-counts");
    assertThat(SafeLocation.of("/bundling", "bundledCount=3&shippedCount=2&couldNotShipped=true"))
        .isEqualTo("/bundling?bundledCount=3&shippedCount=2&couldNotShipped=true");
    assertThat(SafeLocation.of("/bundling", "bundledCount=x&couldNotShipped=maybe"))
        .isEqualTo("/bundling");
  }

  @Test
  @DisplayName("選んだ受注（target）は、名前も値も残さない")
  void dropsTargets() {
    assertThat(SafeLocation.of("/bundling", "target=O000001:3&shipDate=2026-04-14"))
        .isEqualTo("/bundling?shipDate=2026-04-14");
    assertThat(SafeLocation.keptNames()).doesNotContain("target");
    assertThat(SafeLocation.droppedNames()).contains("target");
    assertThat(SafeLocation.keptNames())
        .contains(
            "shipDate",
            "fromMonth",
            "toMonth",
            "month",
            "bundledCount",
            "shippedCount",
            "couldNotShipped");
  }
}
