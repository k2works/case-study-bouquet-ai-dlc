package com.example.bouquet.procurement.adapter.web;

import com.example.bouquet.procurement.domain.model.DomainViolation;
import org.springframework.validation.BindingResult;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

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

    /** 整数にする。整数でなければ null。 */
    static Integer toInt(String text) {
        try {
            return isBlank(text) ? null : Integer.valueOf(text.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static Long toLong(String text) {
        try {
            return isBlank(text) ? null : Long.valueOf(text.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 日付（yyyy-MM-dd）にする。形式が誤りなら null。 */
    static LocalDate toDate(String text) {
        try {
            return isBlank(text) ? null : LocalDate.parse(text.strip());
        } catch (DateTimeParseException e) {
            return null;
        }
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
