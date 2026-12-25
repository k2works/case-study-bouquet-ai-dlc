package com.example.bouquet.acceptance;

import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 受入テスト（BDD）の Spring コンテキストの設定。ステップ定義はアプリケーションサービスを呼ぶ。
 */
@CucumberContextConfiguration
@SpringBootTest
public class CucumberSpringConfiguration {
}
