# コードの計画：U1 細く通す

## Summary

- Builds: 花材と花束の登録、在庫の入力、WEB 注文、受注一覧、7 日間の在庫推移、スタッフのログインが、1 本につながって動くアプリ。4 つの段階に分け、段階ごとに止まって、動くものを見てもらう
- Touches: `apps/bouquet/`（新しいアプリ）、`ops/scripts/bouquet.js`、`docs/operation/bouquet/` の手順書（新規）。今あるファイルは `.gitignore`、`gulpfile.js`、`mkdocs.yml`、`docs/operation/bouquet/index.md` に足すだけ
- Tests: 自動の試験を約 110 件。業務の規則が約 50、保存と入り口が約 40、Chrome と Edge で動かす画面の試験が約 20。ほかに、速さと同時利用の測定

## 進め方

- 試験を先に書き、失敗を確かめてから実装する。失敗したときの出力は、あとで `code-summary.md` に残す
- **段階の終わりごとに止まる。** 動くものを依頼者が確かめてから、次の段階に進む
- この文書では、作る順番を「段階 1」から「段階 4」、`bouquet:verify` の中の検査を「検査 1」から「検査 6」と呼ぶ（[動かす環境の設計の見直し](../infrastructure-design/reviews/review-01.md)の指摘）
- 統合先から Bolt 用のブランチを PC の中に作って進める。コミットは、依頼者が段階を確かめたあとに行う。U1 が承認されたら、1 つのコミットにまとめて統合先に入れる。push はしない
- 決めた基準（カバレッジ、警告、速さ）は緩めない。届かないときは、止まって伝える

正本は、[手順](../functional-design/functional-spec.md)、[決まり](../functional-design/rules.md)、[データの形](../functional-design/entities.md)、[受け渡し](../../../inception/contract-design/contract-summary.md)、[非機能の設計](../nfr-design/logical-components.md)、[動かす環境](../infrastructure-design/infrastructure-specification.md)、[画面](../../../inception/refined-mockups/mockups.md)です。

## 段階 1：ログインと入り口（US5.1、US5.2）

### 土台

- [x] **Step 1**: `apps/bouquet/` に Maven の設定、LC2 のとおりのまとまり、`127.0.0.1:8080` だけで待ち受ける設定を作る。`.gitignore` に `apps/bouquet/var/` と `apps/bouquet/target/` を足し、空の置き場所の印（`apps/bouquet/.gitkeep`）を消す（NFR6.1、NFR12.3）
- [x] **Step 2**: 試験を動かす道具を整え、何もしない試験が 1 つ通ることを確かめる。検査 1 から検査 6 を小さく作り、Spotless、Checkstyle、ArchUnit、JaCoCo が Java 25 で動き、違反を入れると失敗することを確かめる。Playwright は Maven で版を固定して取り寄せ、ブラウザーは PC の Chrome と Edge だけを使う。取り寄せは止め、版を結果に残す（NFR12.1、NFR12.2、NFR12.4、NFR10.1）
- [x] **Step 3**: H2 の前提を、最初に試験で確かめる。(1) 読み取り専用の SERIALIZABLE で、途中の変更が混ざらない。(2) 番号の行を待ったあと、先に保存された内容が見える。(3) `WRITE_DELAY=0` で、強制で終わらせても保存が残る。成り立たなければ、止まって伝える（NFR3.3、NFR3.4、PD2）

### 保存

- [x] **Step 4**（Red）: 表の作成と、スタッフとログイン中の状態の読み書きの試験を書き、失敗を確かめる
- [x] **Step 5**（Green、Refactor）: 次の表と、その読み書きを作る
  - `staff_account`：`login_name`、`display_name`、`password_hash`、`active`（entities の StaffAccount）
  - `staff_session`：`session_hash`、`login_name`、`last_operated_at`（entities の StaffSession。`sessionId` は変換した値だけを置く。SD3）
  - `schema_version`：`version`（表の形の番号。RD6）

### 業務の規則

