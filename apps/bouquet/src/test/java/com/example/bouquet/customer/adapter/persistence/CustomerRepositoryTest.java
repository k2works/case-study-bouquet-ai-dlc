package com.example.bouquet.customer.adapter.persistence;

import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

/** 得意先リポジトリの結合テスト（H2。PostgreSQL 互換モード）。マイグレーション（V6 まで）が適用された DB に対して実行する。 */
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MyBatisCustomerRepository.class)
class CustomerRepositoryTest extends CustomerRepositoryScenarios {
}
