package com.bouquet.accounts.internal;

import com.bouquet.shared.OperatorKind;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * アカウントの行を、読むときと書くときにかけるロックです（NFR4.16、NFR5.40）。
 *
 * <p>ログインの状態を作る側は共有ロックで読み、停止、再設定、消去は更新用のロックで読みます。先に更新した操作が保存されるまで、ログインは待ちます。
 */
@Repository
class AccountLocks {

  private final JdbcClient jdbc;

  AccountLocks(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * ログインの状態を作る前に、アカウントの今の状態を共有ロックで読みます。
   *
   * @return アカウントがなければ空
   */
  Optional<Locked> readShared(OperatorKind kind, long accountId) {
    String sql =
        switch (kind) {
          case CUSTOMER ->
              "select password_hash, true as active from accounts.customer"
                  + " where customer_id = ? for share";
          case STAFF ->
              "select password_hash, active from accounts.staff_member"
                  + " where staff_id = ? for share";
        };
    return jdbc.sql(sql)
        .param(accountId)
        .query((row, i) -> new Locked(row.getString("password_hash"), row.getBoolean("active")))
        .optional();
  }

  /**
   * ロックして読んだ、アカウントの状態です。
   *
   * @param active 停止されたスタッフなら false。得意先はいつも true
   */
  record Locked(String passwordHash, boolean active) {}
}
