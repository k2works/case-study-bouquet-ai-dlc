package com.example.bouquet.order.domain.model.order;

import com.example.bouquet.order.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.ValueObject;

/** 届け先（氏名・住所・電話番号）。個人情報のため、文字列表現に値を出さない（NFR-S-05）。 */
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
