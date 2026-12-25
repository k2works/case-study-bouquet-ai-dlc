package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u3")
@DisplayName("表の形の番号 5 から 6 への移し替え")
class DatabaseMigrationTest {

  private static final String AT = "2026-12-19T09:00:00+09:00";

  @TempDir Path varDir;

  @Test
  @DisplayName("形の番号 5 のファイルは、花材、花束、在庫、入荷予定、受注を残したまま 6 になり、控えが残らない（RD29）")
  void migratesShapeFive() {
    OldShapes.createShapeFive(varDir);
    withClient(DatabaseMigrationTest::insertRowsOfShapeFive);

    migration().run();

    withClient(client -> {
      assertThat(version(client)).isEqualTo(6);
      assertThat(names(client, "material")).containsExactly("バラ（赤）", "カスミソウ");
      assertThat(names(client, "bouquet")).containsExactly("春のバラの花束");
      assertThat(count(client, "recipe_line")).isEqualTo(2);
      assertThat(count(client, "lot")).isEqualTo(1);
      assertThat(count(client, "planned_arrival")).isEqualTo(1);
      assertThat(count(client, "required_material")).isEqualTo(1);
      assertThat(client.sql("SELECT order_number FROM orders").query(String.class).single())
          .isEqualTo("A-0001");
      assertThat(
              client
                  .sql("SELECT COUNT(*) FROM material WHERE changed_at IS NULL")
                  .query(Integer.class)
                  .single())
          .isEqualTo(2);
      assertThat(columns(client)).isEqualTo(columnsOfNewFile());
    });
    assertThat(leftovers()).isEmpty();
  }

  @Test
  @DisplayName("前後の空白を除いて同じ名前の花材があれば、重なった名前を示して止まり、ファイルのバイトを変えない（RD29）")
  void stopsOnDuplicateNames() throws IOException {
    OldShapes.createShapeFive(varDir);
    withClient(client -> {
      insertMaterial(client, "m1", "バラ（赤）");
      insertMaterial(client, "m2", " バラ（赤）　");
      insertMaterial(client, "m3", "カスミソウ");
    });
    byte[] before = fileBytes();

    assertThatThrownBy(() -> migration().run())
        .isInstanceOf(StartupProblem.class)
        .hasMessageContaining("同じ名前の花材があるため、データを新しい形に移せません。花材の名前「バラ（赤）」が重なっています")
        .hasMessageContaining("npx gulp bouquet:reset")
        .hasMessageNotContaining("カスミソウ");

    assertThat(fileBytes()).isEqualTo(before);
    assertThat(leftovers()).isEmpty();
  }

  @Test
  @DisplayName("形の番号 4 のファイルでは、作り直すように示して止まり、ファイルのバイトを変えない（RD29）")
  void stopsOnShapeFour() throws IOException {
    OldShapes.createShapeFour(varDir);
    byte[] before = fileBytes();

    assertThatThrownBy(() -> migration().run())
        .isInstanceOf(StartupProblem.class)
        .hasMessageContaining("作り直して")
        .hasMessageContaining("npx gulp bouquet:reset");

    assertThat(fileBytes()).isEqualTo(before);
    assertThat(leftovers()).isEmpty();
  }

  @ParameterizedTest
  @MethodSource("steps")
  @DisplayName("列を足す段のどこで失敗しても、ファイルのバイトは元と同じになり、控えが残らない（RD29）")
  void restoresOnFailure(int failingStep) throws IOException {
    OldShapes.createShapeFive(varDir);
    withClient(DatabaseMigrationTest::insertRowsOfShapeFive);
    byte[] before = fileBytes();
    IntConsumer failAt =
        step -> {
          if (step == failingStep) {
            throw new IllegalStateException("試験で起こした失敗");
          }
        };

    assertThatThrownBy(() -> new DatabaseMigration(DatabaseFile.location(varDir), failAt).run())
        .isInstanceOf(StartupProblem.class)
        .hasMessageContaining("元のデータに戻しました");

    assertThat(fileBytes()).isEqualTo(before);
    assertThat(leftovers()).isEmpty();
  }

