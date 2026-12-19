package com.bouquet.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.CustomerRegistration;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.accounts.screen.OperatorView;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** 会員登録とログインの決まりを確かめます（BR2.1〜BR2.5）。 */
@Tag("u1")
class AccountsScreenTest extends DatabaseTest {

  private static final String PASSWORD = "rei-no-aikotoba";

  @Autowired private AccountsScreen accounts;
  @Autowired private TestAccounts testAccounts;

  @Test
  void 会員登録をすると_ログインした状態になり_登録した内容でログインできる() {
    LoginTicket ticket = valueOf(register(" 例 太郎 ", " Taro@Example.com ", PASSWORD));

    assertThat(ticket.operator())
        .isEqualTo(new OperatorView(OperatorKind.CUSTOMER, "例 太郎", Set.of()));
    assertThat(accounts.currentOperator(ticket.token())).isEqualTo(Result.ok(ticket.operator()));
    assertThat(valueOf(login("taro@example.com", PASSWORD)).operator())
        .isEqualTo(ticket.operator());
  }

  @Test
  void パスワードは元の文字では保存しない() {
    register("例 太郎", "taro@example.com", PASSWORD);

    assertThat(jdbc.queryForObject("select password_hash from accounts.customer", String.class))
        .startsWith("$argon2id$")
        .doesNotContain(PASSWORD);
  }

  @Test
  void 大文字と小文字と前後の空白だけが違うメールアドレスは_重なりとして断る() {
    register("例 太郎", "taro@example.com", PASSWORD);

    assertThat(register("例 次郎", " TARO@example.com", PASSWORD))
        .isEqualTo(invalid(new FieldError("email", FieldReason.DUPLICATE)));
    assertThat(countOf("accounts.customer")).isEqualTo(1);
  }

  @Test
  void スタッフと同じメールアドレスでも_会員登録できる() {
    testAccounts.staff("staff@example.com", Role.FLORIST);

    assertThat(register("例 太郎", "staff@example.com", PASSWORD)).isInstanceOf(Result.Ok.class);
  }

  @ParameterizedTest
  @CsvSource({"11, TOO_SHORT", "12, ", "128, ", "129, TOO_LONG"})
  void パスワードは_12_文字から_128_文字まで(int length, FieldReason expected) {
    Result<LoginTicket> result = register("例 太郎", "taro@example.com", "あ".repeat(length));

    if (expected == null) {
      assertThat(result).isInstanceOf(Result.Ok.class);
    } else {
      assertThat(errorsOf(result)).extracting(FieldError::reason).containsExactly(expected);
      assertThat(countOf("accounts.customer")).isZero();
    }
  }

  @Test
  void パスワードは前後の空白も数え_そのまま扱う() {
    String withSpaces = " 12345 7890 ";

    assertThat(register("例 太郎", "taro@example.com", withSpaces)).isInstanceOf(Result.Ok.class);
    assertThat(login("taro@example.com", withSpaces)).isInstanceOf(Result.Ok.class);
    assertThat(login("taro@example.com", withSpaces.strip())).isEqualTo(mismatch());
  }

