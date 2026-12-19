# コードの計画 - U1 最初に通す版

## Summary

- Builds: 単品と花束の登録から、会員登録、注文、受注一覧までを、画面からデータベースまで通して動かす最小の版（画面 11 枚、データベースの表 10 個）
- Touches: `apps/bouquet/`（新規）、`.github/workflows/bouquet-ci.yml`（新規）、`docs/operation/bouquet/` の手順書（新規 1、更新 1）、`mkdocs.yml`（1 行追加）
- Tests: およそ 130 個。部品のテスト約 60、データベースを使うテスト約 55、画面からの通しのテスト約 15

## この計画で承認をいただくこと

| 項目 | 内容 |
| :--- | :--- |
| 新しいファイル | 下の「作るファイル」にあるもの |
| データベースの表 | 下の「データベースの表」にある 10 個の表と 1 つの通し番号 |
| ログインと許可の仕組み | Step 9〜14。作り方は `security-design.md` のとおり |
| 使うライブラリの正確な版 | 下の「ライブラリの版」 |
| 手元でのコミット | テストが通る区切りごとに、今の作業ブランチにコミットする。push と Pull Request は、Bolt 1 の動作をオーナーが確かめて承認した後に行う |

## ライブラリの版

種類は、2026-12-19 に承認された一覧のとおりです。ビルドの初めに、この組み合わせで動くことを確かめます。動かないものがあれば、勝手に替えず、版の候補を付けてお聞きします。

| 使うもの | 版 |
| :--- | :--- |
| Java | 25（Gradle の toolchain で固定） |
| Gradle（Wrapper） | 9.9.4。配布物の SHA-256 も確かめる |
| Spring Boot | 4.2.1。Spring Data JDBC、Spring Security、Thymeleaf、Flyway、JUnit、AssertJ、Testcontainers、PostgreSQL ドライバーは、これが決める版を使う |
| Spring Modulith | 2.2.0 |
| Bouncy Castle | 1.87 |
| PostgreSQL の Docker イメージ | `postgres:18.7` |
| JaCoCo | 0.8.16 |
| Checkstyle、Spotless、google-java-format | 14.5.0、8.12.0、2.0.0 |
| Playwright（Java）、axe（Java） | 1.66.1、4.14.1 |
| ESLint と、その公式の推奨設定 `@eslint/js` | 10.17.0 と、同じ 10 系 |
| Prettier | 3.10.3 |

すべての版を、Gradle の固定ファイルと `package-lock.json` で固定します（NFR11.5）。

## データベースの表

部品ごとにスキーマを分け、番号付きの SQL で作ります。どの項目も `entities.md` にあるものです。

| スキーマと表 | 項目 | 決まり | 元 |
| :--- | :--- | :--- | :--- |
| `accounts.staff_member` | `staff_id`、`name`、`email`、`password_hash` | `staff_id` は自動の番号で主キー。`email` は重なりなし。空でない、長さの上限 | StaffMember、BR2.2 |
| `accounts.staff_role` | `staff_id`、`role` | 2 つで主キー。`role` は 3 つの値だけ | StaffMember.roles |
| `accounts.customer` | `customer_id`、`name`、`email`、`phone`、`password_hash` | `customer_id` は自動の番号で主キー。`email` は重なりなし | Customer、BR2.2 |
| `accounts.login_session` | `session_id`、`account_kind`、`account_id`、`last_activity_at` | `session_id`（SHA-256 の値）が主キー | LoginSession、NFR4.4 |
| `catalog.item` | `item_id`、`name`、`shelf_life_days`、`purchase_unit`、`lead_time_days`、`supplier_name` | `item_id` は自動の番号で主キー。数の範囲 | Item、BR3.1 |
| `catalog.bouquet` と `catalog.bouquet_component` | 花束：`bouquet_id`、`name`、`price`、`sale_status`。構成：`bouquet_id`、`line_no`、`item_id`、`quantity` | 構成は `bouquet_id` と `line_no` で主キー。`item_id` は単品を指す。数の範囲 | Bouquet、BR3.2 |
| `ordering.order_submission` | `submission_key`、`operator_kind`、`operator_id`、`issued_at` | `submission_key` が主キー | OrderSubmission、BR4.3 |
| `ordering.customer_order` と `ordering.customer_order_component` | 受注：`order_number`、`channel`、`status`、`received_at`、`submission_key`、`customer_id`、`orderer_name`、`orderer_phone`、`bouquet_id`、`bouquet_name`、`price`、`delivery_date`、`shipping_date`、`recipient_name`、`recipient_address`、`recipient_phone`、`message`。構成：`order_number`、`line_no`、`item_id`、`item_name`、`quantity` | `order_number` が主キー。構成は `order_number` と `line_no` で主キー | Order、BR4.5〜BR4.7 |
| `ordering.order_number_seq` | 通し番号 | 1 から始める | BR4.7 |

