package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.TestPasswords;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.application.LoginResult;
import com.example.bouquet.staffaccess.application.StaffAccess;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u1")
@DisplayName("スタッフの登録のコマンド")
class RegisterStaffCommandTest {

  @TempDir Path varDir;

  private final String password = TestPasswords.random(12);
  private AnnotationConfigApplicationContext context;

  @BeforeEach
  void openStorage() {
    context = StaffSeed.open(varDir);
  }

  @AfterEach
  void closeStorage() {
    context.close();
  }

  @Test
  @DisplayName("尋ねた答えで登録し、ログイン名を示す。パスワードは隠して尋ね、示さない")
  void registersStaff() {
    FakeTerminal terminal = new FakeTerminal(true, "hanako", "架空 花子", password);

    assertThat(run(terminal)).isTrue();

    assertThat(terminal.questions)
        .containsExactly("ログイン名: ", "表示する名前: ", "（隠す）パスワード（12 文字以上。打った文字は出ません）: ");
    assertThat(terminal.shown).containsExactly("スタッフを登録しました。ログイン名: hanako");
    assertThat(canLogIn("hanako", password)).isTrue();
  }

  @Test
  @DisplayName("文字を隠せない端末では、何も尋ねず、登録しない")
  void refusesTerminalThatShowsInput() {
    FakeTerminal terminal = new FakeTerminal(false, "hanako", "架空 花子", password);

    assertThat(run(terminal)).isFalse();

    assertThat(terminal.questions).isEmpty();
    assertThat(terminal.shown)
        .containsExactly("この端末では、打った文字を隠せないため、登録しませんでした。ふつうの端末の画面から動かしてください。");
    assertThat(staffCount()).isZero();
  }

  @Test
  @DisplayName("誤りをすべて示し、登録しない")
  void showsEveryError() {
    FakeTerminal terminal = new FakeTerminal(true, " ", "", TestPasswords.random(11));

    assertThat(run(terminal)).isFalse();

    assertThat(terminal.shown)
        .containsExactly(
            "登録しませんでした。次の点を直して、もう一度動かしてください。",
            "- ログイン名を入力してください",
            "- 表示する名前を入力してください",
            "- パスワードは 12 文字以上にしてください");
    assertThat(staffCount()).isZero();
  }

  @Test
  @DisplayName("同じログイン名があれば、前のスタッフを変えず、登録できなかったと示す")
  void keepsExistingStaff() {
    run(new FakeTerminal(true, "hanako", "架空 花子", password));
    String another = TestPasswords.random(12);
    FakeTerminal terminal = new FakeTerminal(true, "hanako", "架空 次郎", another);

    assertThat(run(terminal)).isFalse();

    assertThat(terminal.shown)
        .singleElement()
        .asString()
        .startsWith("登録できませんでした。何も変わっていません。同じログイン名がすでにあれば、別の名前にしてください。")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}$")
        .doesNotContain(another, "Exception");
    assertThat(canLogIn("hanako", password)).isTrue();
    assertThat(canLogIn("hanako", another)).isFalse();
  }

  private boolean run(Terminal terminal) {
    return new RegisterStaffCommand(
            terminal,
            context.getBean(StaffAccess.class),
            context.getBean(JapanClock.class),
            context.getBean(OperationLog.class))
        .run();
  }

  private boolean canLogIn(String loginName, String candidate) {
    return context
            .getBean(StaffAccess.class)
            .login(loginName, SecretText.of(candidate), context.getBean(JapanClock.class).now())
        instanceof LoginResult.LoggedIn;
  }

  private long staffCount() {
    return context
        .getBean(JdbcClient.class)
        .sql("SELECT COUNT(*) FROM staff_account")
        .query(Long.class)
        .single();
  }
}
