# コードの計画 - U8 電話注文の代行登録

## Summary

- Builds: 受注スタッフが電話で受けた注文を登録する画面（S-12）と、S-03 の「電話注文を登録する」ボタン、登録の入口（ordering）、受注スタッフ向けの確定用の番号の発行、S-11 の「先に登録済み」の注意書き。WEB の確定の処理を共有し、注文した人の情報の取り方と受付方法だけを入口ごとに変える
- Touches: `apps/bouquet/`（`ordering` の `screen` と `internal`、`staffconsole` の画面、`shared` の理由の名前 `NO_WINDOW` と `EventLog`、テンプレート、許可の表、`build.gradle.kts` の速さの測定）、`docs/operation/bouquet/`（速さの測定とログの注意の追記）。データベースの手順は足さない（V8 は作らない）
- Tests: およそ 70 個を足す。部品とデータベースを使うテスト約 40、入口と画面の単位のテスト約 10、画面からの通しのテスト 6〜8（axe を含む）、構造のテスト 2、速さの測定 1。今ある U1〜U7 のテストも通し続ける

## この計画で承認をいただくこと

| 項目 | 内容 |
| :--- | :--- |
| 新しいファイル | 下の「作るファイルと変えるファイル」にあるもの。画面のテンプレート（S-12）、電話注文の入力・結果の型、登録の入口の部品、テストのクラス。新しい手順書は作らない（既存の文書に追記する） |
| 新しいまとまり | なし |
| データベースの形の変更 | なし。表も手順（V8）も足さない |
| 今ある部品の直し（動作の変更） | ① `shared` と `ordering`：届け日の範囲の確かめが、範囲が空のとき、理由 `NO_WINDOW`（届け日を選べない）を返す。今は「早すぎる」と最短の日を返す。WEB の確定の画面も同じ文を出す。U4 のテストのうち、範囲が空の断りの期待値だけを直す（NFR8.69。今あるテストの期待値を変える唯一の箇所）。② `ordering`：同じ確定用の番号の 2 回目の判定に、電話の受注を受注スタッフにだけ返す分岐を足す。本人の判定（`isOwn`）は変えない（NFR5.45）。③ `ordering`：WEB の確定の処理を、電話注文と共有できる形に整える（構造の変更。注文した人の取り方と受付方法を引数にする）。④ `shared`：`EventLog` の 2 回目の記録に受付方法を付ける（NFR10.30） |
| 認証・認可に関わる点 | 電話注文の入口は受注スタッフだけが使える。許可の表に 3 行を足す（「電話注文の確定用の番号を発行する」、「電話注文を登録する」、「電話注文の画面で、販売中の花束を選ぶ」）。U4 の「確定用の番号を発行する」（得意先だけ）の行は変えない。ここを承認の対象にします |
| 共有する理由の追加 | 契約 C4 の補足に、`submissionKey` の追加と、スタッフへの発行を足し済み。理由の名前 `NO_WINDOW` は、このユニットで足す |
| ライブラリ | 足さない。版も変えない。注意書きの受け渡しは、Spring MVC のフラッシュ属性（今ある依存で使える） |
| 手元でのコミット | テストが通る区切りごとに、今の作業ブランチにコミットする。push、Pull Request、マージは行わない |

## データベースの変更

なし。電話の受注は、U1 から作ってある形（受付方法「電話」、会員の番号なし）で、既存の表に書きます（NFR8.70）。

## 作るファイルと変えるファイル

| まとまり | 新しく作るもの | 変えるもの |
| :--- | :--- | :--- |
| ordering の screen | 電話注文の入力（注文した人の氏名・電話番号）と登録の入口（`placePhoneOrder`）、受注スタッフ向けの確定用の番号の発行（`issuePhoneSubmissionKey`）。登録の結果は既存の `PlacedOrder` を使う | `OrderingScreen`（入口の宣言） |
| ordering の internal | 電話注文の登録の処理（共有の処理を呼ぶ）、注文した人の入力の検査（氏名、電話番号。EMPTY、TOO_LONG、前後の空白を取り除く） | `OrderPlacement`（共有の形に整える。2 回目の判定に電話の受注の分岐。範囲が空の理由）、`OrderingScreenService`、`OrderInputCheck`（必要なら） |
| shared | なし | `FieldReason`（`NO_WINDOW`）、`DeliveryWindow`（範囲が空の理由）、`EventLog`（2 回目の記録に受付方法、電話注文の記録）、許可の表の行 |
| staffconsole | S-12 の画面の部品（コントローラー）、S-12 のテンプレート | `OrdersController`（S-03 のボタン。S-11 の注意書き）、`order-detail.html`、`orders.html` |
| storefront | なし | WEB の確定の画面が `NO_WINDOW` の文を出す（`order-input.html` と画面の部品） |
| 設定と手順 | なし | `build.gradle.kts`（`measureSpeed` の対象）、`docs/operation/bouquet/` の速さを測る手順書と `index.md`（U8 の測定、「本番に出さない」注意、所要時間の目安） |
| テスト | U8 のテストのクラス（`@Tag("u8")`）。`src/test` の `ordering`、`staffconsole`、`e2eTest` に置く。速さの測定（`@Tag("speed")`） | 下の「今あるテストの直し」 |