- [x] **Step 6**（Red）: 登録とログインの決まりの試験を書き、失敗を確かめる。必須、12 文字、100 文字で最後だけ違うパスワード、同じログイン名、断り方が同じこと、登録のない名前でも計算すること、ログアウト、最後に操作した日時（BR8.2 から BR8.7、AC5.1.3、AC5.1.6、AC5.2.1、AC5.2.5、NFR5.1、NFR5.4）
- [x] **Step 7**（Green、Refactor）: StaffAccess の規則と手順、PBKDF2 の変換、起動時の全員のログアウトを作る（CT9、SD2、SD3）

### 入り口と受け付け

- [x] **Step 8**（Red）: 入り口の試験を書き、失敗を確かめる。一覧にないアドレスがすべて断られる、操作の確かめの値がないと断る、100 KB を超えると断る、返事の設定が付く、得意先の画面の 413 と 500 が S1 に移らない、クッキーの設定、故障の記録に目印の値が残らない（BR8.1、BR9.1、BR9.2、AC5.1.1、AC5.1.2、NFR5.2、NFR5.3、NFR7.4、NFR7.5、NFR8.1、NFR8.3、NFR11.1 から NFR11.4）
- [x] **Step 9**（Green、Refactor）: `gateway`、記録の部品、失敗の番号、日本時間の時計を作る（SD1、SD3、SD4、SD5、OD1、OD2、RD5、RD7）
- [x] **Step 10**（Red、Green、Refactor）: スタッフの登録のコマンド（W1）を、試験を先に書いて作る。端末で文字を隠せないときは登録しない。ほかがファイルを開いていれば「アプリを止めてから」と示す（BR8.4、BR8.5、RD6）

### 画面

- [x] **Step 11**（Red）: S1 の画面の試験を書き、失敗を確かめる。ログイン、誤り、ログアウト、キーボードだけの操作、axe、幅 1,280（NFR9.1、NFR9.2、NFR10.1、NFR10.2、NFR7.2）
- [x] **Step 12**（Green、Refactor）: S1 と、共通の部分（上のメニュー、誤りの一覧、知らせの枠、確認の窓の土台、幅ごとの並び）を作る。操作する部品には `data-testid` を付ける
- [x] **Step 13**: `ops/scripts/bouquet.js` に `bouquet:start`、`bouquet:staff`、`bouquet:verify` を作り、`gulpfile.js` に登録する。今ある運用スクリプトと同じ呼び方にし、Ctrl+C で Java が残らないことと、パスワードの入力が渡ることを、この PC で確かめる（Q1、AC5.2.1）
- [x] **Step 14**: `bouquet:verify` を通し、**止まって依頼者に見てもらう**：登録したスタッフだけが、スタッフ用の画面を開ける

## 段階 2：登録と在庫（US1.1、US1.2、US4.1）

- [x] **Step 15**（Red）: 花材、花束、在庫の保存の試験を書き、失敗を確かめる。登録した順、途中で失敗したら何も変わらない、版の番号が違うと書き換えない、2 人の同時の保存で成功は 1 件（BR1.3、BR6.1、BR6.5、NFR3.2、NFR4.1、NFR7.3）
- [x] **Step 16**（Green、Refactor）: 次の表と、その読み書きを作る
  - `material`：`material_id`、`name`、`shelf_life_days`、`registered_order`、`version`（entities の Material）
  - `bouquet`：`bouquet_id`、`name`、`price`、`listed`、`registered_order`、`version`（entities の Bouquet）
  - `recipe_line`：`bouquet_id`、`line_no`、`material_id`、`quantity`（entities の RecipeLine。`line_no` は構成の並びを保つ鍵）
  - `stock`：`material_id`、`counted_at`、`changed_at`、`version`（entities の Stock）
  - `lot`：`material_id`、`arrived_on`、`quantity`（entities の Lot）
