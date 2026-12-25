package com.example.bouquet.procurement.adapter.persistence;

import java.time.LocalDate;

/** 発注と入荷の行（発注に入荷を左結合した結果）。 */
public class PurchaseOrderRow {

    private Long purchaseOrderId;
    private long itemId;
    private long supplierId;
    private int quantity;
    private LocalDate orderedDate;
    private LocalDate expectedDate;
    private String status;
    private long version;
    private Long arrivalId;
    private LocalDate arrivalDate;
    private Integer arrivalQuantity;
    private Integer difference;
    private String note;

    public Long getPurchaseOrderId() { return purchaseOrderId; }
    public void setPurchaseOrderId(Long purchaseOrderId) { this.purchaseOrderId = purchaseOrderId; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public long getSupplierId() { return supplierId; }
    public void setSupplierId(long supplierId) { this.supplierId = supplierId; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public LocalDate getOrderedDate() { return orderedDate; }
    public void setOrderedDate(LocalDate orderedDate) { this.orderedDate = orderedDate; }
    public LocalDate getExpectedDate() { return expectedDate; }
    public void setExpectedDate(LocalDate expectedDate) { this.expectedDate = expectedDate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public long getVersion() { return version; }
    public void setVersion(long version) { this.version = version; }
    public Long getArrivalId() { return arrivalId; }
    public void setArrivalId(Long arrivalId) { this.arrivalId = arrivalId; }
    public LocalDate getArrivalDate() { return arrivalDate; }
    public void setArrivalDate(LocalDate arrivalDate) { this.arrivalDate = arrivalDate; }
    public Integer getArrivalQuantity() { return arrivalQuantity; }
    public void setArrivalQuantity(Integer arrivalQuantity) { this.arrivalQuantity = arrivalQuantity; }
    public Integer getDifference() { return difference; }
    public void setDifference(Integer difference) { this.difference = difference; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
