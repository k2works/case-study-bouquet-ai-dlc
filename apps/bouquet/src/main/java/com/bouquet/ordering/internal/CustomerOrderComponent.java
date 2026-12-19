package com.bouquet.ordering.internal;

import org.springframework.data.relational.core.mapping.Table;

/** 受注に写した、花束の構成の 1 行です。 */
@Table(schema = "ordering", name = "customer_order_component")
record CustomerOrderComponent(long itemId, String itemName, int quantity) {}
