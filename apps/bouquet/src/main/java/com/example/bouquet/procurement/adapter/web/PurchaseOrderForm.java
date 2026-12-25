package com.example.bouquet.procurement.adapter.web;

/** 発注の入力。画面の入力はすべて文字列で受ける（誤りを入力のまま戻すため）。 */
public class PurchaseOrderForm {
    private String itemId = "";
    private String quantity = "";
    private String expectedDate = "";

    public String getItemId() { return itemId; }
    public void setItemId(String itemId) { this.itemId = itemId; }
    public String getQuantity() { return quantity; }
    public void setQuantity(String quantity) { this.quantity = quantity; }
    public String getExpectedDate() { return expectedDate; }
    public void setExpectedDate(String expectedDate) { this.expectedDate = expectedDate; }
}
