package com.example.bouquet.datechange.application;

import org.springframework.boot.test.context.SpringBootTest;

/** 並行の届け日の変更（H2。PostgreSQL 互換モード）。PostgreSQL との差は、ふりかえりに記録する。 */
@SpringBootTest
class ConcurrentDateChangeH2Test extends ConcurrentDateChangeScenarios {
}
