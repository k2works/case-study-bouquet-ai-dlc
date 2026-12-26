package com.example.bouquet.customer.domain.model.customer;

import com.example.bouquet.customer.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.AggregateRoot;

/**
 * 得意先
 *
 * <p>氏名・連絡先と、認証のアカウント（アカウント ID）を持つ。アカウントは unit-account が正本で、
 * Unit をまたぐので ID だけで参照する（ADR-0002・ADR-0007）。
 *
 * <p>電話注文の客は、ログインしないのでアカウントを持たない（アカウント ID が null）。その代わり、
 * 検索の手がかりと折り返しのために、連絡先が必須になる（Bolt 6。H8）。
 */
@AggregateRoot
public class Customer {

    private final CustomerId id;
    private final Long accountId;
    private final CustomerName name;
    private final String contact;

    private Customer(CustomerId id, Long accountId, CustomerName name, String contact) {
        this.id = id;
        this.accountId = accountId;
        this.name = name;
        this.contact = contact;
    }

    /** 得意先を登録する。連絡先は任意で、200 文字以内。 */
    public static Customer register(long accountId, CustomerName name, String contact) {
        return new Customer(null, accountId, name, normalizeContact(contact, false));
    }

    /** ログインしない得意先（電話の客）を登録する。連絡先は必須で、200 文字以内。 */
    public static Customer registerWithoutAccount(CustomerName name, String contact) {
        return new Customer(null, null, name, normalizeContact(contact, true));
    }

    /** 氏名・連絡先を修正する。ID とアカウントは変わらない。ログインしない得意先は、連絡先を空にできない。 */
    public Customer update(CustomerName newName, String newContact) {
        return new Customer(id, accountId, newName, normalizeContact(newContact, !hasAccount()));
    }

    private static String normalizeContact(String contact, boolean required) {
        String normalized = contact == null || contact.isBlank() ? null : contact.strip();
        if (normalized == null && required) {
            throw new DomainViolation("contact", "連絡先を入力してください");
        }
        if (normalized != null && normalized.length() > 200) {
            throw new DomainViolation("contact", "連絡先は 200 文字以内で入力してください");
        }
        return normalized;
    }

    /** 保存された得意先を復元する。 */
    public static Customer restore(CustomerId id, Long accountId, CustomerName name, String contact) {
        return new Customer(id, accountId, name, contact);
    }

    /** 採番された ID を持つ得意先を返す。 */
    public Customer withId(CustomerId newId) {
        return new Customer(newId, accountId, name, contact);
    }

    public CustomerId id() {
        return id;
    }

    /** アカウント ID。ログインしない得意先は null。 */
    public Long accountId() {
        return accountId;
    }

    /** ログイン（アカウント）を持つか。 */
    public boolean hasAccount() {
        return accountId != null;
    }

    public CustomerName name() {
        return name;
    }

    public String contact() {
        return contact;
    }
}
