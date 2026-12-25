package com.example.bouquet.order.adapter.web;

/** 注文の入力。画面の入力はすべて文字列で受ける（誤りを入力のまま戻すため）。 */
public class OrderForm {
    private String orderKey = "";
    private String productId = "";
    private String customerLoginId = "";
    private String deliveryDate = "";
    private String destinationName = "";
    private String destinationAddress = "";
    private String destinationPhone = "";
    private String message = "";

    public String getOrderKey() { return orderKey; }
    public void setOrderKey(String orderKey) { this.orderKey = orderKey; }
    public String getProductId() { return productId; }
    public void setProductId(String productId) { this.productId = productId; }
    public String getCustomerLoginId() { return customerLoginId; }
    public void setCustomerLoginId(String customerLoginId) { this.customerLoginId = customerLoginId; }
    public String getDeliveryDate() { return deliveryDate; }
    public void setDeliveryDate(String deliveryDate) { this.deliveryDate = deliveryDate; }
    public String getDestinationName() { return destinationName; }
    public void setDestinationName(String destinationName) { this.destinationName = destinationName; }
    public String getDestinationAddress() { return destinationAddress; }
    public void setDestinationAddress(String destinationAddress) { this.destinationAddress = destinationAddress; }
    public String getDestinationPhone() { return destinationPhone; }
    public void setDestinationPhone(String destinationPhone) { this.destinationPhone = destinationPhone; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