  static IntStream steps() {
    return IntStream.range(0, DatabaseMigration.STEPS);
  }

  @Test
  @DisplayName("控えが残っていても、ファイルの形の番号が 6 なら、控えを消すだけで、データを戻さない（RD29）")
  void removesBackupAfterFinishedMigration() throws IOException {
    OldShapes.createShapeFive(varDir);
    withClient(DatabaseMigrationTest::insertRowsOfShapeFive);
    Path original = varDir.resolve("original.mv.db");
    Files.copy(dataFile(), original);
    migration().run();
    withClient(client -> insertMaterial(client, "m9", "移し替えのあとの花材"));
    Files.copy(original, backup());

    migration().run();

    withClient(client -> {
      assertThat(version(client)).isEqualTo(6);
      assertThat(names(client, "material")).contains("移し替えのあとの花材");
    });
    assertThat(leftovers()).isEmpty();
  }

  @Test
  @DisplayName("控えが残っていて、ファイルの形の番号が 6 でなければ、控えで元に戻してから移し替える（RD29）")
  void restoresFromBackupBeforeMigrating() throws IOException {
    OldShapes.createShapeFive(varDir);
    withClient(DatabaseMigrationTest::insertRowsOfShapeFive);
    Files.copy(dataFile(), backup());
    withClient(client -> client.sql("DELETE FROM required_material").update());

    migration().run();

    withClient(client -> {
      assertThat(version(client)).isEqualTo(6);
      assertThat(count(client, "required_material")).isEqualTo(1);
    });
    assertThat(leftovers()).isEmpty();
  }

  @Test
  @DisplayName("書きかけの控えだけが残っていれば、書きかけを消してから移し替える（RD29）")
  void removesPartialBackup() throws IOException {
    OldShapes.createShapeFive(varDir);
    withClient(DatabaseMigrationTest::insertRowsOfShapeFive);
    Files.write(partialBackup(), new byte[] {1, 2, 3});

    migration().run();

    withClient(client -> assertThat(version(client)).isEqualTo(6));
    assertThat(leftovers()).isEmpty();
  }

  @Test
  @DisplayName("ほかの処理がファイルを開いていれば、止めてからと示して、何も変えない（RD29）")
  void refusesOpenFile() {
    OldShapes.createShapeFive(varDir);

    try (HikariDataSource dataSource = DatabaseFile.dataSource(varDir)) {
      JdbcClient.create(dataSource).sql("SELECT 1").query(Integer.class).single();

      assertThatThrownBy(() -> migration().run())
          .isInstanceOf(StartupProblem.class)
          .hasMessageContaining("アプリを止めてから動かしてください");
    }
    assertThat(leftovers()).isEmpty();
  }

  @Test
  @DisplayName("ファイルがないか、形の番号が 6 なら、何もしない")
  void leavesNewFilesAlone() {
    assertThatCode(() -> migration().run()).doesNotThrowAnyException();
    assertThat(Files.exists(dataFile())).isFalse();

    withClient(client -> new DatabaseSchema(client).prepare());
    migration().run();

    withClient(client -> assertThat(version(client)).isEqualTo(6));
  }

  private DatabaseMigration migration() {
    return new DatabaseMigration(DatabaseFile.location(varDir), _ -> {});
  }

  private void withClient(Consumer<JdbcClient> work) {
    try (HikariDataSource dataSource = DatabaseFile.dataSource(varDir)) {
      work.accept(JdbcClient.create(dataSource));
    }
  }

  private List<String> columnsOfNewFile() {
    Path other = varDir.resolve("new");
    try (HikariDataSource dataSource = DatabaseFile.dataSource(other)) {
      JdbcClient client = JdbcClient.create(dataSource);
      new DatabaseSchema(client).prepare();
      return columns(client);
    }
  }