  @Test
  void 空の項目はすべて_誤りとして返す() {
    assertThat(
            accounts.registerCustomer(
                SessionToken.NONE, new CustomerRegistration(null, " ", "", null)))
        .isEqualTo(
            invalid(
                new FieldError("name", FieldReason.EMPTY),
                new FieldError("email", FieldReason.EMPTY),
                new FieldError("phone", FieldReason.EMPTY),
                new FieldError("password", FieldReason.EMPTY)));
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "@example.com", "taro@", "ta ro@example.com", "太郎@example.com"})
  void メールアドレスの形でなければ断る(String email) {
    assertThat(register("例 太郎", email, PASSWORD))
        .isEqualTo(invalid(new FieldError("email", FieldReason.FORMAT)));
  }

  @Test
  void どちらの誤りでも_同じ理由でログインを断る() {
    register("例 太郎", "taro@example.com", PASSWORD);

    assertThat(login("taro@example.com", "chigau-aikotoba")).isEqualTo(mismatch());
    assertThat(login("jiro@example.com", PASSWORD)).isEqualTo(mismatch());
    assertThat(login("こわれた\u0000入力", PASSWORD)).isEqualTo(mismatch());
    assertThat(login(null, null)).isEqualTo(mismatch());
  }

  @Test
  void 得意先のログインではスタッフを_スタッフのログインでは得意先を探さない() {
    register("例 太郎", "taro@example.com", PASSWORD);
    String staffPassword = testAccounts.staff("staff@example.com", Role.FLORIST).password();

    assertThat(login("staff@example.com", staffPassword)).isEqualTo(mismatch());
    assertThat(
            accounts.loginStaff(SessionToken.NONE, new Credentials("taro@example.com", PASSWORD)))
        .isEqualTo(mismatch());
  }

  @Test
  void スタッフがログインすると_役割が分かる() {
    Credentials credentials = testAccounts.staff("staff@example.com", Role.FLORIST);

    LoginTicket ticket = valueOf(accounts.loginStaff(SessionToken.NONE, credentials));

    assertThat(ticket.operator().kind()).isEqualTo(OperatorKind.STAFF);
    assertThat(ticket.operator().roles()).containsExactly(Role.FLORIST);
  }

  @Test
  void 同じブラウザーでログインし直すと_前の番号は使えなくなる() {
    SessionToken first = valueOf(register("例 太郎", "taro@example.com", PASSWORD)).token();
    Credentials staff = testAccounts.staff("staff@example.com", Role.FLORIST);

    SessionToken second = valueOf(accounts.loginStaff(first, staff)).token();

    assertThat(second).isNotEqualTo(first);
    assertThat(accounts.currentOperator(first))
        .isEqualTo(Result.refused(RefusalReason.NOT_LOGGED_IN));
    assertThat(countOf("accounts.login_session")).isEqualTo(1);
  }

  @Test
  void ログインに失敗したら_前のログインはそのまま残る() {
    SessionToken token = valueOf(register("例 太郎", "taro@example.com", PASSWORD)).token();

    accounts.loginCustomer(token, new Credentials("taro@example.com", "chigau-aikotoba"));

    assertThat(accounts.currentOperator(token)).isInstanceOf(Result.Ok.class);
  }

  @Test
  void データベースには_番号そのものを保存しない() {
    SessionToken token = valueOf(register("例 太郎", "taro@example.com", PASSWORD)).token();

    assertThat(jdbc.queryForObject("select session_id from accounts.login_session", String.class))
        .matches("[0-9a-f]{64}")
        .isNotEqualTo(token.value());
  }

  @Test
  void ログインしていなければ_操作者を読めない() {
    assertThat(accounts.currentOperator(SessionToken.NONE))
        .isEqualTo(Result.refused(RefusalReason.NOT_LOGGED_IN));
    assertThat(accounts.currentOperator(new SessionToken("でたらめな番号")))
        .isEqualTo(Result.refused(RefusalReason.NOT_LOGGED_IN));
  }

  private Result<LoginTicket> register(String name, String email, String password) {
    return accounts.registerCustomer(
        SessionToken.NONE, new CustomerRegistration(name, email, "000-0000-0001", password));
  }

  private Result<LoginTicket> login(String email, String password) {
    return accounts.loginCustomer(SessionToken.NONE, new Credentials(email, password));
  }

  private static <T> T valueOf(Result<T> result) {
    assertThat(result).isInstanceOf(Result.Ok.class);
    return ((Result.Ok<T>) result).value();
  }

  private static List<FieldError> errorsOf(Result<?> result) {
    return ((Result.Refused<?>) result).errors();
  }

  private static Result<LoginTicket> invalid(FieldError... errors) {
    return Result.invalid(List.of(errors));
  }

  private static Result<LoginTicket> mismatch() {
    return Result.refused(RefusalReason.CREDENTIALS_MISMATCH);
  }
}
