package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.CustomerRegistration;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/** 会員登録の決まりを確かめます（BR8.1、BR8.2、NFR8.10）。 */
@Tag("u2")
@Import(CountingPasswords.class)
class RegistrationTest extends DatabaseTest {

  private static final String EMAIL = "taro@example.com";

  @Autowired private AccountsScreen accounts;
  @Autowired private TestAccounts testAccounts;
  @Autowired private CountingPasswords.Counter passwords;

  @BeforeEach
  void 数を戻す() {
    passwords.reset();
  }

  @Test
  void 四つの欄の誤りを_欄の順に_1_つずつ_まとめて返し_計算しない() {
    testAccounts.customer("例 太郎", EMAIL);

    Result<LoginTicket> result =
        register(new CustomerRegistration(" ", " TARO@example.com", "0".repeat(21), "mijikai"));

    assertThat(result)
        .isEqualTo(
            Result.invalid(
                List.of(
                    new FieldError("name", FieldReason.EMPTY),
                    new FieldError("email", FieldReason.DUPLICATE),
                    new FieldError("phone", null, FieldReason.TOO_LONG, "21"),
                    new FieldError("password", FieldReason.TOO_SHORT))));
    assertThat(passwords.total()).isZero();
  }

  @ParameterizedTest
  @CsvSource({"name, 100", "email, 254", "phone, 20", "password, 128"})
  void 長さの上限を超えた欄は_長さの誤りだけを_今の長さと一緒に返す(String field, int limit) {
    // 形も正しくない値でも、先に見つかった長さの誤りだけを返します
    String tooLong = "\u0000" + "あ".repeat(limit);

    assertThat(register(withField(field, tooLong)))
        .isEqualTo(
            Result.invalid(
                List.of(
                    new FieldError(field, null, FieldReason.TOO_LONG, String.valueOf(limit + 1)))));
  }

  @ParameterizedTest
  @ValueSource(strings = {"name", "email", "phone"})
  void 保存できない文字は_形の誤りになる(String field) {
    assertThat(register(withField(field, "こわれた\u0000入力")))
        .isEqualTo(Result.invalid(List.of(new FieldError(field, FieldReason.FORMAT))));
  }

  @Test
  void 同時に同じアドレスで登録しても_1_件だけ作られ_残りは登録済みになる() throws InterruptedException {
    List<Result<LoginTicket>> results =
        Concurrently.run(4, () -> register(testAccounts.registration("例 太郎", EMAIL)));

    assertThat(results).filteredOn(Result.Ok.class::isInstance).hasSize(1);
    assertThat(results)
        .filteredOn(Result.Refused.class::isInstance)
        .hasSize(3)
        .containsOnly(Result.invalid(List.of(new FieldError("email", FieldReason.DUPLICATE))));
    assertThat(countOf("accounts.customer")).isEqualTo(1);
    assertThat(countOf("accounts.login_session")).isEqualTo(1);
  }

  @Test
  void 登録すると_前のログインを消し_そのアドレスの失敗の記録も消す() {
    CustomerRegistration jiro = testAccounts.registration("例 次郎", "jiro@example.com");
    SessionToken before = testAccounts.loggedInCustomer();
    for (int i = 0; i < 5; i++) {
      accounts.loginCustomer(
          SessionToken.NONE, new Credentials(jiro.email(), UUID.randomUUID().toString()));
    }

    assertThat(accounts.registerCustomer(before, jiro)).isInstanceOf(Result.Ok.class);

    assertThat(accounts.currentOperator(before))
        .isEqualTo(Result.refused(RefusalReason.NOT_LOGGED_IN));
    assertThat(countOf("accounts.login_failure")).isZero();
    assertThat(
            accounts.loginCustomer(
                SessionToken.NONE, new Credentials(jiro.email(), jiro.password())))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void ログインを作れなければ_得意先も残らず_前のログインは使える() {
    SessionToken before = testAccounts.loggedInCustomer();

    try (var _ = new BrokenInsert(jdbc, "accounts.login_session", "true")) {
      assertThat(
              accounts.registerCustomer(
                  before, testAccounts.registration("例 次郎", "jiro@example.com")))
          .isEqualTo(Result.failed());
    }

    assertThat(countOf("accounts.customer")).isEqualTo(1);
    assertThat(accounts.currentOperator(before)).isInstanceOf(Result.Ok.class);
  }

  private Result<LoginTicket> register(CustomerRegistration registration) {
    return accounts.registerCustomer(SessionToken.NONE, registration);
  }

  /** 正しい入力の、1 つの欄だけを替えます。 */
  private CustomerRegistration withField(String field, String value) {
    CustomerRegistration good = testAccounts.registration("例 太郎", EMAIL);
    return new CustomerRegistration(
        "name".equals(field) ? value : good.name(),
        "email".equals(field) ? value : good.email(),
        "phone".equals(field) ? value : good.phone(),
        "password".equals(field) ? value : good.password());
  }
}
