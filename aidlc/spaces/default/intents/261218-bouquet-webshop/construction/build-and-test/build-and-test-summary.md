# Build and Test の報告 - フレール・メモワール WEB ショップ（U1〜U9）

## 結論

| 項目 | 結果 |
| :--- | :--- |
| ビルドとすべての検査（`verifyAll`、HEAD `3c0b9b1`、何もない状態から） | 成功（15 分 7 秒） |
| テスト | `test` 1,205 件、`e2eTest` 111 件。失敗 0、スキップ 0 |
| 行カバレッジ | 全体 97.03%（4,746 行中 4,605 行）。目標 80% 以上 |
| 20 人の負荷テスト | 全体の 95 番目 396 ms、誤り 0 件。目標 2 秒以内 |
| 目標の判定（301 件） | Met 296 件、Not Met 0 件、Unverified 4 件、N/A 1 件 |
| 横断の対応（`cross-unit-traceability.md`） | 未達 3 件（`AC5.3.1`、`FR10.4`、`NFR8`）。理由は `cross-unit-traceability.md` |

Not Met はありません。Unverified が 4 件あるため、この段階の判定は「失敗の条件に当たる」です（Unverified があると、成功とは言えません）。Unverified の中身は、実際には動かしていない確かめ（Chrome、Safari、Edge、読み上げソフト、オーナーの実機の確かめ、10 秒の時間切れの測定）です。承認の質問で、オーナーに判断していただきます。

## 前提と準備

- 前提：Java 25、Docker、Node 24 以上。`build-instructions.md` を参照。ビルドは成功しました（`BUILD SUCCESSFUL`）。
- 手元の PC（Docker を動かしている状態）での値です。本番や、本番と同じ環境の値ではありません。

## テストの種類

| 種類 | ファイル、コマンド | 結果 |
| :--- | :--- | :--- |
| 部品とデータベースのテスト（`test`） | `verifyAll` に含む | 1,205 件、失敗 0 |
| 画面からの通しのテスト（`e2eTest`、実際の Chromium を Playwright で動かす） | `verifyAll` に含む | 111 件、失敗 0 |
| 結合テスト（Unit のあいだの境目） | `integration-test-instructions.md` | 上の `test`、`e2eTest` に含む |
| 20 人の負荷テスト（`LoadTest`） | `measureSpeed --tests 'com.bouquet.LoadTest.*'` | 合格（`test-results.md`） |
| 1 人の速さの測定（`SpeedTest`、`PhoneOrderSpeedTest`、`ToolSpeedTest`） | `measureSpeed` | HEAD では再測定していない。各 Unit の `code-summary.md` の記録値を証拠にした |
| 性能と安全の別の手順書 | 作らない（Standard の水準） | 負荷は `LoadTest`、安全は各 Unit の NFR5、NFR6 のテスト |

## カバレッジの見込みと実績

| 対象 | 目標 | 実績 |
| :--- | :--- | :--- |
| 全体の行カバレッジ | 80% 以上（必須） | 97.03%（未達 141 行） |
| 業務ルールの部分 | 90% を目標 | `projection.internal` 100%、`inventory.internal` 99.5%、`ordering.internal` 97.3%、`catalog.internal` 97.1% |

## Target Verification Matrix

凡例：Source の `u1 性能` は、`construction/u1-walking-skeleton/nfr-requirements/performance-requirements.md`（性能、アクセシビリティ、ブラウザー）の意味です。`信頼`、`安全`、`観測`、`拡張` も同じ並びの `reliability`、`security`、`observability`、`scalability` です。証拠の名前は、`apps/bouquet/src/test` または `src/e2eTest` の下のテストのクラス名です。（V）は `verifyAll`、（L）は `LoadTest` の実行です。1 人の速さの行は、HEAD では再測定していません。

