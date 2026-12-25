package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u1")
@DisplayName("表の形")
class DatabaseSchemaTest {

  @TempDir Path varDir;

  private HikariDataSource dataSource;
  private JdbcClient client;
  private DatabaseSchema schema;

  @BeforeEach
  void open() {
    dataSource = DatabaseFile.dataSource(varDir);
    client = JdbcClient.create(dataSource);
    schema = new DatabaseSchema(client);
  }

  @AfterEach
  void close() {
    dataSource.close();
  }

  @Test
  @DisplayName("小数を入れられる列を作らない。金額は整数で持つ（NFR14.3）")
  void keepsMoneyAsIntegers() {
    schema.prepare();

    assertThat(columnsOfType("INTEGER")).contains("bouquet.price", "orders.price");
    assertThat(columnsOfType("DECIMAL", "NUMERIC", "REAL", "DOUBLE PRECISION", "DECFLOAT"))
        .isEmpty();
  }

  @Test
  @Tag("u2")
  @DisplayName("入荷予定の行は、花材ですぐに探せる（PD6）")
  void createsArrivalIndex() {
    schema.prepare();

    assertThat(firstIndexedColumns()).contains("planned_arrival.material_id");
  }

  @Test
  @Tag("u2")
  @DisplayName("U1 の形（番号 4）のデータでは、作り直すように示して止まり、表も中身も変えない（NFR13.4）")
  void refusesShapeOfPreviousUnit() {
    client.sql("CREATE TABLE schema_version (version INT PRIMARY KEY)").update();
    client.sql("INSERT INTO schema_version VALUES (4)").update();
    client.sql("CREATE TABLE staff_account (login_name VARCHAR PRIMARY KEY)").update();
    client.sql("INSERT INTO staff_account VALUES ('hanako')").update();
    List<String> before = columns();

    assertThatThrownBy(schema::prepare)
        .isInstanceOf(StartupProblem.class)
        .hasMessageContaining("npx gulp bouquet:reset");

    assertThat(columns()).isEqualTo(before);
    assertThat(client.sql("SELECT version FROM schema_version").query(Integer.class).single())
        .isEqualTo(4);
    assertThat(client.sql("SELECT login_name FROM staff_account").query(String.class).single())
        .isEqualTo("hanako");
  }

  @Test
  @Tag("u2")
  @Tag("u3")
  @DisplayName("表が 1 つもなければ、計画にある表と列だけを作り、形の番号を書く")
  void createsPlannedTablesOnEmptyDatabase() {
    schema.prepare();

    assertThat(columns())
        .containsExactlyInAnyOrder(
            "staff_account.login_name",
            "staff_account.display_name",
            "staff_account.password_hash",
            "staff_account.active",
            "staff_session.session_hash",
            "staff_session.login_name",
            "staff_session.last_operated_at",
            "material.material_id",
            "material.name",
            "material.shelf_life_days",
            "material.registered_order",
            "material.changed_at",
            "material.version",
            "bouquet.bouquet_id",
            "bouquet.name",
            "bouquet.price",
            "bouquet.listed",
            "bouquet.registered_order",
            "bouquet.changed_at",
            "bouquet.submission_key",
            "bouquet.version",
            "bouquet_photo.bouquet_id",
            "bouquet_photo.format",
            "bouquet_photo.bytes",
            "bouquet_photo.byte_size",
            "bouquet_photo.width",
            "bouquet_photo.height",
            "bouquet_photo.description",
            "recipe_line.bouquet_id",
            "recipe_line.line_no",
            "recipe_line.material_id",
            "recipe_line.quantity",
            "stock.material_id",
            "stock.counted_at",
            "stock.changed_at",
            "stock.version",
            "lot.material_id",
            "lot.arrived_on",
            "lot.quantity",
            "arrival_plan.material_id",
            "arrival_plan.changed_at",
            "arrival_plan.version",
            "planned_arrival.arrival_id",
            "planned_arrival.material_id",
            "planned_arrival.expected_on",
            "planned_arrival.quantity",
            "planned_arrival.added_order",
            "orders.order_number",
            "orders.submission_key",
            "orders.channel",
            "orders.ordered_at",
            "orders.delivery_date",
            "orders.shipping_date",
            "orders.recipient_name",
            "orders.recipient_address",
            "orders.recipient_phone",
            "orders.message",
            "orders.customer_name",
            "orders.customer_phone",
            "orders.customer_email",
            "orders.bouquet_id",
            "orders.bouquet_name",
            "orders.price",
            "orders.status",
            "orders.cancelled_at",
            "required_material.order_number",
            "required_material.material_id",
            "required_material.quantity",
            "order_number_counter.last_number",
            "schema_version.version");
    assertThat(client.sql("SELECT version FROM schema_version").query(Integer.class).list())
        .containsExactly(DatabaseSchema.VERSION);
  }

  @Test
  @Tag("u3")
  @DisplayName("形の番号は 6 で、同じ名前の花材を 2 つ入れると、保存先が断る（RD26、RD29）")
  void refusesSameMaterialName() {
    schema.prepare();
    insertMaterial("m1");

    assertThat(DatabaseSchema.VERSION).isEqualTo(6);
    assertThatThrownBy(() -> insertMaterial("m2"))
        .isInstanceOf(DuplicateKeyException.class)
        .hasMessageContaining("MATERIAL_NAME_UNIQUE");
    assertThat(client.sql("SELECT COUNT(*) FROM material").query(Integer.class).single())
        .isEqualTo(1);
  }

