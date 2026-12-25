package com.example.bouquet.customer.domain.model.customer;

import com.example.bouquet.customer.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.AggregateRoot;

/**
 * 得意先
 *
 * <p>氏名・連絡先と、認証のアカウント（アカウント ID）を持つ。アカウントは unit-account が正本で、
 * Unit をまたぐので ID だけで参照する（ADR-0002・ADR-0007）。
 */
@AggregateRoot
public class Customer {

    private final CustomerId id;
    private final long accountId;
    private final CustomerName name;
    private final String contact;

    private Customer(CustomerId id, long accountId, CustomerName name, String contact) {
        this.id = id;
        this.accountId = accountId;
        this.name = name;
        this.contact = contact;
    }

    /** 得意先を登録する。連絡先は任意で、200 文字以内。 */
    public static Customer register(long accountId, CustomerName name, String contact) {
        String normalized = contact == null || contact.isBlank() ? null : contact.strip();
        if (normalized != null && normalized.length() > 200) {
            throw new DomainViolation("contact", "連絡先は 200 文字以内で入力してください");
        }
        return new Customer(null, accountId, name, normalized);
    }

    /** 保存された得意先を復元する。 */
    public static Customer restore(CustomerId id, long accountId, CustomerName name, String contact) {
        return new Customer(id, accountId, name, contact);
    }

    /** 採番された ID を持つ得意先を返す。 */
    public Customer withId(CustomerId newId) {
        return new Customer(newId, accountId, name, contact);
    }

    public CustomerId id() {
        return id;
    }

    public long accountId() {
        return accountId;
    }

    public CustomerName name() {
        return name;
    }

    public String contact() {
        return contact;
    }
}
