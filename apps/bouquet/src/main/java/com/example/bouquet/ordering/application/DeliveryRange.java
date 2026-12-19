package com.example.bouquet.ordering.application;

import java.time.LocalDate;

/**
 * 選べる届け日（CT4）。両端を含む。
 *
 * @param firstDate いちばん早い日
 * @param lastDate いちばん遅い日
 */
public record DeliveryRange(LocalDate firstDate, LocalDate lastDate) {}
