package com.example.bouquet.customer.adapter.persistence;

import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

/** 得意先リポジトリの結合テスト（H2。PostgreSQL 互換モード）。マイグレーション（V6 まで）が適用された DB に対して実行する。 */
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MyBatisCustomerRepository.class)
class CustomerRepositoryTest extends CustomerRepositoryScenarios {

    @org.springframework.beans.factory.annotation.Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    /** 共有の H2 に残ったデータは、ほかのテストを壊す（Bolt 3 の学び）。自分が作った得意先・届け先を消す。 */
    @org.junit.jupiter.api.AfterEach
    void 作ったデータを消す() {
        jdbc.update("DELETE FROM cus_destination");
        jdbc.update("DELETE FROM cus_customer");
    }
}
