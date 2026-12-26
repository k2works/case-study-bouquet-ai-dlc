package com.example.bouquet.acceptance;

import com.example.bouquet.account.adapter.security.LoginAttemptLimiter;
import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.ja.前提;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 複数の機能で共通のステップ定義と、シナリオの前後の後始末
 *
 * <p>同じ JVM の H2 を使う、ほかのテストにデータを残さない。
 */
public class CommonSteps {

    @Autowired
    AcceptanceClock clock;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    LoginAttemptLimiter limiter;

    @Before
    public void 前にクリーンな状態にする() {
        clock.reset();
        limiter.reset();
        在庫と発注を消す();
    }

    @After
    public void 後にクリーンな状態にする() {
        jdbc.execute("ALTER TABLE stk_lot DROP CONSTRAINT IF EXISTS ck_acceptance_probe");
        在庫と発注を消す();
        clock.reset();
        limiter.reset();
    }

    private void 在庫と発注を消す() {
        // 受注・得意先・アカウントは、Unit をまたぐ外部キーがないため、順序によらず消せる
        jdbc.update("DELETE FROM dch_date_change_request");
        jdbc.update("DELETE FROM shp_shipment");
        jdbc.update("DELETE FROM ord_order_line");
        jdbc.update("DELETE FROM ord_order");
        jdbc.update("DELETE FROM cus_destination");
        jdbc.update("DELETE FROM cus_customer");
        jdbc.update("DELETE FROM acc_recovery_code");
        jdbc.update("DELETE FROM acc_audit_log");
        jdbc.update("DELETE FROM acc_account");
        jdbc.update("DELETE FROM stk_disposal");
        jdbc.update("DELETE FROM stk_lot");
        jdbc.update("DELETE FROM stk_expected_arrival");
        jdbc.update("DELETE FROM stk_reservation");
        jdbc.update("DELETE FROM stk_item_stock");
        jdbc.update("DELETE FROM prc_arrival");
        jdbc.update("DELETE FROM prc_purchase_order");
    }

    @前提("^今日は (\\d{4}-\\d{2}-\\d{2}) である$")
    public void 今日は(String date) {
        clock.setToday(LocalDate.parse(date));
    }

    @前提("^今日は (\\d{4}-\\d{2}-\\d{2}) の (\\d{2}:\\d{2}) である$")
    public void 今日は時刻つき(String date, String time) {
        clock.setNow(LocalDateTime.of(LocalDate.parse(date), LocalTime.parse(time)));
    }
}
