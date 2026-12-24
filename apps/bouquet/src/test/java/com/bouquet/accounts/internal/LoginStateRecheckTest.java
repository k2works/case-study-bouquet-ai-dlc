package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HeldChange;
import com.bouquet.testing.TestAccounts;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * パスワードが合った直後に、停止、消去、再設定が先に保存されたとき、ログインの状態が残らないことを確かめます（NFR4.16、NFR4.17、NFR8.58）。
 *
 * <p>先の操作は、別の接続で行を押さえて作ります。ログインがそれを待っていることを、データベースの待ちの一覧で確かめてから、先の操作を保存します。
 */
@Tag("u7")
class LoginStateRecheckTest extends DatabaseTest {

  @Autowired private AccountsScreen accounts;
  @Autowired private TestAccounts testAccounts;

  @Test
  void 停止が先に保存されたスタッフには_ログインの状態を作らない() throws Exception {
    Credentials staff = testAccounts.staff("staff@example.com", Role.FLORIST);

    Result<LoginTicket> result =
        loginWhileHolding(
            "update accounts.staff_member set active = false", () -> loginStaff(staff));

    assertThat(result).isEqualTo(Result.refused(RefusalReason.CREDENTIALS_MISMATCH));
    assertThat(countOf("accounts.login_session")).isZero();
  }

  @Test
  void 再設定が先に保存された得意先には_前のパスワードでログインの状態を作らない() throws Exception {
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");

    Result<LoginTicket> result =
        loginWhileHolding(
            "update accounts.customer set password_hash = password_hash || 'x'",
            () -> loginCustomer(taro));

    assertThat(result).isEqualTo(Result.refused(RefusalReason.CREDENTIALS_MISMATCH));
    assertThat(countOf("accounts.login_session")).isZero();
  }

  @Test
  void 再設定が先に保存されたスタッフにも_前のパスワードでは作らない() throws Exception {
    Credentials staff = testAccounts.staff("staff@example.com", Role.FLORIST);

    Result<LoginTicket> result =
        loginWhileHolding(
            "update accounts.staff_member set password_hash = password_hash || 'x'",
            () -> loginStaff(staff));

    assertThat(result).isEqualTo(Result.refused(RefusalReason.CREDENTIALS_MISMATCH));
    assertThat(countOf("accounts.login_session")).isZero();
  }

  @Test
  void 消去が先に保存された得意先には_ログインの状態を作らない() throws Exception {
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");

    Result<LoginTicket> result =
        loginWhileHolding("delete from accounts.customer", () -> loginCustomer(taro));

    assertThat(result).isEqualTo(Result.refused(RefusalReason.CREDENTIALS_MISMATCH));
    assertThat(countOf("accounts.login_session")).isZero();
  }

  @Test
  void 何も変わっていなければ_待たずにログインの状態を作る() {
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    Credentials staff = testAccounts.staff("staff@example.com", Role.FLORIST);

    assertThat(loginCustomer(taro)).isInstanceOf(Result.Ok.class);
    assertThat(loginStaff(staff)).isInstanceOf(Result.Ok.class);

    assertThat(countOf("accounts.login_session")).isEqualTo(2);
  }

  @Test
  void 保存用の値が_Argon2id_の形でなければ_例外にせず_一致しないとして断る() {
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    jdbc.update("update accounts.customer set password_hash = 'erased'");

    assertThat(loginCustomer(taro)).isEqualTo(Result.refused(RefusalReason.CREDENTIALS_MISMATCH));

    assertThat(countOf("accounts.login_session")).isZero();
  }

  private Result<LoginTicket> loginWhileHolding(
      String heldStatement, java.util.function.Supplier<Result<LoginTicket>> login)
      throws Exception {
    try (var held = new HeldChange(jdbc, heldStatement);
        var executor = Executors.newSingleThreadExecutor()) {
      Future<Result<LoginTicket>> running = executor.submit(login::get);
      held.awaitWaiting(1);
      held.commit();
      return running.get();
    }
  }

  private Result<LoginTicket> loginCustomer(Credentials credentials) {
    return accounts.loginCustomer(SessionToken.NONE, credentials);
  }

  private Result<LoginTicket> loginStaff(Credentials credentials) {
    return accounts.loginStaff(SessionToken.NONE, credentials);
  }
}
