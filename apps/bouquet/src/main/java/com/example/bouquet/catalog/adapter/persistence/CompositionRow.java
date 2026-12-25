package com.example.bouquet.catalog.adapter.persistence;

/** cat_product_composition の行 */
public class CompositionRow {
    private long productId;
    private long itemId;
    private int quantity;

    public long getProductId() { return productId; }
    public void setProductId(long productId) { this.productId = productId; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
}
