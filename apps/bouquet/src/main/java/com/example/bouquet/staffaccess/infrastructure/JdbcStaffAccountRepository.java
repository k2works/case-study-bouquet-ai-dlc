package com.example.bouquet.staffaccess.infrastructure;

import com.example.bouquet.staffaccess.domain.StaffAccount;
import com.example.bouquet.staffaccess.domain.StaffAccountRepository;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** スタッフを H2 の表に保存する。 */
@Repository
public class JdbcStaffAccountRepository implements StaffAccountRepository {

  private final JdbcClient client;

  /** 保存先とのつなぎを受け取る。 */
  public JdbcStaffAccountRepository(JdbcClient client) {
    this.client = client;
  }

  @Override
  public Optional<StaffAccount> find(String loginName) {
    return client
        .sql(
            """
            SELECT login_name, display_name, password_hash, active
              FROM staff_account
             WHERE login_name = :loginName
            """)
        .param("loginName", loginName)
        .query((row, number) ->
            new StaffAccount(
                row.getString("login_name"),
                row.getString("display_name"),
                row.getString("password_hash"),
                row.getBoolean("active")))
        .optional();
  }

  @Override
  public void add(StaffAccount account) {
    client
        .sql(
            """
            INSERT INTO staff_account (login_name, display_name, password_hash, active)
            VALUES (:loginName, :displayName, :passwordHash, :active)
            """)
        .param("loginName", account.loginName())
        .param("displayName", account.displayName())
        .param("passwordHash", account.passwordHash())
        .param("active", account.active())
        .update();
  }

  @Override
  public int updatePassword(String loginName, String passwordHash) {
    return client
        .sql("UPDATE staff_account SET password_hash = :passwordHash WHERE login_name = :loginName")
        .param("passwordHash", passwordHash)
        .param("loginName", loginName)
        .update();
  }

  @Override
  public int deactivate(String loginName) {
    return client
        .sql("UPDATE staff_account SET active = FALSE WHERE login_name = :loginName")
        .param("loginName", loginName)
        .update();
  }
}