- 表は、花束と受注の構成を分けて数えると 10 個です。`line_no` は、構成の行の順番を表す番号です。
- 上限の長さと大きさは、NFR Requirements の Q5 の値です。
- スキーマをまたぐ外部キーは作りません。受注の `submission_key` も、発行の記録が消えた後に残す決まりなので、外部キーにしません。
- Flyway の実行の記録（`flyway_schema_history`）は、道具が自動で作ります。

## 作るファイル

Java のパッケージの元は `com.bouquet` です。1 つのクラスごとのファイル名は、下のまとまりの中で決めます。

| 場所 | 中身 |
| :--- | :--- |
| `apps/bouquet/` の直下 | `settings.gradle.kts`、`build.gradle.kts`、`gradle.properties`、`gradlew`、`gradlew.bat`、`gradle/`（Wrapper、版の一覧）、固定ファイル、`package.json`、`package-lock.json`、`eslint.config.js`、`.prettierrc.json`、`compose.yaml`、`.env.example`、`.gitignore`、`README.md` |
| `apps/bouquet/config/checkstyle/` | Checkstyle の設定 |
| `src/main/java/com/bouquet/` | `shared`、`accounts`、`catalog`、`ordering`、`storefront`、`staffconsole`、`web` の 7 つのまとまりと、起動のクラス |
| `src/main/resources/` | `application.yml`、`application-dev.yml`、`db/migration/`（`V1__accounts.sql`、`V2__catalog.sql`、`V3__ordering.sql`）、`templates/`（画面 11 枚、失敗の画面、見つからない画面、共通の部品）、`static/`（CSS 1 つ、JavaScript 1 つ）、ログの設定 |
| `src/test/java/com/bouquet/` | 部品のテストと、データベースを使うテスト |
| `src/e2eTest/java/com/bouquet/` | 画面からの通しのテストと、速さを測るテスト |
| `src/test/resources/` | `application-test.yml` |
| リポジトリのほかの場所 | `.github/workflows/bouquet-ci.yml`、`docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md`（新規）。`docs/operation/bouquet/index.md` の表の更新、`mkdocs.yml` の目次に 1 行追加 |

`apps/bouquet/.gitkeep` は、ほかのファイルができるので消します。今ある `docker-compose.yml`、`Dockerfile`、`.gitignore`、ほかの GitHub の設定は変えません。

## 設計の点検で残った点の答え

動かす環境の設計の点検で出た 8 件は、コードで次のように決めます。

| 指摘 | 決めたこと |
| :--- | :--- |
| R-01 設定ファイルがない CI | テストは `.env.local` を読まない。テスト用の設定（`test`）で動き、パスワードは実行のたびに自分でランダムに作る。`.env.local` を読むのは「アプリを動かす」「データベースを動かす」「初期データを入れる」だけで、この 3 つは Gradle が開発用の設定（`dev`）で動かす。どちらの設定もないときは、初期データは動かず、Cookie に Secure が付く |
| R-02 データベース | 版は `gradle.properties` の 1 か所に書き、Compose とテストの両方がこれを読む。テスト用も `127.0.0.1` だけに結び付ける。命令の 5 秒の上限は、アプリの接続の設定に書くので、開発用にもテスト用にも効く。データの置き場は PostgreSQL 18 の新しい場所（`/var/lib/postgresql`）に合わせる |
| R-03 公開される記録 | 失敗したときに残すのは、テスト結果の HTML と画面の写真だけ。動画と操作の記録（トレース）は残さない。ログの検査が失敗したときは、値ではなく項目の名前だけを出す |
| R-04 CI の運用 | 固定した Action の番号は、Bolt の終わりごとに見直す。外の人の初回の実行を承認制にする設定と、「合格しないと入れられない」設定の確かめ方を、手順書に書く。`main` の失敗は、Bolt の終わりに私も確かめる |
| R-05 手元に要るもの | Java 25、Docker、Node 24 以上。手順書に表で書く。CI の Node は 26。操作を Gradle にするのは、CI と同じ 1 つの操作で確かめるため（NFR11.4） |
| R-06 Git に入れないもの | `apps/bouquet/.gitignore` に `.gradle/` などを書き、出力はすべて `build/` の下に集める。オーナーは、`.env.local` をエディターで開いてスタッフのパスワードを見る。手順書に書く |
| R-07 対応の表の抜け | このステージの対応の表と、Step 18 と Step 20 で、NFR11 を確かめる |
| R-08 SLO | 本番の環境を決めるときの宿題として記録に残す。それまでのログの「故障」は、Bolt の動作確認のたびに私が見て報告する |

