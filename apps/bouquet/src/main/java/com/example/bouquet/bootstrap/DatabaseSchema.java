package com.example.bouquet.bootstrap;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 表の形を確かめ、表が 1 つもなければ作る（RD6）。 */
public final class DatabaseSchema {

  /** このアプリが使う、表の形の番号。 */
  static final int VERSION = 6;

  /** 形が合わないときに示す文。 */
  static final String MISMATCH =
      "データの表の形が、このアプリと合いません。データを作り直してください。"
          + "作り直すには、リポジトリの最上位で npx gulp bouquet:reset を動かします（今のデータは消えます）。";

  /** 最後に変えた日時の列。U3 で花材と花束に足した（RD29）。 */
  static final String CHANGED_AT = "changed_at TIMESTAMP(0) WITH TIME ZONE";

  /** 送り直しの印の列。空を許す（RD27、RD29）。 */
  static final String SUBMISSION_KEY = "submission_key VARCHAR";

  /** 同じ名前の花材を断る制約（RD26）。 */
  static final String MATERIAL_NAME_UNIQUE = "CONSTRAINT material_name_unique UNIQUE (name)";

  /** 同じ送り直しの印の花束を断る制約。空はいくつあってもよい（RD27）。 */
  static final String SUBMISSION_KEY_UNIQUE =
      "CONSTRAINT bouquet_submission_key_unique UNIQUE (submission_key)";

  /** 写真の表。花束ごとに 0 か 1 行。同じ部品の中なので、花束の表を指す制約を付ける（RD29、SC10）。 */
  static final String PHOTO_TABLE =
      """
      CREATE TABLE bouquet_photo (
        bouquet_id  VARCHAR PRIMARY KEY REFERENCES bouquet (bouquet_id),
        format      VARCHAR NOT NULL,
        bytes       BLOB NOT NULL,
        byte_size   INT NOT NULL,
        width       INT NOT NULL,
        height      INT NOT NULL,
        description VARCHAR NOT NULL
      )
      """;

