package com.example.bouquet.acceptance;

import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 受入テスト（BDD）の Spring コンテキストの設定。ステップ定義は、画面（MockMvc）から DB（H2）まで通して確かめる。
 */
@CucumberContextConfiguration
@SpringBootTest
@AutoConfigureMockMvc
@Import({AcceptanceClockConfiguration.class, CucumberSpringConfiguration.AuthenticatedByDefault.class})
public class CucumberSpringConfiguration {

    /**
     * 既存の機能（カタログ・在庫・発注）のシナリオは、画面の操作を経営者として行う。
     * 認証・認可そのもののシナリオは、この既定を使わない（ログインの画面から通す）。
     */
    @TestConfiguration
    static class AuthenticatedByDefault {

        @Bean
        MockMvcBuilderCustomizer ownerByDefault() {
            return builder -> builder.defaultRequest(get("/")
                    .with(user("acceptance-owner").roles("OWNER")).with(csrf()));
        }
    }
}