## 進め方

- テストを 1 つ書き、失敗を確かめ、通す最小限を書き、整えます。下の Red、Green、Refactor は、この繰り返しを層ごとにまとめたものです。Red では、失敗した出力を記録します。
- 構造の変更と動作の変更は、別のコミットにします。テストが失敗している状態ではコミットしません。
- 画面の操作する部品には、テスト用の目印（`data-testid`）を付けます。
- 条件の値（カバレッジ 80%、複雑度 10、速さ 1 秒など）は下げません。届かないときは、そのまま報告します。

## ステップ

### 準備

- [x] Step 1: 骨組みを作る。Gradle、7 つのまとまりの空のパッケージ、起動のクラス、設定ファイル、`apps/bouquet/.gitignore`、固定ファイル。警告を失敗にする設定も入れる（NFR11.2、NFR11.5）
- [x] Step 2: テストを動かせるようにする。JUnit、AssertJ、Testcontainers（`127.0.0.1` だけ）、JaCoCo、Playwright の設定。起動するだけのテストを 1 つ動かし、`unit-test-instructions.md` のコマンドで動くことを確かめる。まとまりの境目の検査（Spring Modulith）もここで入れる（NFR11.3、BR5.3）

### データベースの表

- [x] Step 3 (Red): 空のデータベースから表ができること、2 回動かしても変わらないこと、重なりなし・必須・範囲の決まりに反する行が入らないことのテストを書く
- [x] Step 4 (Green): `V1__accounts.sql`、`V2__catalog.sql`、`V3__ordering.sql` で、上の 10 個の表と通し番号を作る（NFR8.6、NFR1.5）
- [x] Step 5 (Refactor): 名前と決まりの書き方をそろえる

### 読み書き

- [x] Step 6 (Red): 7 つのデータの保存と読み出し、一覧の並び、一覧の問い合わせの回数が 1 件でも 20 件でも同じこと、同時の 20 件の注文番号が重ならないことのテストを書く
- [x] Step 7 (Green): accounts、catalog、ordering の読み書きを作る。一覧は、一覧用の型で 1 回で読む（NFR1.4、NFR8.3、BR3.1、BR3.3、BR4.7、BR4.9）
- [x] Step 8 (Refactor): 重なりを除く

### 業務の決まり

- [x] Step 9 (Red): 次のテストを、まとまりごとに 1 つずつ書く
  - shared：日本時間の時計、結果の形、入力の上限（BR1.1、BR1.3）
  - accounts：パスワードの保存と照合、見つからないときも計算すること、ログインの入れ替え、操作者の確認の 4 つの理由、開発用の初期データ（BR2.1〜BR2.5、BR5.1、BR7.1、BR7.2、NFR4.1〜NFR4.6）
  - catalog：単品と花束の登録、日数の計算、部品用の 3 つの入口（BR3.1〜BR3.5）
  - ordering：確定用の番号、注文の確定、内容を写すこと、自分の注文だけを読めること、注文番号の見せ方（BR4.3〜BR4.9、BR5.4）
- [x] Step 10 (Green): 4 つのまとまりの決まりと、部品用の入口（C0、C1、C3、C4 の形）を作る
- [x] Step 11 (Refactor): 複雑度 10 以下を確かめ、名前を要件の言葉に合わせる

### 入口とアドレス

