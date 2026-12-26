package com.bouquet.ordering.screen;

/**
 * 注文を確定した結果です（契約 C4）。
 *
 * @param created 新しく作ったか。U1 ではいつも true
 */
public record PlacedOrder(OrderNumber orderNumber, boolean created) {}
