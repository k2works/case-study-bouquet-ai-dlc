package com.bouquet.projection.internal;

import java.time.LocalDate;

/**
 * 1 日分の計算の結果です。
 *
 * @param balance 在庫予定数。足りないときはマイナス
 * @param shortage 足りない数量。足りていれば 0
 */
record ProjectionDay(
    LocalDate date, int inbound, int outbound, int waste, int balance, int shortage) {}
