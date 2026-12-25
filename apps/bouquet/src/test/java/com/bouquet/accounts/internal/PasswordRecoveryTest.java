package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.parts.AccountRecovery;
import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.LoginTicket;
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
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** パスワードの再設定を確かめます（BR32.1、NFR8.58、NFR8.62）。パスワードは、例用の値だけを使います。 */
@Tag("u7")
class PasswordRecoveryTest extends DatabaseTest {

  private static final String NEW_PASSWORD = "atarashii-reiyou-1";
  private static final String WRONG = UUID.randomUUID().toString();

  @Autowired private AccountRecovery recovery;
  @Autowired private AccountsScreen accounts;
  @Autowired private OperatorCheck operatorCheck;
  @Autowired private TestAccounts testAccounts;

  @Test
  void 得意先は_新しいパスワードに置き換わり_前のパスワードでは入れず_前のログインの状態も切れる() {
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    SessionToken before = tokenOf(accounts.loginCustomer(SessionToken.NONE, taro));

    Result<Long> result = reset(OperatorKind.CUSTOMER, "taro@example.com", NEW_PASSWORD);

    assertThat(result).isInstanceOf(Result.Ok.class);
    assertThat(operatorCheck.check(before, Requirement.customer()))
        .isEqualTo(Result.refused(RefusalReason.NOT_LOGGED_IN));
    assertThat(countOf("accounts.login_session")).isZero();
    assertThat(accounts.loginCustomer(SessionToken.NONE, taro))
        .isEqualTo(Result.refused(RefusalReason.CREDENTIALS_MISMATCH));
    assertThat(
            accounts.loginCustomer(
                SessionToken.NONE, new Credentials("taro@example.com", NEW_PASSWORD)))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void スタッフも同じように置き換わり_メールアドレスは空白と大文字小文字を無視して探す() {
    Credentials staff = testAccounts.staff("hanako@example.com", Role.FLORIST);
    SessionToken before = tokenOf(accounts.loginStaff(SessionToken.NONE, staff));

    assertThat(reset(OperatorKind.STAFF, " HANAKO@example.com ", NEW_PASSWORD))
        .isInstanceOf(Result.Ok.class);

    assertThat(operatorCheck.check(before, Requirement.staff(Role.FLORIST)))
        .isEqualTo(Result.refused(RefusalReason.NOT_LOGGED_IN));
    assertThat(accounts.loginStaff(SessionToken.NONE, staff))
        .isEqualTo(Result.refused(RefusalReason.CREDENTIALS_MISMATCH));
    assertThat(
            accounts.loginStaff(
                SessionToken.NONE, new Credentials("hanako@example.com", NEW_PASSWORD)))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 失敗の回数と_15_分の停止が戻り_すぐにログインできる() {
    testAccounts.customer("例 太郎", "taro@example.com");
    for (int i = 0; i < 5; i++) {
      accounts.loginCustomer(SessionToken.NONE, new Credentials("taro@example.com", WRONG));
    }
    assertThat(
            accounts.loginCustomer(SessionToken.NONE, new Credentials("taro@example.com", WRONG)))
        .isEqualTo(Result.refused(RefusalReason.LOGIN_STOPPED));

    reset(OperatorKind.CUSTOMER, "taro@example.com", NEW_PASSWORD);

    assertThat(countOf("accounts.login_failure")).isZero();
    assertThat(
            accounts.loginCustomer(
                SessionToken.NONE, new Credentials("taro@example.com", NEW_PASSWORD)))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 停止したスタッフにも再設定できるが_停止は解けない() {
    Credentials staff = testAccounts.staff("hanako@example.com", Role.FLORIST);
    jdbc.update("update accounts.staff_member set active = false");

    assertThat(reset(OperatorKind.STAFF, "hanako@example.com", NEW_PASSWORD))
        .isInstanceOf(Result.Ok.class);

    assertThat(jdbc.queryForObject("select active from accounts.staff_member", Boolean.class))
        .isFalse();
    assertThat(
            accounts.loginStaff(
                SessionToken.NONE, new Credentials("hanako@example.com", NEW_PASSWORD)))
        .isEqualTo(Result.refused(RefusalReason.CREDENTIALS_MISMATCH));
    assertThat(staff).isNotNull();
  }

  @Test
  void 続けて再設定しても成功し_最後に設定したパスワードだけが使える() {
    testAccounts.customer("例 太郎", "taro@example.com");

    reset(OperatorKind.CUSTOMER, "taro@example.com", "ichidome-reiyou-12");
    assertThat(reset(OperatorKind.CUSTOMER, "taro@example.com", NEW_PASSWORD))
        .isInstanceOf(Result.Ok.class);

    assertThat(
            accounts.loginCustomer(
                SessionToken.NONE, new Credentials("taro@example.com", "ichidome-reiyou-12")))
        .isEqualTo(Result.refused(RefusalReason.CREDENTIALS_MISMATCH));
    assertThat(
            accounts.loginCustomer(
                SessionToken.NONE, new Credentials("taro@example.com", NEW_PASSWORD)))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void いないアカウントと_消した会員と_種類の違うメールアドレスは_見つからないとして断る() {
    testAccounts.customer("例 太郎", "taro@example.com");
    jdbc.update(
        "update accounts.customer set name = '消去済み', email = 'erased-1@erased.invalid',"
            + " phone = '消去済み', password_hash = 'erased'");
    testAccounts.staff("hanako@example.com", Role.FLORIST);
    String before = hashes();

    assertThat(reset(OperatorKind.CUSTOMER, "taro@example.com", NEW_PASSWORD))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(reset(OperatorKind.CUSTOMER, "nobody@example.com", NEW_PASSWORD))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(reset(OperatorKind.CUSTOMER, "hanako@example.com", NEW_PASSWORD))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(reset(OperatorKind.STAFF, "taro@example.com", NEW_PASSWORD))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));

    assertThat(hashes()).isEqualTo(before);
  }

  @Test
  void 消した会員のメールアドレスの形を渡しても_探さずに断り_保存用の値は消去済みのまま() {
    testAccounts.customer("例 太郎", "taro@example.com");
    jdbc.update(
        "update accounts.customer set name = '消去済み', email = 'erased-1@erased.invalid',"
            + " phone = '消去済み', password_hash = 'erased'");

    assertThat(reset(OperatorKind.CUSTOMER, "erased-1@erased.invalid", NEW_PASSWORD))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(reset(OperatorKind.CUSTOMER, " Erased-1@Erased.Invalid ", NEW_PASSWORD))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));

    assertThat(hashes()).isEqualTo("erased");
  }

