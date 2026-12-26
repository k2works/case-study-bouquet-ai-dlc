package com.example.bouquet.zzzprobe;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

/** 一時の調査用（コミットしない）。全テストの最後に、共有 DB に残った得意先を出す。 */
@SpringBootTest
class LeakProbeTest {
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 残っている得意先を出す() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT customer_id, name, contact, account_id FROM cus_customer ORDER BY customer_id");
        System.out.println("LEAKPROBE count=" + rows.size());
        rows.forEach(r -> System.out.println("LEAKPROBE " + r));
        org.assertj.core.api.Assertions.assertThat(rows).as("残っている得意先").isEmpty();
    }
}
