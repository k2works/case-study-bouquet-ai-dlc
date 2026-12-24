# bouquet

フラワーショップ「フレール・メモワール」の WEB ショップです。得意先が花束を注文し、スタッフが受注を確かめます。

- 動かし方、確かめ方、データベースの操作は、[アプリケーション開発環境セットアップ手順書](../../docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md) を見てください。
- 今できるのは、最初に通す版（U1）、アカウントと役割（U2）、商品の管理（U3）の範囲です。
  - U1：単品と花束の登録、会員登録、ログイン、注文、受注一覧
  - U2：5 回の失敗での 15 分の停止、2 時間の期限と延長、ログアウト、欄ごとの誤り、開こうとした画面への戻り、役割ごとのメニュー
  - U3：単品と花束の修正、花束の一覧、販売の停止と再開、欄と行ごとの誤り、ほかの人が先に更新したときの知らせ、表の変更が止まったときに商品を直す操作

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
| AC2.3.1 ログインして注文へ戻る | `CustomerLoginController`、`ReturnAddresses` | `AccessTest`、`ScreenTest` |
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
| BR4.1 ログインの後に注文へ戻る（U2 の BR10.6 で広げた） | `ReturnAddresses` | `ScreenTest`、`AccessTest` |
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
| NFR4.6 初期データのパスワード | `StaffSeeder`、`createLocalSettings` の操作 | `StaffSeederTest`、`LocalSettingsTest` |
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

## 条件と、コードとテストの対応（U2）

### 受入条件

| 受入条件 | コード | テスト |
| :--- | :--- | :--- |
| AC2.2.2 大文字違いの登録済みアドレスを断る | `RegistrationSteps` | `RegistrationErrorsTest`、`AccountsScreenTest` |
| AC2.2.3 形の誤りと短いパスワードを、欄に示す | `RegistrationSteps`、`FieldErrors` | `RegistrationErrorsTest`、`RegistrationTest` |
| AC2.2.4 利用目的を出す | `templates/storefront/register.html` | `RegistrationErrorsTest` |
| AC2.2.5 空の欄を、欄に示す | `RegistrationSteps`、`FieldErrors` | `RegistrationErrorsTest`、`RegistrationTest` |
| AC2.3.2 どちらの誤りも同じ文章 | `LoginSteps`、`Alert` | `LoginProtectionTest`、`ScreenTest` |
| AC2.3.3 5 回の失敗で 15 分止まる | `LoginSteps`、`LoginFailureStore` | `LoginScreenTest`、`LoginProtectionTest` |
| AC2.3.4 ログアウトの後はログインの画面 | `SessionScreenService`、`CustomerLoginController` | `LoginScreenTest`、`SessionEndpointTest` |
| AC2.3.5 2 時間たつとログインの画面 | `SessionGuard` | `LoginReturnTest`、`SessionExpiryTest` |
| AC2.3.6 成功すると数え直す | `LoginOpener`、`LoginFailures` | `LoginProtectionTest` |
| AC2.3.7 5 分前に知らせ、延ばせる | `SessionWatch`、`static/app.js` | `SessionNoticeTest` |
| AC5.1.2 停止されたスタッフを断る | `LoginAccounts`、`LoginSteps` | `LoginProtectionTest` |
| AC5.1.3 スタッフのログアウトと期限 | `SessionGuard`、`StaffLoginController` | `LoginScreenTest`、`LoginReturnTest` |
| AC5.1.4 スタッフも 5 回で 15 分止まる | `LoginSteps`、`LoginFailureStore` | `LoginProtectionTest` |
| AC5.1.5 スタッフも同じ文章 | `StaffLoginController`、`Alert` | `LoginProtectionTest`、`ScreenTest` |
| AC5.1.6 延ばしても、入れかけの内容が残る | `static/app.js` | `SessionNoticeTest` |
| AC5.2.1 役割で使えない画面 | `StaffPages`、`templates/staff/unavailable.html` | `RoleMenuTest`、`RoleScreenTest` |
| AC5.2.4 得意先はスタッフの画面を開けない | `StaffPages` | `RoleMenuTest`、`PermissionTableTest`、`AccessTest` |

