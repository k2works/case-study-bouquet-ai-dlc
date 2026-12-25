package com.example.bouquet.stock.domain.model.itemstock;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * 単品の在庫計画 ID
 *
 * <p>単品の ID と同じ値。unit-catalog の型は使わず、値だけで参照する。
 */
@ValueObject
public record ItemStockId(long value) {
}
