package bouquet.accounts;

import org.jspecify.annotations.Nullable;

/**
 * 画面に示す得意先の氏名（K2 の getCustomerNames）。
 *
 * @param name 個人情報を消した後は null
 */
public record CustomerName(String customerId, @Nullable String name, boolean isAnonymized) {}
