package com.example.bouquet.inventoryprojection.domain;

/**
 * 1 日の終わりの見込み（BR7.1）。
 *
 * @param available 残りの本数。不足があれば 0
 * @param shortage 足りない本数。前の日からの持ち越しを含む
 */
public record Forecast(long available, long shortage) {

  /** 前の日の不足と、その日の出庫予定を、残りから引く。 */
  Forecast after(long demand) {
    long required = shortage + demand;
    return available >= required
        ? new Forecast(available - required, 0)
        : new Forecast(0, required - available);
  }
}
