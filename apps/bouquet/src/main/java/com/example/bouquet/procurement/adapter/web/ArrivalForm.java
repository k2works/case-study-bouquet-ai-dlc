package com.example.bouquet.procurement.adapter.web;

/** 入荷の入力。画面の入力はすべて文字列で受ける（誤りを入力のまま戻すため）。 */
public class ArrivalForm {
    private String arrivalDate = "";
    private String quantity = "";
    private String note = "";

    public String getArrivalDate() { return arrivalDate; }
    public void setArrivalDate(String arrivalDate) { this.arrivalDate = arrivalDate; }
    public String getQuantity() { return quantity; }
    public void setQuantity(String quantity) { this.quantity = quantity; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
