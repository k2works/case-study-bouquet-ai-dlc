package com.example.bouquet.account.adapter.web;

import com.example.bouquet.account.adapter.security.AccountPrincipal;
import com.example.bouquet.account.adapter.security.DemoLogin;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * 開発・デモ環境のログイン画面に、入力済みの値を渡す
 *
 * <p>{@link DemoLogin} が有効なときだけ値を渡す。認証コードは、パスワードを確認済みのデモのアカウントにだけ渡す。
 */
@ControllerAdvice(assignableTypes = {LoginController.class, OtpController.class})
class DemoLoginAdvice {

    private final ObjectProvider<DemoLogin> demoLogin;

    DemoLoginAdvice(ObjectProvider<DemoLogin> demoLogin) {
        this.demoLogin = demoLogin;
    }

    @ModelAttribute
    void prefill(Model model, @AuthenticationPrincipal AccountPrincipal principal) {
        DemoLogin demo = demoLogin.getIfAvailable();
        if (demo == null || !demo.enabled()) {
            return;
        }
        model.addAttribute("demoLoginId", demo.loginId());
        model.addAttribute("demoPassword", demo.password());
        if (principal != null && demo.isDemoAccount(principal.loginId())) {
            demo.currentCode().ifPresent(code -> model.addAttribute("demoCode", code));
        }
    }
}
