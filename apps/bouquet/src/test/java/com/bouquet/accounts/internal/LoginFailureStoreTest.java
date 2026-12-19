package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.OperatorKind;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestClock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** ログインの失敗を数える命令と、記録の掃除を確かめます（BR9.1、BR9.3、BR10.7、NFR4.7、NFR4.8）。 */
@Tag("u2")
class LoginFailureStoreTest extends DatabaseTest {

  private static final OffsetDateTime NOW = TestClock.DEFAULT_NOW;
  private static final String KEY = "a".repeat(64);

  @Autowired private LoginFailureStore failures;
  @Autowired private TransactionTemplate transaction;

  @Test
  void 失敗するたびに_1_回ずつ増え_5_回目で_15_分の停止が付く() {
    for (int expected = 1; expected <= 4; expected++) {
      assertThat(count(NOW)).hasValue(expected);
      assertThat(row()).containsEntry("locked_until", null);
    }

    assertThat(count(NOW)).hasValue(5);
    assertThat(lockedSeconds()).isEqualTo(15 * 60);
  }

  @Test
  void 停止中は_数えず_停止も延ばさない() {
    fail(5, NOW);
    Map<String, Object> before = row();

    assertThat(count(NOW.plusMinutes(15).minusSeconds(1))).isEmpty();

    assertThat(row()).isEqualTo(before);
  }

  @Test
  void ちょうど_15_分後の失敗は_1_回目になる() {
    fail(5, NOW);

    assertThat(count(NOW.plusMinutes(15))).hasValue(1);
    assertThat(row()).containsEntry("locked_until", null);
  }

  @ParameterizedTest
  @CsvSource({"86399, 4", "86400, 1"})
  void 最後の失敗から_24_時間たつと_1_回目に戻る(long secondsLater, int expected) {
    fail(3, NOW);

    assertThat(count(NOW.plusSeconds(secondsLater))).hasValue(expected);
  }

  @Test
  void 得意先とスタッフと_ほかのアドレスは_別に数える() {
    fail(4, NOW);

    assertThat(failures.count(OperatorKind.STAFF, KEY, NOW)).hasValue(1);
    assertThat(failures.count(OperatorKind.CUSTOMER, "b".repeat(64), NOW)).hasValue(1);
    assertThat(count(NOW)).hasValue(5);
  }

  @Test
  void 記録がないときに同時に_10_件届いても_数え落とさない() throws InterruptedException {
    List<OptionalInt> counts = Concurrently.run(10, () -> count(NOW));

    assertThat(counts.stream().filter(OptionalInt::isPresent).map(OptionalInt::getAsInt))
        .containsExactlyInAnyOrder(1, 2, 3, 4, 5);
    assertThat(row()).containsEntry("failed_count", 5);
  }

  @Test
  void 記録を_1_件だけ消すと_次は_1_回目になる() {
    fail(5, NOW);
    failures.count(OperatorKind.STAFF, KEY, NOW);

    failures.remove(OperatorKind.CUSTOMER, KEY);

    assertThat(countOf("accounts.login_failure")).isEqualTo(1);
    assertThat(count(NOW)).hasValue(1);
  }

  @Test
  void 掃除は_24_時間たったものを_古い順に_100_件まで消す() {
    insertFailures(250, NOW.minusHours(24));
    insertFailure("f".repeat(64), NOW.minusHours(24).plusSeconds(1));

    assertThat(failures.removeOld(NOW)).isEqualTo(100);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from accounts.login_failure where last_failed_at < ?",
                Integer.class,
                NOW.minusHours(24).minusSeconds(150)))
        .isZero();
    assertThat(failures.removeOld(NOW)).isEqualTo(100);
    assertThat(failures.removeOld(NOW)).isEqualTo(50);
    assertThat(failures.removeOld(NOW)).isZero();
    assertThat(countOf("accounts.login_failure")).isEqualTo(1);
  }

  @Test
  void 掃除は_ほかの処理が使っている行を飛ばし_待たない() {
    insertFailures(3, NOW.minusHours(24));

    int removed =
        transaction.execute(status -> {
          jdbc.queryForList(
              "select 1 from accounts.login_failure order by last_failed_at limit 1 for update");
          return CompletableFuture.supplyAsync(() -> failures.removeOld(NOW)).join();
        });

    assertThat(removed).isEqualTo(2);
  }

  private OptionalInt count(OffsetDateTime now) {
    return failures.count(OperatorKind.CUSTOMER, KEY, now);
  }

  private void fail(int times, OffsetDateTime now) {
    for (int i = 0; i < times; i++) {
      count(now);
    }
  }

  private Map<String, Object> row() {
    return jdbc.queryForMap(
        "select * from accounts.login_failure where account_kind = 'CUSTOMER' and email_key = ?",
        KEY);
  }

  private long lockedSeconds() {
    return jdbc.queryForObject(
        "select extract(epoch from locked_until - last_failed_at) from accounts.login_failure",
        Long.class);
  }

  /** 1 件ごとに 1 秒ずつ古い記録を入れます。 */
  private void insertFailures(int size, OffsetDateTime newest) {
    for (int i = 0; i < size; i++) {
      insertFailure("%064x".formatted(i), newest.minus(Duration.ofSeconds(i)));
    }
  }

  private void insertFailure(String emailKey, OffsetDateTime lastFailedAt) {
    jdbc.update(
        """
        insert into accounts.login_failure (account_kind, email_key, failed_count, last_failed_at)
        values ('CUSTOMER', ?, 1, ?)
        """,
        emailKey,
        lastFailedAt);
  }
}
