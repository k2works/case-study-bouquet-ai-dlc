package com.example.bouquet.customer.adapter.web;

/** 会員登録の入力。パスワードは、誤りのときに画面へ戻さない。 */
public class RegistrationForm {
    private String name = "";
    private String loginId = "";
    private String password = "";
    private String contact = "";

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getLoginId() { return loginId; }
    public void setLoginId(String loginId) { this.loginId = loginId; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getContact() { return contact; }
    public void setContact(String contact) { this.contact = contact; }
}
