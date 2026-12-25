package com.example.bouquet.catalog.adapter.web;

/** 単品登録の入力。画面の入力はすべて文字列で受ける（誤りを入力のまま戻すため）。 */
public class ItemForm {
    private String name = "";
    private String shelfLifeDays = "";
    private String purchaseUnit = "";
    private String leadTimeDays = "";
    private String supplierId = "";

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getShelfLifeDays() { return shelfLifeDays; }
    public void setShelfLifeDays(String shelfLifeDays) { this.shelfLifeDays = shelfLifeDays; }
    public String getPurchaseUnit() { return purchaseUnit; }
    public void setPurchaseUnit(String purchaseUnit) { this.purchaseUnit = purchaseUnit; }
    public String getLeadTimeDays() { return leadTimeDays; }
    public void setLeadTimeDays(String leadTimeDays) { this.leadTimeDays = leadTimeDays; }
    public String getSupplierId() { return supplierId; }
    public void setSupplierId(String supplierId) { this.supplierId = supplierId; }
}
