package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.Role;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestClock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** ログインの状態の見分け、期限の更新、掃除を確かめます（BR10.1、BR10.2、BR10.7、BR12.5、NFR1.8、NFR6.9）。 */
@Tag("u2")
class LoginStateStoreTest extends DatabaseTest {

  private static final OffsetDateTime NOW = TestClock.DEFAULT_NOW;
  private static final String ID = "a".repeat(64);

  @Autowired private LoginSessionStore sessions;
  @Autowired private TransactionTemplate transaction;

  @Test
  void ない番号と_持ち主のないログインは_何も返らない() {
    sessions.add(new LoginSession(ID, OperatorKind.CUSTOMER, 999, NOW));

    assertThat(sessions.find("b".repeat(64))).isEmpty();
    assertThat(sessions.find(ID)).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({"7199, false", "7200, true"})
  void ちょうど_2_時間たったときから_切れたと見分けられる(long secondsLater, boolean expired) {
    loginAsCustomer(NOW);

    LoginState state = sessions.find(ID).orElseThrow();

    assertThat(state.operator().name()).isEqualTo("例 太郎");
    assertThat(state.active()).isTrue();
    assertThat(state.isExpired(NOW.plusSeconds(secondsLater))).isEqualTo(expired);
  }

  @Test
  void 有効なスタッフと_停止されたスタッフを_1_回の問い合わせで見分けられる() {
    loginAsStaff();

    int queries =
        queryCounter.countDuring(() -> {
          LoginState state = sessions.find(ID).orElseThrow();
          assertThat(state.active()).isTrue();
          assertThat(state.operator().roles()).containsExactly(Role.FLORIST);
        });
    jdbc.update("update accounts.staff_member set active = false");

    assertThat(queries).isEqualTo(1);
    assertThat(sessions.find(ID)).map(LoginState::active).contains(false);
  }

  @ParameterizedTest
  @CsvSource({"-60, 0", "0.999, 0", "1, 1", "7199, 7199", "7200, 0", "9000, 0"})
  void 最後の操作の日時は_前へ戻らず_1_秒未満では書かず_切れたら延びない(double secondsLater, long expectedSeconds) {
    loginAsCustomer(NOW);

    sessions.recordActivity(ID, NOW.plusNanos((long) (secondsLater * 1_000_000_000)));

    assertThat(lastActivity().toInstant()).isEqualTo(NOW.plusSeconds(expectedSeconds).toInstant());
  }

  @Test
  void 行が使われていれば_待たずに更新を飛ばす() {
    loginAsCustomer(NOW);

    transaction.executeWithoutResult(status -> {
      jdbc.queryForList("select 1 from accounts.login_session for update");
      CompletableFuture.runAsync(() -> sessions.recordActivity(ID, NOW.plusMinutes(1))).join();
    });

    assertThat(lastActivity().toInstant()).isEqualTo(NOW.toInstant());
  }

  @Test
  void 掃除は_期限から_24_時間たったものを_古い順に_100_件まで消す() {
    for (int i = 0; i < 250; i++) {
      sessions.add(
          new LoginSession(
              "%064x".formatted(i), OperatorKind.CUSTOMER, 1, NOW.minusHours(26).minusSeconds(i)));
    }
    sessions.add(
        new LoginSession(
            "f".repeat(64), OperatorKind.CUSTOMER, 1, NOW.minusHours(26).plusSeconds(1)));

    assertThat(sessions.removeOld(NOW)).isEqualTo(100);
    assertThat(oldestKept()).isEqualTo(NOW.minusHours(26).minusSeconds(149).toInstant());
    assertThat(sessions.removeOld(NOW)).isEqualTo(100);
    assertThat(sessions.removeOld(NOW)).isEqualTo(50);
    assertThat(countOf("accounts.login_session")).isEqualTo(1);
  }

  @Test
  void 掃除は_使われている行を飛ばす() {
    loginAsCustomer(NOW.minusDays(3));

    int removed =
        transaction.execute(status -> {
          jdbc.queryForList("select 1 from accounts.login_session for update");
          return CompletableFuture.supplyAsync(() -> sessions.removeOld(NOW)).join();
        });

    assertThat(removed).isZero();
    assertThat(sessions.removeOld(NOW)).isEqualTo(1);
  }

  private void loginAsCustomer(OffsetDateTime at) {
    jdbc.update(
        """
        insert into accounts.customer (name, email, phone, password_hash)
        values ('例 太郎', 'taro@example.com', '000-0000-0001', 'x')
        """);
    sessions.add(new LoginSession(ID, OperatorKind.CUSTOMER, 1, at));
  }

  private void loginAsStaff() {
    jdbc.update(
        """
        insert into accounts.staff_member (name, email, password_hash)
        values ('例 花子', 'staff@example.com', 'x')
        """);
    jdbc.update("insert into accounts.staff_role (staff_id, role) values (1, 'FLORIST')");
    sessions.add(new LoginSession(ID, OperatorKind.STAFF, 1, NOW));
  }

  private OffsetDateTime lastActivity() {
    return jdbc.queryForObject(
        "select last_activity_at from accounts.login_session", OffsetDateTime.class);
  }

  private Instant oldestKept() {
    return jdbc.queryForObject(
            "select min(last_activity_at) from accounts.login_session", OffsetDateTime.class)
        .toInstant();
  }
}
