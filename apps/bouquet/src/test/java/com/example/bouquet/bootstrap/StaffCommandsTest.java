package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.bouquet.TestPasswords;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.application.LoginResult;
import com.example.bouquet.staffaccess.application.StaffAccess;
import com.example.bouquet.staffaccess.domain.StaffSession;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u7")
@DisplayName("パスワードの再設定と利用の停止のコマンド")
class StaffCommandsTest {

  private static final String INQUIRY = "問い合わせの番号";

  @TempDir Path varDir;

  private final String password = TestPasswords.random(12);
  private final String renewed = "MARK-" + TestPasswords.random(12);
  private final Logger logger = (Logger) LoggerFactory.getLogger("bouquet");
  private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
  private AnnotationConfigApplicationContext context;
  private StaffAccess staffAccess;
  private BreakableStaffSessions sessions;

  @BeforeEach
  void openStorage() {
    context = open();
    staffAccess = context.getBean(StaffAccess.class);
    sessions = context.getBean(BreakableStaffSessions.class);
    staffAccess.registerStaff("hanako", "架空 花子", SecretText.of(password), now());
    sessions.add(new StaffSession("hash-hanako", "hanako", now()));
    appender.start();
    logger.addAppender(appender);
  }

  @AfterEach
  void closeStorage() {
    logger.detachAppender(appender);
    if (context.isActive()) {
      context.close();
    }
  }

  @Test
  @DisplayName("再設定は、名前と新しいパスワードを 2 回、隠して尋ねる。前のパスワードは使えず、ログイン中の状態は終わる")
  void resetsPassword() {
    FakeTerminal terminal = new FakeTerminal(true, " hanako ", renewed, renewed);

    assertThat(reset(terminal)).isTrue();

    assertThat(terminal.questions)
        .containsExactly("ログイン名: ", "（隠す）新しいパスワード（12 文字以上。打った文字は出ません）: ", "（隠す）もう一度、新しいパスワード: ");
    assertThat(terminal.shown)
        .containsExactly("パスワードを再設定しました。ログイン名: hanako。この人のログイン中の状態は、すべて終わりました。");
    assertThat(canLogIn("hanako", password)).isFalse();
    assertThat(canLogIn("hanako", renewed)).isTrue();
    assertThat(sessions.find("hash-hanako")).isEmpty();
    assertThat(lines()).contains("op=resetPassword kind=done");
  }

  @Test
  @DisplayName("利用を止めた人の再設定は、ログインできないことも示す")
  void tellsThatStoppedStaffCannotLogIn() {
    staffAccess.disableStaff("hanako");
    FakeTerminal terminal = new FakeTerminal(true, "hanako", renewed, renewed);

    assertThat(reset(terminal)).isTrue();

    assertThat(terminal.shown)
        .containsExactly(
            "パスワードを再設定しました。ログイン名: hanako。この人のログイン中の状態は、すべて終わりました。", "利用を停止しているため、ログインはできません。");
    assertThat(canLogIn("hanako", renewed)).isFalse();
  }

  @Test
  @DisplayName("2 回のパスワードが違えば、何も変えない")
  void refusesDifferentPasswords() {
    FakeTerminal terminal = new FakeTerminal(true, "hanako", renewed, TestPasswords.random(12));

    assertThat(reset(terminal)).isFalse();

    assertThat(terminal.shown).containsExactly("2 回のパスワードが違うため、再設定しませんでした。何も変わっていません。");
    assertThat(canLogIn("hanako", password)).isTrue();
    assertThat(sessions.find("hash-hanako")).isPresent();
  }

  @Test
  @DisplayName("文字を隠せない端末では、どちらのコマンドも、何も尋ねず、何も変えない")
  void refusesTerminalThatShowsInput() {
    FakeTerminal forReset = new FakeTerminal(false, "hanako", renewed, renewed);
    FakeTerminal forDisable = new FakeTerminal(false, "hanako", "hanako");

    assertThat(reset(forReset)).isFalse();
    assertThat(disable(forDisable)).isFalse();

    assertThat(forReset.questions).isEmpty();
    assertThat(forReset.shown)
        .containsExactly("この端末では、打った文字を隠せないため、再設定しませんでした。ふつうの端末の画面から動かしてください。");
    assertThat(forDisable.questions).isEmpty();
    assertThat(forDisable.shown)
        .containsExactly("この端末では、打った文字を隠せないため、停止しませんでした。ふつうの端末の画面から動かしてください。");
    assertThat(canLogIn("hanako", password)).isTrue();
  }

