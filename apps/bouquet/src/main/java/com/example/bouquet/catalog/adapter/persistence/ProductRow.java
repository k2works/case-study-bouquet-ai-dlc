package com.example.bouquet.catalog.adapter.persistence;

/** cat_product の行 */
public class ProductRow {
    private Long productId;
    private String name;
    private int price;

    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getPrice() { return price; }
    public void setPrice(int price) { this.price = price; }
}
