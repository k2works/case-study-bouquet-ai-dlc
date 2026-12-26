# コードの計画 - U6 在庫推移

## Summary

- Builds: 在庫推移の画面（S-07。グラフを除く）、14 日分の日別の在庫予定数の計算（廃棄と不足を含む）、単品の選択、案内の状態、C6 の読み取りの取引の直し（U5 から引き継いだ指摘）
- Touches: `apps/bouquet/`（新しい `projection` のまとまりが中心。inventory は C6 の取引の直しだけ。staffconsole、web は一部）、`docs/operation/bouquet/` の手順書（速さの測り方を更新）。データベースの手順は足さない
- Tests: およそ 85 個を足す。計算の単体テスト約 30、部品とデータベースを使うテスト約 40、画面からの通しのテスト約 15。今ある U1〜U5 のテストも通し続ける

## この計画で承認をいただくこと

| 項目 | 内容 |
| :--- | :--- |
| 新しいファイル | 下の「作るファイルと変えるファイル」にあるもの |
| 新しいまとまり | `com.bouquet.projection`（`internal`、`screen`）。NFR Design の `logical-components.md` で承認済み |
| データベースの形の変更 | なし。表も手順（V8）も足さない。索引は、測って 1 年前で 2 秒を超えたときだけ、そのとき承認を得て足す（Infrastructure Design の Q1） |
| 今ある部品の直し | `inventory` の C6 の読み取りを、新しい取引（読み取り専用、`repeatable read`）で始める形に直す。項目と意味は変えない。U5 の指摘（呼ぶ側がすでに取引の中にいると、設定が無視される）への対応（NFR8.47、NFR8.53） |
| 許可の仕組み | S-07 の入口とアドレスに、今ある操作者の確認（仕入スタッフと受注スタッフ）を付ける。仕組みそのものは変えない |
| 設計の文書の更新 | なし（`interaction-spec.md` の S-07 の文章は、コードを書くときに点検し、足りなければ足す。足すときは、画面とテストと同じ文章にする） |
| ライブラリ | 足さない。版も変えない |
| 手元でのコミット | テストが通る区切りごとに、今の作業ブランチにコミットする。push、Pull Request、マージは行わない |

## データベースの変更

なし。`projection` は表を持たず、在庫の表、入荷予定の表、受注の表を直接読みません（NFR11.17）。値は C3、C5、C6 の入口からだけ読みます。

## 作るファイルと変えるファイル

| まとまり | 新しく作るもの | 変えるもの |
| :--- | :--- | :--- |
| projection（新規） | `package-info.java`（まとまりの宣言）。`internal`：計算（渡された値だけで結果を返す。import は標準のクラスだけ）、計算の入力と結果（ProjectionInput、ProjectionDay、Projection）、入口の部品（操作者の確認、今日の決定、C3、C6、C5 の読み取り、計算の呼び出し、案内の状態の判断。`Entrance.runInSteps` を使い、確認だけを 1 つの段にして接続を放し、読み取りは取引の外で行う）。`screen`：S-07 に返す形（単品の選択の行、表の 1 行、まとめ、案内の状態）。`parts` は作らない | なし |
| inventory | なし | `InventoryPartsService`（C6 の取引の作りだけ。構造の変更として別のコミット）。`StockReads` など、必要な範囲だけ |
| catalog、ordering | なし | なし（C3、C5 を使う。呼び出しの形は変えない） |
| shared | なし | 必要なら画面の文章の部品だけ（`EventLog` の項目は足さない） |
| staffconsole | S-07 の入口（アドレス `/staff/projection`、GET の形。単品の選択、表の表示、案内） | `StaffMenu`、`MenuItem`、`StaffPages`（メニューの「在庫推移」。仕入スタッフと受注スタッフ）、S-06 へのボタン（仕入スタッフだけ） |
| web | なし | 許可の表（S-07 のアドレスを仕入スタッフと受注スタッフに）、`FieldErrors`（要るときだけ） |
| 画面の部品 | `templates/staff/projection.html`（S-07）、表と注意の部品 | `web/parts.html`、`app.css`、`app.js`（単品を選んだだけで切り替える動き。JavaScript が止まっていても「表示する」ボタンで使える） |
| 設定と手順 | なし | `build.gradle.kts`（速さを測る操作の設定が要るときだけ）、`docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md`、`docs/operation/bouquet/index.md`（S-07 の測り方を足す。表の変更の節は変えない） |
| テスト | U6 のテストのクラス。`src/test` と `src/e2eTest` の `projection` と今あるまとまりの下 | 下の「今あるテストの直し」 |

