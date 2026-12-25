package com.example.bouquet.catalog.adapter.persistence;

/** cat_item の行 */
public class ItemRow {
    private Long itemId;
    private String name;
    private int shelfLifeDays;
    private int purchaseUnit;
    private int leadTimeDays;
    private long supplierId;

    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getShelfLifeDays() { return shelfLifeDays; }
    public void setShelfLifeDays(int shelfLifeDays) { this.shelfLifeDays = shelfLifeDays; }
    public int getPurchaseUnit() { return purchaseUnit; }
    public void setPurchaseUnit(int purchaseUnit) { this.purchaseUnit = purchaseUnit; }
    public int getLeadTimeDays() { return leadTimeDays; }
    public void setLeadTimeDays(int leadTimeDays) { this.leadTimeDays = leadTimeDays; }
    public long getSupplierId() { return supplierId; }
    public void setSupplierId(long supplierId) { this.supplierId = supplierId; }
}
