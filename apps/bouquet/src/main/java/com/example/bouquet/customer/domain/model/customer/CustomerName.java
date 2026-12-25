package com.example.bouquet.customer.domain.model.customer;

import com.example.bouquet.customer.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.ValueObject;

/** 得意先の氏名。1〜100 文字。前後の空白は取り除く。 */
@ValueObject
public record CustomerName(String value) {

    public CustomerName {
        value = value == null ? "" : value.strip();
        if (value.isEmpty()) {
            throw new DomainViolation("name", "氏名を入力してください");
        }
        if (value.length() > 100) {
            throw new DomainViolation("name", "氏名は 100 文字以内で入力してください");
        }
    }
}