  private Path dataFile() {
    return Path.of(DatabaseFile.location(varDir) + ".mv.db");
  }

  private Path backup() {
    return Path.of(dataFile() + ".migrating");
  }

  private Path partialBackup() {
    return Path.of(backup() + ".part");
  }

  private byte[] fileBytes() throws IOException {
    return Files.readAllBytes(dataFile());
  }

  private List<Path> leftovers() {
    return List.of(backup(), partialBackup()).stream().filter(Files::exists).toList();
  }

  private static int version(JdbcClient client) {
    return client.sql("SELECT version FROM schema_version").query(Integer.class).single();
  }

  private static int count(JdbcClient client, String table) {
    return client.sql("SELECT COUNT(*) FROM " + table).query(Integer.class).single();
  }

  private static List<String> names(JdbcClient client, String table) {
    return client
        .sql("SELECT name FROM " + table + " ORDER BY registered_order")
        .query(String.class)
        .list();
  }

  private static List<String> columns(JdbcClient client) {
    return client
        .sql(
            """
            SELECT LOWER(table_name || '.' || column_name || ':' || data_type || ':' || is_nullable)
              FROM information_schema.columns
             WHERE table_schema = 'PUBLIC'
             ORDER BY table_name, ordinal_position
            """)
        .query(String.class)
        .list();
  }

  private static void insertMaterial(JdbcClient client, String materialId, String name) {
    client
        .sql(
            """
            INSERT INTO material (material_id, name, shelf_life_days, version)
            VALUES (:id, :name, 5, 1)
            """)
        .param("id", materialId)
        .param("name", name)
        .update();
  }

  /** 形の番号 5 の表に、その形の列だけで、架空の行を入れる。 */
  private static void insertRowsOfShapeFive(JdbcClient client) {
    insertMaterial(client, "rose", "バラ（赤）");
    insertMaterial(client, "gypsophila", "カスミソウ");
    List.of(
            """
            INSERT INTO bouquet (bouquet_id, name, price, listed, version)
            VALUES ('spring', '春のバラの花束', 5500, TRUE, 1)
            """,
            "INSERT INTO recipe_line VALUES ('spring', 0, 'rose', 5)",
            "INSERT INTO recipe_line VALUES ('spring', 1, 'gypsophila', 3)",
            "INSERT INTO stock VALUES ('rose', TIMESTAMP WITH TIME ZONE '"
                + AT
                + "', "
                + "TIMESTAMP WITH TIME ZONE '"
                + AT
                + "', 1)",
            "INSERT INTO lot VALUES ('rose', DATE '2026-12-18', 30)",
            "INSERT INTO arrival_plan VALUES ('rose', TIMESTAMP WITH TIME ZONE '" + AT + "', 1)",
            """
            INSERT INTO planned_arrival (arrival_id, material_id, expected_on, quantity)
            VALUES ('a1', 'rose', DATE '2026-12-21', 20)
            """,
            """
            INSERT INTO orders (
              order_number, submission_key, channel, ordered_at, delivery_date, shipping_date,
              recipient_name, recipient_address, recipient_phone, message,
              customer_name, customer_phone, customer_email, bouquet_id, bouquet_name, price,
              status)
            VALUES (
              'A-0001', 'key', 'web', TIMESTAMP WITH TIME ZONE '2026-12-19T09:00:00+09:00',
              DATE '2026-12-22', DATE '2026-12-21', '見本 一郎', '架空県見本市 1-2-3',
              '000-0000-0000', NULL, '見本 花子', '000-0000-0001', NULL, 'spring',
              '春のバラの花束', 5500, 'accepted')
            """,
            "INSERT INTO required_material VALUES ('A-0001', 'rose', 5)",
            "UPDATE order_number_counter SET last_number = 1")
        .forEach(statement -> client.sql(statement).update());
  }
}
