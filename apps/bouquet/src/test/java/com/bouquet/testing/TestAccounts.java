package com.bouquet.testing;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.CustomerRegistration;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

/** テスト用の得意先とスタッフを作ります。パスワードは、実行のたびにランダムに作ります。 */
@TestComponent
public class TestAccounts {

  private static final String PASSWORD = UUID.randomUUID().toString();
  private static final String PASSWORD_HASH =
      new Argon2PasswordEncoder(16, 32, 1, 19_456, 2).encode(PASSWORD);

  private final JdbcTemplate jdbc;
  private final AccountsScreen accounts;

  public TestAccounts(JdbcTemplate jdbc, AccountsScreen accounts) {
    this.jdbc = jdbc;
    this.accounts = accounts;
  }

  /** 得意先を作ります。 */
  public Credentials customer(String name, String email) {
    jdbc.update(
        "insert into accounts.customer (name, email, phone, password_hash) values (?, ?, ?, ?)",
        name,
        email,
        "000-0000-0001",
        PASSWORD_HASH);
    return new Credentials(email, PASSWORD);
  }

  /** スタッフを作ります。 */
  public Credentials staff(String email, Role... roles) {
    Long staffId =
        jdbc.queryForObject(
            """
            insert into accounts.staff_member (name, email, password_hash)
            values ('例 花子', ?, ?) returning staff_id
            """,
            Long.class,
            email,
            PASSWORD_HASH);
    for (Role role : roles) {
      jdbc.update(
          "insert into accounts.staff_role (staff_id, role) values (?, ?)", staffId, role.name());
    }
    return new Credentials(email, PASSWORD);
  }

  /** 「例 太郎」を作り、ログインさせます。 */
  public SessionToken loggedInCustomer() {
    return loggedInCustomer("例 太郎", "taro@example.com");
  }

  /** 得意先を作り、ログインさせます。 */
  public SessionToken loggedInCustomer(String name, String email) {
    return tokenOf(accounts.loginCustomer(SessionToken.NONE, customer(name, email)));
  }

  /** 役割を持つスタッフを作り、ログインさせます。 */
  public SessionToken loggedInStaff(Role... roles) {
    String email = "staff-" + UUID.randomUUID() + "@example.com";
    return tokenOf(accounts.loginStaff(SessionToken.NONE, staff(email, roles)));
  }

  /** 会員登録の入力です。 */
  public CustomerRegistration registration(String name, String email) {
    return new CustomerRegistration(name, email, "000-0000-0001", PASSWORD);
  }

  private static SessionToken tokenOf(Result<LoginTicket> result) {
    if (result instanceof Result.Ok<LoginTicket> ok) {
      return ok.value().token();
    }
    throw new IllegalStateException("テスト用のログインに失敗しました");
  }
}