  @Test
  @DisplayName("短いパスワードは、直す点を示して、何も変えない")
  void showsPasswordError() {
    String shorter = TestPasswords.random(11);
    FakeTerminal terminal = new FakeTerminal(true, "hanako", shorter, shorter);

    assertThat(reset(terminal)).isFalse();

    assertThat(terminal.shown)
        .containsExactly("再設定しませんでした。次の点を直して、もう一度動かしてください。", "- パスワードは 12 文字以上にしてください");
    assertThat(canLogIn("hanako", password)).isTrue();
    assertThat(lines()).contains("op=resetPassword kind=invalidInput");
  }

  @Test
  @DisplayName("ない名前は、どちらのコマンドも決まった文で終わり、問い合わせの番号を示さない")
  void tellsUnknownName() {
    FakeTerminal forReset = new FakeTerminal(true, "ghost", renewed, renewed);
    FakeTerminal forDisable = new FakeTerminal(true, "ghost", "ghost");

    assertThat(reset(forReset)).isFalse();
    assertThat(disable(forDisable)).isFalse();

    assertThat(forReset.shown).containsExactly("そのログイン名は登録されていません。何も変わっていません。");
    assertThat(forDisable.shown).containsExactly("そのログイン名は登録されていません。何も変わっていません。");
    assertThat(lines()).contains("op=resetPassword kind=notFound", "op=disableStaff kind=notFound");
  }

  @Test
  @DisplayName("停止は、名前を入れ直して確かめてから止め、ログイン中の状態を終わらせる")
  void disablesStaff() {
    FakeTerminal terminal = new FakeTerminal(true, " hanako ", "hanako");

    assertThat(disable(terminal)).isTrue();

    assertThat(terminal.questions)
        .containsExactly(
            "ログイン名: ", "hanako の利用を停止します。停止すると、ログインできなくなります。続けるときは、ログイン名をもう一度入れてください: ");
    assertThat(terminal.shown).containsExactly("利用を停止しました。ログイン名: hanako。この人のログイン中の状態は、すべて終わりました。");
    assertThat(canLogIn("hanako", password)).isFalse();
    assertThat(sessions.find("hash-hanako")).isEmpty();
    assertThat(lines()).contains("op=disableStaff kind=done");
  }

  @Test
  @DisplayName("入れ直した名前が違えば、止めない")
  void refusesDifferentConfirmation() {
    FakeTerminal terminal = new FakeTerminal(true, "hanako", "hanak");

    assertThat(disable(terminal)).isFalse();

    assertThat(terminal.shown).containsExactly("入れ直した名前が違うため、停止しませんでした。何も変わっていません。");
    assertThat(canLogIn("hanako", password)).isTrue();
  }

  @Test
  @DisplayName("保存先で失敗したら、何も変えず、次にすることと、記録と結び付く問い合わせの番号を示す（NFR11.27）")
  void showsInquiryNumberOnFault() {
    sessions.deleteByLoginNameBroken = true;
    FakeTerminal forReset = new FakeTerminal(true, "hanako", renewed, renewed);
    FakeTerminal forDisable = new FakeTerminal(true, "hanako", "hanako");

    assertThat(reset(forReset)).isFalse();
    assertThat(disable(forDisable)).isFalse();

    assertFault(forReset, "再設定できませんでした。何も変わっていません。もう一度動かしてください。", "resetPassword");
    assertFault(forDisable, "停止できませんでした。何も変わっていません。もう一度動かしてください。", "disableStaff");
    assertThat(canLogIn("hanako", password)).isTrue();
    assertThat(sessions.find("hash-hanako")).isPresent();
  }

