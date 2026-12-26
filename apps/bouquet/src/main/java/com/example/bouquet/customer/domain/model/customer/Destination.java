package com.example.bouquet.customer.domain.model.customer;

import com.example.bouquet.customer.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.ValueObject;

/**
 * 得意先が過去に使った届け先（氏名・住所・電話番号）。個人情報のため、文字列表現に値を出さない（NFR-S-05）。
 *
 * <p>注文の成立時に得意先へ保存し、次の注文でコピーして使う（US-15）。受注は届け先を複写して持つので、
 * ここから消しても過去の受注は変わらない（US-16）。同じ 3 つの値は、同じ届け先として 1 件にまとめる。
 */
@ValueObject
public record Destination(String name, String address, String phone) {

    public Destination {
        name = require(name, "destinationName", "届け先の氏名", 100);
        address = require(address, "destinationAddress", "届け先の住所", 300);
        phone = require(phone, "destinationPhone", "届け先の電話番号", 30);
    }

    private static String require(String value, String field, String label, int max) {
        String stripped = value == null ? "" : value.strip();
        if (stripped.isEmpty()) {
            throw new DomainViolation(field, label + "を入力してください");
        }
        if (stripped.length() > max) {
            throw new DomainViolation(field, label + "は " + max + " 文字以内で入力してください");
        }
        return stripped;
    }

    @Override
    public String toString() {
        return "Destination[****]";
    }
}
