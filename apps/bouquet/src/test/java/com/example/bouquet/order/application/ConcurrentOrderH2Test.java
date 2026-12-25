package com.example.bouquet.order.application;

import org.springframework.boot.test.context.SpringBootTest;

/** 並行の注文（H2。PostgreSQL 互換モード）。PostgreSQL との差は、ふりかえりに記録する。 */
@SpringBootTest
class ConcurrentOrderH2Test extends ConcurrentOrderScenarios {
}
