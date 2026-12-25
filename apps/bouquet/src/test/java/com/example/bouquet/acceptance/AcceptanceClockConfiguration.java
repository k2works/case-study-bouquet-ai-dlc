package com.example.bouquet.acceptance;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.time.ZoneId;

/** 受入テストの時計の設定。アプリの時計より優先して、シナリオが今日を決められるようにする。 */
@TestConfiguration
public class AcceptanceClockConfiguration {

    @Bean
    @Primary
    AcceptanceClock acceptanceClock() {
        return new AcceptanceClock(ZoneId.of("Asia/Tokyo"));
    }
}
