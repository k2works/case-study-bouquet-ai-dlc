package com.example.bouquet.catalog.adapter.web;

import com.example.bouquet.catalog.domain.model.DomainViolation;
import org.springframework.validation.BindingResult;

import java.util.function.Supplier;

/**
 * 画面の入力の検査の補助
 *
 * <p>入力は文字列で受け、ドメインの値オブジェクトで検査する。誤りの文言は、ドメインが持つ。
 */
final class FormSupport {

    private FormSupport() {
    }

    /** 文字列を整数にする。整数でなければ、ドメインの検査で必ず拒否される値（下限未満）を返す。 */
    static int toInt(String text, int invalid) {
        if (text == null) {
            return invalid;
        }
        try {
            return Integer.parseInt(text.strip());
        } catch (NumberFormatException e) {
            return invalid;
        }
    }

    static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    /** 検査を実行し、業務ルール違反なら、項目の誤りとして記録する。誤りがなければ true。 */
    static boolean check(BindingResult errors, Runnable validation) {
        try {
            validation.run();
            return true;
        } catch (DomainViolation e) {
            record(errors, e);
            return false;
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

    static <T> T value(Supplier<T> supplier) {
        return supplier.get();
    }
}
