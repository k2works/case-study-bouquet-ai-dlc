package com.example.bouquet.stock.adapter.web;

/** 廃棄の入力。画面の入力はすべて文字列で受ける（誤りを入力のまま戻すため）。 */
public class DisposalForm {
    private String lotId = "";
    private String quantity = "";
    private String reason = "DAMAGED";
    private String note = "";

    public String getLotId() { return lotId; }
    public void setLotId(String lotId) { this.lotId = lotId; }
    public String getQuantity() { return quantity; }
    public void setQuantity(String quantity) { this.quantity = quantity; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
