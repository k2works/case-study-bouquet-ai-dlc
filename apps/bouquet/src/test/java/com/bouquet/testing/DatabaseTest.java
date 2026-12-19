package com.bouquet.testing;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 本物の PostgreSQL につないで、アプリ全体を動かすテストの土台です。 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class DatabaseTest {

  /** テストの実行の間、1 つの入れ物を使い回します。終わると Testcontainers が消します。 */
  private static final PostgreSQLContainer POSTGRES = TestPostgres.create();

  static {
    POSTGRES.start();
  }

  @DynamicPropertySource
  static void databaseSettings(DynamicPropertyRegistry registry) {
    TestPostgres.settingsFor(POSTGRES).forEach((name, value) -> registry.add(name, () -> value));
  }
}
