package com.example.bouquet.account.adapter.web;

import com.example.bouquet.account.adapter.security.AccountPrincipal;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** ログイン後の入口。ロールごとの最初の画面へ案内する。 */
@Controller
@PrimaryAdapter
public class HomeController {

    @GetMapping("/")
    public String home(@AuthenticationPrincipal AccountPrincipal principal) {
        return "redirect:" + switch (principal.role()) {
            case CUSTOMER -> "/shop/products";
            case ORDER_STAFF -> "/admin/orders";
            case PROCUREMENT_STAFF, FLORIST -> "/admin/stock";
            case OWNER -> "/admin/orders";
        };
    }
}
