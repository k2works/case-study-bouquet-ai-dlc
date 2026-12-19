package com.bouquet.ordering.internal;

import com.bouquet.ordering.screen.OrderStatus;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Sequence;
import org.springframework.data.relational.core.mapping.Table;

/**
 * 受注です。花束の内容と注文した人の情報は、注文したときの写しです（ADR-003）。
 *
 * @param orderNumber 保存する前は null。保存のときに、通し番号から付ける（BR4.7）
 * @param customerId WEB の受注では必須。電話の受注では null
 * @param price 税込みの円
 * @param shippingDate 届け日の前日
 * @param message 空なら null
 */
@Table(schema = "ordering", name = "customer_order")
record CustomerOrder(
    @Id @Sequence(schema = "ordering", sequence = "order_number_seq") Long orderNumber,
    OrderChannel channel,
    OrderStatus status,
    OffsetDateTime receivedAt,
    String submissionKey,
    Long customerId,
    String ordererName,
    String ordererPhone,
    long bouquetId,
    String bouquetName,
    int price,
    @MappedCollection(idColumn = "order_number", keyColumn = "line_no")
        List<CustomerOrderComponent> composition,
    LocalDate deliveryDate,
    LocalDate shippingDate,
    String recipientName,
    String recipientAddress,
    String recipientPhone,
    String message) {}
