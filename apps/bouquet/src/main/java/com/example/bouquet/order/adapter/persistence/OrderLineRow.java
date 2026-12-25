package com.example.bouquet.order.adapter.persistence;

/** ord_order_line の行 */
public class OrderLineRow {
    private long itemId;
    private int quantity;

    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
}