| Target ID | Source | Expected | Actual | Evidence | Owning Stage | Verdict |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| NFR10.1 | u1 観測 | 想定外の故障を、日時、起きた場所、操作の名前、問い合わせ… | 合格 | EntranceTest, FaultTest | build-and-test | Met |
| NFR10.2 | u1 観測 | 故障の画面に、次にできることと問い合わせ番号を出す。内部… | 合格 | FaultTest | build-and-test | Met |
| NFR10.3 | u1 観測 | 1 回の呼び出しごとに、日時、操作の名前、結果の番号、か… | 合格 | PrivacyTest | build-and-test | Met |
| NFR10.4 | u1 観測 | プログラムとデータベースが使えるかを答える入口を 1 つ… | 合格 | OutageTest | build-and-test | Met |
| NFR10.5 | u1 観測 | 断った操作は、理由の名前だけをログに残す。入力された値は… | 合格 | PrivacyTest | build-and-test | Met |
| NFR1.1 | u1 性能 | 1 人で使うとき、U1 の 11 画面の表示の 95% … | 各 Unit で測定し条件内。HEAD では再測定していない | U1 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR1.2 | u1 性能 | 1 人で使うとき、保存（会員登録、ログイン、単品と花束の… | 各 Unit で測定し条件内。HEAD では再測定していない | U1 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR2.1 | u1 性能 | 11 画面のすべてで、axe による WCAG 2.1 … | 合格 | AccessibilityTest | build-and-test | Met |
| NFR2.2 | u1 性能 | 単品の登録から受注の確認までを、キーボードだけで行える | 合格（自動テスト。Chromium） | MainFlowTest | build-and-test | Met |
| NFR2.3 | u1 性能 | 誤りや状態を、色だけでなく文章でも示す。誤りの文章は、す… | 合格（axe と role の自動検査。読み上げソフトは T-SR） | AccessibilityTest, BrowserTest | build-and-test | Met |
| NFR3.1 | u1 性能 | 得意先向けは幅 375 px、スタッフ向けは幅 1280 px… | 合格 | AccessibilityTest | build-and-test | Met |
| NFR3.2 | u1 性能 | U1 では Chromium で自動テストを行う。Chr… | Chromium は合格。Chrome、Safari、Edge は動かしていない | e2eTest。他のブラウザーは証拠なし | build-and-test | Unverified |
| NFR8.1 | u1 信頼 | 会員登録、花束の登録、注文の確定で、途中で失敗したら何も… | 合格 | FaultTest | build-and-test | Met |
| NFR8.2 | u1 信頼 | 同じメールアドレスの会員登録が同時に届いても、1 人だけ… | 合格 | FaultTest | build-and-test | Met |
| NFR8.3 | u1 信頼 | 注文が同時に 20 件届いても、注文番号が重ならず、20… | 合格 | OrderingStoreTest | build-and-test | Met |
| NFR8.4 | u1 信頼 | プログラムを入れ直しても、保存したデータ、ログインの状態… | 合格 | OutageTest | build-and-test | Met |
| NFR8.5 | u1 信頼 | データベースが止まると、10 秒以内に「表示できませんで… | 合格 | OutageTest | build-and-test | Met |
| NFR8.6 | u1 信頼 | 表の形の変更は、番号の付いた手順として残し、空のデータベ… | 合格 | MigrationTest | build-and-test | Met |
| NFR9.1 | u1 信頼 | 「今日」と日時は、パソコンの時間帯の設定に関わらず、日本… | 合格 | JapanClock, JapanClockTest | build-and-test | Met |
| NFR9.2 | u1 信頼 | 金額は円の整数だけで扱い、小数を使わない | 合格 | CatalogSchemaTest | build-and-test | Met |
| NFR1.3 | u1 拡張 | ログインの状態、確定用の番号、入力の途中の内容を、プログ… | 合格 | OutageTest | build-and-test | Met |
| NFR1.4 | u1 拡張 | 1 回の表示で、件数に比例してデータベースへの問い合わせ… | 合格 | CatalogStoreTest, QueryCounter | build-and-test | Met |
| NFR1.5 | u1 拡張 | メールアドレス、ログインの番号、確定用の番号、注文番号で… | 合格 | AccountsSchemaTest | build-and-test | Met |
| NFR4.1 | u1 安全 | パスワードは Argon2id で、1 件ごとに違う値を… | 合格 | PasswordHasher, PasswordHasherTest | build-and-test | Met |
| NFR4.2 | u1 安全 | パスワードは 12 文字以上 128 文字以下。前後の空… | 合格 | PasswordRule | build-and-test | Met |
| NFR4.3 | u1 安全 | メールアドレスがない場合も、パスワードが違う場合も、同じ… | 合格 | PasswordHasherTest | build-and-test | Met |
| NFR4.4 | u1 安全 | ログインの番号は、安全な乱数で 256 ビット作り、ログ… | 合格 | SessionTokensTest | build-and-test | Met |
| NFR4.5 | u1 安全 | ログインの Cookie は、JavaScript から… | 合格 | LoginCookies, StartupSettingsTest | build-and-test | Met |
| NFR4.6 | u1 安全 | 初期データのパスワードは環境の設定から読む。リポジトリ、… | 合格 | StaffSeeder, StaffSeederTest | build-and-test | Met |
| NFR5.1 | u1 安全 | 画面から呼ばれる入口は、`rules.md` の許可の表… | 合格 | PermissionTableTest | build-and-test | Met |
| NFR5.2 | u1 安全 | 使える人を書いていない入口があれば、断る。そのような入口… | 合格 | AllowedAddresses, PermissionTableTest | build-and-test | Met |
| NFR5.3 | u1 安全 | 得意先は、ほかの得意先の注文番号を開いても、ない番号と同… | 合格 | AccessTest, PermissionTableTest | build-and-test | Met |
| NFR5.4 | u1 安全 | 部品どうしの入口を、画面の部品から呼ぶコードがあれば、検… | 合格 | ModuleBoundaryTest, PermissionTableTest | build-and-test | Met |
| NFR5.5 | u1 安全 | 読み取り以外のすべての送信は、このシステムの画面から送ら… | 合格 | WebSecurityConfiguration, WebSecurityTest | build-and-test | Met |
| NFR5.6 | u1 安全 | 入力の長さと大きさは、下の上限の表のとおりにサーバー側で… | 合格 | InputCheck, InputCheckTest | build-and-test | Met |
| NFR5.7 | u1 安全 | 入力された文章は、画面に文字として出し、命令として動かさ… | 合格 | SourceRulesTest, WebSecurityTest | build-and-test | Met |
| NFR5.8 | u1 安全 | データベースへの命令と入力の値を分けて渡す。文章をつない… | 合格 | CatalogRulesTest | build-and-test | Met |
| NFR6.1 | u1 安全 | 氏名、住所、電話番号、メールアドレス、パスワード、メッセ… | 合格 | PrivacyTest | build-and-test | Met |
| NFR6.2 | u1 安全 | 同じ値を、アドレスにも出さない。S-02c のアドレスは… | 合格 | PrivacyTest | build-and-test | Met |
| NFR6.3 | u1 安全 | 開発者のパソコンでは、アプリもデータベースも、そのパソコ… | 合格 | StartupSettingsTest | build-and-test | Met |
| NFR6.4 | u1 安全 | ログインが要る画面と、個人情報を出す画面は、ブラウザーに… | 合格 | ResponseHeaders, WebSecurityTest | build-and-test | Met |
| NFR6.5 | u1 安全 | テストと初期データには、実在の人の情報を使わない。メール… | 合格 | TestAccounts | build-and-test | Met |
| NFR7.1 | u1 安全 | 個人情報を保存する所を、Customer と Order… | 合格 | MigrationTest | build-and-test | Met |
| NFR10.6 | u2 観測 | ログインが停止になったとき、日時、得意先かスタッフかの種… | 合格 | EventLogTest | build-and-test | Met |
| NFR10.7 | u2 観測 | 停止中、期限切れ、役割がない、停止されたスタッフで断った… | 合格 | EventLogTest | build-and-test | Met |
| NFR10.8 | u2 観測 | 掃除に失敗したことと、失敗した場所を、注意のログに残す | 合格 | EventLogTest | build-and-test | Met |
| NFR1.6 | u2 性能 | 1 人で使うとき、U2 で変えた画面（S-08、S-09… | 各 Unit で測定し条件内。HEAD では再測定していない | U2 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR1.7 | u2 性能 | 1 人で使うとき、会員登録、ログインの成功、ログインの失… | 各 Unit で測定し条件内。HEAD では再測定していない | U2 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR1.8 | u2 性能 | 期限の更新のために増えるデータベースへの書き込みは、1 … | 合格 | ScreenExpiryTest, LoginStateStoreTest | build-and-test | Met |
| NFR2.4 | u2 性能 | 変えた画面のすべてで、axe による WCAG 2.1 … | 合格 | AccountScreensAccessibilityTest | build-and-test | Met |
| NFR2.5 | u2 性能 | 期限の知らせは、読み上げソフトに伝わり、キーボードの位置… | 合格（自動検査。読み上げソフトは T-SR） | SessionNoticeTest | build-and-test | Met |
| NFR2.6 | u2 性能 | 期限の知らせは期限の 5 分前から、ログインの画面への移… | 合格 | SessionNoticeTest | build-and-test | Met |
| NFR2.7 | u2 性能 | 誤りのある欄に、誤りがあることと理由が結び付いていて、最… | 合格 | RegistrationErrorsTest | build-and-test | Met |
| NFR3.3 | u2 性能 | 得意先向けは幅 375 px、スタッフ向けは幅 1280 px… | 合格 | AccountScreensAccessibilityTest | build-and-test | Met |
| NFR8.7 | u2 信頼 | ログインを断っても、失敗の記録は残る。ログインしている人… | 合格 | RefusalRecordsTest, EntranceFormsTest | build-and-test | Met |
| NFR8.8 | u2 信頼 | 失敗の記録を保存できないときは、ログインを通さず、故障と… | 合格 | LoginProtectionTest, OutageTest | build-and-test | Met |
| NFR8.9 | u2 信頼 | 古い記録を消せなくても、ログインと会員登録は成功する。消… | 合格 | LoginProtectionTest | build-and-test | Met |
| NFR8.10 | u2 信頼 | 会員登録の途中で失敗したら、会員、ログインの状態、失敗の… | 合格 | RegistrationTest, EntranceFormsTest | build-and-test | Met |
| NFR8.11 | u2 信頼 | 成功と失敗のログインが同時に届いても、故障にならず、どち… | 合格 | LoginProtectionTest | build-and-test | Met |
| NFR8.12 | u2 信頼 | プログラムを入れ直しても、失敗の回数、停止、期限が続く | 合格 | OutageTest, SessionEndpointTest | build-and-test | Met |
| NFR8.13 | u2 信頼 | データベースが止まっているときに「ログインを延ばす」を選… | 合格 | SessionNoticeTest | build-and-test | Met |
| NFR8.14 | u2 信頼 | 表の形の変更は、新しい番号の手順で足す。U1 で作ったデ… | 合格 | UpgradeTest | build-and-test | Met |
| NFR9.3 | u2 信頼 | 停止、期限、掃除の日時は、サーバーの時計だけで決める。画… | 合格 | SessionExpiryTest, SessionNoticeTest | build-and-test | Met |
| NFR1.9 | u2 拡張 | 失敗の回数、停止、期限を、プログラムのメモリーに置かない… | 合格 | OutageTest | build-and-test | Met |
| NFR1.10 | u2 拡張 | 失敗の記録は種類とアドレスの値で、掃除は日時で探す。種類… | 合格 | LoginProtectionSchemaTest | build-and-test | Met |
| NFR1.11 | u2 拡張 | 同じアドレスのログインが 10 件並んでいる間も、ほかの… | 合格 | LoginProtectionTest, HashingSlotsTest | build-and-test | Met |
| NFR4.7 | u2 安全 | 同じ種類と同じアドレスで 5 回続けて失敗すると、15 … | 合格 | LoginProtectionTest, LoginFailureStoreTest | build-and-test | Met |
| NFR4.8 | u2 安全 | 同じアドレスに失敗が同時に 10 件届いても、数え落とさ… | 合格 | LoginProtectionTest, LoginFailureStoreTest | build-and-test | Met |
| NFR4.9 | u2 安全 | 登録のあるアドレスと、ないアドレスで、失敗の 1 回目か… | 合格 | LoginProtectionTest | build-and-test | Met |
| NFR4.10 | u2 安全 | 失敗の記録のアドレスは、前後の空白を除いて小文字にそろえ… | 合格 | EmailKeys, EmailKeysTest | build-and-test | Met |
| NFR4.11 | u2 安全 | 鍵は 32 バイト以上のランダムな値とし、リポジトリ、ロ… | 合格 | LocalSettingsTest, EmailKeysTest | build-and-test | Met |
| NFR4.12 | u2 安全 | 最後の操作から 2 時間たったログインは使えない。1 時… | 合格 | SessionExpiryTest | build-and-test | Met |
| NFR4.13 | u2 安全 | ログアウトした番号、入れ替えた前の番号では、次の呼び出し… | 合格 | SessionExpiryTest | build-and-test | Met |
| NFR4.14 | u2 安全 | 254 文字を超えるメールアドレスと、128 文字を超え… | 合格 | LoginProtectionTest, SessionExpiryTest | build-and-test | Met |
| NFR5.9 | u2 安全 | 許可の表のすべての入口を、ログインなし、期限切れ、得意先… | 合格 | PermissionTableTest | build-and-test | Met |
| NFR5.10 | u2 安全 | 役割の変更とスタッフの停止は、次の呼び出しから効く | 合格 | RoleScreenTest | build-and-test | Met |
| NFR5.11 | u2 安全 | 戻り先は、決まった画面の表にあるものだけを受け付ける。ほ… | 合格 | ReturnAddressesTest, LoginReturnTest | build-and-test | Met |
| NFR5.12 | u2 安全 | ログアウトと「ログインを延ばす」は、送信（POST）だけ… | 合格 | SessionEndpointTest | build-and-test | Met |
| NFR5.13 | u2 安全 | S-13 とログインの画面に、開こうとした画面の内容を含… | 合格 | RoleScreenTest | build-and-test | Met |
| NFR6.6 | u2 安全 | ログインの失敗、停止、期限切れ、会員登録の誤りで、メール… | 合格 | PrivacyTest | build-and-test | Met |
| NFR6.7 | u2 安全 | ログアウトの後と期限の後に、ブラウザーの「戻る」で開いて… | 合格 | LoginScreenTest, SessionNoticeTest | build-and-test | Met |
| NFR6.8 | u2 安全 | 会員登録の画面は、利用目的を、登録のボタンより前に出す | 合格 | RegistrationErrorsTest | build-and-test | Met |
| NFR6.9 | u2 安全 | 期限から 24 時間たったログインの状態と、最後の失敗か… | 合格 | LoginProtectionTest, LoginStateStoreTest | build-and-test | Met |
| NFR7.2 | u2 安全 | 失敗の記録を、種類とアドレスから 1 件だけ消せる。U7… | 合格 | LoginFailureStoreTest | build-and-test | Met |
| NFR10.9 | u3 観測 | 単品の登録と修正、花束の登録と修正、販売状態の切り替えが… | 合格 | ProductChangeLogTest | build-and-test | Met |
| NFR10.10 | u3 観測 | 保存が取り消されたとき、断ったとき、すでに同じ販売状態で… | 合格 | ProductChangeLogTest | build-and-test | Met |
| NFR10.11 | u3 観測 | `ALREADY_UPDATED`、`DUPLICATE… | 合格 | ProductChangeLogTest | build-and-test | Met |
| NFR10.12 | u3 観測 | 名前の重なりで表の変更が止まったとき、どの決まりで止まっ… | 合格 | MigrationFailureTest | build-and-test | Met |
| NFR1.12 | u3 性能 | 1 人で使うとき、U3 で変えた画面（S-01、S-02… | 各 Unit で測定し条件内。HEAD では再測定していない | U3 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR1.13 | u3 性能 | 1 人で使うとき、単品と花束の登録と修正、販売状態の切り… | 各 Unit で測定し条件内。HEAD では再測定していない | U3 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR2.8 | u3 性能 | 変えた画面のすべてで、axe による WCAG 2.1 … | 合格 | ProductAccessibilityTest | build-and-test | Met |
| NFR2.9 | u3 性能 | 誤りのある欄と理由が結び付き、最初の誤りの欄にキーボード… | 合格 | BouquetMaintenanceTest, ProductFieldsTest | build-and-test | Met |
| NFR2.10 | u3 性能 | 「直す」と販売状態のボタンの名前に、対象の商品の名前が含… | 合格 | ProductScreenTest | build-and-test | Met |
| NFR2.11 | u3 性能 | 単品の修正と、花束の登録、修正、販売状態の切り替えを、キ… | 合格 | BouquetMaintenanceTest | build-and-test | Met |
| NFR3.4 | u3 性能 | S-04、S-04b、S-05、S-05b は幅 128… | 合格 | ProductAccessibilityTest | build-and-test | Met |
| NFR8.15 | u3 信頼 | 花束の修正が途中で失敗したら、名前、価格、構成、販売状態… | 合格 | ProductRevisionTest | build-and-test | Met |
| NFR8.16 | u3 信頼 | 同じ商品の修正が、同じ更新の回数で同時に 10 件届いて… | 合格 | SimultaneousChangeTest | build-and-test | Met |
| NFR8.17 | u3 信頼 | 同じ名前の登録が同時に 10 件届いても、1 件だけが通… | 合格 | SimultaneousChangeTest | build-and-test | Met |
| NFR8.18 | u3 信頼 | 販売状態の切り替えと、修正の保存が同時に届いても、どちら… | 合格 | SimultaneousChangeTest, ProductRevisionTest | build-and-test | Met |
| NFR8.19 | u3 信頼 | 販売停止が終わった後に始まった確定は、必ず断る。断ったと… | 合格 | StoppedBouquetOrderTest | build-and-test | Met |
| NFR8.20 | u3 信頼 | 商品を直しても、受け付け済みの受注の内容は、1 文字も変… | 合格 | StoppedBouquetOrderTest | build-and-test | Met |
| NFR8.21 | u3 信頼 | 表の形の変更は、新しい番号の手順で足す。U2 までに作っ… | 合格 | CatalogUpgradeTest | build-and-test | Met |
| NFR8.22 | u3 信頼 | 今あるデータに、同じ名前の単品、同じ名前の花束、1 つの… | 合格 | CatalogRepairTest, CatalogUpgradeTest | build-and-test | Met |
| NFR8.23 | u3 信頼 | データベースが止まっているときに保存や切り替えを選ぶと、… | 合格 | OutageTest | build-and-test | Met |
| NFR8.24 | u3 信頼 | 受注に写す花束の名前、価格、販売状態、構成、単品の名前は… | 合格 | StoppedBouquetOrderTest, ProductRevisionTest | build-and-test | Met |
| NFR9.4 | u3 信頼 | 価格は、登録、修正、一覧、商品一覧で、円の整数のまま同じ… | 合格 | ProductScreenTest | build-and-test | Met |
| NFR1.14 | u3 拡張 | 花束の一覧、単品の一覧、商品一覧、花束の修正の画面で、件… | 合格 | ProductRevisionTest | build-and-test | Met |
| NFR1.15 | u3 拡張 | 単品の名前、花束の名前、1 つの花束の中の単品は、それぞ… | 合格 | CatalogSchemaTest | build-and-test | Met |
| NFR1.16 | u3 拡張 | 更新の回数、入力の途中の内容を、プログラムのメモリーに置… | 合格 | SimultaneousChangeTest | build-and-test | Met |
| NFR5.14 | u3 安全 | U3 で足すすべての入口を、ログインなし、期限切れ、得意… | 合格 | PermissionTableTest, ProductScreenTest | build-and-test | Met |
| NFR5.15 | u3 安全 | 使えない人には、対象の商品があるときも、ないときも、同じ… | 合格 | ProductScreenTest | build-and-test | Met |
| NFR5.16 | u3 安全 | 名前、仕入先、価格、日数、購入単位、数量、行の数は、U1… | 合格 | ProductRulesTest, ProductScreenTest | build-and-test | Met |
| NFR5.17 | u3 安全 | 画面を通さずに作った送信でも、次のものは保存しない。ない… | 合格 | ProductRulesTest, ProductScreenTest | build-and-test | Met |
| NFR5.18 | u3 安全 | 修正と販売状態の切り替えは、送信（POST）だけで受け付… | 合格 | ProductScreenTest | build-and-test | Met |
| NFR5.19 | u3 安全 | 商品一覧と注文の画面の応答に、販売停止の花束、仕入先、日… | 合格 | ProductScreenTest | build-and-test | Met |
| NFR5.20 | u3 安全 | 名前と仕入先に `<script>` や `'` が入っ… | 合格 | ProductScreenTest | build-and-test | Met |
| NFR6.10 | u3 安全 | 商品を変更した記録（`observability-req… | 合格 | ProductChangeLogTest | build-and-test | Met |
| NFR10.13 | u4 観測 | 注文を確定して受注ができたとき、日時、操作の名前、注文番… | 合格 | OrderLogTest | build-and-test | Met |
| NFR10.14 | u4 観測 | 受注を取り消したとき、日時、操作の名前、注文番号、スタッ… | 合格 | OrderLogTest | build-and-test | Met |
| NFR10.15 | u4 観測 | 同じ確定用の番号の 2 回目以降が届き、最初の注文番号を… | 合格 | OrderLogTest | build-and-test | Met |
| NFR10.16 | u4 観測 | 断ったとき（入力の誤り、範囲の外、販売停止、期限切れ、`… | 合格 | OrderLogTest | build-and-test | Met |
| NFR10.17 | u4 観測 | 取り消した受注の出庫予定の集計、範囲が空の花束の断り、古… | 合格 | OrderLogTest | build-and-test | Met |
| NFR10.18 | u4 観測 | 受注の表の変更が、同じ確定用の番号の重なりで止まったとき… | 合格 | OrderingRepairTest | build-and-test | Met |
| NFR1.17 | u4 性能 | 1 人で使うとき、U4 で変えた画面（S-02a、S-02b… | 各 Unit で測定し条件内。HEAD では再測定していない | U4 code-summary.md の記録値（SpeedTest）、OrderQueriesTest | build-and-test | Met |
| NFR1.18 | u4 性能 | 1 人で使うとき、注文の確定、取り消し、確定の再送（最初… | 各 Unit で測定し条件内。HEAD では再測定していない | U4 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR1.19 | u4 性能 | 出庫予定の集計（契約 C5）が、1 つの単品、90 日の… | 各 Unit で測定し条件内。HEAD では再測定していない | U4 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR1.20 | u4 性能 | 20 人が同時に使い、1 日 100 件の受注が 90 … | 95 番目：S-02a 328、S-02b 435、確定 254、完了 222、S-03 290（ms）。誤り 0 | LoadTest（L） | build-and-test | Met |
| NFR2.12 | u4 性能 | 変えた画面のすべてで、axe による WCAG 2.1 … | 合格 | OrderingScreensTest | build-and-test | Met |
| NFR2.13 | u4 性能 | 誤りのある欄と理由が結び付き、最初の誤りの欄にキーボード… | 合格 | OrderingScreensTest | build-and-test | Met |
| NFR2.14 | u4 性能 | S-03 は、条件を絞り込んだ後の件数、「何件目から何件… | 合格 | OrderingScreensTest | build-and-test | Met |
| NFR2.15 | u4 性能 | 取り消しの小窓は、開くとキーボードの位置が小窓に移り、閉… | 合格 | OrderingScreensTest | build-and-test | Met |
| NFR2.16 | u4 性能 | 注文の入力から完了まで、受注の一覧から詳細、取り消しまで… | 合格 | OrderingScreensTest | build-and-test | Met |
| NFR3.5 | u4 性能 | S-02a、S-02b、S-02c は幅 375 px、… | 合格 | OrderingScreensTest, PhoneOrderScreensTest | build-and-test | Met |
| NFR8.25 | u4 信頼 | 同じ確定用の番号の確定が同時に 10 件届いても、受注は… | 合格 | OrderWritesTest, OrderingSchemaTest | build-and-test | Met |
| NFR8.26 | u4 信頼 | 同じ受注の取り消しが同時に 10 件届いても、1 件だけ… | 合格 | OrderWritesTest | build-and-test | Met |
| NFR8.27 | u4 信頼 | 確定が途中で失敗したら、受注の表も、構成の行も、確定用の… | 合格 | OrderWritesTest | build-and-test | Met |
| NFR8.28 | u4 信頼 | 取り消しが途中で失敗したら、状態、取り消した日時、スタッ… | 合格 | OrderingOutageTest | build-and-test | Met |
| NFR8.29 | u4 信頼 | 断られた確定（入力の誤り、範囲の外、販売停止、期限切れ）… | 合格 | OrderingOutageTest | build-and-test | Met |
| NFR8.30 | u4 信頼 | 確定用の番号の期限（24 時間）の境目が、決まりどおりに… | 合格 | OrderingOutageTest | build-and-test | Met |
| NFR8.31 | u4 信頼 | 届け日の範囲の境目が、決まりどおりに働く。最短の日と最長… | 合格 | DeliveryWindowTest | build-and-test | Met |
| NFR8.32 | u4 信頼 | 範囲が空の花束（最短の日が最長の日より後。リードタイムが… | 合格 | DeliveryWindowTest | build-and-test | Met |
| NFR8.33 | u4 信頼 | 取り消しの境目が、決まりどおりに働く。出荷日の前日の 2… | 合格 | OrderingSchemaTest | build-and-test | Met |
| NFR8.34 | u4 信頼 | 出庫予定の集計は、取り消しと同時に読まれても、取り消しの… | 合格 | OrderQueriesTest | build-and-test | Met |
| NFR8.35 | u4 信頼 | 表の形の変更（取り消しの記録の制約、確定用の番号の重なり… | 合格 | OrderingUpgradeTest | build-and-test | Met |
| NFR8.36 | u4 信頼 | 今ある受注に、同じ確定用の番号の受注が複数あれば、手順は… | 合格 | OrderingRepairTest, OrderingUpgradeTest | build-and-test | Met |
| NFR8.37 | u4 信頼 | データベースが止まっているときに確定や取り消しを選ぶと、… | 合格 | OrderingOutageTest | build-and-test | Met |
| NFR8.38 | u4 信頼 | 受注に写した花束の名前、価格、構成、単品の名前、届け日、… | 合格 | StoppedBouquetOrderTest | build-and-test | Met |
| NFR9.5 | u4 信頼 | 価格は、確認、完了、一覧、詳細で、円の整数のまま同じ値に… | 合格 | OrderLogTest | build-and-test | Met |
| NFR1.21 | u4 拡張 | 受注の一覧は、1 ページ 50 件で、全件数が 100 … | 合格 | OrderQueriesTest | build-and-test | Met |
| NFR1.22 | u4 拡張 | 受注 9,000 件（構成の行は 1 件 5 行ほど）で… | 各 Unit で測定し条件内。HEAD では再測定していない | U4 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR1.23 | u4 拡張 | 受注番号の採番、同じ確定用の番号を 1 件に限ること、取… | 合格 | OrderWritesTest, OrderingOutageTest | build-and-test | Met |
| NFR1.24 | u4 拡張 | 古い確定用の番号の記録は、新しい番号の発行のときに消す。… | 合格 | OrderWritesTest | build-and-test | Met |
| NFR5.21 | u4 安全 | U4 で足すすべての入口（選べる届け日、確定用の番号の発… | 合格 | PermissionTableTest | build-and-test | Met |
| NFR5.22 | u4 安全 | 得意先は、ほかの得意先の受注を、完了の画面、自分の注文の… | 合格 | PermissionTableTest | build-and-test | Met |
| NFR5.23 | u4 安全 | 同じ確定用の番号で、ほかの得意先が確定を送っても、最初の… | 合格 | OrderScreenTest | build-and-test | Met |
| NFR5.24 | u4 安全 | 届け日、届け先の氏名、住所、電話番号、メッセージ、確定用… | 合格 | OrderInputCheckTest | build-and-test | Met |
| NFR5.25 | u4 安全 | 画面を通さずに作った送信でも、次のものは保存しない。存在… | 合格 | OrderScreenTest | build-and-test | Met |
| NFR5.26 | u4 安全 | 確定、取り消し、確定用の番号の発行は、送信（POST）だ… | 合格 | OrderScreenTest | build-and-test | Met |
| NFR5.27 | u4 安全 | 得意先向けの応答（S-02a、S-02b、S-02c、自… | 合格 | OrderQueriesTest | build-and-test | Met |
| NFR5.28 | u4 安全 | 氏名、住所、電話番号、メッセージに `<script>`… | 合格 | OrderScreenTest | build-and-test | Met |
| NFR5.29 | u4 安全 | 確定用の番号は、推測できない値のままにする。受注スタッフ… | 合格 | OrderScreenTest | build-and-test | Met |
| NFR6.11 | u4 安全 | 一覧の条件（日付、状態、ページ）以外を、アドレスに入れな… | 合格 | OrderLogTest | build-and-test | Met |
| NFR6.12 | u4 安全 | 確定、取り消し、断り、故障のどの場合も、氏名、住所、電話… | 合格 | OrderLogTest | build-and-test | Met |
| NFR6.13 | u4 安全 | 受注の詳細と一覧の応答の `Cache-Control`… | 合格 | OrderLogTest | build-and-test | Met |
| NFR7.3 | u4 安全 | 個人情報を消した受注（NFR7、U7 が消す）は、一覧に… | 合格 | ScreenExpiryTest | build-and-test | Met |
| NFR10.19 | u5 観測 | 在庫と入荷予定の保存が成功したとき、日時、操作の名前、単… | 合格 | StockLogTest | build-and-test | Met |
| NFR10.20 | u5 観測 | ほかの人が先に更新していて断ったとき、日時、操作の名前、… | 合格 | StockLogTest | build-and-test | Met |
| NFR10.21 | u5 観測 | 入力の誤りで断ったとき、保存が取り消されたときは、在庫と… | 合格 | StockLogTest | build-and-test | Met |
| NFR10.22 | u5 観測 | 在庫の表の変更が、手順の途中で止まったとき、どの決まりで… | 合格 | InventoryUpgradeTest | build-and-test | Met |
| NFR1.25 | u5 性能 | 1 人で使うとき、S-06 を開く、単品を選ぶ、在庫と入… | 各 Unit で測定し条件内。HEAD では再測定していない | U5 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR1.26 | u5 性能 | 契約 C6（単品の在庫と入荷予定を読む）が、上限の単品で… | 各 Unit で測定し条件内。HEAD では再測定していない | U5 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR1.27 | u5 性能 | 20 人が同時に使う状態でも、U5 の画面の表示と保存の… | 95 番目：S-06 一覧 335、入力 449、保存 245（ms）。誤り 0 | LoadTest（L） | build-and-test | Met |
| NFR2.17 | u5 性能 | S-06 のすべての状態で、axe による WCAG 2… | 合格 | StockEntryTest | build-and-test | Met |
| NFR2.18 | u5 性能 | 誤りのある欄と理由が結び付き、最初の誤りの欄にキーボード… | 合格 | StockEntryTest | build-and-test | Met |
| NFR2.19 | u5 性能 | 「今日は未入力」の印は、色だけでなく文字でも示す。保存し… | 合格 | StockEntryTest | build-and-test | Met |
| NFR2.20 | u5 性能 | 保存していない変更の小窓は、開くとキーボードの位置が小窓… | 合格 | StockEntryTest | build-and-test | Met |
| NFR2.21 | u5 性能 | 単品の選択から、在庫の入力、入荷予定の追加と削除、保存ま… | 合格 | StockEntryTest | build-and-test | Met |
| NFR3.6 | u5 性能 | S-06 は幅 1280 px で、横スクロールが出ない… | 合格 | StockEntryTest | build-and-test | Met |
| NFR8.39 | u5 信頼 | 同じ単品の保存が、同じ版の番号で同時に 10 件届いても… | 合格 | StockSimultaneousTest, StockWritesTest | build-and-test | Met |
| NFR8.40 | u5 信頼 | 在庫の記録がない単品（版 0）に、2 人が同時に初めて保… | 合格 | StockSimultaneousTest, InventorySchemaTest | build-and-test | Met |
| NFR8.41 | u5 信頼 | 別の単品の保存は、互いに待たず、断らない。20 人が別々… | 合格 | StockSimultaneousTest | build-and-test | Met |
| NFR8.42 | u5 信頼 | 保存が途中で失敗したら、在庫の行、入荷予定の追加、修正、… | 合格 | StockWritesTest, StockSaveTest | build-and-test | Met |
| NFR8.43 | u5 信頼 | 断られた保存（入力の誤り、使える最後の日の超過、先に更新… | 合格 | StockSaveTest | build-and-test | Met |
| NFR8.44 | u5 信頼 | 数え直して保存すると、前の在庫の行はすべて置き換わり、足… | 合格 | StockSaveTest | build-and-test | Met |
| NFR9.6 | u5 信頼 | 数えた日、入荷日、入荷する日の区切りは日本時間の 0 時… | 合格 | StockInputRulesTest | build-and-test | Met |
| NFR8.45 | u5 信頼 | 日付の境目が、決まりどおりに働く。今日の入荷予定は保存で… | 合格 | StockInputRulesTest | build-and-test | Met |
| NFR8.46 | u5 信頼 | 品質維持日数を直した後の保存は、新しい日数で使える最後の… | 合格 | StockInputRulesTest | build-and-test | Met |
| NFR8.47 | u5 信頼 | C6 は、保存と同時に読まれても、保存の前か後のどちらか… | 合格 | InventoryPartsTest | build-and-test | Met |
| NFR8.48 | u5 信頼 | 表の形の変更（在庫の表、入荷予定の表、単品ごとの 1 記… | 合格 | InventoryUpgradeTest | build-and-test | Met |
| NFR8.49 | u5 信頼 | データベースが止まっているときに保存を選ぶと、10 秒以… | 合格 | InventoryOutageTest | build-and-test | Met |
| NFR1.28 | u5 拡張 | 単品の一覧は、単品が 100 件のときと 200 件のと… | 合格 | StockQueriesTest | build-and-test | Met |
| NFR1.29 | u5 拡張 | 保存と C6 の読み取りは、上限の単品（50 行、50 … | 合格（InventorySchemaTest）。速さは U5 の記録値、HEAD では再測定していない | InventorySchemaTest, SpeedTest | build-and-test | Met |
| NFR1.30 | u5 拡張 | 版の番号の比べと書き込み、記録のない単品への初めての保存… | 合格 | StockSimultaneousTest, InventoryOutageTest | build-and-test | Met |
| NFR5.30 | u5 安全 | S-06 を開く入口と保存の入口を、ログインなし、期限切… | 合格 | PermissionTableTest, InventoryAddressTest | build-and-test | Met |
| NFR5.31 | u5 安全 | 数えた日、入荷日、入荷する日、数量、単品の番号、版の番号… | 合格 | InventoryAddressTest, StockBadInputTest | build-and-test | Met |
| NFR5.32 | u5 安全 | 保存は、送信（POST）だけで受け付け、印（CSRF ト… | 合格 | InventoryAddressTest | build-and-test | Met |
| NFR5.33 | u5 安全 | 過去の日付の入荷予定を直接送って変えようとしても、その件… | 合格 | StockBadInputTest, InventoryAddressTest | build-and-test | Met |
| NFR5.34 | u5 安全 | 更新したスタッフの氏名の写しは、スタッフ向けの画面だけに… | 合格 | InventoryAddressTest | build-and-test | Met |
| NFR6.14 | u5 安全 | S-06 のアドレスに入れるのは、単品の番号だけにする。… | 合格 | StockLogTest, InventoryAddressTest | build-and-test | Met |
| NFR6.15 | u5 安全 | 保存、断り、故障のどの場合も、スタッフの氏名を、ログに出… | 合格 | StockLogTest | build-and-test | Met |
| NFR6.16 | u5 安全 | S-06 の応答の `Cache-Control` を、… | 合格 | InventoryAddressTest | build-and-test | Met |
| NFR10.23 | u6 観測 | 在庫推移を開いたとき、成功のログは残さない。U6 は読む… | 合格 | ProjectionAddressTest | build-and-test | Met |
| NFR10.24 | u6 観測 | 想定外のエラー（C3、C6、C5 の読み取りの失敗、計算… | 合格 | ProjectionAddressTest, ProjectionChartTest | build-and-test | Met |
| NFR10.25 | u6 観測 | 断った理由（LOGIN、ROLE、NOT_FOUND）は… | 合格 | ProjectionAddressTest | build-and-test | Met |
| NFR1.31 | u6 性能 | 1 人で使うとき、S-07 を開く、単品を切り替える操作… | 各 Unit で測定し条件内。HEAD では再測定していない | U6 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR1.32 | u6 性能 | 数えた日が 1 年前の単品でも、S-07 を開く、単品を… | 各 Unit で測定し条件内。HEAD では再測定していない | U6 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR1.33 | u6 性能 | 20 人が同時に使う状態でも、S-07 の表示の 95%… | 95 番目：S-07 599 ms。誤り 0 | LoadTest（L） | build-and-test | Met |
| NFR2.22 | u6 性能 | S-07 のすべての状態で、axe による WCAG 2… | 合格 | ProjectionScreenTest | build-and-test | Met |
| NFR2.23 | u6 性能 | 不足と廃棄は、色だけでなく文章でも示す（「不足：6 本足… | 合格 | ProjectionScreenTest | build-and-test | Met |
| NFR2.24 | u6 性能 | 表は、見出しと各行のつながりが、読み上げソフトに伝わる。… | 合格（自動検査。読み上げソフトは T-SR） | ProjectionScreenTest | build-and-test | Met |
| NFR2.25 | u6 性能 | 単品の選択から表を読むところまで、キーボードだけで行える | 合格 | ProjectionScreenTest | build-and-test | Met |
| NFR3.7 | u6 性能 | S-07 は幅 1280 px で、横スクロールが出ない… | 合格 | ProjectionScreenTest | build-and-test | Met |
| NFR8.50 | u6 信頼 | 計算は、渡された値だけで結果が決まる。同じ入力から、いつ… | 合格 | StockCalculationTest | build-and-test | Met |
| NFR8.51 | u6 信頼 | 受入条件の数値例が、そのままテストになる。AC4.4.1… | 合格 | StockCalculationTest | build-and-test | Met |
| NFR8.52 | u6 信頼 | 計算の端が、決まりどおりに働く。数えた日が今日、今日の前… | 合格 | StockCalculationTest | build-and-test | Met |
| NFR8.53 | u6 信頼 | 在庫と入荷予定は、C6 が返す同じ時点の内容で計算する。… | 合格 | InventoryPartsTest, SpeedTest | build-and-test | Met |
| NFR9.7 | u6 信頼 | 日付の区切りは日本時間の 0 時とし、サーバーの時刻帯に… | 合格 | ProjectionOpenTest | build-and-test | Met |
| NFR8.55 | u6 信頼 | 在庫を一度も数えていない単品、単品がない状態、数えた日が… | 合格 | ProjectionOpenTest | build-and-test | Met |
| NFR8.56 | u6 信頼 | C3、C6、C5 のどれかが読めなかった（データベースが… | 専用の文章と途中の表が出ないことは合格。10 秒以内は測っていない（設計で CI では測らない） | ProjectionAddressTest | build-and-test | Unverified |
| NFR8.57 | u6 信頼 | 表の形の変更は、新しい表を足さない。索引が要るかは In… | db/migration は V1〜V7 のみ。V8 はない | ディレクトリの一覧 | build-and-test | Met |
| NFR1.34 | u6 拡張 | 1 回の表示で、C3、C6、C5 の読み取りと、データベ… | 合格 | ProjectionOpenTest | build-and-test | Met |
| NFR1.35 | u6 拡張 | 計算は、数えた日が 1 年前（約 380 日）でも、計算… | 合格 | StockCalculationTest | build-and-test | Met |
| NFR1.36 | u6 拡張 | 出庫予定の読み取り（C5）は、単品の番号と出荷日の索引で… | 各 Unit で測定し条件内。HEAD では再測定していない | U6 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR5.35 | u6 安全 | S-07 を開く入口を、ログインなし、期限切れ、得意先、… | 合格 | PermissionTableTest, ProjectionAddressTest | build-and-test | Met |
| NFR5.36 | u6 安全 | 単品の番号は、サーバー側で確かめる。画面を通さずに作った… | 合格 | ProjectionAddressTest | build-and-test | Met |
| NFR5.37 | u6 安全 | S-07 は読み取りだけで、データを変えない。送信（PO… | 合格 | ProjectionAddressTest | build-and-test | Met |
| NFR5.38 | u6 安全 | S-06 へのボタンは、仕入スタッフだけに出す。受注スタ… | 合格 | PermissionTableTest, ProjectionAddressTest | build-and-test | Met |
| NFR6.17 | u6 安全 | S-07 のアドレスに入れるのは、単品の番号だけにする。… | 合格 | ProjectionAddressTest | build-and-test | Met |
| NFR6.18 | u6 安全 | C5 から受け取るのは、出荷日と数量だけにする。注文番号… | 合格 | ProjectionAddressTest | build-and-test | Met |
| NFR6.19 | u6 安全 | S-07 の応答の `Cache-Control` を、… | 合格 | ProjectionAddressTest | build-and-test | Met |
| NFR10.26 | u7 観測 | 道具の操作ごとに、アプリのログに 1 行残す。入れるのは… | 合格 | ToolEntranceTest | build-and-test | Met |
| NFR10.27 | u7 観測 | 想定外のエラーは、U1 の決まりのとおり、日時、操作の名… | 合格 | ToolEntranceTest | build-and-test | Met |
| NFR10.28 | u7 観測 | 断った理由（NOT_FOUND、INVALID_INPU… | 合格 | ToolEntranceTest | build-and-test | Met |
| NFR1.37 | u7 性能 | 道具の処理そのもの（起動を除く）は、95% が 3 秒以… | 各 Unit で測定し条件内。HEAD では再測定していない | U7 code-summary.md の記録値（ToolSpeedTest） | build-and-test | Met |
| NFR1.38 | u7 性能 | 起動を含めた全体（Gradle のタスクから、結果が出る… | 記録のみ（合否にしない）。8〜10 秒（U7 で 5 回測定）。HEAD では再測定していない | U7 code-summary.md | build-and-test | Met |
| NFR8.59 | u7 信頼 | 道具の 1 回の操作は、1 回の保存でまとめて行い、途中… | 合格 | CustomerErasureTest | build-and-test | Met |
| NFR8.60 | u7 信頼 | 結果は、道具が出す「結果の行」の先頭の言葉で見分ける（成… | 自動テストは合格。作った人の実機確認も済み。別の人の確かめ（AC5.3.1）は未 | ToolEntranceTest, ToolProcessTest、U7 code-summary.md | build-and-test | Met |
| NFR8.61 | u7 信頼 | データベースに届かないとき、接続の待ちの上限（3 秒。接… | 合格 | ToolProcessTest | build-and-test | Met |
| NFR8.62 | u7 信頼 | スタッフの停止は、すでに停止している人にも成功を返し、何… | 合格 | StaffDeactivationTest, PasswordRecoveryTest | build-and-test | Met |
| NFR8.63 | u7 信頼 | 消えたことの確かめは、残っている場所と項目の名前だけを返… | 合格 | CustomerErasureTest | build-and-test | Met |
| NFR9.8 | u7 信頼 | 日付の区切りは日本時間の 0 時とし、サーバーの時刻帯に… | 合格 | CustomerErasureTest | build-and-test | Met |
| NFR8.64 | u7 信頼 | 表の形の変更は、足さない（V8 なし）。消した値は、U4… | db/migration は V1〜V7 のみ。V8 はない | ディレクトリの一覧, ToolStructureTest | build-and-test | Met |
| NFR1.39 | u7 拡張 | 会員の消去は、その会員の受注の数に比例して時間がかかる。… | 各 Unit で測定し条件内。HEAD では再測定していない | U7 code-summary.md の記録値（ToolSpeedTest） | build-and-test | Met |
| NFR8.58 | u7 拡張 | 道具は、同時に何人も動かす想定をしない。それでも、同時に… | 合格 | PasswordRecoveryTest, LoginStateRecheckTest | build-and-test | Met |
| NFR4.15 | u7 安全 | パスワードは、標準入力から 1 行で読み、2 回入力して… | 自動テストは合格。作った人の実機確認も済み。別の人の確かめ（AC5.3.1）は未 | ToolEntranceTest, ToolTasksTest、U7 code-summary.md | build-and-test | Met |
| NFR4.16 | u7 安全 | パスワードの再設定、スタッフの停止、会員の消去は、その人… | 合格 | LoginStateRecheckTest | build-and-test | Met |
| NFR4.17 | u7 安全 | 消した会員のパスワードの保存用の値は、Argon2id … | 合格 | CustomerErasureTest, LoginStateRecheckTest | build-and-test | Met |
| NFR5.39 | u7 安全 | 道具は、画面から呼べない。Web を起こさず、ポートを開… | 合格 | ToolStructureTest, ToolProcessTest | build-and-test | Met |
| NFR5.40 | u7 安全 | 最後の 1 人の有効なスタッフは、停止できない（LAST… | 合格 | StaffDeactivationTest | build-and-test | Met |
| NFR5.41 | u7 安全 | 入力は、道具の入口で確かめる。未知の操作の名前、引数の数… | 合格 | ToolEntranceTest | build-and-test | Met |
| NFR5.42 | u7 安全 | 受注の消去は、対象（届け先、注文した人、両方）を指定し、… | 合格 | OrderErasureTest | build-and-test | Met |
| NFR6.20 | u7 安全 | 成功の出力、断りの案内、ログのどれにも、パスワード、氏名… | 合格 | ToolEntranceTest | build-and-test | Met |
| NFR6.21 | u7 安全 | 故障のログは、例外の種類、場所（操作の名前）、処理の番号… | 合格 | ToolEntranceTest | build-and-test | Met |
| NFR6.22 | u7 安全 | メールアドレスは、契約どおり引数で受け取るため、操作者の… | 書き方の手順は作った人が実機で確認済み。書いた人とは別のオーナーの確かめ（AC5.3.1）は未 | U7 code-summary.md、手順書 | build-and-test | Unverified |
| NFR7.4 | u7 安全 | 会員の消去は、会員と、その会員のすべての受注の個人情報を… | 合格 | CustomerErasureTest | build-and-test | Met |
| NFR7.5 | u7 安全 | 会員の消去は、会員の行をロックする。受注の受け付けは、連… | 合格 | ErasedCustomerOrderTest, CustomerErasureTest | build-and-test | Met |
| NFR7.6 | u7 安全 | 会員のログインの失敗の記録は、メールアドレスで探して、消… | 合格 | ErasedEmailRuleTest | build-and-test | Met |
| NFR10.29 | u8 観測 | 電話注文を登録して受注ができたとき、日時、操作の名前、注… | 合格 | PhoneLogTest | build-and-test | Met |
| NFR10.30 | u8 観測 | 同じ確定用の番号での 2 回目以降の登録で、最初の注文番… | 合格 | PhoneLogTest | build-and-test | Met |
| NFR10.31 | u8 観測 | 断った登録（入力の誤り、範囲の外、販売停止、期限切れ、役… | 合格 | PhoneLogTest | build-and-test | Met |
| NFR1.40 | u8 性能 | 1 人で使うとき、S-12 を開く（確定用の番号の発行と… | 各 Unit で測定し条件内。HEAD では再測定していない | U8 code-summary.md の記録値（PhoneOrderSpeedTest） | build-and-test | Met |
| NFR1.41 | u8 性能 | 20 人が同時に使い、1 日 100 件の受注が 90 日分たまった状態でも、S-12 の表示と登録の 95% が 2 秒以内 | 95 番目：S-12 開く 338、登録 249（ms）。誤り 0 | LoadTest（L） | build-and-test | Met |
| NFR2.26 | u8 性能 | S-12 の axe による WCAG 2.1 A と … | 合格 | PhoneOrderScreensTest, PhoneOrderScreenTest | build-and-test | Met |
| NFR2.27 | u8 性能 | 誤りのある欄と理由が結び付き、最初の誤りの欄にキーボード… | 合格 | PhoneOrderScreensTest, PhoneOrderScreenTest | build-and-test | Met |
| NFR2.28 | u8 性能 | S-03 から S-12 を開き、入力して登録し、S-1… | 合格 | PhoneOrderScreensTest, PhoneOrderScreenTest | build-and-test | Met |
| NFR3.8 | u8 性能 | S-12 は幅 375 px で、横スクロールが出ない。… | 合格 | PhoneOrderScreensTest | build-and-test | Met |
| NFR8.65 | u8 信頼 | 電話注文の登録は、受注と構成の行を 1 回の保存で作り、… | 合格 | PhoneRefusalTest, PhoneOrderTest | build-and-test | Met |
| NFR8.66 | u8 信頼 | 同じ確定用の番号での登録を、続けて、または同時に 2 回… | 合格 | PhoneReplayTest | build-and-test | Met |
| NFR8.67 | u8 信頼 | 登録のときに、花束の販売状態と届け日の範囲を、そのとき読… | 合格 | PhoneRefusalTest | build-and-test | Met |
| NFR8.68 | u8 信頼 | 「戻る」で S-12 に戻り、入力を書き換えて送り直した… | 合格 | PhoneOrderScreenTest, PhoneOrderScreensTest | build-and-test | Met |
| NFR8.69 | u8 信頼 | 電話注文の登録で、届け日の範囲が空の花束（選べる届け日が… | 合格 | PhoneRefusalTest | build-and-test | Met |
| NFR8.70 | u8 信頼 | 表の形の変更は、足さない（V8 なし）。電話の受注は、U… | 合格 | PhoneOrderStructureTest | build-and-test | Met |
| NFR9.9 | u8 信頼 | 日付の区切りは日本時間の 0 時とし、サーバーの時刻帯に… | 合格 | PhoneOrderTest | build-and-test | Met |
| NFR1.42 | u8 拡張 | 電話注文は、WEB の注文と同じ表と索引を使う。新しい索… | 各 Unit で測定し条件内。HEAD では再測定していない | U8 code-summary.md の記録値（PhoneOrderSpeedTest） | build-and-test | Met |
| NFR1.43 | u8 拡張 | 販売中の花束の数が増えても、S-12 の選択欄は、販売中… | 各 Unit で測定し条件内。HEAD では再測定していない | U8 code-summary.md の記録値（PhoneOrderSpeedTest） | build-and-test | Met |
| NFR5.43 | u8 安全 | S-12 のアドレス、確定用の番号の発行（S-12 から… | 合格 | PermissionTableTest | build-and-test | Met |
| NFR5.44 | u8 安全 | S-03 の「電話注文を登録する」のボタンは、受注スタッ… | 合格 | PhoneOrderScreenTest | build-and-test | Met |
| NFR5.45 | u8 安全 | 電話の受注の確定用の番号を、得意先が WEB の確定で使… | 合格 | PhoneSubmissionKeyTest | build-and-test | Met |
| NFR5.46 | u8 安全 | 注文した人の氏名（100 文字）、電話番号（20 文字）… | 合格 | PhoneIntakeTest | build-and-test | Met |
| NFR5.47 | u8 安全 | 電話注文の登録と、確定用の番号の発行は、送信（POST）… | 合格 | PhoneOrderScreenTest | build-and-test | Met |
| NFR5.48 | u8 安全 | 氏名、住所、電話番号、メッセージに `<script>`… | 合格 | PhoneOrderScreenTest | build-and-test | Met |
| NFR6.23 | u8 安全 | 電話注文の入力（氏名、電話番号、住所、メッセージ）と確定… | 合格 | PhoneLogTest | build-and-test | Met |
| NFR7.7 | u8 安全 | 電話注文の人の個人情報は、U7 の「受注の個人情報を消す… | 合格 | PhoneOrderEffectsTest | build-and-test | Met |
| NFR1.44 | u9 性能 | グラフを足した状態で、U6 の S-07 の速さの条件を… | 各 Unit で測定し条件内。HEAD では再測定していない | U9 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR1.45 | u9 性能 | グラフの値の計算と SVG の書き出しの時間を、S-07… | 各 Unit で測定し条件内。HEAD では再測定していない | U9 code-summary.md の記録値（SpeedTest） | build-and-test | Met |
| NFR1.46 | u9 性能 | 20 人が同時に使う状態でも、グラフを含む S-07 の… | 95 番目：S-07（グラフ入り）599 ms。誤り 0 | LoadTest（L） | build-and-test | Met |
| NFR2.29 | u9 性能 | グラフを含む S-07 のすべての状態で、axe による… | 合格 | StockChartScreenTest | build-and-test | Met |
| NFR2.30 | u9 性能 | グラフは、色だけで伝えない。マイナスは、0 の線より下に… | 合格 | StockChartScreenTest | build-and-test | Met |
| NFR2.31 | u9 性能 | グラフは 1 つの画像として読み上げられ、説明に、最も多… | 合格（自動検査。読み上げソフトは T-SR） | StockChartScreenTest | build-and-test | Met |
| NFR2.32 | u9 性能 | JavaScript が動かないときも、グラフが出る | 合格 | StockChartScreenTest | build-and-test | Met |
| NFR3.9 | u9 性能 | グラフを含む S-07 は幅 1280 px で、画面全… | 合格 | StockChartScreenTest | build-and-test | Met |
| NFR5.49 | u9 安全 | グラフの文字（日付、数値、目盛り、説明）は、画面の部品が… | 合格 | StockChartTest, StockChartScreenTest | build-and-test | Met |
| NFR5.50 | u9 安全 | グラフは、外部の画像、フォント、スクリプト、ライブラリを… | 合格 | StockChartScreenTest | build-and-test | Met |
| T-COV-ALL | チーム規則 Testing Posture | 全体の行カバレッジ 80% 以上 | 97.03%（4,746 行中 4,605 行） | jacocoTestReport.csv、jacocoTestCoverageVerification 成功（V） | build-and-test | Met |
| T-COV-RULE | チーム規則 Testing Posture | 業務ルールの部分 90% を目標 | projection.internal 100%、inventory.internal 99.5%、ordering.internal 97.3%、catalog.internal 97.1% | jacocoTestReport.csv（V） | build-and-test | Met |
| T-WARN | チーム規則 Code Style | リンターとコンパイラーの警告 0 件 | 0 件（-Xlint:all -Werror、Checkstyle maxWarnings=0、ESLint --max-warnings 0 が成功） | verifyAll（V） | build-and-test | Met |
| T-CC | チーム規則 Code Style | 循環的複雑度 10 以下 | 違反 0（Checkstyle CyclomaticComplexity、ESLint complexity 10 が成功） | verifyAll（V） | build-and-test | Met |
| T-TEST | チーム規則 Testing Posture | すべてのテストが成功 | test 1,205 件、e2eTest 111 件、失敗 0、スキップ 0 | build/test-results の XML（V） | build-and-test | Met |
| T-E2E | チーム規則 Testing Posture | Bolt ごとに主要な流れの E2E を 1〜数本 | e2eTest 111 件（実際の Chromium）。MainFlowTest ほか各 Unit の画面テスト | e2eTest（V） | build-and-test | Met |
| T-CI | チーム規則、各 Testing Contract | CI でビルド、lint、テストを実行してから main に入れる（CI の義務） | N/A。CI Pipeline はこの計画の後ろにあり、CI で動かす設定は CI Pipeline が行う | なし | ci-pipeline | N/A |
| T-SR | U1〜U9 code-summary.md | 実際の読み上げソフトでの動作 | axe と role の自動検査のみ。実際の読み上げソフトでは確かめていない | なし | build-and-test | Unverified |

