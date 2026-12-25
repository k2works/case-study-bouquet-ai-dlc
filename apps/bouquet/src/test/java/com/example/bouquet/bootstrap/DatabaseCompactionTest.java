package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u3")
@DisplayName("データのファイルを詰める")
class DatabaseCompactionTest {

  @TempDir Path varDir;

  @Test
  @DisplayName("写真 50 枚ほどを 2 回取り替えたファイルを詰めると小さくなり、そのあともつなぎを使える（SC10）")
  void shrinksFileAndKeepsPoolUsable() {
    try (HikariDataSource dataSource = DatabaseFile.dataSource(varDir)) {
      JdbcClient client = JdbcClient.create(dataSource);
      churn(client);
      long before = fileSize();

      new DatabaseCompaction(dataSource).compact();

      assertThat(fileSize()).isLessThan(before / 2);
      assertThat(client.sql("SELECT COUNT(*) FROM churn").query(Integer.class).single())
          .isEqualTo(50);
    }
  }

  @Test
  @DisplayName("アプリを止めるときは、Web の受け付けが止まり、処理中の保存が終わってから詰める（SC10、NFR2.11）")
  void compactsAfterWebStops() {
    List<String> events = new ArrayList<>();
    long[] before = new long[1];
    AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    context
        .getEnvironment()
        .getPropertySources()
        .addFirst(new MapPropertySource("test", Map.of("bouquet.var-dir", varDir.toString())));
    context.register(StorageConfiguration.class, CompactionConfiguration.class);
    context.registerBean(
        FakeWebServer.class, () -> new FakeWebServer(context, events, this::fileSize, before));
    context.refresh();
    churn(context.getBean(JdbcClient.class));
    before[0] = fileSize();

    context.close();

    assertThat(context.getBeanFactory().getBeanNamesForType(DatabaseCompaction.class)).hasSize(1);
    assertThat(events).containsExactly("処理中の保存が終わった", "Web の受け付けが止まった");
    assertThat(fileSize()).isLessThan(before[0] / 2);
    try (HikariDataSource reopened = DatabaseFile.dataSource(varDir)) {
      assertThat(
              JdbcClient.create(reopened)
                  .sql("SELECT COUNT(*) FROM churn WHERE id = 999")
                  .query(Integer.class)
                  .single())
          .isEqualTo(1);
    }
  }

  /** Web の受け付けの代わり。止めるときに、処理中の保存を 1 つ終わらせてから止まる。 */
  private record FakeWebServer(
      AnnotationConfigApplicationContext context,
      List<String> events,
      LongSupplier fileSize,
      long[] sizeBefore)
      implements SmartLifecycle {

    @Override
    public void start() {}

    @Override
    public void stop() {
      context.getBean(JdbcClient.class).sql("INSERT INTO churn VALUES (999, X'00')").update();
      // 詰めるのがまだなら、ファイルは小さくなっていない
      if (fileSize.getAsLong() >= sizeBefore[0]) {
        events.add("処理中の保存が終わった");
      }
      events.add("Web の受け付けが止まった");
    }

    @Override
    public boolean isRunning() {
      return true;
    }
  }

  /** 200 KB ほどの中身を 50 行入れ、取り替え、最後に小さな中身に取り替える。古い中身の場所が残る。 */
  private static void churn(JdbcClient client) {
    client.sql("CREATE TABLE IF NOT EXISTS churn (id INT PRIMARY KEY, bytes VARBINARY)").update();
    for (int round = 0; round < 2; round++) {
      client.sql("DELETE FROM churn").update();
      client
          .sql("INSERT INTO churn SELECT x, SECURE_RAND(200000) FROM SYSTEM_RANGE(1, 50)")
          .update();
    }
    client.sql("UPDATE churn SET bytes = X'00'").update();
  }

  private long fileSize() {
    try {
      return Files.size(Path.of(DatabaseFile.location(varDir) + ".mv.db"));
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}
