package com.example.bouquet.catalog.adapter.persistence;

/** cat_supplier の行 */
public class SupplierRow {
    private Long supplierId;
    private String name;
    private String contact;

    public Long getSupplierId() { return supplierId; }
    public void setSupplierId(Long supplierId) { this.supplierId = supplierId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getContact() { return contact; }
    public void setContact(String contact) { this.contact = contact; }
}
