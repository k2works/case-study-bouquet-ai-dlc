package com.example.bouquet.catalog.domain.model.product;

import com.example.bouquet.catalog.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.ValueObject;

/**
 * 商品名
 *
 * <p>前後の空白を除く。空は不可。100 文字まで。
 */
@ValueObject
public record ProductName(String value) {

    public static final int MAX_LENGTH = 100;

    public ProductName {
        value = value == null ? "" : value.strip();
        if (value.isEmpty()) {
            throw new DomainViolation("name", "商品名を入力してください");
        }
        if (value.length() > MAX_LENGTH) {
            throw new DomainViolation("name", "商品名は " + MAX_LENGTH + " 文字以内にしてください");
        }
    }
}