### 判定の内訳

| 判定 | 件数 |
| :--- | :--- |
| Met | 296 |
| Not Met | 0 |
| Unverified | 4 |
| N/A | 1 |
| 合計 | 301（NFR 293 件、チームの規則など 8 件） |

### Unverified の一覧

| Target ID | 理由 | 直し方の候補 |
| :--- | :--- | :--- |
| NFR3.2 | Chrome、Safari、Edge では動かしていない（Chromium のみ） | オーナーが各ブラウザーで主要な流れを手で確かめる、または Playwright の他のエンジンを足す（`build.gradle.kts` の変更が要る） |
| NFR8.56 | 専用の文章と途中の表が出ないことは合格。10 秒以内の時間は測っていない（設計で CI では測らない決め） | データベースを止めて S-07 を開く時間を、オーナーが手で測って記録する（約 10 分。手順は下の Readiness）。この段階では、ログインのパスワードが `.env.local` にしかなく、開かない決まりのため測れなかった |
| NFR6.22 | オーナーによる実機の確かめ（AC5.3.1）が未 | オーナーが手順書の「確かめの記録」の欄に日付と結果を書く |
| T-SR | 実際の読み上げソフトでの確かめは、どの Unit でも未実施 | オーナーが主要な画面を読み上げソフトで確かめる |

