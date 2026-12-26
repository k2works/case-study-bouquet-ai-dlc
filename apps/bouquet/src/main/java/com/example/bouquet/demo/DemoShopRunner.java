package com.example.bouquet.demo;

import com.example.bouquet.account.adapter.security.DemoLogin;
import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.customer.application.CustomerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 開発・デモ環境の顧客（demo-shop）を、認証コード登録済みの状態で作る
 *
 * <p>{@link DemoLogin} が有効で顧客のログイン ID が設定され、そのアカウントがないときだけ作る。ログイン画面の
 * 「顧客として試す」から、顧客向けの商品一覧・注文・注文履歴を、すぐに確かめられる。資格情報は開発・デモ専用の公開の値で、
 * 本番（prod）では {@link DemoLogin} が有効にならないため動かない。
 */
@Component
class DemoShopRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(DemoShopRunner.class);

    private final CustomerService customers;
    private final AccountService accounts;
    private final DemoLogin demo;

    DemoShopRunner(CustomerService customers, AccountService accounts, DemoLogin demo) {
        this.customers = customers;
        this.accounts = accounts;
        this.demo = demo;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!demo.shopEnabled() || accounts.findAccountId(demo.shopLoginId()).isPresent()) {
            return;
        }
        customers.register("デモ ショップ", demo.shopLoginId(), demo.shopPassword(), "demo-shop@example.com");
        long accountId = accounts.findAccountId(demo.shopLoginId()).orElseThrow();
        demo.enrollOtp(accounts, accountId);
        LOG.info("開発・デモ用の顧客のアカウントを作成しました（ログイン ID: {}）", demo.shopLoginId());
    }
}
