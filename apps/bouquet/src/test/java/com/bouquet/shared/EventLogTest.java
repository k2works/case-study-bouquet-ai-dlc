package com.bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 注意のログに残す項目を確かめます（NFR10.6〜NFR10.8）。 */
@Tag("u2")
@ExtendWith(OutputCaptureExtension.class)
class EventLogTest {

  @ParameterizedTest
  @EnumSource(OperatorKind.class)
  void ログインの停止は_得意先かスタッフかだけを_警告として残す(OperatorKind kind, CapturedOutput output) {
    EventLog.loginLocked(kind);

    assertThat(output.getAll().strip())
        .contains("WARN")
        .endsWith("kind=notice type=LOGIN_LOCKED account=" + kind);
  }

  @Test
  void 停止されたスタッフを断ったことは_種類だけを_情報として残す(CapturedOutput output) {
    EventLog.staffInactive();

    assertThat(output.getAll().strip())
        .contains("INFO")
        .endsWith("kind=notice type=STAFF_INACTIVE");
  }

  @Test
  @Tag("u3")
  void 変更は_操作と対象とスタッフの番号を_情報として残す(CapturedOutput output) {
    EventLog.change("test.change", "ITEM:12", 3);

    assertThat(output.getAll().strip())
        .contains("INFO")
        .endsWith("kind=change operation=test.change target=ITEM:12 staff=3");
  }

  @Test
  void 掃除の失敗は_故障の種類と場所を残し_文章は残さない(CapturedOutput output) {
    EventLog.cleanupFailed(new IllegalStateException("ひみつの文章", new SQLException("ひみつの値", "57014")));

    assertThat(output.getAll())
        .contains("WARN", "kind=notice type=CLEANUP_FAILED failure=IllegalStateException")
        .contains("at=com.bouquet.shared.EventLogTest", "sqlState=57014")
        .doesNotContain("ひみつ");
  }
}
