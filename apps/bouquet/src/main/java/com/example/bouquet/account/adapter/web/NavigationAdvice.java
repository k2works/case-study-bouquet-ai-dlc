package com.example.bouquet.account.adapter.web;

import com.example.bouquet.account.adapter.security.AccountPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * 画面のナビゲーション用に、ログイン中の利用者を渡す
 *
 * <p>メニューは、ロールで出し分ける。出し分けは見た目だけで、アクセスの制限は SecurityConfig が行う。
 */
@ControllerAdvice
public class NavigationAdvice {

    @ModelAttribute("currentRole")
    public String currentRole() {
        return principal() == null ? null : principal().role().name();
    }

    @ModelAttribute("currentLoginId")
    public String currentLoginId() {
        return principal() == null ? null : principal().loginId();
    }

    private static AccountPrincipal principal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AccountPrincipal principal
                && authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().startsWith("ROLE_"))) {
            return principal;
        }
        return null;
    }
}
