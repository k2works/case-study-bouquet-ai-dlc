package com.example.bouquet.account.adapter.web;

import com.example.bouquet.account.adapter.security.AccountPrincipal;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * ログイン（1 段階目: ログイン ID とパスワード）
 *
 * <p>認証の処理そのものは Spring Security が行う。ここは画面を返すだけ。失敗の理由は、画面に出さない。
 */
@Controller
@PrimaryAdapter
public class LoginController {

    @GetMapping("/login")
    public String login() {
        Authentication current = SecurityContextHolder.getContext().getAuthentication();
        // 匿名の利用者も ROLE_ANONYMOUS を持つため、認証された利用者（AccountPrincipal）かどうかで見る
        boolean signedIn = current != null && current.getPrincipal() instanceof AccountPrincipal
                && current.getAuthorities().stream().anyMatch(a -> a.getAuthority().startsWith("ROLE_"));
        return signedIn ? "redirect:/" : "account/login";
    }
}