- [x] Step 12 (Red): 次のテストを書く
  - 許可の表と、入口・アドレス・使ってよい一覧の突き合わせ。表のすべての操作を 5 種類の人で呼ぶこと（NFR5.1〜NFR5.4、BR5.1〜BR5.3）
  - 一覧にないアドレスは 404、CSRF の印がない送信は 403、応答の見出し、Cookie の設定、ログインのたびの印と番号の入れ替え（NFR4.5、NFR5.5、NFR5.7、NFR6.4）
  - 途中の失敗で何も残らないこと、同時の会員登録が 1 つだけ成功すること、故障が `failed` になりログに 1 回だけ残ること（NFR8.1、NFR8.2、BR1.2、BR1.5、NFR10.1、NFR10.2）
  - データベースを止めた場合と一時停止した場合に、10 秒以内に失敗の画面が出て、戻すと 30 秒以内に使えること。`/health` の答え（NFR8.5、NFR10.4）
  - プログラムを入れ直しても、ログインと注文の途中が続くこと（NFR8.4、NFR1.3）
  - ログとアドレスに個人情報が出ないこと。壊れた入力でも調べる（NFR6.1、NFR6.2、BR1.4、NFR10.3、NFR10.5）
- [x] Step 13 (Green): 画面用の入口（外側と内側の 2 段）、アドレスの処理、Spring Security の設定、問い合わせ番号、ログ、失敗の画面、`/health` を作る
- [x] Step 14 (Refactor): 共通の部分をまとめる

### 画面

- [x] Step 15 (Red): 画面からの通しのテストを書く
  - 主な流れ 1 本：スタッフが単品と花束を登録し、得意先が会員登録をして注文し、スタッフが受注一覧で見る（AC5.1.1、AC1.1.1、AC1.3.1、AC2.1.1、AC2.1.2、AC2.2.1、AC2.2.6、AC2.4.6、AC2.5.1、AC3.1.1）
  - 同じ流れを、キーボードだけで 1 本、JavaScript を止めて 1 本（NFR2.2、BR4.1、BR4.2）
  - 会員がログインして注文へ戻る流れ（AC2.3.1、BR2.4、BR4.1）、ほかの得意先の注文が見えないこと（AC5.2.4）、役割が違う人の行き先（AC5.2.3、BR5.2、BR6.1、BR6.2）
  - 11 画面の axe の検査、誤りの読み上げ、375 px と 1280 px で横スクロールが出ないこと（NFR2.1、NFR2.3、NFR3.1、NFR3.2）
- [x] Step 16 (Green): 11 枚の画面、共通の枠（メニュー、店の連絡先、失敗と誤りの見せ方）、CSS、JavaScript（保存中のボタン、花束の行の増減）を、`mockups.md` に合わせて作る（BR4.2、BR4.8、BR6.1）
- [x] Step 17 (Refactor): 画面の共通の部品をまとめる。`th:utext` の禁止、今の日時を求めるコードの禁止、ほかのスキーマを読む SQL の禁止の検査を入れる（NFR5.7、NFR9.1、NFR11.3）

### 環境

- [x] Step 18: `compose.yaml`、`.env.example`、Gradle の操作（準備、データベースを動かす・止める、アプリを動かす、初期データを入れる、すべて確かめる、速さを測る、データベースを空にする）、CI の設定を作る。準備は、今ある `.env.local` を書き換えないことを確かめる。「データベースを空にする」は、消すことを示す引数がなければ動かないことを確かめる（NFR6.3、NFR11.1、NFR11.4）
- [x] Step 19: 速さを測るテストを作る。受注 100 件、単品 50 件、花束 20 件を入れ、30 回温めた後に 100 回測る（NFR1.1、NFR1.2）

### 仕上げ

- [x] Step 20: 「すべて確かめる」を、何もない状態から 1 回動かす。カバレッジ 80% 以上、警告 0 件、複雑度 10 以下を確かめる。続けて速さを測る。公開の記録に出して困る値がないことも確かめる
- [x] Step 21: 手順書を書き、書いたとおりに動かして確かめる。`docs/operation/bouquet/index.md` と `mkdocs.yml` の目次を更新する
- [x] Step 22: 受入条件、決まり、条件と、コードやテストの対応の表を作る

## ストーリーとの対応

