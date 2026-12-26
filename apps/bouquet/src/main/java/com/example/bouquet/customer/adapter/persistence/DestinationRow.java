package com.example.bouquet.customer.adapter.persistence;

/** cus_destination の行 */
public class DestinationRow {
    private long destinationId;
    private long customerId;
    private String name;
    private String address;
    private String phone;

    public long getDestinationId() { return destinationId; }
    public void setDestinationId(long destinationId) { this.destinationId = destinationId; }
    public long getCustomerId() { return customerId; }
    public void setCustomerId(long customerId) { this.customerId = customerId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    private java.time.LocalDateTime lastUsedAt;

    public java.time.LocalDateTime getLastUsedAt() {
        return lastUsedAt;
    }

    public void setLastUsedAt(java.time.LocalDateTime lastUsedAt) {
        this.lastUsedAt = lastUsedAt;
    }
}
