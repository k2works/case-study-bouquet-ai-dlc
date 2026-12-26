# コードの計画 - U4 注文と受注

## Summary

- Builds: 届け日の範囲と確定の確かめ直し、同じ番号の再送で二重にならない確定、受注の一覧（絞り込み、並び、50 件ずつのページ）、受注の詳細と取り消し（3 つの断り）、出庫予定の集計（C5）、範囲が空の花束の案内、V6 の手順と止まったときの 2 つの操作
- Touches: `apps/bouquet/`（ordering、storefront、staffconsole、shared が中心。web、catalog は一部）、データベースの手順 V6（列 3 個、決まり 2 個、索引 4 個）、`docs/operation/bouquet/` の手順書 2 つ（更新）
- Tests: およそ 170 個を足す。部品のテスト約 50、データベースを使うテスト約 90、画面からの通しのテスト約 30。今ある 529 個以上も通し続ける（決まりを改めたものは直す）

## この計画で承認をいただくこと

| 項目 | 内容 |
| :--- | :--- |
| 新しいファイル | 下の「作るファイルと変えるファイル」にあるもの |
| データベースの形の変更 | 下の「データベースの変更」。NFR Design と Infrastructure Design で承認済みの内容 |
| 許可の仕組み | U4 で足す入口とアドレスに、今ある操作者の確認を付ける。仕組みそのものは変えない |
| 新しい操作 | Gradle の操作 2 つ（`findDuplicateSubmissions`、`reissueSubmissionKey`）。手元の開発用のデータベースだけが対象。Infrastructure Design の Q2 で承認済み |
| 既存の決まりの変更 | メッセージの上限を 1,000 文字から 200 文字へ。受注の一覧の並びを、注文番号順から出荷日順へ。どちらも機能設計で承認済み |
| ライブラリ | 足さない。版も変えない |
| 手元でのコミット | テストが通る区切りごとに、今の作業ブランチにコミットする。push、Pull Request、マージは行わない |

## データベースの変更

`V6__ordering_revision.sql` を足します。V1〜V5 は書き換えません。

| 対象 | 足すもの | 決まり | 元 |
| :--- | :--- | :--- | :--- |
| `ordering.customer_order` | `cancelled_at`（日時） | 空を許す | Order.cancelledAt、BR21.1 |
| 同じ | `cancelled_by_staff_id`（スタッフの番号） | 空を許す | Order.cancelledByStaffId、BR21.1 |
| 同じ | `cancelled_by_name`（文字列） | 空を許す。スタッフの氏名の写し | Order.cancelledByName、BR21.1、BR19.3 |
| 同じ | 取り消しの整合 | `CANCELLED` のときだけ 3 項目がそろう | BR21.1、NFR8.28 |
| 同じ | `submission_key` | 1 つだけであること | BR18.2、NFR8.25、NFR1.23 |
| 同じ | 索引 | （出荷日、注文番号）、（届け日）、（出荷日、状態） | BR19.1、BR19.2、BR22.1、NFR1.22 |
| `ordering.order_submission` | 索引 | 発行の日時 | BR18.1、NFR1.24 |

手順の先頭で、同じ確定用の番号の受注と、`CANCELLED` の行がないかを調べ、あれば、決まりの名前と数だけを出して止まります（NFR8.36）。構成の行（`item_id`）の索引は、Step 22 の測定が 0.5 秒を超えたときだけ、V7 で足します（Infrastructure Design の Q2）。

## 作るファイルと変えるファイル

| まとまり | 新しく作るもの | 変えるもの |
| :--- | :--- | :--- |
| shared | `DeliveryWindow`（届け日の範囲の計算）、断りの理由 `CANCEL_TOO_LATE` | `Limits`（メッセージ 200 文字）、`RefusalReason`、`EventLog`（U4 の行。文字を渡せない型）、応答のヘッダーの設定の確認 |
| ordering | 注文の検査の部品、確定、受注の読み取り（一覧のページ、詳細、自分の注文）、取り消し、出庫予定（C5）、一覧と詳細と取り消しの形、確定用の番号の期限と削除、表の変更が止まったときの案内と 2 つの操作のプログラム（入口と中身） | `OrderingScreenService`（検査と読み取りを分けた後、確かめ直しと同じ番号の探索を足す）、`CustomerOrderRepository`、`OrderSubmissionStore`、`PlacedOrder`、`OwnOrder`（状態と取り消した日） |
| catalog | なし | `CatalogParts`（`bouquetForOrder` の戻り値は変えず、範囲の計算に使う） |
| storefront | 確かめ直しの結果と取り消された注文の表示 | `OrderController`、`OrderConfirmation` の表示、`order-input.html`、`order-confirmation.html`、`order-done.html`、`products.html` |
| staffconsole | 受注の詳細と取り消し（S-11）、取り消しの確認の画面 | `OrdersController`（S-03 の絞り込み、ページ、並び）、`StaffMenu`、`MenuItem`、`StaffPages` |
| web | `MigrationFailureAnalyzer` に V6 の理由を足す | `FieldErrors`（届け日とメッセージの文章） |
| 画面の部品 | `templates/staff/order-detail.html`、`templates/staff/order-cancel.html` | `staff/orders.html`、`web/parts.html`、`app.css`、`app.js`（取り消しの小窓） |
| 設定と手順 | `V6__ordering_revision.sql` | `build.gradle.kts`（操作 2 つ）、`docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md`、`docs/operation/bouquet/index.md` |
| テスト | U4 のテストのクラス。`src/test` と `src/e2eTest` の、今あるまとまりの下 | 下の「今あるテストの直し」 |

