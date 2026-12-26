package com.example.bouquet.catalog.adapter.web;

/** 単品登録の入力。画面の入力はすべて文字列で受ける（誤りを入力のまま戻すため）。 */
public class ItemForm {
    /** 登録済みの単品の現在の属性を入力済みにした、更新の入力。 */
    public static ItemForm of(com.example.bouquet.catalog.domain.model.item.Item item) {
        ItemForm form = new ItemForm();
        form.name = item.name().value();
        form.shelfLifeDays = String.valueOf(item.shelfLifeDays().value());
        form.purchaseUnit = String.valueOf(item.purchaseUnit().value());
        form.leadTimeDays = String.valueOf(item.leadTimeDays().value());
        form.supplierId = String.valueOf(item.supplierId().value());
        return form;
    }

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
