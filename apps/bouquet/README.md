# bouquet

フラワーショップ「フレール・メモワール」の WEB ショップです。得意先が花束を注文し、スタッフが受注を確かめます。

- 動かし方、確かめ方、データベースの操作は、[アプリケーション開発環境セットアップ手順書](../../docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md) を見てください。
- 今できるのは、最初に通す版（U1）の範囲です。単品と花束の登録、会員登録、ログイン、注文、受注一覧までです。

## まとまり

Java のパッケージの元は `com.bouquet` です。ほかのまとまりは、公開された入口（`screen`、`parts`）だけを使います。境目は `ModuleBoundaryTest` が確かめます。

| まとまり | 役割 | 持つ表 |
| :--- | :--- | :--- |
| `shared` | 結果と断りの形、操作者、日本時間の時計、入力の検査、入口の共通の処理 | なし |
| `accounts` | 得意先とスタッフ、ログイン、操作者の確認 | `accounts` |
| `catalog` | 単品、花束、日数の計算 | `catalog` |
| `ordering` | 注文の確認と確定、受注の一覧 | `ordering` |
| `storefront` | 得意先向けの画面 | なし |
| `staffconsole` | スタッフ向けの画面 | なし |
| `web` | 使ってよいアドレス、CSRF、応答の見出し、ログ、失敗の画面 | なし |

## 条件と、コードとテストの対応（U1）

テストは `src/test/java/com/bouquet/`（部品とデータベース）と `src/e2eTest/java/com/bouquet/`（画面からの通し）にあります。下の表ではクラスの名前だけを書きます。

### 受入条件

| 受入条件 | コード | テスト |
| :--- | :--- | :--- |
| AC1.1.1 単品を登録する | `catalog`、`ItemsController` | `MainFlowTest`、`CatalogRulesTest`、`ScreenTest` |
| AC1.3.1 花束を登録する | `catalog`、`BouquetsController` | `MainFlowTest`、`CatalogRulesTest`、`ScreenBehaviorTest` |
| AC2.1.1 販売中の花束を見る | `ProductsController` | `MainFlowTest`、`CatalogStoreTest` |
| AC2.1.2 写真の代わりの表示 | `templates/storefront/products.html` | `ScreenTest` |
| AC2.2.1 会員登録をする | `accounts`、`CustomerLoginController` | `MainFlowTest`、`AccountsScreenTest` |
| AC2.2.6 パスワードを元の文字で残さない | `PasswordHasher` | `AccountsScreenTest`、`PasswordHasherTest` |
| AC2.3.1 ログインして注文へ戻る | `CustomerLoginController`、`BouquetChoice` | `AccessTest`、`ScreenTest` |
| AC2.4.6 支払いの説明 | `templates/storefront/parts.html` | `MainFlowTest`、`ScreenTest` |
| AC2.5.1 注文を確定する | `ordering`、`OrderController` | `MainFlowTest`、`OrderingRulesTest` |
| AC3.1.1 受注一覧 | `OrdersController` | `MainFlowTest`、`OrderingStoreTest` |
| AC5.1.1 スタッフのログイン | `accounts`、`StaffLoginController` | `MainFlowTest`、`ScreenTest` |
| AC5.2.3 役割ごとに使える機能（U1 の分） | 各部品の入口、`StaffPages` | `PermissionTableTest`、`AccessTest` |
| AC5.2.4 ほかの人の情報を見せない（U1 の分） | `ordering`、`StaffPages` | `AccessTest`、`OrderingRulesTest` |

### 業務の決まり

| 決まり | コード | テスト |
| :--- | :--- | :--- |
| BR1.1 入力の検査 | `InputCheck` | `InputCheckTest`、`CatalogRulesTest`、`OrderingRulesTest` |
| BR1.2 途中で失敗したら残さない | `Entrance` | `EntranceTest`、`FaultTest` |
| BR1.3 今日は 1 回だけ求める | `JapanClock` | `JapanClockTest`、`OrderingRulesTest` |
| BR1.4 ログとアドレスに個人情報を出さない | `Entrance`、`RequestLogFilter` | `PrivacyTest` |
| BR1.5 想定外の故障を残す | `Entrance`、`ErrorPageController` | `EntranceTest`、`FaultTest` |
| BR2.1〜BR2.3 会員登録、重なり、パスワード | `accounts` | `AccountsScreenTest`、`FaultTest` |
| BR2.4、BR2.5 ログインと入れ替え | `accounts`、`LoginCookies` | `AccountsScreenTest`、`WebSecurityTest` |
| BR3.1、BR3.2 単品と花束の登録 | `catalog` | `CatalogRulesTest`、`CatalogSchemaTest` |
| BR3.3 商品一覧 | `catalog`、`ProductsController` | `CatalogStoreTest`、`MainFlowTest` |
| BR3.4、BR3.5 日数の計算 | `Item`、`catalog` | `ItemTest`、`CatalogRulesTest` |
| BR4.1 ログインの後に注文へ戻る | `BouquetChoice` | `ScreenTest`、`AccessTest` |
| BR4.2 支払いの説明 | `templates/storefront/parts.html` | `MainFlowTest` |
| BR4.3、BR4.4 確定用の番号 | `ordering` | `OrderingRulesTest` |
| BR4.5〜BR4.7 受注の作成、写し、注文番号 | `ordering` | `OrderingRulesTest`、`OrderingStoreTest`、`OrderNumberTest` |
| BR4.8 注文の完了 | `OrderController` | `MainFlowTest`、`ScreenTest` |
| BR4.9 受注一覧 | `ordering` | `OrderingStoreTest`、`MainFlowTest` |
| BR5.1 使える人を毎回確かめる | 各部品の入口、`OperatorCheck` | `OperatorCheckTest`、`PermissionTableTest` |
| BR5.2 断られた人の行き先 | `StorefrontPages`、`StaffPages` | `PermissionTableTest`、`AccessTest` |
| BR5.3 部品用の入口を分ける | `parts` のパッケージ | `ModuleBoundaryTest` |
| BR5.4 ほかの得意先の注文 | `ordering` | `OrderingRulesTest`、`AccessTest` |
| BR6.1、BR6.2 メニューと最初の画面 | `StaffMenu` | `ScreenTest` |
| BR7.1、BR7.2 開発用の初期データ | `StaffSeeder` | `StaffSeederTest`、`SeedCommandTest` |