### 業務の決まり

| 決まり | コード | テスト |
| :--- | :--- | :--- |
| BR8.1 欄ごとの理由と直し方 | `RegistrationSteps`、`AccountField`、`FieldErrors` | `FieldErrorsTest`、`RegistrationTest`、`RegistrationErrorsTest` |
| BR8.2 登録済みならログインを案内 | `RegistrationSteps`、`templates/storefront/register.html` | `RegistrationErrorsTest`、`ScreenTest` |
| BR8.3 利用目的 | `templates/storefront/register.html` | `RegistrationErrorsTest` |
| BR9.1、BR9.3 5 回で 15 分の停止と、数え直し | `LoginRules`、`LoginFailureStore` | `LoginProtectionTest`、`LoginFailureStoreTest` |
| BR9.2、BR9.4、BR9.5 登録の有無やスタッフの停止を知らせない | `LoginSteps`、`LoginAccounts` | `LoginProtectionTest` |
| BR9.6 断った後も記録を残す | `Entrance` の段に分けた入口 | `RefusalRecordsTest`、`EntranceFormsTest` |
| BR10.1、BR10.2 2 時間の期限と、操作のたびの更新 | `SessionGuard`、`LoginSessionStore` | `SessionExpiryTest`、`ScreenExpiryTest` |
| BR10.3〜BR10.5 知らせ、延長、移動 | `SessionController`、`SessionWatch`、`static/app.js` | `SessionNoticeTest`、`SessionEndpointTest` |
| BR10.6 開こうとした画面へ戻る | `ReturnAddresses` | `ReturnAddressesTest`、`LoginReturnTest` |
| BR10.7 古い記録を消す | `OldRecordCleaner` | `LoginProtectionTest`、`LoginFailureStoreTest`、`LoginStateStoreTest` |
| BR11.1 どの画面からもログアウト | `templates/storefront/frame.html`、`templates/staff/frame.html` | `LoginScreenTest`、`SessionEndpointTest` |
| BR11.2 ボタンで送ったときだけ受け付ける | `SessionController`、`WebSecurityConfiguration` | `SessionEndpointTest` |
| BR12.1、BR12.3 役割ごとのメニューと最初の画面 | `StaffMenu` | `RoleScreenTest`、`RoleMenuTest` |
| BR12.2、BR12.4 使えない画面と、種類の違う人 | `StaffPages` | `RoleScreenTest`、`PermissionTableTest`、`RoleMenuTest` |
| BR12.5 停止されたスタッフ | `SessionGuard` | `SessionExpiryTest`、`RoleScreenTest` |

### 非機能の条件

