package com.example.bouquet.stock.application;

import org.springframework.boot.test.context.SpringBootTest;

/** 並行の確保（H2。PostgreSQL 互換モード）。PostgreSQL との差は、ふりかえりに記録する。 */
@SpringBootTest
class ConcurrentReservationH2Test extends ConcurrentReservationScenarios {
}
