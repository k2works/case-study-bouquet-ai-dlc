package com.example.bouquet.ordering.domain;

import java.time.LocalDate;

/**
 * 出庫予定。同じ日に出荷する受注の、注文時の本数の合計（BR5.2）。
 *
 * @param materialId 花材の番号
 * @param shippingDate 出荷日
 * @param quantity 本数の合計
 */
public record MaterialDemand(String materialId, LocalDate shippingDate, long quantity) {}
