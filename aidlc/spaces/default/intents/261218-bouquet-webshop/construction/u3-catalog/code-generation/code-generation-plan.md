# コードの計画 - U3 商品の管理

## Summary

- Builds: 単品と花束の修正、花束の一覧、販売の停止と再開、欄と行ごとの誤り、同じ名前と同時の修正の断り、販売停止の花束の注文の断り、表の変更が止まったときに使う 3 つの操作
- Touches: `apps/bouquet/`（catalog、staffconsole、web、shared が中心。storefront、ordering、accounts は一部）、データベースの手順 V5（項目 2 個、決まり 7 個）、`docs/operation/bouquet/` の手順書 2 つ（更新）
- Tests: およそ 150 個を足す。部品のテスト約 45、データベースを使うテスト約 80、画面からの通しのテスト約 25。今ある 529 個も通し続ける（決まりを改めたものは直す）

## この計画で承認をいただくこと

| 項目 | 内容 |
| :--- | :--- |
| 新しいファイル | 下の「作るファイルと変えるファイル」にあるもの |
| データベースの形の変更 | 下の「データベースの変更」。NFR Design の Q1 で承認済みの内容 |
| 許可の仕組み | U3 で足す入口とアドレスに、今ある操作者の確認を付ける。仕組みそのものは変えない |
| 新しい操作 | Gradle の操作 3 つ。手元の開発用のデータベースだけが対象。Infrastructure Design の Q2 で承認済み |
| ライブラリ | 足さない。版も変えない |
| 手元でのコミット | テストが通る区切りごとに、今の作業ブランチにコミットする。push、Pull Request、マージは行わない |

## データベースの変更

`V5__catalog_revision.sql` を足します。V1〜V4 は書き換えません。

| 対象 | 足すもの | 決まり | 元 |
| :--- | :--- | :--- | :--- |
| `catalog.item` | `revision`（整数） | 空を許さない。決まった値 1。1 以上（`item_revision_range`） | Item.revision、BR16.1、NFR8.16 |
| `catalog.bouquet` | `revision`（整数） | 同じ（`bouquet_revision_range`） | Bouquet.revision、BR15.1、BR16.1 |
| `catalog.item`、`catalog.bouquet` の `name` | 前後に空白がないこと | `item_name_trimmed`、`bouquet_name_trimmed` | BR13.2、BR14.4、NFR Design の Q1 |
| 同じ | 1 つだけであること | `item_name_key`、`bouquet_name_key` | BR13.2、BR14.4、NFR1.15 |
| `catalog.bouquet_component` の `bouquet_id`、`item_id` | 組が 1 つだけであること | `bouquet_component_item_key` | BR14.3、NFR1.15 |

## 作るファイルと変えるファイル

| まとまり | 新しく作るもの | 変えるもの |
| :--- | :--- | :--- |
| shared | 制約の名前の取り出し（accounts から移す） | `Entrance`、`EntranceSteps`（要るときだけ）、`RefusalReason`、`EventLog`、`InputCheck`（上限の値を返す） |
| catalog | 商品の検査、行の押さえ、修正と一覧の形（修正の入力、花束の一覧の行、切り替えの結果）、名前の重なりの断り、表の変更が止まったときのプログラム（入口と中身） | `CatalogScreen`、`CatalogScreenService`、`CatalogReader`、`Item`、`Bouquet`、2 つの Repository、`ItemRegistration`、`BouquetRegistration`、`ItemView` |
| ordering | なし | `OrderingScreenService`（販売停止の断り） |
| accounts | なし | `RegistrationSteps`（移した部品を使う）。動きは変えない |
| web | 欄と文章の表の型、`MigrationFailureAnalyzer` | `FieldErrors`、`AccountField`、`Alert`、`AllowedAddresses`、`META-INF/spring.factories` |
| staffconsole | 商品の欄の文章の表、保存した知らせ | `ItemsController`、`BouquetsController`、`BouquetRows`、`ItemChoices`、`StaffPages`、`StaffMenu`、`MenuItem`、`StaffLoginController`（欄の誤りの渡し方） |
| storefront | なし | `ProductsController`、`OrderController`、`CustomerLoginController`（欄の誤りの渡し方） |
| 画面の部品 | `templates/staff/bouquets.html`（S-05） | `staff/items.html`、`staff/item-form.html`、`staff/bouquet-form.html`、`storefront/products.html`、`storefront/order-confirmation.html`、`web/parts.html`、`app.css`、`app.js` |
| 設定と手順 | `V5__catalog_revision.sql` | `build.gradle.kts`（操作 3 つ）、`docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md`、`docs/operation/bouquet/index.md` |
| テスト | U3 のテストのクラス。`src/test` と `src/e2eTest` の、今あるまとまりの下 | 下の「今あるテストの直し」 |

