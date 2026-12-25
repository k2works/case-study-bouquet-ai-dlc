package com.example.bouquet.procurement.domain.model;

/**
 * 業務ルール違反
 *
 * <p>どの項目が違反したかを {@link #field()} で示す。画面は、この項目名で誤りを表示する。
 */
public class DomainViolation extends RuntimeException {

    private final String field;

    public DomainViolation(String field, String message) {
        super(message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