  @Test
  void パスワードの決まりに合わなければ_何も変えずに断る() {
    testAccounts.customer("例 太郎", "taro@example.com");
    String before = hashes();

    assertThat(reset(OperatorKind.CUSTOMER, "taro@example.com", "short"))
        .isEqualTo(Result.invalid(List.of(new FieldError("password", FieldReason.TOO_SHORT))));
    assertThat(reset(OperatorKind.CUSTOMER, "taro@example.com", ""))
        .isEqualTo(Result.invalid(List.of(new FieldError("password", FieldReason.EMPTY))));

    assertThat(hashes()).isEqualTo(before);
  }

  @Test
  void 受け取ったパスワードの配列は_保存用の値を作った後に_0_で埋める() {
    testAccounts.customer("例 太郎", "taro@example.com");
    char[] password = NEW_PASSWORD.toCharArray();

    recovery.resetPassword(OperatorKind.CUSTOMER, "taro@example.com", password);

    assertThat(password).containsOnly('\0');
  }

  private Result<Long> reset(OperatorKind kind, String email, String password) {
    return recovery.resetPassword(kind, email, password.toCharArray());
  }

  private String hashes() {
    return String.join(
        "|",
        jdbc.queryForList(
            "select password_hash from accounts.customer union all"
                + " select password_hash from accounts.staff_member",
            String.class));
  }

  private static SessionToken tokenOf(Result<LoginTicket> result) {
    return ((Result.Ok<LoginTicket>) result).value().token();
  }
}