`.env.local` は、作業の中で開きません。`.env.example`、CI の設定、Compose の設定、`application.yml` は変えません。

### 今あるテストの直し

- U4 のテストのうち、範囲が空の花束の断りの期待値だけを、理由 `NO_WINDOW` に合わせて直します（直す理由：NFR 設計のレビューの指摘。画面が「早すぎる」と見分けられなかったため）。
- 許可の表のテストに、U8 の 3 行を足します（U4 の行の期待値は変えません）。
- 境目の検査に、画面の部品が `ordering.internal` に依存しないことを確かめる行を保ちます。
- 上のほかのテストが失敗したら、テストではなくコードを直します。確かめる中身は弱めません。

## 設計の点検で残った点の答え

| 点 | 決めたこと |
| :--- | :--- |
| 機能設計のレビュー R-05：氏名と電話番号の前後の空白 | 前後の空白は取り除いて保存する。空白だけは EMPTY。最初のテストで確かめる |
| インフラ設計のレビュー：`-Punit` は `verifyAll` に効かない | U4 の WEB のテストを変えずに通す確かめは、手元で `-Punit=u1`、`-Punit=u4` を 1 回ずつ動かして報告に載せる（Step の最後）。CI は `verifyAll` が全部を動かす |
| NFR 設計：フラッシュ属性での注意書き | S-12 の登録後の S-11 への移動に、結果の種類だけを渡す。再読み込みと、新しい注文には出さない |
| 手順書の追記範囲 | 速さを測る手順書と `index.md` に追記する。ログの保存期間と、登録したスタッフを調べる手順は、環境を決めるときに書く |
| 「本番に出さない」 | 手順書の注意に書く。コードでは止めない（本番の環境がまだない） |

## 進め方

- テストを 1 つ書き、失敗を確かめ、通す最小限を書き、整えます。下の Red、Green、Refactor は、この繰り返しを層ごとにまとめたものです。Red では、失敗した出力を記録します。
- 構造の変更と動作の変更は、別のコミットにします。テストが失敗している状態ではコミットしません。
- 条件の値（カバレッジ 80%、複雑度 10、速さ 1 秒、待つ上限など）は変えません。届かないときは、そのまま報告します。
- 業務ルールは `ordering` の入口の中に置き、画面は入力と表示だけを受け持ちます。登録は 1 回の保存です。
- 同時の操作は、先の操作が待っていることをデータベースで確かめてから進めます。待つだけの処理は書きません。
- 氏名、電話番号、住所、メッセージ、確定用の番号は、ログ、アドレス、例外の文面に出しません。テストの例には、例用の値だけを使います。

## ステップ

### 準備

- [x] Step 1: 今あるテストがすべて通ることと、`unit-test-instructions.md` のコマンドが `@Tag("u8")` の付いたテストだけを動かすことを確かめる。U1 から U7 のテストを `-Punit=u1`、`-Punit=u4` で動かせることも確かめる
- [x] Step 2 (構造の変更): WEB の確定の処理（`OrderPlacement`）を、注文した人の取り方と受付方法を引数にした共有の形に整える。動作は変えず、U4 のテストがそのまま通ることを確かめる。別のコミットにする

### 今ある部品の直し（動作の変更）

