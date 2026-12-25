package com.example.bouquet.customer.adapter.persistence;

/** cus_customer の行 */
public class CustomerRow {
    private Long customerId;
    private long accountId;
    private String name;
    private String contact;

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }
    public long getAccountId() { return accountId; }
    public void setAccountId(long accountId) { this.accountId = accountId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getContact() { return contact; }
    public void setContact(String contact) { this.contact = contact; }
}