`.env.local` は、作業の中で開きません。`.env.example`、CI の設定、Compose の設定、`application.yml` は変えません。

### 今あるテストの直し

- メニューの項目と許可の表のテストに、U6 の行を足します。
- 境目の検査（まとまりどうしの呼び出しの決まり）に、projection を足します（計算の部分は標準のクラス以外を import しない。在庫、入荷予定、受注の表を読まない）。
- 上のほかのテストが失敗したら、テストではなくコードを直します。確かめる中身は弱めません。

## 引き継ぎと設計の点検で残った点の答え

| 点 | 決めたこと |
| :--- | :--- |
| U5 の指摘：C6 の `repeatable read` と読み取り専用が、呼ぶ側の取引の中では無視される（Major） | 最初に直す。Red：外側の取引（`read committed`）の中から C6 を呼び、保存と同時に読んでも同じ時点の内容であることを確かめるテスト。Green：C6 の内側を新しい取引で始める。別のコミットにする（NFR8.47、NFR8.53） |
| U5 の指摘：入荷予定の修正と削除が、1 件ずつの命令になっている（Minor、最大 50 件） | U6 では直さない。Build and Test の `measureSpeed` で、S-06 の保存の速さに影響するかを測り、影響があれば報告する |
| 接続の数（上限 10 本、待つ 3 秒） | S-07 の入口は取引の外で読むので、1 回の操作が握る接続は 1 本まで。外側の取引の中から呼ぶ形は 4 並列まで（計 8 本）で確かめる。20 並列は外側の取引なしで、接続待ちのタイムアウトが 0 件であることを確かめる |
| C3 の単品の一覧が、仕入スタッフと受注スタッフの両方に返るか（機能設計の確かめ事項） | U3 の許可の表と照らして確かめる。返らなければ、S-07 の入口が使う読み取りの形を直す。直すときは、オーナーに報告する |
| 受注スタッフのメニューと S-06 へのボタン | メニューは両方、S-06 へのボタンは仕入スタッフだけ。許可の表のテストで確かめる |

## 進め方

- テストを 1 つ書き、失敗を確かめ、通す最小限を書き、整えます。下の Red、Green、Refactor は、この繰り返しを層ごとにまとめたものです。Red では、失敗した出力を記録します。
- 構造の変更と動作の変更は、別のコミットにします。テストが失敗している状態ではコミットしません。
- 画面の操作する部品には、テスト用の目印（`data-testid`）を付けます。
- 条件の値（カバレッジ 80%、複雑度 10、速さ 1 秒と 2 秒、待つ上限など）は変えません。届かないときは、そのまま報告します。
- 計算は、日付と数量の値だけを受け取る単純なクラスにし、データベースにも時計にもほかのまとまりにも触れません（ADR-001）。1 日の手順は小さな関数に分け、循環的複雑度を 10 以下に保ちます。
- 同時の操作は、先の操作が待っていることをデータベースで確かめてから進めます。待つだけの処理は書きません。

## ステップ

### 準備

- [x] Step 1: 動作を変えない準備をする。`projection` のまとまりの宣言（`package-info.java`）と、境目の検査への登録を足す（構造の変更。NFR11.16、NFR11.17）
- [x] Step 2: 今あるテストがすべて通ることと、`unit-test-instructions.md` のコマンドが `@Tag("u6")` の付いたテストだけを動かすことを確かめる

### C6 の取引の直し（U5 からの引き継ぎ）

- [x] Step 3 (Red): 外側の取引の中から C6 を呼んでも、保存と同時に読んでも同じ時点の内容を返すこと。4 並列で外側の取引の中から呼んでも、接続が尽きないこと（NFR8.47、NFR8.53）
- [x] Step 4 (Green): C6 の読み取りを、新しい取引（読み取り専用、`repeatable read`）で始める形に直す。U5 のテストの期待値は変えない。別のコミットにする
- [x] Step 5 (Refactor): 取引の作りを 1 か所にまとめる

### 計算（業務の決まり）

