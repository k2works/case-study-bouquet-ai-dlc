package com.example.bouquet.customer.domain.model.customer;

import org.jmolecules.ddd.annotation.ValueObject;

import java.util.Locale;

/**
 * 得意先の検索条件。氏名と連絡先の部分一致（H8）。
 *
 * <p>電話の客は、氏名か電話番号を口にする。連絡先は自由記述なので、ハイフンや空白の有無で探せなくならないよう、
 * 比べるときはハイフンと空白（半角・全角）を除き、英字は大文字と小文字を区別しない。
 * 検索語が空（ハイフンや空白だけを含む）なら、すべての得意先に一致する。
 *
 * <p>一致の定義は、このクラスの {@link #matches} が正本である。SQL（永続化）は同じ定義で絞り込み、
 * 結合テストが両者を突き合わせて、ずれを検出する。
 */
@ValueObject
public record CustomerSearch(String keyword) {

    /** 一覧に返す件数の上限。 */
    public static final int LIMIT = 100;

    public CustomerSearch {
        keyword = keyword == null ? "" : keyword.strip();
    }

    public static CustomerSearch of(String keyword) {
        return new CustomerSearch(keyword);
    }

    /** 比べるために整えた検索語（ハイフン・空白を除き、小文字にする）。 */
    public String normalizedKeyword() {
        return normalize(keyword);
    }

    /** 条件がない（すべてに一致する）か。 */
    public boolean isBlank() {
        return normalizedKeyword().isEmpty();
    }

    public boolean matches(Customer customer) {
        if (isBlank()) {
            return true;
        }
        String wanted = normalizedKeyword();
        return normalize(customer.name().value()).contains(wanted)
                || (customer.contact() != null && normalize(customer.contact()).contains(wanted));
    }

    /** ハイフン（半角・全角など）と空白（半角・全角）を除き、小文字にする。SQL の整え方と同じにする。 */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (!IGNORED_CHARS.contains(String.valueOf(c))) {
                sb.append(c);
            }
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    /** 比較で無視する文字（SQL の REPLACE と同じ集合）。 */
    public static final java.util.List<String> IGNORED_CHARS = java.util.List.of(" ", "\u3000", "-", "\uFF0D");

}
