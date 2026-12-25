package com.example.bouquet.bootstrap;

import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 前の単位の表の形で、データのファイルを作る（U3 の Code Generation の Q1）。
 *
 * <p>U2 から U6 の形（番号 5）と、U1 の形（番号 4）の作り方の写し。アプリの作り方が変わっても、この写しは変えない。
 */
public final class OldShapes {

  /** 入荷予定の表を作る命令。U2 で足したもので、U1 の形にはない。 */
  private static final List<String> ARRIVAL_TABLES =
      List.of(
          """
          CREATE TABLE arrival_plan (
            material_id VARCHAR PRIMARY KEY,
            changed_at  TIMESTAMP(0) WITH TIME ZONE NOT NULL,
            version     INT NOT NULL
          )
          """,
          """
          CREATE TABLE planned_arrival (
            arrival_id  VARCHAR PRIMARY KEY,
            material_id VARCHAR NOT NULL REFERENCES arrival_plan (material_id),
            expected_on DATE NOT NULL,
            quantity    INT NOT NULL,
            added_order BIGINT GENERATED ALWAYS AS IDENTITY UNIQUE
          )
          """,
          "CREATE INDEX planned_arrival_material ON planned_arrival (material_id)");

  private static final List<String> BEFORE_ARRIVALS =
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
            version          INT NOT NULL
          )
          """,
          """
          CREATE TABLE bouquet (
            bouquet_id       VARCHAR PRIMARY KEY,
            name             VARCHAR NOT NULL,
            price            INT NOT NULL,
            listed           BOOLEAN NOT NULL,
            registered_order BIGINT GENERATED ALWAYS AS IDENTITY UNIQUE,
            version          INT NOT NULL
          )
          """,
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
          """);

  private static final List<String> AFTER_ARRIVALS =
      List.of(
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
          "INSERT INTO order_number_counter (last_number) VALUES (0)");

  private OldShapes() {}

  /** U2 から U6 の形（番号 5）で、空のデータのファイルを作る。 */
  public static void createShapeFive(Path varDir) {
    create(
        varDir,
        5,
        Stream.of(BEFORE_ARRIVALS, ARRIVAL_TABLES, AFTER_ARRIVALS).flatMap(List::stream).toList());
  }

  /** U1 の形（番号 4）で、空のデータのファイルを作る。 */
  public static void createShapeFour(Path varDir) {
    create(varDir, 4, Stream.of(BEFORE_ARRIVALS, AFTER_ARRIVALS).flatMap(List::stream).toList());
  }

  private static void create(Path varDir, int version, List<String> tables) {
    try (HikariDataSource dataSource = DatabaseFile.dataSource(varDir)) {
      JdbcClient client = JdbcClient.create(dataSource);
      client.sql("CREATE TABLE schema_version (version INT PRIMARY KEY)").update();
      tables.forEach(table -> client.sql(table).update());
      client
          .sql("INSERT INTO schema_version (version) VALUES (:version)")
          .param("version", version)
          .update();
    }
  }
}