### 非機能の条件

| 条件 | 満たし方 | 確かめ方 |
| :--- | :--- | :--- |
| NFR1.1、NFR1.2 95% が 1 秒以内 | 1 画面の問い合わせを少なくする | `SpeedTest`（`measureSpeed`。普段のテストと CI には入らない） |
| NFR1.3 メモリーだけに置かない | ログインの状態と確定用の番号を表に置く | `OutageTest`、`WebSecurityTest` |
| NFR1.4 問い合わせの回数 | 一覧用の型で 1 回で読む | `CatalogStoreTest`、`OrderingStoreTest` |
| NFR1.5 索引 | 主キーと重なりなしの決まり | `db/migration/` の SQL |
| NFR2.1、NFR2.3 WCAG 2.1 AA、誤りの読み上げ | `templates/web/parts.html` の共通の部品 | `AccessibilityTest`（axe） |
| NFR2.2 キーボードだけの操作 | リンク、ボタン、入力欄だけで作る | `MainFlowTest` |
| NFR3.1 横スクロールなし | `static/app.css` | `AccessibilityTest` |
| NFR3.2 Chromium | Playwright | 画面からのテスト全部 |
| NFR4.1〜NFR4.4 パスワードとログインの番号 | `PasswordHasher`、`SessionTokens` | `PasswordHasherTest`、`SessionTokensTest`、`AccountsScreenTest` |
| NFR4.5 Cookie | `CookieSettings`、`LoginCookies` | `WebSecurityTest`、`StartupSettingsTest` |
| NFR4.6 初期データのパスワード | `StaffSeeder`、`createLocalSettings` の操作 | `StaffSeederTest` |
| NFR5.1、NFR5.2 許可の表 | 各部品の入口、`AllowedAddresses` | `PermissionTableTest` |
| NFR5.3 ない注文と同じ見え方 | `OrderController` | `ScreenTest`、`AccessTest` |
| NFR5.4 部品用の入口 | `parts` のパッケージ | `ModuleBoundaryTest` |
| NFR5.5 CSRF | `WebSecurityConfiguration` | `WebSecurityTest` |
| NFR5.6 長さと大きさ | `InputCheck`、`Limits` | `InputCheckTest`、各 `SchemaTest`、`PrivacyTest` |
| NFR5.7 文字を命令として動かさない | CSP、`th:text` | `ScreenTest`、`SourceRulesTest`、`WebSecurityTest`、`MainFlowTest` |
| NFR5.8 SQL と値を分ける | Spring Data JDBC と値の引き渡し | `CatalogRulesTest` |
| NFR6.1、NFR6.2 ログとアドレス | `RequestLogFilter`、`logback-spring.xml` | `PrivacyTest` |
| NFR6.3 パソコンの中だけ | `application.yml`、`compose.yaml` | `StartupSettingsTest`、手順書どおりに動かして確認 |
| NFR6.4 画面を残させない | `ResponseHeaders` | `WebSecurityTest` |
| NFR6.5 例用の値だけ | テストと初期データ | コードの確認 |
| NFR7.1 個人情報の置き場 | 表の分け方 | `MigrationTest` |
| NFR8.1、NFR8.2 途中の失敗、同時の登録 | `Entrance`、重なりなしの決まり | `FaultTest` |
| NFR8.3 同時の 20 件の注文 | `ordering.order_number_seq` | `OrderingStoreTest` |
| NFR8.4、NFR8.5 入れ直しと、データベースの停止 | 表に置く、つなぐ時間の上限 | `OutageTest` |
| NFR8.6 表の作り直し | `db/migration/` の番号付きの SQL | `MigrationTest` |
| NFR9.1 日本時間 | `JapanClock` | `JapanClockTest`、Checkstyle |
| NFR9.2 円の整数 | `integer` の列と `int` | `CatalogSchemaTest` |
| NFR10.1〜NFR10.3、NFR10.5 ログと失敗の画面 | `Entrance`、`RequestLogFilter`、`ErrorPageController` | `FaultTest`、`EntranceTest`、`PrivacyTest` |
| NFR10.4 使えるかの入口 | `HealthController` | `OutageTest` |
| NFR11.1 カバレッジ 80% 以上 | `build.gradle.kts` の JaCoCo の設定 | `verifyAll` |
| NFR11.2 警告 0 件、複雑度 10 以下 | コンパイラー、Checkstyle、ESLint の設定 | `verifyAll` |
| NFR11.3 まとまりの境目 | パッケージの分け方 | `ModuleBoundaryTest`、`SourceRulesTest` |
| NFR11.4 1 つの操作で確かめる | `verifyAll`、`.github/workflows/bouquet-ci.yml` | 手元で実行。CI は最初の Pull Request で確認 |
| NFR11.5 版の固定 | Gradle の固定ファイル、`package-lock.json` | `verifyAll` |
