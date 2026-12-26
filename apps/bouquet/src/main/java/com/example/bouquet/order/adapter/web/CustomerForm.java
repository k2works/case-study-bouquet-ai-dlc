package com.example.bouquet.order.adapter.web;

/** 得意先の氏名・連絡先の入力（修正・電話の客の登録）。画面の入力は文字列で受ける。 */
public class CustomerForm {
    private String name = "";
    private String contact = "";

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getContact() { return contact; }
    public void setContact(String contact) { this.contact = contact; }
}