| 条件 | 満たし方 | 確かめ方 |
| :--- | :--- | :--- |
| NFR1.6、NFR1.7 95% が 1 秒以内 | 増やす命令を少なくする | `SpeedTest`（`measureSpeed`） |
| NFR1.8 期限の書き込みは 1 回まで | `LoginSessionStore` | `ScreenExpiryTest`、`SessionExpiryTest` |
| NFR1.9 プログラムを 2 つ動かしても 5 回 | 回数と停止を表に置く | `OutageTest` |
| NFR1.10 制約と索引 | `V4__login_protection.sql` | `LoginProtectionSchemaTest` |
| NFR1.11 並んでもほかの人を待たせない | `HashingSlots`、接続を持たない計算 | `LoginProtectionTest`、`HashingSlotsTest` |
| NFR2.4 WCAG 2.1 AA | `templates/web/parts.html` | `AccountScreensAccessibilityTest`（axe） |
| NFR2.5、NFR2.6 知らせと移動 | `static/app.js` | `SessionNoticeTest` |
| NFR2.7 誤りと欄の結び付き | `templates/web/parts.html` | `RegistrationErrorsTest` |
| NFR3.3 横スクロールなし | `static/app.css` | `AccountScreensAccessibilityTest` |
| NFR4.7、NFR4.8 停止と、同時の 10 件 | `LoginFailureStore` | `LoginProtectionTest`、`LoginFailureStoreTest` |
| NFR4.9 登録の有無で変わらない | `LoginSteps` | `LoginProtectionTest` |
| NFR4.10 アドレスを HMAC にして保存 | `EmailKeys` | `EmailKeysTest`、`LoginProtectionTest` |
| NFR4.11 鍵の作り方と、ないときの停止 | `createLocalSettings` の操作、`EmailKeys` | `LocalSettingsTest`、`EmailKeysTest` |
| NFR4.12 ちょうど 2 時間 | `SessionGuard` | `SessionExpiryTest` |
| NFR4.13 ログアウトした番号は使えない | `SessionScreenService` | `SessionExpiryTest`、`AccountsScreenTest` |
| NFR4.14 長すぎる値は計算しない | `LoginSteps` | `LoginProtectionTest` |
| NFR5.9 許可の表 | 各部品の入口、`SessionGuard` | `PermissionTableTest` |
| NFR5.10 役割と停止は次の操作から | `SessionGuard` | `SessionExpiryTest`、`RoleScreenTest` |
| NFR5.11 戻り先は表にあるものだけ | `ReturnAddresses` | `ReturnAddressesTest` |
| NFR5.12 送信と印だけで受け付ける | `WebSecurityConfiguration` | `SessionEndpointTest` |
| NFR5.13 S-13 に元の内容を出さない | `StaffPages` | `RoleScreenTest` |
| NFR6.6 ログとアドレスに出さない | `EventLog`、`Entrance` | `PrivacyTest` |
| NFR6.7 戻っても前の内容を出さない | `static/app.js` | `LoginScreenTest`、`SessionNoticeTest` |
| NFR6.8 利用目的をボタンより前に | `templates/storefront/register.html` | `RegistrationErrorsTest` |
| NFR6.9 24 時間たった記録を消す | `OldRecordCleaner` | `LoginProtectionTest`、`LoginStateStoreTest` |
| NFR7.2 失敗の記録を 1 件だけ消せる | `LoginFailureStore` | `LoginFailureStoreTest`、`LoginProtectionTest` |
| NFR8.7 断ったときに残るもの | `Entrance`、`SessionGuard` | `RefusalRecordsTest` |
| NFR8.8、NFR8.9、NFR8.11 失敗の記録と掃除の故障、同時の成功と失敗 | `LoginSteps`、`OldRecordCleaner` | `LoginProtectionTest` |
| NFR8.10 会員登録の途中の失敗 | `RegistrationSteps` | `RegistrationTest` |
| NFR8.12 入れ直しても続く | 表に置く | `OutageTest` |
| NFR8.13 延ばせないとき | `static/app.js`、`SessionController` | `SessionNoticeTest`、`OutageTest` |
| NFR8.14 U1 のデータがそのまま使える | `V4__login_protection.sql` | `UpgradeTest` |
| NFR9.3 サーバーの時計だけ | `SessionExpiry`、`SessionWatch` | `SessionExpiryTest`、`SessionNoticeTest` |
| NFR10.6〜NFR10.8 停止、断り、掃除の失敗のログ | `EventLog` | `EventLogTest`、`LoginProtectionTest` |
| NFR11.6 U1 の条件を守る | `build.gradle.kts` | `verifyAll` |
| NFR11.7 値を 1 か所に書く | `LoginRules` | コードの確認、`ScreenExpiryTest` |

## 条件と、コードとテストの対応（U3）

### 受入条件