`.env.local` は、作業の中で開きません。`.env.example`、CI の設定、Compose の設定、`application.yml` は変えません。

### 今あるテストの直し

- `Item` と `Bouquet` の形が変わるので、直接作っている `ItemTest`、`CatalogRulesTest`、`CatalogStoreTest` を合わせます。
- 同じ名前の商品を 2 つ作っているテストは、名前を分けます。
- 花束を登録した後に S-05 を開くので、行き先を見ている `ScreenTest` と `AccessibilityTest` などを直します。
- 最初の画面とメニューの行き先が S-05 に変わるので、`RoleScreenTest` と `RoleMenuTest` などを直します。
- 上のほかのテストが失敗したら、テストではなくコードを直します。確かめる中身は弱めません。

## 設計の点検で残った点の答え

| 点 | 決めたこと |
| :--- | :--- |
| U2 の版に戻したときに動くか | U2 の形の登録の命令が、V5 の後も通ることと、V4 までしか知らない Flyway が止まらないことを自動テストで確かめる。Step 21 で、U2 のコードを別のフォルダーに取り出し、使い捨てのデータベースで 1 回動かして、登録と注文ができることも見る |
| 日本語の名前の渡し方 | プログラムの引数で渡す。Step 19 で、使い捨てのデータベースに対して動かし、化けないことを見る。化けるときは、UTF-8 の環境変数に替える |
| 操作を本物の手元のデータで試すか | 試さない。手元の開発用のデータベースには触らず、使い捨てのデータベースだけで確かめる |

## 進め方

- テストを 1 つ書き、失敗を確かめ、通す最小限を書き、整えます。下の Red、Green、Refactor は、この繰り返しを層ごとにまとめたものです。Red では、失敗した出力を記録します。
- 構造の変更と動作の変更は、別のコミットにします。テストが失敗している状態ではコミットしません。
- 画面の操作する部品には、テスト用の目印（`data-testid`）を付けます。
- 条件の値（カバレッジ 80%、複雑度 10、速さ 1 秒、待つ上限 2 秒など）は変えません。届かないときは、そのまま報告します。
- 同時の操作は、先の操作が待っていることをデータベースで確かめてから進めます。待つだけの処理は書きません。

## ステップ

### 準備

- [ ] Step 1: 動作を変えない準備をする。商品の検査を `CatalogScreenService` から分ける。欄の誤りの部品を、画面ごとの文章の表を受け取る形にする。制約の名前の取り出しを shared へ移す（NFR11.9）
- [ ] Step 2: 今あるテストがすべて通ることと、`unit-test-instructions.md` のコマンドが `@Tag("u3")` の付いたテストだけを動かすことを確かめる

### データベースの表

- [ ] Step 3 (Red): 次のテストを書く
  - V4 までのデータに V5 を当てても、商品、会員、受注がそのまま読め、更新の回数が 1 になること（NFR8.21）
  - 前後の空白、同じ名前、同じ単品のそれぞれで V5 が止まり、表もデータも変わらないこと（NFR8.22）
  - すべての空白の文字で、`InputCheck` と V5 の判断が同じこと（BR13.2）
  - 7 つの決まりに反する行が入らないこと（NFR1.15）。U2 の形の登録が通ること
- [ ] Step 4 (Green): `V5__catalog_revision.sql` を作る。上の表の `revision` 2 個と決まり 7 個を足す
- [ ] Step 5 (Refactor): 書き方を V1〜V4 にそろえる。同じ名前の商品を作っている今あるテストを直す

### 読み書き

