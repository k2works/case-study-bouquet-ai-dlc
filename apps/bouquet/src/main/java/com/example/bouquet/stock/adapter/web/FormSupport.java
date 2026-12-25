package com.example.bouquet.stock.adapter.web;

import com.example.bouquet.stock.domain.model.DomainViolation;
import org.springframework.validation.BindingResult;

/**
 * 画面の入力の検査の補助
 *
 * <p>入力は文字列で受け、誤りの文言はドメインが持つ。業務ルール違反は、入力の項目に紐づけて記録する。
 */
final class FormSupport {

    private FormSupport() {
    }

    static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    /** 業務ルール違反を、入力の項目に紐づけて記録する。項目がなければ画面全体の誤りにする。 */
    static void record(BindingResult errors, DomainViolation violation) {
        if (errors.getFieldType(violation.field()) != null) {
            errors.rejectValue(violation.field(), "violation", violation.getMessage());
        } else {
            errors.reject("violation", violation.getMessage());
        }
    }
}