## 準備できているか

| 項目 | 判定 |
| :--- | :--- |
| ビルドの準備 | 済み（`verifyAll` 成功） |
| テストの準備 | 済み |
| デプロイの準備 | 対象外。この計画は、開発者のパソコンと CI までです。CI の整備は ci-pipeline が行います |
| 残る Unverified 4 件 | オーナーの手での確かめが済み次第、下の「記録の欄」を埋め、この表の判定を Met に直します（確かめの結果が合わなければ Not Met にして、直し方を相談します） |

### 残る Unverified の確かめの手順（誰が何をするか）

| Target ID | 誰が | 何をするか | 記録の欄 |
| :--- | :--- | :--- | :--- |
| NFR8.56 | オーナー（`.env.local` のパスワードが要るため） | ①`apps/bouquet/gradlew -p apps/bouquet dbUp`、`seedStaff`、`bootRun` でアプリを動かし、仕入担当（`purchaser@example.com`）でログインして S-07（`/staff/projection`）が開くことを確かめる。②`apps/bouquet/gradlew -p apps/bouquet dbDown` でデータベースを止める（中身は残る）。③S-07 を開き直した時刻から、「在庫推移を表示できませんでした。もう一度お試しください。」が出るまでを、ストップウォッチで測る（10 秒以内）。途中の表が出ていないことも見る。④`dbUp` で戻し、S-07 が開くことを確かめる | 日付、測った秒数、結果、誰が確かめたか |
| NFR6.22 と AC5.3.1 | オーナー（書いた人とは別の人） | `docs/operation/bouquet/アカウントと受注の運用手順書.md` の手順を、書いてあるとおりに実機で動かし、履歴に残さない方法が動くことを確かめる | 同じ手順書の「確かめの記録」の欄（日付、結果、誰が確かめたか） |
| NFR3.2 | オーナー | 最新の Chrome、Safari、Edge で、`bootRun` で動かしたアプリの主要な流れ（商品一覧、注文、スタッフの受注一覧、在庫推移）を通し、画面が崩れないことと横スクロールが出ないことを見る | 日付、ブラウザーと版、結果、誰が確かめたか |
| T-SR | オーナー | macOS の VoiceOver（または NVDA）で、注文の入力、在庫の入力、在庫推移のグラフの読み上げを確かめる | 日付、読み上げソフトと版、結果、誰が確かめたか |

