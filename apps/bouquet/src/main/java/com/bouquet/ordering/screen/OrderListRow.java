package com.bouquet.ordering.screen;

import java.time.LocalDate;

/** 受注一覧の 1 行です（BR4.9）。 */
public record OrderListRow(
    OrderNumber orderNumber,
    String ordererName,
    String bouquetName,
    String recipientName,
    LocalDate shippingDate,
    LocalDate deliveryDate,
    OrderStatus status) {}