- [ ] Step 6 (Red): 次のテストを書く
  - 登録した直後の更新の回数が 1 で、保存のたびに 1 増えること（BR16.1）
  - 行を押さえて今の値を読むこと、行がないこと、待つ上限の 2 秒、単品を押さえている間も花束を保存できること（NFR8.18）
  - 花束の置き換えが途中で失敗したら、何も変わらないこと（NFR8.15）
  - 花束の一覧、修正の内容、確定用の内容を、1 回の問い合わせで読むこと。件数と行の数で回数が増えないこと（NFR1.14、NFR8.24）
- [ ] Step 7 (Green): `Item` と `Bouquet` に更新の回数を足し、行の押さえと読み取りを作る
- [ ] Step 8 (Refactor): 重なりを除く

### 業務の決まり

- [ ] Step 9 (Red): 次のテストを書く
  - 入口：決まりに当たった例外を断りに変えても、操作者の確認の分が残ること。断りのログが 1 行で、故障のログが 0 行であること（NFR8.17、NFR10.11）
  - 検査：文章の表の各行、上限と下限の境目、リードタイム 0、空の行、50 行と 51 行、同じ単品、ない単品、1 度に全部の誤りを返すこと。登録と修正の両方（BR13.1、BR14.1〜BR14.3、NFR5.16、NFR5.17、NFR11.9）
  - 名前の重なり：前後の空白、自分自身、販売停止の花束、同時の 10 件、登録と修正の同時（BR13.2、BR14.4、NFR8.17）
  - 修正：確かめる順番、NOT_FOUND、ALREADY_UPDATED、壊れた更新の回数、同時の 10 件（BR13.3、BR14.5、BR16.1、NFR8.16）
  - 切り替え：両方の向き、同じ状態、修正との同時（BR15.1、NFR8.18）
  - 確定：販売停止の断り、受注と確定用の番号の表が変わらないこと、販売中に戻した後の同じ番号の確定、修正との同時（BR15.2、NFR8.19、NFR8.24）
  - 受注：商品を直しても、写した内容が変わらないこと（BR13.4、BR14.5、NFR8.20）
  - 変更のログ：5 つの操作で 1 行、断りと故障と変わらない切り替えで 0 行、名前とスタッフの個人情報が出ないこと（NFR10.9、NFR10.10、NFR6.10）
  - 2 つのプログラムを同じデータベースにつないだ、同時の修正と登録（NFR1.16）
- [ ] Step 10 (Green): 入口の形、検査、重なり、修正、一覧、切り替え、確定の断り、変更のログを作る
- [ ] Step 11 (Refactor): 複雑度 10 以下を確かめ、名前を要件の言葉に合わせる

### 入口とアドレス

- [ ] Step 12 (Red): 次のテストを書く
  - 許可の表に、U3 の入口とアドレスを足す。ある番号、ない番号、壊れた番号で、使えない人への応答が同じこと（BR16.2、NFR5.14、NFR5.15）
  - POST だけで変わり、印がなければ 403 になること（NFR5.18）
  - ログインの後の戻り先（BR16.3）
  - 得意先の画面に、販売停止の花束、仕入先、日数、購入単位、更新の回数が出ないこと。確定の断りで、番号を作り変えても、その花束の名前と価格が出ないこと（NFR5.19）
  - 作り変えた文字が、5 つの画面、誤り、知らせで、文字として出ること（NFR5.20）
  - 保存と切り替えの知らせ。知らない種類と番号を無視すること（NFR2.10）
  - データベースを止めた場合の、修正と切り替え（NFR8.23）。価格の境目の値が全画面で同じこと（NFR9.4）
- [ ] Step 13 (Green): 画面の処理とアドレスの一覧、メニューと最初の画面の行き先を作る
- [ ] Step 14 (Refactor): 共通の部分をまとめ、まとまりの境目の検査を通す

### 画面

