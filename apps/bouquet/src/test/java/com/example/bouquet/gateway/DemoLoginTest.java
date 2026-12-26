package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.shared.DemoMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("デモのログイン画面")
class DemoLoginTest extends EntryTestApp {

  @AfterEach
  void endDemo() {
    DemoMode.end();
  }

  @Test
  @DisplayName("デモ起動のときだけ、ログイン名とパスワードが入った状態で示す")
  void prefillsTheLoginOnlyInTheDemo() {
    String usual = newClient().get("/staff/login").body();
    assertThat(usual).doesNotContain("value=\"demo\"");

    DemoMode.start(false);
    String demo = newClient().get("/staff/login").body();

    assertThat(demo)
        .contains("value=\"" + DemoMode.LOGIN_NAME + "\"")
        .contains("value=\"" + DemoMode.login().orElseThrow().secret() + "\"");
  }
}
