package com.bouquet.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.shared.SetupException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.util.PlaceholderResolutionException;

/** 危ない設定や足りない設定では、動かさずに止めることを確かめます（NFR4.5、NFR6.3）。 */
@Tag("u1")
class StartupSettingsTest {

  @Test
  void 開発用とテスト用のほかでは_Secure_でない_Cookie_で動かせない() {
    MockEnvironment production = new MockEnvironment();

    assertThatThrownBy(() -> new CookieSettings(production, false))
        .isInstanceOf(SetupException.class)
        .hasMessageContaining("bouquet.cookies.secure");
    assertThat(new CookieSettings(production, true).secure()).isTrue();
  }

  @Test
  void 開発用とテスト用では_Secure_でない_Cookie_で動かせる() {
    for (String profile : new String[] {"dev", "test"}) {
      MockEnvironment environment = new MockEnvironment();
      environment.setActiveProfiles(profile);

      assertThat(new CookieSettings(environment, false).secure()).isFalse();
    }
  }

  @Test
  void 設定の誤りは_足跡を付けずに理由だけを出す() {
    FailureAnalysis analysis =
        new SetupFailureAnalyzer().analyze(new IllegalStateException(new SetupException("理由")));

    assertThat(analysis.getDescription()).isEqualTo("理由");
  }

  @Test
  void 足りない設定は_名前だけを出す() {
    PlaceholderResolutionException failure = missing("BOUQUET_DB_PASSWORD");

    FailureAnalysis analysis = new MissingSettingFailureAnalyzer().analyze(failure);

    assertThat(analysis.getDescription()).contains("BOUQUET_DB_PASSWORD");
    assertThat(analysis.getAction()).contains(".env.local");
  }

  private static PlaceholderResolutionException missing(String name) {
    try {
      new StandardEnvironment().resolveRequiredPlaceholders("${" + name + "}");
    } catch (PlaceholderResolutionException e) {
      return e;
    }
    throw new IllegalStateException("この設定は、ないはずです：" + name);
  }
}
