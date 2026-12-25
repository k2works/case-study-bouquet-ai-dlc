package com.example.bouquet.account.adapter.security;

import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.account.domain.model.account.OtpSecret;
import com.example.bouquet.account.domain.model.account.Role;
import com.example.bouquet.account.domain.model.account.Totp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.Clock;

/**
 * 開発・デモ環境の経営者のアカウントを、固定の資格情報と OTP 登録済みの状態で作る
 *
 * <p>{@link DemoLogin} が有効で、そのログイン ID のアカウントがないときだけ作る。起動のたびに DB が空になる環境で、
 * すぐに画面を試せるようにするための例外であり、本番では動かない。
 */
@Component
class DemoOwnerRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(DemoOwnerRunner.class);

    private final AccountService accounts;
    private final DemoLogin demo;
    private final Clock clock;

    DemoOwnerRunner(AccountService accounts, DemoLogin demo, Clock clock) {
        this.accounts = accounts;
        this.demo = demo;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!demo.enabled() || accounts.findAccountId(demo.loginId()).isPresent()) {
            return;
        }
        long id = accounts.register(demo.loginId(), demo.password(), Role.OWNER);
        // 登録は 1 つ前の時間枠のコードで行う。同じ枠のコードを使うと、使用済みとして、入力済みの現在のコードが拒まれる
        String code = Totp.code(new OtpSecret(demo.otpSecret()), Totp.stepOf(clock.instant()) - 1, 6);
        accounts.completeOtpEnrollment(id, demo.otpSecret(), code);
        LOG.info("開発・デモ用の経営者のアカウントを作成しました（ログイン ID: {}）", demo.loginId());
    }
}
