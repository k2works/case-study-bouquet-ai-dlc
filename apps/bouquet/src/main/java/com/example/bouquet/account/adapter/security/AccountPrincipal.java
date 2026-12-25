package com.example.bouquet.account.adapter.security;

import com.example.bouquet.account.domain.model.account.Role;

import java.io.Serializable;
import java.security.Principal;

/**
 * 認証された利用者
 *
 * <p>セッションに持つ。パスワードや秘密鍵は持たない。
 */
public record AccountPrincipal(long accountId, String loginId, Role role, boolean otpEnabled)
        implements Serializable, Principal {

    /** パスワードだけが確認された状態（OTP の確認前）を示す権限。この権限だけでは、業務の画面に入れない。 */
    public static final String PRE_AUTH = "PRE_AUTH";

    /** 認証された名前はログイン ID。他の Unit は、この型を知らずに、{@code Principal#getName()} でログイン ID を得る。 */
    @Override
    public String getName() {
        return loginId;
    }
}
