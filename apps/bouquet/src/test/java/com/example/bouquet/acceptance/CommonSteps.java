package com.example.bouquet.acceptance;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.ja.前提;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;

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

    @Before
    public void 前にクリーンな状態にする() {
        clock.reset();
        在庫と発注を消す();
    }

    @After
    public void 後にクリーンな状態にする() {
        jdbc.execute("ALTER TABLE stk_lot DROP CONSTRAINT IF EXISTS ck_acceptance_probe");
        在庫と発注を消す();
        clock.reset();
    }

    private void 在庫と発注を消す() {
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
}
