package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.PerfReport;
import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.Page;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 知らせの窓と、S1 に移るまでの速さ（NFR1.23、NFR1.24、PD31）。時刻を進める土台（RD53）で、表のタブで測る（PD30）。 測る時間には、区切りの 0.2
 * 秒前から待つ分も入るので、基準より厳しく測っている。
 */
@Tag("u7")
@DisplayName("知らせの窓と時間切れの速さ")
class SessionTimeoutSpeedPerf extends ClockedScreenTestApp {

  /** 1 回目は数えないので、20 回を数えるには 21 回動かす。 */
  private static final int ROUNDS = 21;

  private static final double REQUIRED_RATIO = 19.0 / 20;
  private static final long LEAD_MILLIS = 200;
  private static final Duration WARNING_LIMIT = Duration.ofSeconds(1);
  private static final String WARNING = "知らせの窓が開く（終わる 2 分前から）";
  private static final String CONTINUE = "「続けて使う」で窓が閉じる";
  private static final List<String> ENDINGS = List.of("input", "dialog", "otherTab");

  private final PerfReport report = new PerfReport();

  @Test
  @DisplayName(
      "窓は 2 分前から 1 秒以内、「続けて使う」は 2 秒以内、S1 は終わる時刻から 2 秒以内（入力を残したとき、窓を開いたとき、ほかのタブも）に、20 回中 19 回以上なる")
  void warnsAndEndsInTime() {
    String materialId = registerMaterial("速さの花材");
    try (Browsers browsers = Browsers.open("chrome")) {
      for (String ending : ENDINGS) {
        for (int round = 0; round < ROUNDS; round++) {
          measureRound(browsers, ending, materialId);
        }
      }
    }
    report.note("区切りの 0.2 秒前まで時計を進め、そこから見えるまでを測った（0.2 秒を含む）");
    report.write("session-timeout.md", "知らせの窓と時間切れの速さ（NFR1.23、NFR1.24）");

    List<Duration> warnings = report.times().get(WARNING);
    // 窓と「続けて使う」は、3 通りのどの回でも測るので、数えないのは全体の 1 回目だけ
    assertThat(warnings).hasSize(ENDINGS.size() * ROUNDS - 1);
    assertThat(warnings.stream().filter(time -> time.compareTo(WARNING_LIMIT) <= 0).count())
        .isGreaterThanOrEqualTo((long) Math.ceil(REQUIRED_RATIO * warnings.size()));
    assertThat(report.slowerThan(REQUIRED_RATIO)).isEmpty();
  }

  private void measureRound(Browsers browsers, String ending, String materialId) {
    String loginName = "speed-" + UUID.randomUUID().toString().substring(0, 8);
    Page page = newPage(browsers);
    try {
      logIn(page, loginName, registerStaff(loginName));
      Page other = prepare(page, ending, materialId);

      runUntil(page, endsAt(page) - Duration.ofMinutes(2).toMillis() - LEAD_MILLIS);
      report.measureAfterFirst(
          WARNING, () -> assertThat(page.getByTestId("session-warning")).isVisible());
      report.measureAfterFirst(
          CONTINUE,
          () -> {
            page.getByTestId("session-continue").click();
            assertThat(page.getByTestId("session-warning")).isHidden();
          });
      if (ending.equals("dialog")) {
        assertThat(page.getByTestId("remove-dialog")).isVisible();
      }

      runUntil(page, endsAt(page) - LEAD_MILLIS);
      report.measureAfterFirst(
          "S1 に移る（" + label(ending) + "）",
          () -> {
            page.waitForURL(url("/staff/login?reason=expired"));
            if (other != null) {
              other.waitForURL(url("/staff/login?reason=expired"));
            }
          });
    } finally {
      page.context().close();
    }
  }

  /** 終わり方に合わせて、画面を用意する。ほかのタブを開いたときは、そのタブを返す。 */
  private Page prepare(Page page, String ending, String materialId) {
    switch (ending) {
      case "input" -> {
        page.navigate(url("/staff/stock?materialId=" + materialId));
        page.getByTestId("lot-quantity").first().fill("21");
        return null;
      }
      case "dialog" -> {
        page.navigate(url("/staff/materials"));
        page.getByTestId("material-edit").first().click();
        page.getByTestId("material-remove").click();
        assertThat(page.getByTestId("remove-dialog")).isVisible();
        return null;
      }
      default -> {
        Page other = page.context().newPage();
        other.navigate(url("/staff/projection"));
        page.bringToFront();
        return other;
      }
    }
  }

  private static String label(String ending) {
    return switch (ending) {
      case "input" -> "保存していない入力";
      case "dialog" -> "消す確かめの窓";
      default -> "ほかのタブも";
    };
  }

  /** 画面が数えている、いちばん遅い終わる時刻（ブラウザーの時刻のミリ秒）。 */
  private static long endsAt(Page page) {
    return Long.parseLong((String) page.evaluate("localStorage.getItem('bouquet.session.endsAt')"));
  }

  /** ブラウザーの時刻が決めた時刻になるまで、両方の時計を進める。 */
  private static void runUntil(Page page, long browserMillis) {
    long now = ((Number) page.evaluate("Date.now()")).longValue();
    if (browserMillis > now) {
      advance(page, Duration.ofMillis(browserMillis - now));
    }
  }
}