- [x] Step 3 (Red): 範囲が空の花束で、確定が届け日の理由 `NO_WINDOW` で断られ、受注が作られないこと。範囲の外の日付は、今までどおり「早すぎる」と最短、「遅すぎる」と最長の日を返すこと。WEB の確定の画面も、`NO_WINDOW` の文（「この花束は、今は届け日を選べません。花材の入荷を待つか、別の花束を選んでください。」）を出すこと（NFR8.69、BR38.3）
- [x] Step 4 (Green): 範囲の確かめと理由の名前、WEB の画面の文を足す。U4 のテストのうち、範囲が空の断りの期待値だけを直す。別のコミットにする
- [x] Step 5 (Red): 同じ確定用の番号の 2 回目：電話の受注の番号を、得意先が WEB の確定で使うと、発行していない番号と同じに断られること。WEB の受注の番号を、電話注文の登録で使うと同じに断られること。スタッフが発行した番号を、得意先が使うと断られること。別の受注スタッフが使う（受注がまだない）と断られること。電話の受注がすでにある番号を受注スタッフが使うと、最初の注文番号が返ること。`isOwn` を使う「自分の注文を読む」の振る舞いが変わらないこと（NFR5.45、BR38.5）
- [x] Step 6 (Green): 2 回目の判定に、電話の受注の分岐を足す。`isOwn` は変えない

### 電話注文の登録（業務の決まり）

- [x] Step 7 (Red): 注文した人の入力：氏名が空、空白だけ、100 文字、101 文字。電話番号が空、20 文字、21 文字。前後の空白が取り除かれること。すべての誤りを欄ごとに返すこと（`orderer.name`、`orderer.phone`）。届け先、メッセージ、届け日、花束の検査は WEB と同じ（BR38.2、NFR5.46）
- [x] Step 8 (Green): 入力の検査を作る。届け先などの検査は `OrderInputCheck` を共有する
- [x] Step 9 (Red): 確定用の番号の発行：受注スタッフに発行され、24 時間まで使えること。役割ごと（ログインなし、期限切れ、得意先、仕入スタッフ、フローリスト、停止されたスタッフ）に断られること。許可の表に 3 行があり、U4 の行が変わらないこと（BR38.1、NFR5.43）
- [x] Step 10 (Green): 発行の入口と、許可の表の行を足す
- [x] Step 11 (Red): 登録：受付方法「電話」、会員の番号なし、状態は受注済、出荷日は届け日の前日で、受注と構成の行が 1 回の保存で作られること。花束の名前・価格・構成が、そのとき読んだ内容で写ること。注文した人の氏名・電話番号が、入力の値で写ること。花材が足りない見込みでも受け付けること。役割ごとに断られること（BR38.6、BR38.1、NFR8.65）
- [x] Step 12 (Green): 登録の入口を作る。共有の処理を呼ぶ
- [x] Step 13 (Red): 断り：販売停止（S-12 を開いた後に停止）で受注が作られず BOUQUET_STOPPED、ない花束で NOT_FOUND、早すぎる、遅すぎる、`NO_WINDOW`、期限切れの番号。断りは何も保存せず、同じ番号でもう一度登録できること。確かめる順番が WEB と同じであること（BR38.3、BR38.4、NFR8.67）
- [x] Step 14 (Green): 共有の処理で通ることを確かめ、足りないところを直す
- [x] Step 15 (Red): 同じ番号の 2 回目：続けて、同時に 2 つ。受注は 1 件だけで、2 回目は最初の注文番号と「新しく作ったか＝いいえ」。取り消された電話の受注でも同じ。同時の送信は、先の操作が待っていることをデータベースで確かめてから進めること（BR38.5、NFR8.66）
- [x] Step 16 (Green): 共有の処理で通ることを確かめ、足りないところを直す
- [x] Step 17 (Red): 一覧と集計：登録した電話の受注が、S-03 に「電話」の行として出ること。出庫予定（C5）に、WEB の注文と同じに入ること。U7 の消去と確かめを、U8 の入口で作った受注に動かすと、注文した人と届け先の個人情報が残らないこと（BR38.7、BR38.8、NFR7.7）
- [x] Step 18 (Green): 通ることを確かめる。足りないところがあれば直す
- [x] Step 19 (Red): ログ：登録、2 回目、断りの行。氏名、電話番号、住所、メッセージ、確定用の番号が入っていないこと。断りは故障の件数に入らないこと。WEB の確定のログが変わらないこと（NFR10.29〜NFR10.31、NFR6.23）
- [x] Step 20 (Green): `EventLog` に記録を足す
- [x] Step 21 (Refactor): 重なりを除き、複雑度 10 以下を確かめる

### 画面

