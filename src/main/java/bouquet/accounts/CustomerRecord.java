package bouquet.accounts;

import org.jspecify.annotations.Nullable;

/**
 * 社内の画面（S9）に示す得意先。パスワードの情報は含めない。
 *
 * @param version 仮のパスワードを出すときに渡す版
 */
public record CustomerRecord(
    String customerId,
    @Nullable String name,
    @Nullable String email,
    boolean isActive,
    boolean isAnonymized,
    int version) {}