  @Test
  @Tag("u3")
  @DisplayName("送り直しの印は、空なら何件でも入り、同じ印は断る。写真は、ある花束だけを指せる（RD27、RD29）")
  void guardsSubmissionKeysAndPhotos() {
    schema.prepare();
    insertBouquet("b1", null);
    insertBouquet("b2", null);
    insertBouquet("b3", "key-1");

    assertThatThrownBy(() -> insertBouquet("b4", "key-1"))
        .isInstanceOf(DuplicateKeyException.class)
        .hasMessageContaining("BOUQUET_SUBMISSION_KEY_UNIQUE");
    assertThatThrownBy(() ->
            client
                .sql(
                    """
                    INSERT INTO bouquet_photo
                    VALUES ('none', 'png', X'00', 1, 1, 1, '架空の説明')
                    """)
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private void insertMaterial(String materialId) {
    client
        .sql(
            """
            INSERT INTO material (material_id, name, shelf_life_days, version)
            VALUES (:id, 'バラ（赤）', 5, 1)
            """)
        .param("id", materialId)
        .update();
  }

  private void insertBouquet(String bouquetId, String submissionKey) {
    client
        .sql(
            """
            INSERT INTO bouquet (bouquet_id, name, price, listed, version, submission_key)
            VALUES (:id, '架空の花束', 1000, TRUE, 1, :key)
            """)
        .param("id", bouquetId)
        .param("key", submissionKey)
        .update();
  }

  @Test
  @DisplayName("受注の出荷日、送り直しを見分ける値、必要な花材の受注番号、入荷分の花材で、すぐに探せる（PD1）")
  void createsPlannedIndexes() {
    schema.prepare();

    assertThat(firstIndexedColumns())
        .contains(
            "orders.shipping_date",
            "orders.submission_key",
            "required_material.order_number",
            "lot.material_id");
  }

  @Test
  @DisplayName("つなぎは 10 本までで 3 秒だけ待ち、保存の遅れは 0 にする")
  void limitsConnections() {
    assertThat(dataSource.getMaximumPoolSize()).isEqualTo(10);
    assertThat(dataSource.getConnectionTimeout()).isEqualTo(3_000);
    assertThat(
            client
                .sql(
                    """
                    SELECT setting_value FROM information_schema.settings
                     WHERE setting_name = 'WRITE_DELAY'
                    """)
                .query(String.class)
                .list())
        .containsOnly("0");
    assertThat(dataSource.getJdbcUrl()).contains(";DB_CLOSE_ON_EXIT=FALSE");
  }

  @Test
  @DisplayName("形が合っていれば、保存した内容を残す")
  void keepsContentsWhenVersionMatches() {
    schema.prepare();
    client.sql("INSERT INTO staff_account VALUES ('hanako', '架空 花子', 'x', TRUE)").update();

    schema.prepare();

    assertThat(client.sql("SELECT login_name FROM staff_account").query(String.class).list())
        .containsExactly("hanako");
  }

  @Test
  @DisplayName("形の番号が違えば、作り直すように示して、何も変えない")
  void refusesDifferentVersion() {
    schema.prepare();
    client.sql("UPDATE schema_version SET version = 999").update();

    assertThatThrownBy(schema::prepare)
        .isInstanceOf(StartupProblem.class)
        .hasMessageContaining("作り直して")
        .hasMessageContaining("npx gulp bouquet:reset");
    assertThat(client.sql("SELECT version FROM schema_version").query(Integer.class).single())
        .isEqualTo(999);
  }

  @Test
  @DisplayName("表があるのに形の番号がなければ、作り直すように示す")
  void refusesTablesWithoutVersion() {
    client.sql("CREATE TABLE staff_account (login_name VARCHAR(10))").update();

    assertThatThrownBy(schema::prepare)
        .isInstanceOf(StartupProblem.class)
        .hasMessageContaining("作り直して");
    assertThat(columns()).containsExactly("staff_account.login_name");
  }

  @Test
  @DisplayName("形の番号の行だけがなくても、作り直すように示す")
  void refusesEmptyVersionTable() {
    schema.prepare();
    client.sql("DELETE FROM schema_version").update();

    assertThatThrownBy(schema::prepare)
        .isInstanceOf(StartupProblem.class)
        .hasMessageContaining("作り直して");
  }

  private List<String> firstIndexedColumns() {
    return client
        .sql(
            """
            SELECT LOWER(table_name || '.' || column_name)
              FROM information_schema.index_columns
             WHERE table_schema = 'PUBLIC' AND ordinal_position = 1
            """)
        .query(String.class)
        .list();
  }

  private List<String> columns() {
    return client
        .sql(
            """
            SELECT LOWER(table_name || '.' || column_name)
              FROM information_schema.columns
             WHERE table_schema = 'PUBLIC'
            """)
        .query(String.class)
        .list();
  }

  private List<String> columnsOfType(String... types) {
    return client
        .sql(
            """
            SELECT LOWER(table_name || '.' || column_name) FROM information_schema.columns
             WHERE table_schema = 'PUBLIC' AND data_type IN (:types)
            """)
        .param("types", List.of(types))
        .query(String.class)
        .list();
  }
}