| 受入条件 | コード | テスト |
| :--- | :--- | :--- |
| AC1.1.2 日数の誤りを、欄に示す | `ProductCheck`、`ProductField` | `ItemMaintenanceTest`、`ProductRulesTest`、`ProductScreenTest` |
| AC1.1.3 前後の空白だけ違う名前を断る | `ProductCheck`、`V5__catalog_revision.sql` | `ItemMaintenanceTest`、`ProductRulesTest` |
| AC1.1.4 リードタイム 0 を保存できる | `ProductCheck` | `ItemMaintenanceTest`、`ProductRulesTest` |
| AC1.1.5 単品を削除する操作がない | `templates/staff/items.html` | `ItemMaintenanceTest` |
| AC1.2.3 修正の誤りでは、元の値を保つ | `ProductChanges`、`ItemsController` | `ProductRulesTest`、`ProductScreenTest` |
| AC1.3.2 単品を選ばない保存を断る | `ProductCheck`、`RowErrors` | `ProductRulesTest`、`ProductFieldsTest` |
| AC1.3.3 同じ単品の 2 行を断る | `ProductCheck`、`RowErrors` | `BouquetMaintenanceTest`、`ProductRulesTest`、`ProductScreenTest` |
| AC1.3.4 価格と数量の誤りを、欄に示す | `ProductCheck`、`RowErrors` | `ProductRulesTest`、`ProductScreenTest`、`BouquetMaintenanceTest` |
| AC1.4.1、AC1.4.3 販売の停止と再開 | `ProductChanges`、`BouquetsController` | `BouquetMaintenanceTest`、`ProductRulesTest`、`StoppedBouquetOrderTest` |
| AC1.4.2、AC1.4.5 直しても受注は変わらない | `ordering` の写し | `StoppedBouquetOrderTest` |
| AC1.4.4 販売停止も含む花束の一覧 | `BouquetsController`、`templates/staff/bouquets.html` | `ProductScreenTest`、`ProductRevisionTest` |
| AC2.1.1 販売停止の花束を商品一覧に出さない | `BouquetRepository` | `ProductRulesTest`、`BouquetMaintenanceTest` |
| AC2.1.3 販売中の花束がないとき | `templates/storefront/products.html` | `ProductScreenTest`、`ProductAccessibilityTest` |
| AC5.2.3 役割ごとに使える機能（U3 の分） | `catalog` の入口、`StaffMenu` | `RoleMenuTest`、`PermissionTableTest`、`ProductScreenTest` |

### 業務の決まり

| 決まり | コード | テスト |
| :--- | :--- | :--- |
| BR13.1 単品の欄ごとの理由と直し方 | `ProductCheck`、`ProductField` | `ProductRulesTest`、`ProductFieldsTest`、`ProductScreenTest` |
| BR13.2 同じ名前の単品を作らない | `ProductCheck`、`ViolatedConstraint`、`V5__catalog_revision.sql` | `ProductRulesTest`、`SimultaneousChangeTest` |
| BR13.3 単品の 5 つの項目を直す | `ProductChanges`、`ItemsController` | `ProductRulesTest`、`ItemMaintenanceTest` |
| BR13.4 日数の変更は次の計算から使う | `Item`、`ordering` の写し | `StoppedBouquetOrderTest`、`ItemTest` |
| BR13.5 削除する操作を置かない | `AllowedAddresses`、`templates/staff/` | `ItemMaintenanceTest`、`PermissionTableTest` |
| BR14.1〜BR14.3 花束の欄と行の検査 | `ProductCheck`、`RowErrors` | `ProductRulesTest`、`ProductFieldsTest`、`BouquetMaintenanceTest` |
| BR14.4 同じ名前の花束を作らない | `ProductCheck`、`V5__catalog_revision.sql` | `ProductRulesTest`、`SimultaneousChangeTest` |
| BR14.5 花束を直しても、受注は変わらない | `ProductChanges`、`ordering` の写し | `ProductRulesTest`、`StoppedBouquetOrderTest` |
| BR14.6 スタッフの一覧に販売停止も出す | `BouquetRepository`、`BouquetRows` | `ProductScreenTest`、`ProductRevisionTest` |
| BR15.1 押したとおりの販売状態にする | `ProductChanges` | `ProductRulesTest`、`SimultaneousChangeTest` |
| BR15.2 販売停止の花束は注文できない | `OrderingScreenService`、`OrderController` | `StoppedBouquetOrderTest`、`BouquetMaintenanceTest` |
| BR15.3 販売中の花束がないとき | `templates/storefront/products.html` | `ProductScreenTest` |
| BR16.1 ほかの人の保存を上書きしない | `ProductLock`、`ProductChanges` | `SimultaneousChangeTest`、`ItemMaintenanceTest`、`BouquetMaintenanceTest` |
| BR16.2 単品は仕入スタッフ、花束はフローリスト | `catalog` の入口 | `PermissionTableTest`、`ProductScreenTest` |
| BR16.3 メニューから花束の一覧を開く | `StaffMenu` | `RoleMenuTest`、`RoleScreenTest` |

