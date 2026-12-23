package bouquet.shared.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u1")
@DisplayName("まとめての確定と取り消し（NFR7.1、BR1.7、BR3.14）")
class TransactionsTest {
  private static final Actor ACTOR = Actor.staff("sato", true);

  private static TestDatabase database;
  private static TestApp app;
  private static Transactions transactions;
  private static JdbcClient jdbc;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    app = TestApp.withoutWeb(database.app(), new TestClock("2026-04-01T00:00:00Z"));
    transactions = app.get(Transactions.class);
    jdbc = app.get(JdbcClient.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void clear() {
    database.asOwner().sql("DELETE FROM supplier").update();
  }

  @Test
  @DisplayName("できたら全部を確定し、断るか例外なら全部を元に戻す")
  void commitsOnlyWhenDone() {
    transactions.runInOneTransaction(ACTOR, () -> Result.done(insert("DONE")));
    transactions.runInOneTransaction(
        ACTOR,
        () -> {
          insert("REFUSED");
          return Result.refused("not-found");
        });
    assertThatThrownBy(() ->
            transactions.runInOneTransaction(
                ACTOR,
                () -> {
                  insert("FAILED");
                  throw new IllegalStateException("途中の失敗");
                }))
        .hasMessage("途中の失敗");

    assertThat(suppliers()).containsExactly("DONE");
  }

  @Test
  @DisplayName("呼ばれた部品は始まっているまとまりに加わり、後で失敗したら一緒に元に戻る")
  void joinsStartedTransaction() {
    transactions.runInOneTransaction(
        ACTOR,
        () -> {
          transactions.runInOneTransaction(ACTOR, () -> Result.done(insert("INNER")));
          return Result.refused("not-found");
        });

    assertThat(suppliers()).isEmpty();
  }

  @Test
  @DisplayName("呼ばれた部品が断ったのに、呼んだ側ができたとしても、確定しない")
  void neverCommitsAfterInnerRefusal() {
    assertThatThrownBy(() ->
            transactions.runInOneTransaction(
                ACTOR,
                () -> {
                  transactions.runInOneTransaction(
                      ACTOR,
                      () -> {
                        insert("INNER");
                        return Result.refused("not-found");
                      });
                  return Result.done("できた");
                }))
        .isInstanceOf(RuntimeException.class);

    assertThat(suppliers()).isEmpty();
  }

  @Test
  @DisplayName("断っても残す変更は、確定してから断りを返す")
  void keepsChangesBeforeRefusing() {
    var result =
        transactions.runKeepingChanges(
            ACTOR,
            () -> {
              insert("KEPT");
              return Result.refused("login-failed");
            });

    assertThat(result.refusal().reason()).isEqualTo("login-failed");
    assertThat(suppliers()).containsExactly("KEPT");
    assertThatThrownBy(() ->
            transactions.runInOneTransaction(
                ACTOR,
                () -> transactions.runKeepingChanges(ACTOR, () -> Result.done(insert("NESTED")))))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("いくつかの読み取りは、途中でほかの人が変えても、同じ時点の内容を見る")
  void readsAtOnePoint() {
    insert("BEFORE");

    var seen =
        transactions.readAtOnePoint(() -> {
          var first = suppliers();
          insertByOther("LATER");
          return java.util.List.of(first, suppliers());
        });

    assertThat(seen.get(1)).isEqualTo(seen.get(0)).containsExactly("BEFORE");
    assertThat(suppliers()).containsExactly("BEFORE", "LATER");
  }

  @Test
  @DisplayName("大きなまとまりの中からの読み取りは、そのまとまりに加わり、自分の変更が見える")
  void readsWithinStartedTransaction() {
    var seen =
        transactions.runInOneTransaction(
            ACTOR,
            () -> {
              insert("MINE");
              return Result.done(transactions.readAtOnePoint(TransactionsTest::suppliers));
            });

    assertThat(seen.value()).containsExactly("MINE");
  }

  @Test
  @DisplayName("時間の上限つきの読み取りは、取引の外でだけ使え、上限は終わった後に残らない")
  void limitsOnlyOutsideTransactions() {
    var before = jdbc.sql("SHOW statement_timeout").query(String.class).single();
    var inside =
        transactions.readWithin(
            java.time.Duration.ofMillis(1_500),
            () -> jdbc.sql("SHOW statement_timeout").query(String.class).single());
    var after = transactions.readWithin(java.time.Duration.ofSeconds(2), () -> "x");
    var later = jdbc.sql("SHOW statement_timeout").query(String.class).single();

    assertThat(inside).isEqualTo("1500ms");
    assertThat(after).isEqualTo("x");
    assertThat(later).isEqualTo(before).isNotEqualTo("1500ms");
    assertThatThrownBy(() ->
            transactions.readAtOnePoint(
                () -> transactions.readWithin(java.time.Duration.ofSeconds(1), () -> "x")))
        .isInstanceOf(IllegalStateException.class);
  }

  private static String insert(String id) {
    return insert(jdbc, id);
  }

  private static void insertByOther(String id) {
    insert(database.asOwner(), id);
  }

  private static String insert(JdbcClient client, String id) {
    client
        .sql(
            "INSERT INTO supplier (supplier_id, name, contact, updated_by, updated_at)"
                + " VALUES (:id, '花の市場', '03', 'sato', now())")
        .param("id", id)
        .update();
    return id;
  }

  private static java.util.List<String> suppliers() {
    return jdbc.sql("SELECT supplier_id FROM supplier ORDER BY supplier_id")
        .query(String.class)
        .list();
  }
}