- [x] Step 6 (Red): 計算の単体テストを書く（データベースなし）
  - AC4.4.1（21 日 20、22 日 35）、AC4.5.1（23 日の廃棄 7、在庫予定数 20）、AC4.5.3（使い切る予定なら廃棄 0）、AC4.6.1〜AC4.6.3（−6、4、0）、AC4.2.6（今日の在庫予定数 40）、AC4.1.6（0 本から）、AC4.4.5（数えた日が今日でない）
  - 数えた日の時点で使える最後の日を過ぎている行は、数えた日の廃棄にして、出庫予定から引かない（BR28.4）
  - 数量 0 の行、出庫予定が 0 の日、不足が続く日、入荷でちょうど 0 になる日、入荷が不足を超える日、不足の日に廃棄が出ないこと（BR28.2〜BR28.5）
  - 同じ入力を 2 回渡して同じ結果（NFR8.50）。数えた日が 2 年前でも、結果の日数が正しく、走査の回数が日数に比例すること（秒数は使わない。NFR1.35）
- [x] Step 7 (Green): 計算を作る。手持ちを使える最後の日の順に並べて持ち、1 日の手順を小さな関数に分ける
- [x] Step 8 (Refactor): 複雑度 10 以下を確かめ、名前を要件の言葉に合わせる

### 入口（読み取りと案内）

- [x] Step 9 (Red): 次のテストを書く（データベースを使う）
  - 開く流れ：操作者の確認、今日の決定、C3 の単品の一覧、先頭の単品の選び方（画面が選んで渡す）、C3 の購入単位とリードタイムと今日発注した場合の入荷日（BR28.10）、C6 の読み取り（今日の 13 日後まで）、C5 の読み取り（数えた日から今日の 13 日後まで）、C3 の使える最後の日（BR28.3）、計算、14 日分を返す（BR29.1〜BR29.3、BR28.8）
  - 案内：一度も数えていない、数えた日が今日より後、単品がない、単品が指定されていてない（NOT_FOUND）。仕入スタッフには S-06 へのボタン、受注スタッフには「仕入スタッフに入力を頼んでください」（BR28.6、BR29.3、NFR8.55）
  - 数えた日が今日でないときの表示用の値（BR28.7）。時計を差し替えて日付の境目を確かめる（NFR9.7）
  - 受注の追加、花束の変更、入荷予定の修正の後に開き直すと、結果が最新になること（AC4.4.2、AC4.4.3、AC4.2.4）
  - C3、C6、C5 のどれかを失敗させたとき、決まった文章が出て、途中までの表は出ないこと（NFR8.56）
  - 問い合わせの回数が、受注 9,000 件と 36,500 件で同じこと（NFR1.34）
  - 保存しないこと（表に書き込みがない。BR29.2）
- [x] Step 10 (Green): 入口の部品を作る。`Entrance.runInSteps` で確認だけを 1 つの段にし、読み取りは取引の外で行う
- [x] Step 11 (Refactor): 重なりを除き、複雑度 10 以下を確かめる

### アドレスと画面の入口

- [x] Step 12 (Red): 次のテストを書く
  - 許可の表：S-07 のアドレスを、仕入スタッフと受注スタッフが使え、ログインなし、期限切れ、得意先、停止されたスタッフには同じ応答であること。メニューの「在庫推移」が両方に出て、S-06 へのボタンが仕入スタッフだけに出ること。C3 の単品の一覧が両方に返ること（NFR5.35、NFR5.38、AC5.2.2、AC5.2.3）
  - 悪い単品の番号（ない、数字でない、桁あふれ）が NOT_FOUND になること。POST を受け付けないこと（NFR5.36、NFR5.37）
  - 応答に注文番号、得意先の情報、スタッフの氏名がないこと。アドレスは単品の番号だけ。`Cache-Control: no-store`（NFR6.17〜NFR6.19）
  - 成功のログの行がなく、想定外のエラーのログに個人情報がないこと。断りが理由の名前で見分けられ、故障に入らないこと（NFR10.23〜NFR10.25）
  - 20 並列で呼んで、接続待ちのタイムアウトが 0 件であること（NFR8.53）
- [x] Step 13 (Green): S-07 の入口、アドレス、メニューの行き先を作る
- [x] Step 14 (Refactor): 共通の部分をまとめ、まとまりの境目の検査を通す

### 画面

