package com.example.bouquet.datechange.domain.model.request;

import org.jmolecules.ddd.annotation.ValueObject;

/** 申込の状態。申込中から、確定か不可に一度だけ進む（終端）。 */
@ValueObject
public enum RequestStatus {
    REQUESTED("申込中"),
    CONFIRMED("確定"),
    REJECTED("不可");

    private final String label;

    RequestStatus(String label) {
        this.label = label;
    }

    /** 画面に出す名前。 */
    public String label() {
        return label;
    }
}