### 非機能の条件

| 条件 | 満たし方 | 確かめ方 |
| :--- | :--- | :--- |
| NFR1.12、NFR1.13 95% が 1 秒以内 | 1 画面の問い合わせを少なくする | `SpeedTest`（`measureSpeed`） |
| NFR1.14 件数が増えても問い合わせの回数は同じ | 一覧用の型で 1 回で読む | `ProductRevisionTest` |
| NFR1.15 名前と単品の重なりを表で断る | `V5__catalog_revision.sql` | `CatalogSchemaTest` |
| NFR1.16 メモリーだけに置かない | 更新の回数を表に置く | `SimultaneousChangeTest` |
| NFR2.8 WCAG 2.1 AA | `templates/web/parts.html` | `ProductAccessibilityTest`（axe） |
| NFR2.9 誤りと欄の結び付き | `RowErrors`、`FieldErrors` | `ItemMaintenanceTest`、`BouquetMaintenanceTest`、`ProductFieldsTest` |
| NFR2.10 ボタンの名前と、保存の知らせ | `templates/staff/`、`ProductNotice` | `ProductScreenTest` |
| NFR2.11 キーボードだけの操作 | リンク、ボタン、入力欄だけで作る | `BouquetMaintenanceTest` |
| NFR3.4 横スクロールなし | `static/app.css` | `ProductAccessibilityTest` |
| NFR5.14、NFR5.15 許可の表と、同じ応答 | `catalog` の入口、`StaffMenu` | `PermissionTableTest`、`ProductScreenTest` |
| NFR5.16、NFR5.17 登録でも修正でも値を確かめる | `ProductCheck`、`ProductChanges` | `ProductRulesTest`、`ProductScreenTest` |
| NFR5.18 送信と印だけで受け付ける | `WebSecurityConfiguration` | `ProductScreenTest` |
| NFR5.19 得意先に店の中の情報を出さない | `OrderController` | `ProductScreenTest` |
| NFR5.20 文字を命令として動かさない | `th:text` | `ProductScreenTest` |
| NFR6.10 変更の記録に氏名とアドレスを書かない | `EventLog` | `ProductChangeLogTest` |
| NFR8.15 途中の失敗では何も変わらない | `Entrance` の 1 つの保存 | `ProductRevisionTest` |
| NFR8.16〜NFR8.18 同時の修正、登録、切り替え | `ProductLock`、`V5__catalog_revision.sql` | `SimultaneousChangeTest` |
| NFR8.19、NFR8.20 停止の後の確定と、受注の内容 | `OrderingScreenService` | `StoppedBouquetOrderTest` |
| NFR8.21 U2 のデータがそのまま使える | `V5__catalog_revision.sql` | `CatalogUpgradeTest`、`UpgradeTest` |
| NFR8.22 合わない商品があれば止まり、直せる | `CatalogRepair`、`CatalogTables` | `CatalogUpgradeTest`、`CatalogRepairTest` |
| NFR8.23 データベースの停止でも入力が残る | つなぐ時間の上限、`BouquetFormController` | `OutageTest`、`ProductScreenTest` |
| NFR8.24 写す内容の時点をそろえる | 花束を 1 回の問い合わせで読む | `StoppedBouquetOrderTest` |
| NFR9.4 円の整数のまま | `integer` の列と `int` | `ProductScreenTest` |
| NFR10.9、NFR10.10 変更の記録 | `EventLog`、`ProductChanges` | `ProductChangeLogTest` |
| NFR10.11 断りを理由の名前で見分ける | `RefusalReason`、`Entrance` | `SimultaneousChangeTest`、`RefusalRecordsTest` |
| NFR10.12 止まった決まりの名前を出す | `MigrationFailureAnalyzer` | `MigrationFailureTest` |
| NFR11.8 U1 の条件を守る | `build.gradle.kts` | `verifyAll` |
| NFR11.9 登録と修正で同じ検査を使う | `ProductCheck` | `ProductRulesTest`、コードの確認 |

