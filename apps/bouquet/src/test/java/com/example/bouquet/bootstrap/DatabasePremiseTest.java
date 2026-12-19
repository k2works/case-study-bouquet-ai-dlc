package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariDataSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** 設計が頼っている H2 の動きを、試験だけの表で確かめる（NFR3.3、NFR3.4、PD2）。 */
@Tag("u1")
@DisplayName("H2 の前提")
class DatabasePremiseTest {

  @TempDir Path varDir;

  @Test
  @DisplayName("読み取り専用の SERIALIZABLE では、途中で保存された変更が混ざらない")
  void serializableReadKeepsOneSnapshot() {
    try (HikariDataSource dataSource = DatabaseFile.dataSource(varDir)) {
      JdbcClient client = JdbcClient.create(dataSource);
      client.sql("CREATE TABLE premise_stock (quantity INT)").update();
      client.sql("CREATE TABLE premise_order (quantity INT)").update();
      client.sql("INSERT INTO premise_stock VALUES (30)").update();

      TransactionTemplate snapshot = transaction(dataSource);
      // REPEATABLE READ では、あとから初めて読む表に、途中の変更が混ざる
      snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_SERIALIZABLE);
      snapshot.setReadOnly(true);
      int[] seen =
          snapshot.execute(status -> {
            int first = number(client, "SELECT quantity FROM premise_stock");
            saveFromAnotherConnection(client);
            int orders = number(client, "SELECT COUNT(*) FROM premise_order");
            int again = number(client, "SELECT quantity FROM premise_stock");
            return new int[] {first, orders, again};
          });

      assertThat(seen).containsExactly(30, 0, 30);
      assertThat(number(client, "SELECT quantity FROM premise_stock")).isEqualTo(99);
      assertThat(number(client, "SELECT COUNT(*) FROM premise_order")).isEqualTo(1);
    }
  }

  @Test
  @DisplayName("番号の行を待ったあと、先に保存された内容が見える")
  void waitingForCounterRowSeesCommittedOrder() throws Exception {
    try (HikariDataSource dataSource = DatabaseFile.dataSource(varDir);
        ExecutorService second = Executors.newSingleThreadExecutor()) {
      JdbcClient client = JdbcClient.create(dataSource);
      client.sql("CREATE TABLE premise_counter (last_number INT)").update();
      client.sql("CREATE TABLE premise_order (submission_key VARCHAR(10))").update();
      client.sql("INSERT INTO premise_counter VALUES (0)").update();
      TransactionTemplate transaction = transaction(dataSource);
      transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
      String lock = "SELECT last_number FROM premise_counter FOR UPDATE";
      CountDownLatch secondStarts = new CountDownLatch(1);

      CompletableFuture<int[]> waiting =
          transaction.execute(status -> {
            number(client, lock);
            CompletableFuture<int[]> result =
                CompletableFuture.supplyAsync(
                    () ->
                        transaction.execute(inner -> {
                          // 待つ前に一度読んでおき、待ったあとに新しい内容へ変わることを見る
                          int before = number(client, "SELECT COUNT(*) FROM premise_order");
                          secondStarts.countDown();
                          int last = number(client, lock);
                          int orders = number(client, "SELECT COUNT(*) FROM premise_order");
                          return new int[] {before, last, orders};
                        }),
                    second);
            await(secondStarts);
            assertThat(result)
                .as("先の注文が終わるまで待つ")
                .failsWithin(Duration.ofMillis(500))
                .withThrowableOfType(TimeoutException.class);
            client.sql("INSERT INTO premise_order VALUES ('same-key')").update();
            client.sql("UPDATE premise_counter SET last_number = 1").update();
            return result;
          });

      assertThat(waiting.get(10, TimeUnit.SECONDS)).containsExactly(0, 1, 1);
    }
  }

  @Test
  @DisplayName("保存が終わった直後にプログラムを強制で終わらせても、保存が残る")
  void committedRowsSurviveForcedKill() throws Exception {
    for (int round = 1; round <= 5; round++) {
      Path dir = varDir.resolve("round" + round);
      int committed = commitAndKill(dir);

      try (HikariDataSource dataSource = DatabaseFile.dataSource(dir)) {
        int saved =
            number(
                JdbcClient.create(dataSource),
                "SELECT COALESCE(MAX(number), 0) FROM premise_commit");
        assertThat(saved).as("%d 回目の保存の残り", round).isGreaterThanOrEqualTo(committed);
      }
    }
  }

  /**
   * H2 の版を上げたときに、保存が消える版を見つけるための試験。
   *
   * <p>H2 2.5.252 は、データを作ってから 45
   * 秒ほど過ぎると、強制終了のあとに開き直したとき、最後の保存を失うことがあった。上の試験は毎回新しいファイルを使い、短い時間で終わるので、見つけられない。
   */
  @Test
  @DisplayName("同じファイルで、保存の直後の強制終了と開き直しを 12 回繰り返しても、毎回、前の保存が残る（NFR3.3）")
  void committedRowsSurviveRepeatedForcedKills() throws Exception {
    List<Integer> found = new ArrayList<>();
    // 13 回目は、12 回目の保存を読むために開く
    for (int round = 1; round <= 13; round++) {
      found.add(reopenCommitAndKill(varDir));
    }

    assertThat(found)
        .as("開き直すたびに読めた、前の保存の番号")
        .containsExactlyElementsOf(IntStream.rangeClosed(0, 12).boxed().toList());
  }

  @Test
  @Tag("u2")
  @DisplayName("表をつないだ 1 回の読み取りでは、保存が続いていても、版の番号と行がずれない（RD12）")
  void oneReadKeepsVersionAndRowsTogether() throws Exception {
    try (HikariDataSource dataSource = DatabaseFile.dataSource(varDir);
        ExecutorService writer = Executors.newSingleThreadExecutor()) {
      JdbcClient client = JdbcClient.create(dataSource);
      client.sql("CREATE TABLE premise_plan (version INT)").update();
      client.sql("CREATE TABLE premise_row (quantity INT)").update();
      client.sql("INSERT INTO premise_plan VALUES (0)").update();
      client.sql("INSERT INTO premise_row VALUES (0), (0)").update();
      CountDownLatch reading = new CountDownLatch(1);

      CompletableFuture<Void> saves =
          CompletableFuture.runAsync(
              () -> {
                await(reading);
                for (int version = 1; version <= 1_000; version++) {
                  saveRowsWithVersion(dataSource, client, version);
                }
              },
              writer);
      int mixed = 0;
      int reads = 0;
      while (!saves.isDone()) {
        mixed +=
            number(
                client,
                """
                SELECT COUNT(*) FROM
                  (SELECT p.version, r.quantity FROM premise_plan p LEFT JOIN premise_row r ON TRUE)
                 WHERE quantity IS NULL OR quantity <> version
                """);
        reads++;
        reading.countDown();
      }
      saves.get(10, TimeUnit.SECONDS);

      assertThat(reads).as("保存の間に読んだ回数").isGreaterThan(100);
      assertThat(mixed).as("版の番号と合わなかった行").isZero();
    }
  }

  @Test
  @Tag("u2")
  @DisplayName("FOR UPDATE WAIT 1 は、ほかの人が押さえている行を、つなぎの決まりの 3 秒より短い、約 1 秒であきらめる（RD9）")
  void waitForLockedRowIsShort() {
    try (HikariDataSource dataSource = DatabaseFile.dataSource(varDir)) {
      JdbcClient client = JdbcClient.create(dataSource);
      client.sql("CREATE TABLE premise_plan (version INT)").update();
      client.sql("INSERT INTO premise_plan VALUES (1)").update();
      TransactionTemplate transaction = transaction(dataSource);
      String lock = "SELECT version FROM premise_plan FOR UPDATE WAIT 1";

      transaction.executeWithoutResult(_ -> {
        number(client, lock);
        long start = System.nanoTime();
        Throwable refusal =
            CompletableFuture.supplyAsync(() -> transaction.execute(_ -> number(client, lock)))
                .handle((_, failure) -> failure)
                .join();

        assertThat(Duration.ofNanos(System.nanoTime() - start))
            .isBetween(Duration.ofMillis(800), Duration.ofMillis(2_500));
        // 別の流れの誤り、Spring の誤り、H2 の誤りの順に包まれている
        assertThat(refusal)
            .cause()
            .cause()
            .isInstanceOfSatisfying(
                SQLException.class, cause -> assertThat(cause.getSQLState()).isEqualTo("HYT00"));
      });
    }
  }

  /** 版の番号を進め、行を消して、同じ番号の入った行に入れ直す。ひとまとまりで行う。 */
  private static void saveRowsWithVersion(
      HikariDataSource dataSource, JdbcClient client, int version) {
    transaction(dataSource)
        .executeWithoutResult(_ -> {
          client.sql("UPDATE premise_plan SET version = :v").param("v", version).update();
          client.sql("DELETE FROM premise_row").update();
          client.sql("INSERT INTO premise_row VALUES (:v), (:v)").param("v", version).update();
        });
  }

  /** 別のプログラムで前の保存を読み、次の 1 件の「終わった」を受け取った直後に強制で終わらせる。読めた番号を返す。 */
  private static int reopenCommitAndKill(Path dir) throws IOException, InterruptedException {
    Process process = start(PremiseReopener.class, dir);
    try (BufferedReader output = process.inputReader()) {
      String found = readLineOf(output, "found ");
      readLineOf(output, "committed");
      return Integer.parseInt(found.substring("found ".length()));
    } finally {
      process.destroyForcibly();
      process.waitFor();
    }
  }

  /** ほかの部品の記録の行を飛ばし、決めた言葉で始まる行を読む。 */
  private static String readLineOf(BufferedReader output, String start) throws IOException {
    String line = output.readLine();
    while (line != null && !line.startsWith(start)) {
      line = output.readLine();
    }
    assertThat(line).as("別のプログラムからの「%s」の知らせ", start).isNotNull();
    return line;
  }

  private static Process start(Class<?> program, Path dir) throws IOException {
    return new ProcessBuilder(
            Path.of(System.getProperty("java.home"), "bin", "java").toString(),
            "-cp",
            System.getProperty("java.class.path"),
            program.getName(),
            dir.toString())
        .redirectError(ProcessBuilder.Redirect.INHERIT)
        .start();
  }

  /** 別のプログラムで保存を続け、20 件目の「終わった」を受け取った直後に強制で終わらせる。 */
  private static int commitAndKill(Path dir) throws IOException, InterruptedException {
    Process process = start(PremiseCommitter.class, dir);
    int committed = 0;
    try (BufferedReader output = process.inputReader()) {
      String line = output.readLine();
      while (line != null && committed < 20) {
        if (line.startsWith("committed ")) {
          committed = Integer.parseInt(line.substring("committed ".length()));
        }
        if (committed == 20) {
          process.destroyForcibly();
        } else {
          line = output.readLine();
        }
      }
    } finally {
      process.destroyForcibly();
      process.waitFor();
    }
    assertThat(committed).as("別のプログラムが終わらせた保存の数").isEqualTo(20);
    return committed;
  }

  private static void saveFromAnotherConnection(JdbcClient client) {
    CompletableFuture.runAsync(
            () -> {
              client.sql("UPDATE premise_stock SET quantity = 99").update();
              client.sql("INSERT INTO premise_order VALUES (5)").update();
            })
        .orTimeout(5, TimeUnit.SECONDS)
        .join();
  }

  private static TransactionTemplate transaction(HikariDataSource dataSource) {
    return new TransactionTemplate(new JdbcTransactionManager(dataSource));
  }

  private static int number(JdbcClient client, String sql) {
    return client.sql(sql).query(Integer.class).single();
  }

  private static void await(CountDownLatch latch) {
    try {
      assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }
}