`.env.local` は、作業の中で開きません。`.env.example`、CI の設定、Compose の設定、`application.yml` は変えません。

### 今あるテストの直し

- メッセージの上限が 200 文字になるので、1,000 文字を通すテストを直します。
- 受注の一覧の並びが出荷日順になるので、注文番号順を期待するテストを直します。
- 確定の確かめ直しで断りの順が決まるので、順を見ているテスト（`StoppedBouquetOrderTest` など）を直します。順は変わらないことを確かめます。
- `OrderingSchemaTest` に、V6 の制約と索引を足します。
- 画面のテスト（`ScreenTest`、`AccessibilityTest`）に、S-02a の範囲、S-03 のページ、S-11 を足します。
- 上のほかのテストが失敗したら、テストではなくコードを直します。確かめる中身は弱めません。

## 設計の点検で残った点の答え

| 点 | 決めたこと |
| :--- | :--- |
| V3 の制約と V6 | 取り消しの 3 列は V3 にない。V6 で足す。状態の値は `ACCEPTED` と `CANCELLED` で、画面の「受注済」「取消」は表示だけの名前 |
| Spring Data JDBC の `save` | 確定の書き込みは `JdbcClient` の `insert … on conflict do nothing returning` で行う。注文番号は今の番号の仕組みから取る |
| 確定用の番号の文字の確かめ | 同じ番号の探索の前に、壊れた文字は INVALID_INPUT で断る（故障にしない） |
| U3 の版に戻したときに動くか | Step 24 で、U3 のコードを別のフォルダーに取り出し、V6 の後の使い捨てのデータベースで 1 回動かし、注文ができることを見る。取消済みの受注が入った状態でも動かす |
| 操作を本物の手元のデータで試すか | 試さない。使い捨てのデータベースだけで確かめる |

## 進め方

- テストを 1 つ書き、失敗を確かめ、通す最小限を書き、整えます。下の Red、Green、Refactor は、この繰り返しを層ごとにまとめたものです。Red では、失敗した出力を記録します。
- 構造の変更と動作の変更は、別のコミットにします。テストが失敗している状態ではコミットしません。
- 画面の操作する部品には、テスト用の目印（`data-testid`）を付けます。
- 条件の値（カバレッジ 80%、複雑度 10、速さ 1 秒、待つ上限 2 秒など）は変えません。届かないときは、そのまま報告します。
- 同時の操作は、先の操作が待っていることをデータベースで確かめてから進めます。待つだけの処理は書きません。

## ステップ

### 準備

- [x] Step 1: 動作を変えない準備をする。`OrderingScreenService` から、注文の検査と読み取りを分ける。届け日の範囲の計算を `DeliveryWindow` に取り出す（今の動きのまま。NFR11.11）
- [x] Step 2: 今あるテストがすべて通ることと、`unit-test-instructions.md` のコマンドが `@Tag("u4")` の付いたテストだけを動かすことを確かめる

### データベースの表

- [x] Step 3 (Red): 次のテストを書く
  - V5 までのデータに V6 を当てても、受注と構成がそのまま読めること。取り消しの 3 列が空で入ること
  - 同じ確定用の番号、`CANCELLED` の行のそれぞれで V6 が止まり、表もデータも変わらないこと（NFR8.36）
  - 取り消しの整合の制約が、`CANCELLED` で 3 項目がそろわない行と、`ACCEPTED` で項目がある行を断ること（NFR8.28）
  - 同じ確定用の番号の 2 件目が入らないこと（NFR8.25）
- [x] Step 4 (Green): `V6__ordering_revision.sql` を作る。上の表の列 3 個、決まり 2 個、索引 4 個を足す
- [x] Step 5 (Refactor): 書き方を V1〜V5 にそろえる