- [x] Step 15 (Red): 画面からの通しのテストを書く
  - 単品の選択、14 日分の表、不足と廃棄の注意（文章と色の両方。同じ日に両方なら 2 つの文章）、まとめ、発注の判断の情報（購入単位、リードタイム、今日発注した場合の入荷日）、15 日目以降は分からないという文（AC4.4.1〜AC4.4.6、AC4.5.1〜AC4.5.3、AC4.6.1〜AC4.6.3、AC4.7.1、AC4.7.2。BR28.9）
  - 案内の状態（一度も数えていない、単品がない）と、数えた日が今日でないときの「その日の在庫に基づく」表示（BR28.6、BR28.7）
  - JavaScript を止めた切り替え（「表示する」）、キーボードだけの操作を 1 本、新しい画面と状態の axe の検査、決まった幅と長い文字で横スクロールが出ないこと（NFR2.22〜NFR2.25、NFR3.7）
  - 役割ごとに使える画面（AC5.2.2、AC5.2.3 の在庫推移の分）
- [x] Step 16 (Green): 画面、共通の部品、CSS、JavaScript を、`mockups.md` と `interaction-spec.md` に合わせて作る
- [x] Step 17 (Refactor): 画面の共通の部品をまとめる

### 環境

- [x] Step 18: 速さを測るテストのデータに、受注 9,000 件・単品 200 件の S-07 を開く、単品を切り替える、受注 36,500 件で数えた日が 1 年前の S-07、計算だけの時間（14 日前、1 年前、2 年前）、C6 を外側の取引の中から呼んだ形（4 並列）を足す（NFR1.31、NFR1.32、NFR1.35、NFR1.36）。1 年前が 2 秒を超えたら、足す索引の案とともに報告する
- [x] Step 19: 「すべて確かめる」を、何もない状態から動かす。カバレッジ 80% 以上、警告 0 件、複雑度 10 以下を確かめ、かかった時間を記録する。続けて速さを測る（`measureSpeed`）。条件に届かないときは、値を変えずに報告する
- [x] Step 20: 手順書と `index.md` を直す（速さを測る節に S-07 の測定を足す。表の変更の節は変えない）。書いたとおりに動くことを、自動テストの範囲で確かめる
- [ ] Step 21: U5 の版（C6 の直しを入れる前）が、今のデータベースで動き、在庫を保存できることを 1 回見る。表を足していないので、コードを取り消した場合の確かめになる
- [ ] Step 22: 受入条件、決まり、条件と、コードやテストの対応の表を作る

## ストーリーとの対応

| ストーリー | 受入条件（U6 の分） | ステップ |
| :--- | :--- | :--- |
| US4.4 日別の在庫予定数を見る | AC4.4.1〜AC4.4.6 | 6〜17 |
| US4.5 廃棄になる花材を知る | AC4.5.1〜AC4.5.3 | 6〜8、15〜17 |
| US4.6 足りなくなる日を知る | AC4.6.1〜AC4.6.3 | 6〜8、15〜17 |
| US4.7 発注の判断に使う情報を見る | AC4.7.1、AC4.7.2 | 9〜11、15〜17 |
| US4.1（U5 から） | AC4.1.6 のうち在庫推移 | 6〜8 |
| US4.2（U5 から） | AC4.2.3、AC4.2.4 のうち在庫推移、AC4.2.6 | 3〜11 |
| US5.2 役割に応じた画面だけを使う | AC5.2.2、AC5.2.3 の在庫推移の行 | 12〜16 |

Step 18〜22 は、上のすべてのストーリーを、今あるデータと環境で使えるようにするためのものです（NFR1.31〜NFR1.36、NFR11.16）。

## この計画に入れないもの

- 在庫推移のグラフ（U9）。S-07 の表の下に足す形で、U9 が作る
- 発注の操作（BR28.10。S-07 には置かない）
- 20 人、90 日分の負荷テストの実行（NFR1.33。Build and Test で行う）、Safari と Edge での確認。結果の正しさを見る同時のテストは入れる
- 表の変更（V8）。測って 2 秒を超えたときだけ、承認を得て足す
- `StockWrites` の 1 件ずつの命令の見直し（`measureSpeed` で影響があるときだけ報告する）
- push、Pull Request、マージ。オーナーの評価が終わってから、オーナーと決めます。

## Sources

- `functional-design/`、`nfr-requirements/`、`nfr-design/`、`infrastructure-design/` のすべての文書
- `inception/contract-design/contract-summary.md`、`inception/domain-design/components.md`、`inception/units-generation/unit-of-work.md`、`inception/units-generation/unit-of-work-story-map.md`
- `inception/requirements-analysis/requirements.md`、`inception/user-stories/stories.md`、`inception/refined-mockups/mockups.md`、`inception/refined-mockups/interaction-spec.md`
- `construction/u5-inventory/code-generation/code-summary.md`（引き継ぎ）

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
