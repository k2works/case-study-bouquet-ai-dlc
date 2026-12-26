package com.example.bouquet.datechange.application;

import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 並行の届け日の変更（実 PostgreSQL。Testcontainers。Docker が必要）。申込の行ロック、確保の移動、受注の条件つき更新の
 * 原子性とロックの順序（申込 → 在庫 → 受注）を、実 DB で検証する。
 */
@Tag("postgres")
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class ConcurrentDateChangePostgresTest extends ConcurrentDateChangeScenarios {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }
}
