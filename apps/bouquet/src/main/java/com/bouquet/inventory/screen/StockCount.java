package com.bouquet.inventory.screen;

import java.time.LocalDate;

/**
 * 数えた単品と、その数えた日です。
 *
 * @param missingToday 数えた日が今日でないとき true。単品の一覧に「今日は未入力」の印を付ける（BR24.5）
 */
public record StockCount(long itemId, LocalDate countedOn, boolean missingToday) {}