- [ ] Step 15 (Red): 画面からの通しのテストを書く
  - 単品の登録の誤り、重なり、リードタイム 0、修正、空の購入単位、削除の操作がないこと（AC1.1.2〜AC1.1.5、AC1.2.3、BR13.5）
  - 花束の登録の誤り、重なり、同じ単品、行を外した後の誤りの結び付き（AC1.3.2〜AC1.3.4、NFR2.9）
  - 一覧、修正、販売の停止と再開、受注が変わらないこと（AC1.4.1〜AC1.4.5、BR14.6）
  - 確認の画面を開いた後の販売停止と「花束を選び直す」。花束がないときの文章（AC2.1.1、AC2.1.3、BR15.2、BR15.3）
  - ほかの人が先に更新した知らせと「最新の内容を見る」（BR16.1）
  - 役割ごとに使える画面（AC5.2.3 の 3 行）
  - キーボードだけで、花束の登録、修正、切り替えを行う 1 本。JavaScript を止めたときの、行の変更と修正（NFR2.11）
  - 新しい画面と状態の axe の検査。決まった幅と 100 文字の名前で横スクロールが出ないこと（NFR2.8、NFR3.4）
- [ ] Step 16 (Green): 画面、共通の部品、CSS、JavaScript を、`mockups.md` と `interaction-spec.md` に合わせて作る
- [ ] Step 17 (Refactor): 画面の共通の部品をまとめる

### 環境

- [ ] Step 18 (Red): 次のテストを書く
  - 止まったときの案内：5 つの決まりの名前と SQL State が出て、商品の名前が出ないこと。案内の見出しが手順書にあること（NFR10.12）
  - 探す操作：3 種類が同時にあるデータで、すべてが出ること。データを変えないこと
  - 直す操作：探す操作に出ないものを断ること、重なる名前を断ること、50 行の花束で途中の行を外しても順番が変わらないこと（表の中の並びを逆にしたデータも）、単品の番号が合わないときの断り、途中の失敗、V5 の後の断り
  - 探して直した後に V5 が最後まで進むこと（NFR8.22）
- [ ] Step 19 (Green): `MigrationFailureAnalyzer`、3 つの操作のプログラム、Gradle の操作を作る。使い捨てのデータベースで、日本語の名前を渡して確かめる
- [ ] Step 20: 速さを測るテストのデータを、単品 200 件、花束 100 件に増やし、U3 の画面と操作を足す（NFR1.12、NFR1.13）

### 仕上げ

- [ ] Step 21: 「すべて確かめる」を、何もない状態から動かす。カバレッジ 80% 以上、警告 0 件、複雑度 10 以下を確かめ、かかった時間を記録する。続けて速さを測る。U2 の版を V5 の後のデータベースで 1 回動かす
- [ ] Step 22: 手順書と `index.md` を直す。書いたとおりに動くことを、使い捨てのデータベースと自動テストの範囲で確かめる
- [ ] Step 23: 受入条件、決まり、条件と、コードやテストの対応の表を作る

## ストーリーとの対応

| ストーリー | 受入条件（U3 の分） | ステップ |
| :--- | :--- | :--- |
| US1.1 単品を登録する | AC1.1.2〜AC1.1.5 | 1、3〜17 |
| US1.2 単品を修正する | AC1.2.3 | 3〜17 |
| US1.3 花束を登録する | AC1.3.2〜AC1.3.4 | 1、3〜17 |
| US1.4 花束を修正し、販売を止める | AC1.4.1〜AC1.4.5 | 3〜17 |
| US2.1 花束を見て選ぶ | AC2.1.1 のうち販売停止を出さないこと、AC2.1.3 | 12、13、15、16 |
| US5.2 役割に応じた画面だけを使う | AC5.2.3 のうち、単品と花束の 3 行 | 12、13、15、16 |

Step 18〜23 は、上のすべてのストーリーを、今あるデータと環境で使えるようにするためのものです（NFR8.22、NFR10.12、NFR11.8）。

## この計画に入れないもの

- 届け日の計算の確かめ（AC1.2.1）と、注文の入力画面での販売停止の見せ方。U4 で作ります。
- 在庫の使える最後の日（AC1.2.2）。U5 で作ります。
- 商品の削除、変更の履歴の画面、花束の写真、一覧の絞り込みとページ分け。
- 20 人の負荷テスト、Safari と Edge での確認。
- push、Pull Request、マージ。オーナーの評価が終わってから、オーナーと決めます。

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