- NFR8.56 を、この段階で測らなかった理由：測るには仕入担当でログインする必要があり、そのパスワードは `apps/bouquet/.env.local` にしかありません。`.env.local` は開かない決まりなので、ログインして S-07 を開くことができませんでした。開発用のデータベースには触っていません。測り方の独自の一時スクリプトも作っていません。
- 4 件が済むまで、この段階は「失敗の条件」のままです。承認の質問で、オーナーが、この 4 件を後で確かめて承認するか、確かめてから承認するかを決めます。

## 既知の制限と残り

- 速さの 1 人の目標（NFR1.1 など 22 件）は、HEAD では再測定していません。各 Unit の `code-summary.md` の記録値が証拠です。再測定するには `measureSpeed`（約 35 分）を動かします。
- 負荷テストは、アプリが応答を返し終えるまでの時間で、ブラウザーの描画は含みません。クライアントとアプリとデータベースは、同じ PC（Docker を動かしている状態）で動かしました。
- ブラウザーで確かめた項目はすべて、実際の Chromium（Playwright の `e2eTest`）で動かしました。Chrome、Safari、Edge と読み上げソフトでは動かしていません。
- `NFR8.57`、`NFR8.64`：V8 がないことは、`db/migration` の一覧（V1〜V7）で確かめました。
- 横断の対応の検査（`sensor-traceability`）が `NFR8.56` の対象を「ファイルがない」と報告しますが、`ProjectionAddressTest.java` は存在します。対象の文字に説明文が続いているための読み違いです（詳細は `cross-unit-traceability.md`）。
