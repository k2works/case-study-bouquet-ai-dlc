package com.example.bouquet;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * 時計の設定
 *
 * <p>「今日」は {@link Clock} から決める。テストで差し替えて固定する。日付は東京の暦で数える。
 */
@Configuration
class ClockConfig {

    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("Asia/Tokyo"));
    }
}