  @Test
  @DisplayName("目印のパスワードは、出力、記録、保存先のどこにも元の文字で出ない（NFR5.6）")
  void neverShowsPassword() {
    reset(new FakeTerminal(true, "hanako", renewed, renewed));
    reset(new FakeTerminal(true, "hanako", renewed, renewed + "x"));
    disable(new FakeTerminal(true, "hanako", "hanako"));
    FakeTerminal last = new FakeTerminal(true, "hanako", renewed, renewed);
    reset(last);

    assertThat(String.join("\n", last.shown)).doesNotContain(renewed);
    assertThat(String.join("\n", lines())).doesNotContain(renewed, "MARK-");
    String saved =
        context
            .getBean(JdbcClient.class)
            .sql("SELECT password_hash FROM staff_account WHERE login_name = 'hanako'")
            .query(String.class)
            .single();
    assertThat(saved).doesNotContain(renewed, "MARK-");
  }

  @Test
  @DisplayName("組み立てを開き直しても、再設定と停止は残り、失敗の数は 0 に戻る（NFR3.22）")
  void survivesReopening() {
    staffAccess.registerStaff("taro", "架空 太郎", SecretText.of(password), now());
    staffAccess.registerStaff("jiro", "架空 次郎", SecretText.of(password), now());
    reset(new FakeTerminal(true, "hanako", renewed, renewed));
    disable(new FakeTerminal(true, "taro", "taro"));
    for (int i = 0; i < 4; i++) {
      staffAccess.login("jiro", SecretText.of(TestPasswords.random(12)), now());
    }
    context.close();

    context = open();
    staffAccess = context.getBean(StaffAccess.class);
    staffAccess.login("jiro", SecretText.of(TestPasswords.random(12)), now());

    assertThat(canLogIn("hanako", renewed)).isTrue();
    assertThat(canLogIn("taro", password)).isFalse();
    assertThat(canLogIn("jiro", password)).isTrue();
  }

  @Test
  @DisplayName("登録のコマンドも、同じ名前と入力の誤りを、名前を入れずに 1 行ずつ記録する（OD14）")
  void logsRegistrationRefusals() {
    FakeTerminal same = new FakeTerminal(true, "hanako", "架空 次郎", TestPasswords.random(12));
    FakeTerminal empty = new FakeTerminal(true, "", "架空 次郎", TestPasswords.random(12));

    new RegisterStaffCommand(
            same, staffAccess, context.getBean(JapanClock.class), new OperationLog())
        .run();
    new RegisterStaffCommand(
            empty, staffAccess, context.getBean(JapanClock.class), new OperationLog())
        .run();

    assertThat(lines())
        .containsExactly(
            "op=registerStaff kind=alreadyExists", "op=registerStaff kind=invalidInput");
  }

  private void assertFault(FakeTerminal terminal, String start, String operation) {
    String shown = terminal.shown.getLast();
    assertThat(shown).startsWith(start).containsPattern(INQUIRY + "：[0-9a-z]{8}$");
    String id = shown.substring(shown.length() - 8);
    assertThat(appender.list)
        .anySatisfy(event -> {
          assertThat(event.getFormattedMessage()).startsWith("op=" + operation + " kind=fault");
          assertThat(event.getMDCPropertyMap()).containsEntry("id", id);
        });
  }

  private AnnotationConfigApplicationContext open() {
    return StaffSeed.open(varDir, BreakableStaffSessions.InCommandConfiguration.class);
  }

  private boolean reset(Terminal terminal) {
    return new ResetPasswordCommand(
            terminal, staffAccess, context.getBean(JapanClock.class), new OperationLog())
        .run();
  }

  private boolean disable(Terminal terminal) {
    return new DisableStaffCommand(terminal, staffAccess, new OperationLog()).run();
  }

  private boolean canLogIn(String loginName, String candidate) {
    return staffAccess.login(loginName, SecretText.of(candidate), now())
        instanceof LoginResult.LoggedIn;
  }

  private OffsetDateTime now() {
    return context.getBean(JapanClock.class).now();
  }

  private List<String> lines() {
    return appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
  }
}
