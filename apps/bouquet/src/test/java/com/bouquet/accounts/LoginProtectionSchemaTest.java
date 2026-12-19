package com.bouquet.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.testing.DatabaseTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

/** ログインの失敗の記録の表が、決まりに反する行を入れないことを確かめます（BR9.1〜BR9.3、NFR1.10）。 */
@Tag("u2")
class LoginProtectionSchemaTest extends DatabaseTest {

  private static final String KEY = "a".repeat(64);
  private static final String LOCKED_UNTIL = "2026-12-21T10:15:00+09:00";

  @Test
  void 失敗の記録は_種類とアドレスの値の組で_1_つだけである() {
    insertFailure("CUSTOMER", KEY, 1, null);
    insertFailure("STAFF", KEY, 5, LOCKED_UNTIL);

    assertThatThrownBy(() -> insertFailure("CUSTOMER", KEY, 2, null))
        .isInstanceOf(DuplicateKeyException.class);
  }

  @ParameterizedTest
  @CsvSource({"ROBOT, 64, 1", "CUSTOMER, 63, 1", "CUSTOMER, 64, 0", "CUSTOMER, 64, 6"})
  void 知らない種類と_長さの違う値と_1_から_5_までにない回数は入らない(String kind, int keyLength, int count) {
    assertThatThrownBy(() -> insertFailure(kind, "a".repeat(keyLength), count, null))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 元のメールアドレスの文字は入らない() {
    String longEmail = "a".repeat(52) + "@example.com";

    assertThat(longEmail).hasSize(64);
    assertThatThrownBy(() -> insertFailure("CUSTOMER", longEmail, 1, null))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 停止の期限は_回数が_5_のときだけあり_5_のときは必ずある() {
    assertThatCode(() -> insertFailure("CUSTOMER", KEY, 5, LOCKED_UNTIL))
        .doesNotThrowAnyException();

    assertThatThrownBy(() -> insertFailure("STAFF", KEY, 4, LOCKED_UNTIL))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> insertFailure("STAFF", KEY, 5, null))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 日時で探すための索引がある() {
    assertThat(
            jdbc.queryForList(
                """
                select tablename || ' ' || substring(indexdef from '\\(.*\\)') from pg_indexes
                where schemaname = 'accounts'
                """,
                String.class))
        .contains(
            "login_failure (account_kind, email_key)",
            "login_failure (last_failed_at)",
            "login_session (last_activity_at)");
  }

  private void insertFailure(String kind, String emailKey, int count, String lockedUntil) {
    jdbc.update(
        """
        insert into accounts.login_failure
          (account_kind, email_key, failed_count, last_failed_at, locked_until)
        values (?, ?, ?, '2026-12-21T10:00:00+09:00', ?::timestamptz)
        """,
        kind,
        emailKey,
        count,
        lockedUntil);
  }
}