### 読み書き

- [x] Step 6 (Red): 次のテストを書く
  - 確定の書き込み：`on conflict do nothing` で、2 件目が 0 行になり、同じ番号の受注を読み直して最初の注文番号と `created: false` を返すこと。同時の 10 件で受注が 1 件だけになること（NFR8.25、NFR1.23）
  - 構成の行を受注と同じ保存のまとまりで書き、途中で失敗したら受注も残らないこと（NFR8.27）
  - 一覧：出荷日、注文番号の順、50 件ずつ、全件数が別の 1 回の問い合わせ、絞り込み（届け日、出荷日、状態）、ページの補正。受注 100 件と 9,000 件で問い合わせの回数が同じこと（NFR1.17、NFR1.21）
  - 詳細：受注と構成を読む。ない番号。得意先に返す形にスタッフの項目が入らないこと（NFR5.27）
  - 取り消しの更新：1 回の命令で状態と 3 項目が書かれ、0 行のときは読み直して理由が決まること（NFR8.26）
  - 出庫予定：取り消していない受注の構成を単品ごとに合計し、両端を含み、to が from より前なら空を返すこと（NFR8.34）
  - 確定用の番号：発行のときに、24 時間より古いものが消え、受注は変わらないこと（NFR1.24）
- [x] Step 7 (Green): 確定の書き込み、一覧、詳細、取り消しの更新、出庫予定、番号の削除を作る
- [x] Step 8 (Refactor): 重なりを除く

### 業務の決まり

- [x] Step 9 (Red): 次のテストを書く
  - 届け日の範囲：今日と、花材がそろう日から求める最短と最長（今日から 90 日）の両端、範囲が空のとき（BR17.1〜BR17.5、NFR8.31、NFR8.32）
  - 入力の検査：4 つの欄とメッセージ 200 文字の境目、1 度に全部の誤りを返すこと（BR17.2〜BR17.4、NFR5.24）
  - 確定の順番：操作者、同じ番号の受注、入力、番号の期限、花束 NOT_FOUND、BOUQUET_STOPPED、範囲の確かめ直し、書き込み。24 時間後の再送でも最初の注文番号を返すこと。ほかの得意先の番号での再送を断ること（BR18.1〜BR18.4、NFR8.29、NFR8.30）
  - 取り消し：受注スタッフだけ。ALREADY_UPDATED を先に見る、CANCEL_TOO_LATE（出荷日以降）、NOT_FOUND。同時の 2 件で 1 件だけが取り消されること（BR21.1〜BR21.4、NFR8.26、NFR8.33）
  - 自分の注文：取り消された注文の表示（BR20.1、BR20.2）
  - ログ：受注、取り消し、再送、番号の削除の行が 1 行で、断りと故障では出ないこと。個人情報が出ないこと（NFR10.13〜NFR10.17、NFR6.12）
  - 速さの測定の前提：問い合わせの回数（NFR1.21）
  - データベースを止めた場合の確定と取り消し（NFR8.37）。商品を直しても受注の内容と価格が変わらないこと（NFR8.38、NFR9.5）
  - 2 つのプログラムを同じデータベースにつないだ、同時の確定と取り消し（NFR1.23）
- [x] Step 10 (Green): 確かめ直し、同じ番号の探索、期限、取り消し、一覧、出庫予定、ログを作る
- [x] Step 11 (Refactor): 複雑度 10 以下を確かめ、名前を要件の言葉に合わせる

### 入口とアドレス

- [x] Step 12 (Red): 次のテストを書く
  - 許可の表に、U4 の入口とアドレスを足す。C5 に画面のアドレスがないこと。使えない人への応答が同じこと（NFR5.21、NFR5.22、NFR5.29、NFR11.12）
  - POST だけで変わり、印がなければ 403 になること（NFR5.26）
  - 一覧の条件とページはアドレスに残り、個人情報が URL に入らないこと。応答に `Cache-Control: no-store` が付くこと（NFR6.11、NFR6.13）
  - 得意先の画面にスタッフの項目が出ないこと。作り変えた文字が文字として出ること。個人情報が消去済みの受注の表示（NFR5.27、NFR5.28、NFR7.3）
  - ほかの得意先の注文番号での表示を断ること（NFR5.23）
- [x] Step 13 (Green): 画面の処理とアドレスの一覧、メニューの行き先を作る
- [x] Step 14 (Refactor): 共通の部分をまとめ、まとまりの境目の検査を通す

### 画面

