package com.bouquet.accounts;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.testing.DatabaseTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

/** アカウントの表が、決まりに反する行を入れないことを確かめます（BR2.2、NFR1.5）。 */
@Tag("u1")
class AccountsSchemaTest extends DatabaseTest {

  @Test
  void 得意先どうしで同じメールアドレスは入らない() {
    insertCustomer("例 一郎", "taro@example.com", "000-0000-0001");

    assertThatThrownBy(() -> insertCustomer("例 二郎", "taro@example.com", "000-0000-0002"))
        .isInstanceOf(DuplicateKeyException.class);
  }

  @Test
  void スタッフどうしで同じメールアドレスは入らないが_得意先と同じものは入る() {
    insertCustomer("例 一郎", "same@example.com", "000-0000-0001");
    insertStaff("例 花子", "same@example.com");

    assertThatThrownBy(() -> insertStaff("例 次郎", "same@example.com"))
        .isInstanceOf(DuplicateKeyException.class);
  }

  @Test
  void 氏名_100_文字とメールアドレス_254_文字と電話番号_20_文字までは入る() {
    String email = "a".repeat(242) + "@example.com";

    assertThatCode(() -> insertCustomer("花".repeat(100), email, "0".repeat(20)))
        .doesNotThrowAnyException();
  }

  @ParameterizedTest
  @CsvSource(
      ignoreLeadingAndTrailingWhitespace = false,
      value = {"name,101", "email,255", "phone,21", "name,0", "email,0", "phone,0"})
  void 上限を超えた文章と_空の文章は入らない(String column, int length) {
    insertCustomer("例 一郎", "taro@example.com", "000-0000-0001");

    assertThatThrownBy(() ->
            jdbc.update(
                "update accounts.customer set %s = ?".formatted(column), "a".repeat(length)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 大文字を含むメールアドレスは入らない() {
    assertThatThrownBy(() -> insertCustomer("例 一郎", "Taro@example.com", "000-0000-0001"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void スタッフの役割は_3_つの値だけで_同じ役割は重ならない() {
    insertStaff("例 花子", "staff@example.com");
    for (String role : new String[] {"FLORIST", "PURCHASER", "ORDER_CLERK"}) {
      insertRole(role);
    }

    assertThatThrownBy(() -> insertRole("FLORIST")).isInstanceOf(DuplicateKeyException.class);
    assertThatThrownBy(() -> insertRole("MANAGER"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void ログインの状態は_種類と最後の操作の日時が要り_番号は重ならない() {
    insertSession("a".repeat(64), "CUSTOMER");

    assertThatThrownBy(() -> insertSession("a".repeat(64), "STAFF"))
        .isInstanceOf(DuplicateKeyException.class);
    assertThatThrownBy(() -> insertSession("b".repeat(64), "ROBOT"))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> insertSession("元の番号", "STAFF"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private void insertCustomer(String name, String email, String phone) {
    jdbc.update(
        "insert into accounts.customer (name, email, phone, password_hash) values (?, ?, ?, 'x')",
        name,
        email,
        phone);
  }

  private void insertStaff(String name, String email) {
    jdbc.update(
        "insert into accounts.staff_member (name, email, password_hash) values (?, ?, 'x')",
        name,
        email);
  }

  private void insertRole(String role) {
    jdbc.update("insert into accounts.staff_role (staff_id, role) values (1, ?)", role);
  }

  private void insertSession(String sessionId, String kind) {
    jdbc.update(
        """
        insert into accounts.login_session (session_id, account_kind, account_id, last_activity_at)
        values (?, ?, 1, '2026-12-21T10:00:00+09:00')
        """,
        sessionId,
        kind);
  }
}
