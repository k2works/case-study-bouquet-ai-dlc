package com.bouquet.accounts.internal;

import com.bouquet.shared.OperatorKind;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 手順書の道具が使う、アカウントの行の読み書きです（BR31〜BR33）。
 *
 * <p>行をロックするときは、スタッフ、会員の順で、番号の小さい順にそろえます。同時の操作が、互いを待って止まらないためです（NFR5.40）。
 */
@Repository
class AccountEdits {

  private final JdbcClient jdbc;

  AccountEdits(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** 有効なスタッフの行を、番号の小さい順に、更新用にロックして、番号を返します。 */
  List<Long> lockActiveStaff() {
    return jdbc.sql(
            "select staff_id from accounts.staff_member where active order by staff_id for update")
        .query(Long.class)
        .list();
  }

  Optional<Long> findStaffIdByEmail(String email) {
    return jdbc.sql("select staff_id from accounts.staff_member where email = ?")
        .param(email)
        .query(Long.class)
        .optional();
  }

  void deactivateStaff(long staffId) {
    jdbc.sql("update accounts.staff_member set active = false where staff_id = ?")
        .param(staffId)
        .update();
  }

  /** メールアドレスで探したアカウントの行を、更新用にロックします。 */
  Optional<Long> lockByEmail(OperatorKind kind, String email) {
    String sql =
        switch (kind) {
          case CUSTOMER -> "select customer_id from accounts.customer where email = ? for update";
          case STAFF -> "select staff_id from accounts.staff_member where email = ? for update";
        };
    return jdbc.sql(sql).param(email).query(Long.class).optional();
  }

  void replacePasswordHash(OperatorKind kind, long accountId, String passwordHash) {
    String sql =
        switch (kind) {
          case CUSTOMER -> "update accounts.customer set password_hash = ? where customer_id = ?";
          case STAFF -> "update accounts.staff_member set password_hash = ? where staff_id = ?";
        };
    jdbc.sql(sql).param(passwordHash).param(accountId).update();
  }

  /** 得意先の登録済みの値を読みます（本人の照合）。 */
  Optional<CustomerRow> customerByEmail(String email) {
    return jdbc.sql(
            "select customer_id, name, email, phone, password_hash from accounts.customer"
                + " where email = ?")
        .param(email)
        .query((row, i) ->
            new CustomerRow(
                row.getLong("customer_id"),
                row.getString("name"),
                row.getString("email"),
                row.getString("phone"),
                row.getString("password_hash")))
        .optional();
  }

  Optional<CustomerRow> customerById(long customerId) {
    return jdbc.sql(
            "select customer_id, name, email, phone, password_hash from accounts.customer"
                + " where customer_id = ?")
        .param(customerId)
        .query((row, i) ->
            new CustomerRow(
                row.getLong("customer_id"),
                row.getString("name"),
                row.getString("email"),
                row.getString("phone"),
                row.getString("password_hash")))
        .optional();
  }

  void eraseCustomer(long customerId) {
    jdbc.sql(
            """
            update accounts.customer
            set name = :text, email = :email, phone = :text, password_hash = :hash
            where customer_id = :id
            """)
        .param("text", ErasedValues.TEXT)
        .param("email", ErasedValues.emailOf(customerId))
        .param("hash", ErasedValues.PASSWORD_HASH)
        .param("id", customerId)
        .update();
  }

  boolean hasSession(OperatorKind kind, long accountId) {
    return jdbc.sql(
            "select exists (select 1 from accounts.login_session"
                + " where account_kind = ? and account_id = ?)")
        .param(kind.name())
        .param(accountId)
        .query(Boolean.class)
        .single();
  }

  /** 会員の行です。値は、画面にも出力にも出さず、比べるためだけに読みます。 */
  record CustomerRow(
      long customerId, String name, String email, String phone, String passwordHash) {

    @Override
    public String toString() {
      return "CustomerRow[***]";
    }
  }
}