- [x] Step 15 (Red): 画面からの通しのテストを書く
  - 注文の入力：届け日の範囲、メッセージ 200 文字、誤りの文章、範囲が空の案内と「確認へ進む」がないこと（AC2.4.1〜AC2.4.7、AC1.2.1、BR17.5）
  - 確認と確定：確かめ直しで範囲外になったときの知らせ、再送で二重にならないこと、完了の画面（AC2.5.1〜AC2.5.6）
  - 受注の一覧：絞り込み、ページ、並び、取り消しの文字（AC3.1.1〜AC3.1.5）
  - 詳細と取り消し：確認の小窓、JavaScript を止めたときの別の確認の画面、3 つの断りの文章（AC3.2.1、AC3.2.2、AC3.3.1〜AC3.3.5）
  - 自分の注文：取り消された注文の表示
  - 役割ごとに使える画面（AC5.2.1〜AC5.2.4 の受注の分）
  - キーボードだけの操作を 1 本。新しい画面と状態の axe の検査。決まった幅と長い文字で横スクロールが出ないこと（NFR2.12〜NFR2.16、NFR3.5）
- [x] Step 16 (Green): 画面、共通の部品、CSS、JavaScript を、`mockups.md` と `interaction-spec.md` に合わせて作る
- [x] Step 17 (Refactor): 画面の共通の部品をまとめる

### 環境

- [x] Step 18 (Red): 次のテストを書く
  - 止まったときの案内：決まりの名前、SQL State、重なった番号の数だけが出て、番号の値が出ないこと。案内の見出しが手順書にあること（NFR10.18）
  - `findDuplicateSubmissions`：重なりのあるデータの組をすべて出し、データを変えないこと
  - `reissueSubmissionKey`：探す操作に出ない受注を断ること、組の最後の 1 件を断ること、途中の失敗、V6 の後の断り、新しい値が発行の記録に入らないこと
  - 探して直した後に V6 が最後まで進むこと（NFR8.36）
- [x] Step 19 (Green): `MigrationFailureAnalyzer` の追加、2 つの操作のプログラム、Gradle の操作を作る。使い捨てのデータベースで確かめる

### 速さと仕上げ

- [x] Step 20: 速さを測るテストのデータに、受注 9,000 件（1 割が取消）を足し、S-03、S-11、確定、取り消し、出庫予定を足す（NFR1.17〜NFR1.19、NFR1.22）。出庫予定が 0.5 秒を超えたときだけ、`item_id` の索引を V7 で足す（Step 22 の結果で決める）
- [x] Step 21: 「すべて確かめる」を、何もない状態から動かす。カバレッジ 80% 以上、警告 0 件、複雑度 10 以下を確かめ、かかった時間を記録する。続けて速さを測る
- [x] Step 22: 速さの結果で、構成の行の索引の要不要を決める。要らなければ足さず、結果を記録する
- [x] Step 23: 手順書と `index.md` を直す（2 つの操作、表の変更が止まったとき、取消済みの受注の確認と直し方）。書いたとおりに動くことを、使い捨てのデータベースと自動テストの範囲で確かめる
- [ ] Step 24: U3 の版を V6 の後のデータベース（取消済みの受注入り）で 1 回動かし、注文ができることを見る
- [x] Step 25: 受入条件、決まり、条件と、コードやテストの対応の表を作る

## ストーリーとの対応

| ストーリー | 受入条件（U4 の分） | ステップ |
| :--- | :--- | :--- |
| US1.2 届け日の計算 | AC1.2.1〜AC1.2.3 | 1、3〜17 |
| US2.4 注文の入力 | AC2.4.1〜AC2.4.7 | 1、3〜17 |
| US2.5 注文の確定 | AC2.5.1〜AC2.5.6 | 3〜17 |
| US3.1 受注の一覧 | AC3.1.1〜AC3.1.5 | 3〜17 |
| US3.2 受注の詳細 | AC3.2.1、AC3.2.2 | 3〜17 |
| US3.3 受注の取り消し | AC3.3.1〜AC3.3.5 | 3〜17 |
| US5.2 役割に応じた画面だけを使う | AC5.2.1〜AC5.2.4 の受注の分 | 12、13、15、16 |

Step 18〜25 は、上のすべてのストーリーを、今あるデータと環境で使えるようにするためのものです（NFR8.36、NFR10.18、NFR11.10）。

## この計画に入れないもの

- 在庫の使える最後の日（AC1.2.2 のうち在庫の推移）と、出庫予定を使う画面。U5 と U6 で作ります。
- 電話注文の入力（U8）。範囲の計算は共有の部品として用意します。
- 個人情報の消去の操作（U7）。表示だけ対応します。
- 20 人の負荷テストの実行、Safari と Edge での確認。結果の正しさを見る 20 人の同時のテストは入れます。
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
