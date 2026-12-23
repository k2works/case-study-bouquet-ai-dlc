package com.bouquet.ordering.parts;

import java.time.LocalDate;

/**
 * ある単品の、ある出荷日の出庫予定です（契約 C5）。
 *
 * @param shippingDate 出荷日
 * @param quantity 取り消していない受注の数量の合計。1 以上
 */
public record OutboundDay(LocalDate shippingDate, int quantity) {}
