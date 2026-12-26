package com.bouquet.catalog.internal;

import org.springframework.data.relational.core.mapping.Table;

/** 花束の構成の 1 行です。 */
@Table(schema = "catalog", name = "bouquet_component")
record BouquetComponent(long itemId, int quantity) {}