- [x] **Step 17**（Red）: 花材、花束、在庫の決まりの試験を書き、失敗を確かめる（BR1.1 から BR1.4、BR2.1、BR6.2 から BR6.4、AC1.1.1、AC1.2.1、AC4.1.1、AC4.1.4、AC4.1.6）
- [x] **Step 18**（Green、Refactor）: ProductCatalog と Inventory の規則と手順を作る（CT2、CT3、CT7）
- [x] **Step 19**（Red）: S4、S5、S6 の受け付けと画面の試験を書き、失敗を確かめる。誤りの文、入力が残ること、形に合わない値の記録の種類、先に変更があったときの文、引く前の本数の案内、axe、キーボード（BR1.4、BR6.5、BR6.6、AC4.1.2、NFR7.1、NFR7.2、NFR9、NFR11.3）
- [x] **Step 20**（Green、Refactor）: S5、S6、S4 の「現在の在庫」を作る。行を足す動きは短い JavaScript で作る
- [x] **Step 21**（Red、Green、Refactor）: 作り直しのコマンドと `bouquet:reset` を、試験を先に書いて作る。対象の表示、「はい」だけで進むこと、起動中は変えないこと、途中で止まったものを起動時に見つけること（W9、RD6、NFR13.1、NFR13.2）
- [x] **Step 22**: 在庫の保存の直後に強制で終わらせる試験を足し、`bouquet:verify` を通す（NFR3.3）。**止まって依頼者に見てもらう**：保存したものが、起動し直しても残っている

## 段階 3：注文（US2.1 から US2.4）

- [x] **Step 23**（Red）: 受注の保存の試験を書き、失敗を確かめる。途中で失敗したら受注も番号も残らない、同じ値を同時に 2 回送っても 1 件（20 回繰り返す）、5 人の同時の確定で番号が重ならない（BR4.1、BR4.4、BR4.6、NFR2.2、NFR3.1、NFR3.4）
- [x] **Step 24**（Green、Refactor）: 次の表と、その読み書きを作る
  - `orders`：`order_number`、`submission_key`、`channel`、`ordered_at`、`delivery_date`、`shipping_date`、`recipient_name`、`recipient_address`、`recipient_phone`、`message`、`customer_name`、`customer_phone`、`customer_email`、`bouquet_id`、`bouquet_name`、`price`、`status`、`cancelled_at`（entities の Order）
  - `required_material`：`order_number`、`material_id`、`quantity`（entities の RequiredMaterial）
  - `order_number_counter`：`last_number`（最後に配った番号の行。RD2）
- [x] **Step 25**（Red）: 注文の決まりの試験を書き、失敗を確かめる。必須、28 日の両端、年末とうるう日、出荷日、確かめ直しの順番、送り直しの「違う」の印、構成の並びだけの違い（BR3.1 から BR3.3、BR4.1 から BR4.5、BR4.7、AC2.2.1 から AC2.2.3、AC2.4.1 から AC2.4.3、NFR14.1、NFR14.2、NFR14.3）
- [x] **Step 26**（Green、Refactor）: Ordering の規則と手順を作る（CT4）
- [x] **Step 27**（Red）: C1 から C4 の受け付けと画面の試験を書き、失敗を確かめる。「出す」だけを示す、支払いの欄がない、確認の画面、確定、10 秒で答えがないときの文、送り直し、戻ってもう一度押したとき、アドレスと記録に個人情報がない、ほかのブラウザーで完了の画面を見られない、幅 375、axe、キーボード（BR2.2、BR3.4、BR3.5、BR9.1、AC2.1.3、AC2.2.6、AC2.3.1、NFR8.1、NFR8.2、NFR9、NFR10.2）
- [x] **Step 28**（Green、Refactor）: C1 から C4 を作る。確定だけは JavaScript で送り、10 秒で待つのをやめる。状態の移り先は functional-spec の図と RD5 の補いに従う
- [x] **Step 29**: 確定の直後に強制で終わらせる試験を足し、`bouquet:verify` を通す（NFR3.3）。**止まって依頼者に見てもらう**：ログインせずに注文でき、送り直しても 1 件のまま

## 段階 4：受注と在庫推移（US3.1、US4.4）