- [x] Step 22 (Red): 画面の部品のテストと、画面からの通しのテストを書く。S-03 のボタンが受注スタッフにだけ出ること。S-03 から S-12 を開く、入力して登録する、S-11 が開くこと。販売中の花束だけが選択欄に出ること。欄の誤り（注文した人、花束、届け日、届け先、メッセージ）が欄の下に出て、入力が残り、最初の誤りの欄にキーボードの位置が移ること。範囲の外で最短・最長の日が出ること。`NO_WINDOW` の文。販売停止の文。戻って送り直すと、S-11 の注意書きが出て、受注が 1 件のままで、書き換えが保存されていないこと。再読み込みと新しい注文には注意書きが出ないこと。JavaScript を止めた流れ 1 本。キーボードだけの操作。幅 375 px の横スクロール。axe の違反 0 件（開いた状態、誤りの状態、断りの状態、花束がない状態、S-03 のボタン）（NFR2.26〜NFR2.28、NFR3.8、NFR5.44、NFR8.68）
- [x] Step 23 (Green): S-12 のテンプレートとコントローラー、S-03 のボタン、S-11 の注意書き（フラッシュ属性）を作る。POST と CSRF の印、エスケープを確かめる（NFR5.47、NFR5.48）
- [x] Step 24 (Refactor): 画面の部品の重なりを除し、境目の検査を通す

### 環境と手順書

- [x] Step 25: 速さを測る測定を足す（`@Tag("speed")`、`e2eTest`）。受注 9,000 件と、販売中の花束 100 件の状態で、30 回温めた後、S-12 を開く、登録、再送、範囲の外の断り、販売停止の断りを、それぞれ 100 回測り、95 番目の値を出す（NFR1.40、NFR1.42、NFR1.43）。`measureSpeed` の対象に足す
- [x] Step 26: 「すべて確かめる」を、何もない状態から動かす。カバレッジ 80% 以上、警告 0 件、複雑度 10 以下を確かめ、かかった時間を記録する。続けて速さを測る（`measureSpeed`）。条件に届かないときは、値を変えずに報告する
- [x] Step 27: U4 の WEB の確定のテストが、範囲が空の断りの期待値のほかは変えずに通ることを、`-Punit=u1`、`-Punit=u4` で確かめ、結果を報告する。戻した版の確かめ（WEB の注文と U7 の道具が動くこと）を、1 回動かして見る（NFR11.22）。実施の記録：`-Punit=u1`、`-Punit=u4` と `verifyAll` は成功。版を実際に戻す確かめは行っていない（作業ツリーを戻す操作を避けたため）。U8 を入れた状態で WEB の注文と U7 の道具のテストが通ることで代える。戻す確かめが必要なら、オーナーの指示で行う。許可の表の 3 行目（販売中の花束を選ぶ）は、同じ入口が WEB の来訪者にも使われる「誰でも」の行のままとし、S-12 自体を受注スタッフだけにすることで守る（レビューの指摘への答え）
- [x] Step 28: 速さを測る手順書と `index.md` に、U8 の測定、「電話注文は、ログの保存先と期間が決まるまで本番に出さない」注意、登録したスタッフはログの「スタッフの番号」から分かること、所要時間の目安（測った値）を足す
- [x] Step 29: 受入条件、決まり、条件と、コードやテストの対応の表を作る

## ストーリーとの対応

| ストーリー | 受入条件（U8 の分） | ステップ |
| :--- | :--- | :--- |
| US3.4 電話注文を代わりに登録する | AC3.4.1〜AC3.4.6（AC3.4.7 は U7。Step 17 で U8 の入口の受注が対象になることを確かめる） | 3〜23 |
| US5.2 役割に応じた画面だけを使う | AC5.2.1〜AC5.2.4 のうち S-12、S-03 のボタン、許可の表の行 | 9〜11、22、23 |

Step 25〜29 は、上のストーリーを、今あるデータと環境で使えるようにするためのものです（NFR1.40〜NFR1.43、NFR11.22〜NFR11.24）。

## この計画に入れないもの

- 注文の修正と、電話口での取り消し（取り消しは U4 の S-11）
- 会員の情報の読み込みと、電話番号から会員を探すこと
- 届け日の最短・最長を、花束を選んだ時点で日付の欄に出すこと
- ログの保存先と期間、登録したスタッフを調べる手順（環境を決めるときに決める）
- 20 人の負荷テスト（Build and Test で U4 と合わせて 1 回）
- push、Pull Request、マージ。オーナーの評価が終わってから、オーナーと決めます。

## Sources

- `functional-design/`、`nfr-requirements/`、`nfr-design/`、`infrastructure-design/` のすべての文書
- `inception/contract-design/contract-summary.md`、`inception/domain-design/components.md`、`inception/units-generation/unit-of-work.md`
- `inception/requirements-analysis/requirements.md`
- `construction/u7-operations-tools/code-generation/code-generation-plan.md`（形の参考）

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