  /** 表と、はじめから要る行を作る順番。 */
  private static final List<String> TABLES =
      List.of(
          """
          CREATE TABLE staff_account (
            login_name    VARCHAR PRIMARY KEY,
            display_name  VARCHAR NOT NULL,
            password_hash VARCHAR NOT NULL,
            active        BOOLEAN NOT NULL
          )
          """,
          """
          CREATE TABLE staff_session (
            session_hash     VARCHAR PRIMARY KEY,
            login_name       VARCHAR NOT NULL REFERENCES staff_account (login_name),
            last_operated_at TIMESTAMP(0) WITH TIME ZONE NOT NULL
          )
          """,
          """
          CREATE TABLE material (
            material_id      VARCHAR PRIMARY KEY,
            name             VARCHAR NOT NULL,
            shelf_life_days  INT NOT NULL,
            registered_order BIGINT GENERATED ALWAYS AS IDENTITY UNIQUE,
            %s,
            version          INT NOT NULL,
            %s
          )
          """
              .formatted(CHANGED_AT, MATERIAL_NAME_UNIQUE),
          """
          CREATE TABLE bouquet (
            bouquet_id       VARCHAR PRIMARY KEY,
            name             VARCHAR NOT NULL,
            price            INT NOT NULL,
            listed           BOOLEAN NOT NULL,
            registered_order BIGINT GENERATED ALWAYS AS IDENTITY UNIQUE,
            %s,
            %s,
            version          INT NOT NULL,
            %s
          )
          """
              .formatted(CHANGED_AT, SUBMISSION_KEY, SUBMISSION_KEY_UNIQUE),
          PHOTO_TABLE,
          """
          CREATE TABLE recipe_line (
            bouquet_id  VARCHAR NOT NULL REFERENCES bouquet (bouquet_id),
            line_no     INT NOT NULL,
            material_id VARCHAR NOT NULL REFERENCES material (material_id),
            quantity    INT NOT NULL,
            PRIMARY KEY (bouquet_id, line_no),
            UNIQUE (bouquet_id, material_id)
          )
          """,
          // 在庫の花材は別の部品のものなので、参照の制約を付けず、番号だけを持つ（LC4）
          """
          CREATE TABLE stock (
            material_id VARCHAR PRIMARY KEY,
            counted_at  TIMESTAMP(0) WITH TIME ZONE NOT NULL,
            changed_at  TIMESTAMP(0) WITH TIME ZONE NOT NULL,
            version     INT NOT NULL
          )
          """,
          """
          CREATE TABLE lot (
            material_id VARCHAR NOT NULL REFERENCES stock (material_id),
            arrived_on  DATE NOT NULL,
            quantity    INT NOT NULL,
            PRIMARY KEY (material_id, arrived_on)
          )
          """,
          """
          CREATE TABLE arrival_plan (
            material_id VARCHAR PRIMARY KEY,
            changed_at  TIMESTAMP(0) WITH TIME ZONE NOT NULL,
            version     INT NOT NULL
          )
          """,
          // 同じ日の予定を、足した順に並べるための番号を持つ（W10）
          """
          CREATE TABLE planned_arrival (
            arrival_id  VARCHAR PRIMARY KEY,
            material_id VARCHAR NOT NULL REFERENCES arrival_plan (material_id),
            expected_on DATE NOT NULL,
            quantity    INT NOT NULL,
            added_order BIGINT GENERATED ALWAYS AS IDENTITY UNIQUE
          )
          """,
          // 入荷予定は、花材で探す（PD6）
          "CREATE INDEX planned_arrival_material ON planned_arrival (material_id)",
          // 花束と花材は別の部品のものなので、参照の制約を付けず、番号だけを持つ（LC4）
          """
          CREATE TABLE orders (
            order_number      VARCHAR PRIMARY KEY,
            submission_key    VARCHAR NOT NULL UNIQUE,
            channel           VARCHAR NOT NULL,
            ordered_at        TIMESTAMP(0) WITH TIME ZONE NOT NULL,
            delivery_date     DATE NOT NULL,
            shipping_date     DATE NOT NULL,
            recipient_name    VARCHAR NOT NULL,
            recipient_address VARCHAR NOT NULL,
            recipient_phone   VARCHAR NOT NULL,
            message           VARCHAR,
            customer_name     VARCHAR NOT NULL,
            customer_phone    VARCHAR NOT NULL,
            customer_email    VARCHAR,
            bouquet_id        VARCHAR NOT NULL,
            bouquet_name      VARCHAR NOT NULL,
            price             INT NOT NULL,
            status            VARCHAR NOT NULL,
            cancelled_at      TIMESTAMP(0) WITH TIME ZONE
          )
          """,
          // 受注一覧と出庫予定は、出荷日で探す。ほかの探し方の索引は、主キーと UNIQUE が兼ねる（PD1）
          "CREATE INDEX orders_shipping_date ON orders (shipping_date)",
          """
          CREATE TABLE required_material (
            order_number VARCHAR NOT NULL REFERENCES orders (order_number),
            material_id  VARCHAR NOT NULL,
            quantity     INT NOT NULL,
            PRIMARY KEY (order_number, material_id)
          )
          """,
          "CREATE TABLE order_number_counter (last_number INT NOT NULL)",
          // 行は 1 つだけ。注文の確定は、この行を押さえた順に進む（RD2）
          "INSERT INTO order_number_counter (last_number) VALUES (0)");

  private static final String VERSION_TABLE = "schema_version";

  private final JdbcClient client;

  /** 保存先とのつなぎを受け取る。 */
  public DatabaseSchema(JdbcClient client) {
    this.client = client;
  }

  /** 表を使える形にする。形が違えば、何も変えずに例外にする。 */
  public void prepare() {
    List<String> tables = existingTables();
    if (tables.isEmpty()) {
      rebuild(() -> {});
    } else if (!tables.contains(VERSION_TABLE) || !versions().equals(List.of(VERSION))) {
      throw new StartupProblem(MISMATCH);
    }
  }

  /** 表の行の数。表がなければ 0。 */
  long count(String table) {
    return existingTables().contains(table)
        ? client.sql("SELECT COUNT(*) FROM " + table).query(Long.class).single()
        : 0;
  }

  /**
   * すべての表を消して作り、最初のデータを入れる。
   *
   * <p>どこで止まっても起動のときに分かるように、形の番号を最初に消し、最後に書く（RD6）。
   */
  void rebuild(Runnable insertFirstData) {
    client.sql("CREATE TABLE IF NOT EXISTS schema_version (version INT PRIMARY KEY)").update();
    client.sql("DELETE FROM schema_version").update();
    existingTables().stream()
        .filter(table -> !table.equals(VERSION_TABLE))
        .forEach(table -> client.sql("DROP TABLE " + table + " CASCADE").update());
    TABLES.forEach(table -> client.sql(table).update());
    insertFirstData.run();
    client
        .sql("INSERT INTO schema_version (version) VALUES (:version)")
        .param("version", VERSION)
        .update();
  }

  private List<String> existingTables() {
    return client
        .sql(
            """
            SELECT LOWER(table_name) FROM information_schema.tables WHERE table_schema = 'PUBLIC'
            """)
        .query(String.class)
        .list();
  }

  private List<Integer> versions() {
    return client.sql("SELECT version FROM schema_version").query(Integer.class).list();
  }
}