- [x] **Step 30**（Red）: 受注一覧と出庫予定の読み取り、在庫推移の途中で保存が入っても前後が混ざらないことの試験を書き、失敗を確かめる（BR5.1、BR5.2、PD2）
- [x] **Step 31**（Green、Refactor）: 読み取りと、PD1 の索引を作る。新しい表は足さない（CT5、CT6）
- [x] **Step 32**（Red）: 見込みの計算の試験を書き、失敗を確かめる。functional-spec の計算の例、入力日より前の受注、未入力の花材、0 本の在庫、不足の持ち越し（BR7.1 から BR7.3、AC4.4.4）
- [x] **Step 33**（Green、Refactor）: InventoryProjection の計算と、読み取り専用のひとまとまりを作る（CT8）
- [x] **Step 34**（Red）: S2 と S3 の画面の試験と、花材の登録から在庫推移までを通す試験を書き、失敗を確かめる（BR5.1、BR7.4、BR9.3、AC3.1.1、AC3.1.2、AC3.1.4、NFR9、NFR10）
- [x] **Step 35**（Green、Refactor）: S2 と S3 を作る
- [x] **Step 36**: `bouquet:perf` を作って 1 回動かし、結果を残す。画面と操作の速さ、8 人の同時利用、ログインの時間の差、強制で終わらせる試験を受注と在庫で 10 回ずつ（NFR1.1 から NFR1.3、NFR2.1、NFR2.3、NFR3.3、NFR5.4）
- [x] **Step 37**: 使い方の手順書 `docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md` を書く。起動、登録、作り直し、検査、故障の調べ方、Gulp を使わない動かし方を入れ、`docs/operation/bouquet/index.md` と `mkdocs.yml` の目次から案内する。文書の決まり（OKF）の検査も通す
- [x] **Step 38**: `bouquet:verify` を最初から通し、要件と決まりの対応表を実際のファイルで確かめる。**止まって依頼者に見てもらう**：注文が一覧に載り、出荷日の見込みが減る

## ストーリーとの対応

| ストーリー | Step |
| :--- | :--- |
| US5.1 ログイン | 4 から 9、11、12、14 |
| US5.2 スタッフの登録 | 4 から 7、10、13 |
| US1.1 花材の登録 | 15 から 20 |
| US1.2 花束の登録 | 15 から 20 |
| US4.1 在庫の入力 | 15 から 20、22 |
| US2.1 花束を選ぶ | 27、28 |
| US2.2 注文の入力 | 25 から 28 |
| US2.3 内容の確認 | 25 から 28 |
| US2.4 注文の確定 | 23 から 29 |
| US3.1 受注一覧 | 30、31、34、35 |
| US4.4 在庫推移 | 30 から 35 |
| 全体（NFR） | 1 から 3、21、36 から 38 |

要件に理由のない表や項目は、足しません。

## Testing Contract

```json
{
  "version": 1,
  "methodology": "tdd",
  "source": "team",
  "ordering": "失敗するテストを先に書き、失敗を確かめてから、そのテストを通す最小限の実装を書き、テストが通る状態でリファクタリングする。",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "brownfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: tdd\n- **Ordering**: 失敗するテストを先に書き、失敗を確かめてから、そのテストを通す最小限の実装を書き、テストが通る状態でリファクタリングする。\n- **Methodology evidence**: テストを先に書くことは、このチームの以前からの規律で、`CLAUDE.md` の規約とも一致する\n- 失敗するテストを書くまで、プロダクションコードを書かない\n- 失敗するテストは、失敗するのに十分なだけ書く\n- 現在失敗しているテストを成功させる以上のプロダクションコードを書かない\n- テストが本当に失敗したことを確認してから実装に進む\n- テストのデータは、架空のものだけを使う\n- 行カバレッジは全体で 80% 以上、在庫推移の計算などの業務の規則を表すコードは 90% 以上にする\n- カバレッジの対象は `apps/bouquet/` のコードだけとし、今ある運用スクリプト（`ops/scripts/`）は含めない\n- 統合先に入れる前に、書き方の検査、テスト（カバレッジの下限を含む）、ビルドをまとめて実行する 1 つのコマンドを PC で通す。通らなければ入れない\n- PC でこのコマンドを通すことを、組織のルールが求める「マージ前の CI の実行」とみなす\n- push したあとに、GitHub でも同じ検査を動かす"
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
  "input_sha256": "sha256:cb52311e460dde7dada1c2d973e603800e31b0dbffeef2a8f4b1e887c54f95fc",
  "contract_sha256": "sha256:6263f4e83453b8c3c3bdcb9f84312d0f2e49f1c6de806959618010ec69345d24"
}
```
