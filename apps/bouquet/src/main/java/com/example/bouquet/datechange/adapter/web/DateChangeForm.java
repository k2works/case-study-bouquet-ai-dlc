package com.example.bouquet.datechange.adapter.web;

/** 届け日の変更の申込のフォーム。入力は文字列のまま受け、画面で日付として確かめる（誤りのとき、入力を保持する）。 */
public class DateChangeForm {

    private String deliveryDate = "";

    public String getDeliveryDate() {
        return deliveryDate;
    }

    public void setDeliveryDate(String deliveryDate) {
        this.deliveryDate = deliveryDate == null ? "" : deliveryDate;
    }
}
