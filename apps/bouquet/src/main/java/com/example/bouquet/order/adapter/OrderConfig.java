package com.example.bouquet.order.adapter;

import com.example.bouquet.order.domain.model.order.OrderingWindow;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalTime;

/**
 * 注文の設定
 *
 * <p>受付の締め時刻を設定から決める（論点 8。店が設定できる）。既定は 12:00。時刻は店の現地時刻（東京）で数える。
 */
@Configuration
class OrderConfig {

    @Bean
    OrderingWindow orderingWindow(@Value("${bouquet.order.cutoff-time:12:00}") String cutoff) {
        return new OrderingWindow(LocalTime.parse(cutoff));
    }
}