| ストーリー | 受入条件（U1 の分） | ステップ |
| :--- | :--- | :--- |
| US5.1 スタッフとしてログインする | AC5.1.1 | 9、10、12、13、15、16 |
| US1.1 単品を登録する | AC1.1.1 | 3〜16 |
| US1.3 花束を登録する | AC1.3.1 | 3〜16 |
| US2.1 花束を見て選ぶ | AC2.1.1、AC2.1.2 | 6、7、15、16 |
| US2.2 会員登録をする | AC2.2.1、AC2.2.6 | 9、10、12、13、15、16 |
| US2.3 ログインとログアウトをする | AC2.3.1 | 9、10、15、16 |
| US2.4 届け日と届け先を指定する | AC2.4.6 | 15、16 |
| US2.5 内容を確かめて注文する | AC2.5.1 | 3〜16 |
| US3.1 受注を一覧で確かめる | AC3.1.1 | 6、7、15、16 |
| US5.2 役割に応じた画面だけを使う | AC5.2.3、AC5.2.4 の U1 の分 | 9、10、12、13、15 |

## この計画に入れないもの

- 二重の注文の防止、届け日の範囲、欄ごとの誤りの理由、ログアウト、ログインの停止と期限。U2〜U4 で作ります（`rules.md` の「U1 では守らない決まり」）。このため、U1 の版は本番では使いません。
- 20 人の負荷テスト、Chrome・Safari・Edge での確認。Build and Test で行います。
- 設計書と ADR を `docs/` に写す作業。Bolt 1 の承認の後に、分けて提案します。

## Sources

- `functional-design/`、`nfr-requirements/`、`nfr-design/`、`infrastructure-design/` のすべての文書
- `inception/contract-design/contract-summary.md`、`inception/domain-design/components.md`、`inception/units-generation/unit-of-work.md`、`inception/units-generation/unit-of-work-story-map.md`
- `inception/requirements-analysis/requirements.md`、`inception/user-stories/stories.md`、`inception/refined-mockups/mockups.md`、`inception/refined-mockups/interaction-spec.md`

## Testing Contract

```json
{
  "version": 1,
  "methodology": "tdd",
  "source": "team",
  "ordering": "失敗するテストを 1 つ書いて失敗を確認し、そのテストを通す最小限の実装を書き、テストが通る状態でリファクタリングする。",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "brownfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra`, `classic` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: tdd\n- **Ordering**: 失敗するテストを 1 つ書いて失敗を確認し、そのテストを通す最小限の実装を書き、テストが通る状態でリファクタリングする。\n- **Methodology evidence**: `CLAUDE.md` の TDD の三原則と、開発体制についてのオーナーの回答に基づきます。\n- テストの量は Standard を下限にします。本番で使う機能は、これより減らしません。\n- 全体の行カバレッジは 80% 以上を必須にします。在庫推移などの業務ルールの部分は 90% を目標にします。目標に届かなくても、マージは止めません。\n- E2E テスト（画面から通しで動かすテスト）は、Bolt ごとに主要な流れを 1〜数本作ります。すべての受入条件を E2E で確かめることはしません。\n- `main` に入れる前に、CI でビルド、lint、すべてのテストを実行します。1 つでも失敗したら入れません。\n- テストフレームワークは、技術スタック選定で決めます。"
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "tdd",
    "runner_step": "Verify the existing test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Verify the existing test runner/configuration and record the exact unit-scoped command.",
      "Data model / database behavior - Red: write the failing tests and record the failing command output.",
      "Data model / database behavior - Green: implement only enough behavior to pass.",
      "Data model / database behavior - Refactor: improve the implementation while tests stay green.",
      "Repository / data access - Red: write the failing tests and record the failing command output.",
      "Repository / data access - Green: implement only enough behavior to pass.",
      "Repository / data access - Refactor: improve the implementation while tests stay green.",
      "Business logic - Red: write the failing tests and record the failing command output.",
      "Business logic - Green: implement only enough behavior to pass.",
      "Business logic - Refactor: improve the implementation while tests stay green.",
      "API / endpoint - Red: write the failing tests and record the failing command output.",
      "API / endpoint - Green: implement only enough behavior to pass.",
      "API / endpoint - Refactor: improve the implementation while tests stay green.",
      "Frontend behavior - Red: write the failing tests and record the failing command output.",
      "Frontend behavior - Green: implement only enough behavior to pass.",
      "Frontend behavior - Refactor: improve the implementation while tests stay green.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:c07707abe073f8a81b5dcc9f438ed70970540e8efa8bb806f3b9c226bf0935d4",
  "contract_sha256": "sha256:2d6fd39b58a963f70bcd67a3095ce8c0360856fbc151be80a7b95c6f07707cdf"
}
```
