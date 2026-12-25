package com.example.bouquet;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class ApplicationTests {

    // 一時的に無効にしている。リポジトリの実装（永続化のアダプター。Bolt 1 ステップ 9）が入ると、
    // CatalogService の依存が満たされる。ステップ 9 で有効に戻す。
    @Disabled("Bolt 1 ステップ 9 で永続化のアダプターが入るまで")
    @Test
    void contextLoads() {
    }
}