## 条件と、コードとテストの対応（U7）

U7 は画面を持たず、運用の操作を Gradle のタスク（`addStaff`、`deactivateStaff`、`resetPassword`、`verifyCustomer`、`eraseCustomer`、`eraseOrder`、`checkErased`）で行います。使い方は [アカウントと受注の運用手順書](../../docs/operation/bouquet/アカウントと受注の運用手順書.md) を見てください。入口は `com.bouquet.tool.ToolMain` で、まとまり `tool` は `accounts::parts` と `ordering::parts` だけを使います。

### 受入条件と業務の決まり

| 条件 | コード | テスト |
| :--- | :--- | :--- |
| AC5.3.1、BR31.1 スタッフの追加と、追加した人のログイン | `StaffAdministrationService`、`AddStaffOperation` | `StaffAdditionTest`、`ToolEntranceTest`。別の人の確かめは未（手順書の「確かめの記録」） |
| AC5.3.2、BR31.2、BR31.3 停止と、最後の 1 人 | `StaffAdministrationService`、`DeactivateStaffOperation` | `StaffDeactivationTest`、`LoginStateRecheckTest` |
| AC5.3.3、AC5.3.4、BR32.1 パスワードの再設定 | `AccountRecoveryService`、`ResetPasswordOperation` | `PasswordRecoveryTest`、`ToolEntranceTest` |
| AC5.3.5、BR32.2、BR36.1 本人の照合と手順書 | `AccountRecoveryService.verifyCustomer`、`VerifyCustomerOperation` | `CustomerVerificationTest`、`ToolEntranceTest` |
| AC5.4.1、AC5.4.3、BR33.2、BR35.2 会員の消去 | `ErasureService`、`EraseCustomerOperation` | `CustomerErasureTest`、`ErasedCustomerOrderTest` |
| AC5.4.4、BR33.1、BR34.2 出荷日が今日以降の受注済は消さない | `ErasureService` | `CustomerErasureTest`、`OrderErasureTest` |
| AC5.4.5、AC5.4.6、AC3.4.7、BR34.1 受注の消去 | `ErasureService`、`EraseOrderOperation`、`Targets` | `OrderErasureTest` |
| BR35.1 消えたことの確かめ | `ErasureService`、`CheckErasedOperation` | `CustomerErasureTest`、`OrderErasureTest` |
| BR33.3 消した形のアドレスを使わせない | `EmailAddress` | `ErasedEmailRuleTest` |
| BR30.1〜BR30.3 道具の入口と引数 | `ToolMain`、`ToolCommands`、`ToolArguments`、`ToolInput` | `ToolEntranceTest`、`ToolProcessTest` |

### 非機能の条件

| 条件 | 満たし方 | 確かめ方 |
| :--- | :--- | :--- |
| NFR1.37〜NFR1.39 操作の速さ | 会員の番号の索引（U4）で受注を探す | `ToolSpeedTest`（`measureSpeed`） |
| NFR4.15〜NFR4.17 パスワードは標準入力だけ | `ToolInput.secretLine`、`PasswordLines` | `ToolEntranceTest`、`ToolTasksTest` |
| NFR5.39〜NFR5.42 道具をアプリの入口にしない | `ToolBean`、`ToolConfiguration` | `ToolStructureTest`、`ModuleBoundaryTest` |
| NFR6.20〜NFR6.22 ログに値を出さない | `ToolLog`、`EventLog` | `ToolEntranceTest`、`ToolProcessTest` |
| NFR8.58〜NFR8.64 結果の行、1 回の保存、待ちの上限 | `Outcomes`、`logback-spring.xml`（`tool`）、`ToolMain` | `ToolProcessTest`、`ToolEntranceTest` |
| NFR11.19〜NFR11.21 タスクの定義と手順書 | `build.gradle.kts`、手順書 | `ToolTasksTest` |
