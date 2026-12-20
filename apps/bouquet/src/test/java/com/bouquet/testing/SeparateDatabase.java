package com.bouquet.testing;

import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** 前の版の形から始めるテストのために、同じ入れ物の中に別のデータベースを作ります。閉じると消します。 */
public final class SeparateDatabase implements AutoCloseable {

  private static final String NAME = "separate_test";

  private final JdbcTemplate owner;
  private final String url;
  private final String user;
  private final String password;
  private final DataSource dataSource;
  private final JdbcTemplate jdbc;

  public SeparateDatabase(JdbcTemplate owner, Environment environment) {
    this.owner = owner;
    this.url =
        environment
            .getRequiredProperty("spring.datasource.url")
            .replaceFirst("/[^/]+$", "/" + NAME);
    this.user = environment.getRequiredProperty("spring.datasource.username");
    this.password = environment.getRequiredProperty("spring.datasource.password");
    this.dataSource = new DriverManagerDataSource(url, user, password);
    this.jdbc = new JdbcTemplate(dataSource);
    owner.execute("create database " + NAME);
  }

  /** 決まった番号までの手順を動かします。 */
  public int migrateTo(String version) {
    return Flyway.configure()
        .dataSource(dataSource)
        .locations("classpath:db/migration")
        .target(version)
        .load()
        .migrate()
        .migrationsExecuted;
  }

  public DataSource dataSource() {
    return dataSource;
  }

  public JdbcTemplate jdbc() {
    return jdbc;
  }

  public String url() {
    return url;
  }

  public String user() {
    return user;
  }

  public String password() {
    return password;
  }

  @Override
  public void close() {
    owner.execute("drop database " + NAME + " with (force)");
  }
}
