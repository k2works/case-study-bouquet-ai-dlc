package com.example.bouquet.acceptance;

import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/**
 * 受入テスト（BDD）の Spring コンテキストの設定。ステップ定義は、画面（MockMvc）から DB（H2）まで通して確かめる。
 */
@CucumberContextConfiguration
@SpringBootTest
@AutoConfigureMockMvc
@Import(AcceptanceClockConfiguration.class)
public class CucumberSpringConfiguration {
}
