package com.example.bouquet.ordering.application;

import java.util.List;

/**
 * 受注の一覧（CT5）。
 *
 * @param orders 示す順に並べた受注
 * @param totalCount 当てはまる受注の全件数
 */
public record OrderList(List<OrderSummary> orders, int totalCount) {}
