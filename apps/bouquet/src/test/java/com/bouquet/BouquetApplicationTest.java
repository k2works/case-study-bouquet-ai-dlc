package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.DatabaseTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** アプリが、空のデータベースにつないで起動することを確かめます。 */
@Tag("u1")
class BouquetApplicationTest extends DatabaseTest {

  @Autowired private JdbcTemplate jdbc;

  @Test
  void 開発用と同じ版の_PostgreSQL_につないで起動する() {
    assertThat(jdbc.queryForObject("show server_version", String.class)).startsWith("18.7");
  }
}
