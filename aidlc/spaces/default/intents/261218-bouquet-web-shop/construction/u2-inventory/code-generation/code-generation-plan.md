# コードの計画：U2 在庫と入荷予定

## Summary

- Builds: 入荷予定の入力と保存、届いた花材を在庫に移す「入荷した」、ほかの人が先に直していたときの知らせ、保存していない入力を守る動き。2 つの段階に分け、段階ごとに止まって、動くものを見てもらう
- Touches: `apps/bouquet/` の在庫の部品、在庫の画面、表の形、架空のデータ、試験。ほかに `docs/operation/bouquet/` の手順書と、U2 の設計の文書の補い。新しいライブラリはない。U1 で作ったデータのファイルは、作り直しが要る
- Tests: 自動の試験を約 95 件足す。業務の規則が約 35、保存と受け付けが約 35、Chrome と Edge で動かす画面の試験が約 25。ほかに、速さと同時利用の測定

## 進め方

- 試験を先に書き、失敗を確かめてから実装する。失敗したときの出力は、あとで `code-summary.md` に残す
- **段階の終わりごとに止まる。** 動くものを依頼者が確かめてから、次に進む。「段階」はこの文書の作る順番、「検査 1 から 6」は `bouquet:verify` の中の検査を指す
- `bolt/u2-inventory` ブランチで進める。コミットは、依頼者が段階を確かめたあとに PC の中だけで行う。U2 が承認されたら、1 つのコミットにまとめて統合先に入れる。push はしない
- 構造だけの変更（ファイルを分けるなど）は、動きの変更と別のコミットにする
- 決めた基準（カバレッジ、警告、速さ）は緩めない。届かないときは、止まって伝える

正本は、[手順](../functional-design/functional-spec.md)、[決まり](../functional-design/rules.md)、[データの形](../functional-design/entities.md)、[受け渡し](../../../inception/contract-design/contract-summary.md)の CT7、[非機能の設計](../nfr-design/reliability-design.md)、[画面](../../../inception/refined-mockups/mockups.md)の S4、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)です。

### U1 の動きから変わること

| U1 の動き | U2 での動き | 理由 |
| :--- | :--- | :--- |
| 在庫を保存すると、画面を開き直す | 返ってきた画面に入れ替える。もう片方の枠の入力が残る | BR13.2、RD12 |
| 先の変更では、文だけを示す | 今の内容と自分の入力を並べ、選んでもらう | BR12.2 |
| 「入力を元に戻す」で、画面全体を開き直す | その枠だけを戻す | W10 |
| 在庫の誤りを、枠の先頭だけに示す | 欄のすぐ下にも示す | BR13.1 |
| 在庫推移のボタンと画面の題名が「在庫」だけ | 「在庫と入荷予定を入力する」 | 機能の設計の要約 |

このため、U1 の在庫の画面の試験のうち、上の動きを確かめているものは書き直します。ほかの U1 の試験は変えずに通します。

## 段階 1：入荷予定の入力と保存（US4.1、US4.2）

### 土台

- [x] **Step 1**: `npx gulp bouquet:verify` と同じ検査が、変える前に通ることを確かめる。U2 の試験の印 `u2` で絞って動かせることを、1 つの試験で確かめる
- [x] **Step 2**: 設計が頼る前提を、短い試験で確かめる。成り立たなければ、止まって伝える
  - H2：版の番号と行を 1 回で読めばずれない。`FOR UPDATE WAIT 1` で約 1 秒であきらめる（RD9、RD12）
  - Chrome と Edge：`dialog` が、キーボードと axe の要件を満たす。先頭の送信ボタンが押せないとき、JavaScript なしの Enter で何も送られない（RD12、RD16、NFR9.3、NFR9.4）
- [x] **Step 3**: 動きを変えずに、画面の動きのファイルを、全画面用の `app.js` と S4 用の `stock.js` に分けられる形にする。U1 の注文で使う「送って画面を入れ替える」動きを、ほかの画面でも使える形に直す。U1 の試験が通ったままであることを確かめる（PD7、LC6）

### 保存

- [x] **Step 4**（Red）: 表の形と、入荷予定の読み書きの試験を書き、失敗を確かめる。同じ日の行を足した順に読む、番号を変えずに直す、途中で失敗したら前のまま、版の番号が違うと書き換えない、2 人が同時に初めて保存、U1 の形のファイルで起動すると止まりファイルを変えない（BR10.2、BR10.3、NFR3.6、NFR4.2、NFR13.4）
- [x] **Step 5**（Green、Refactor）: 次の表と、その読み書きを作る。表の形の番号を 5 にする
  - `arrival_plan`：`material_id`、`changed_at`、`version`（entities の ArrivalPlan）
  - `planned_arrival`：`arrival_id`、`material_id`、`expected_on`、`quantity`（entities の PlannedArrival）、`added_order`（W10 の「同じ日は足した順」のための番号）。`material_id` に索引を付ける（PD6）

### 業務の規則

- [x] **Step 6**（Red）: 入荷予定の決まりの試験を書き、失敗を確かめる。空の日と本数、0 以上の整数、今日からの日、日付の境目（前の日、当日、次の日、年末、23:59:59 と 0:00:00）、過ぎた行を変えずに残すと受け付けて直すと断る、同じ日の行、もうない番号、同じ番号が 2 行、ほかの花材の番号、確かめる順番、`countedAt` を変えない（BR10.1 から BR10.6、BR12.1、AC4.2.2、AC4.2.3、NFR14.4、NFR14.5）
- [x] **Step 7**（Green、Refactor）: Inventory に、入荷予定を読む操作と保存する操作を作る（CT7 の `getArrivalPlan`、`listArrivalPlans`、`replaceArrivalPlan`、RD10）

### 受け付け

- [x] **Step 8**（Red）: S4 の受け付けの試験を書き、失敗を確かめる
  - 片方の枠の保存、誤り、先の変更、故障のあとも、もう片方の枠の入力と版の番号が残る（BR13.2、NFR11.5）
  - 先の変更で、今の内容、日時、自分の入力、もうない行の印が並ぶ。選んだあとの 2 つの動き。印の付いた行が保存されない（BR12.2、BR12.3、AC4.1.5、AC4.2.4、NFR4.5）
  - 誤りの文が、枠の先頭と欄のすぐ下に出る（BR13.1、AC4.1.3）
  - 「入力が古い」、確認待ち、予定なしの表示（BR10.5、BR13.5）
  - ログインなし、確かめの値なし、画面を通さない誤った値では、何も変わらない。花材名が文字として出る（NFR7.6、NFR7.7、NFR7.9）
  - 記録の種類と重さ。本数と日付が記録にない（NFR11.7 から NFR11.9）
- [x] **Step 9**（Green、Refactor）: S4 の受け付けと、2 つの枠の状態の決め方を作る。記録の部品に `conflict` を足す（RD12、SD8、SD9、OD4）

### 画面

- [x] **Step 10**（Red）: 画面の試験を書き、失敗を確かめる。行を足す、直す、除く、保存する、先の変更での選択、移る前の確かめ（花材の切り替え、リンク、ログアウト、残る、移る）、元の値に戻したら確かめない、Enter がその枠の保存になる、JavaScript なしの Enter と保存、10 秒で答えがないとき、キーボードだけの操作、axe（予定なし、確認待ち、誤り、先の変更、確認の窓）、幅 1,280 と 768（BR13.3、NFR9.3 から NFR9.5、NFR10.3、NFR11.6）
- [x] **Step 11**（Green、Refactor）: S4 の 2 つの枠、先の変更の知らせ、保存していない入力の確かめを作る。全画面用のファイルに、S4 の名前、アドレス、文がないことを検査に足す（RD12、RD13、NFR12.6）。`innerHTML` などを使ったら失敗する検査も足す（SD10）
- [x] **Step 12**: 架空のデータに入荷予定を足す。これからの予定、同じ日の 2 行、確認待ちの予定を、作り直した日をもとに決める。入荷予定の保存の直後に強制で終わらせる試験を 1 回足す（RD11、RD15、NFR3.8、NFR13.3）
- [x] **Step 13**: `bouquet:verify` を通し、**止まって依頼者に見てもらう**：入荷予定を入れて保存でき、2 つの画面で同時に直しても、気づかずに消えない

## 段階 2：届いた花材を在庫に移す（US4.3）

- [ ] **Step 14**（Red）: 「入荷した」の保存の試験を書き、失敗を確かめる（BR11.7、BR11.8、NFR3.5、NFR3.7、NFR4.3、NFR4.4）
  - 在庫に足したあとに故障すると、在庫も予定も前のまま
  - 同じ予定を同時に 2 回。20 回繰り返し、足すのは毎回 1 回だけ
  - 在庫の保存、入荷予定の保存との同時。20 回ずつ繰り返し、成功は 1 つだけ
  - 在庫の保存と入荷予定の保存の同時。20 回繰り返し、両方が成功
  - 行を待つ時間の合計が 10 秒より短い
- [ ] **Step 15**（Red）: 「入荷した」の決まりの試験を書き、失敗を確かめる（BR11.1 から BR11.6、AC4.3.1、NFR7.8、NFR14.4）
  - 同じ入荷日の行に足す、なければ作る、`countedAt` を変えない、予定と違う本数でも予定は全部消える
  - 在庫に足すかを決める RD9 の表の 4 行。入力した日の前の日、同じ日、次の日
  - 0 本では尋ねずに予定だけを消す。要らない答えは使わない。知らない答えは、答えがないものとする
  - 今日より後の入荷日、在庫が未入力、ちょうど上限と 1 本超える本数、確かめる順番
- [ ] **Step 16**（Green、Refactor）: Inventory に `receiveArrival` を作る。在庫、入荷予定の順に行を押さえる（CT7、RD9）。新しい表と列は足さない
- [ ] **Step 17**（Red）: 入荷の窓の、受け付けと画面の試験を書き、失敗を確かめる
  - W13 の答えごとの動きと文。ほかの行の入力が残り、次の保存が通る（BR13.2）
  - 窓の初めの値、尋ねる条件が入荷日と本数で変わる、選ばずに押したとき、やめると Esc（AC4.3.1）
  - 「入荷した」を押せない条件と、理由の文（BR11.6、BR13.4）
  - 誤り、質問、故障で返ったあとも、窓が開き直し、操作の場所が中にある。答えがないときの文（RD16、NFR9.3、NFR9.4）
  - 記録に、在庫に足したかどうかが残る（NFR11.8）
- [ ] **Step 18**（Green、Refactor）: 入荷の窓と、「入荷した」の受け付けを作る（W13、RD16）
- [ ] **Step 19**（Red、Green）: 受け入れの流れを 1 本の画面の試験にする。入荷予定を入れて保存し、「入荷した」を押し、在庫推移の見込みが増える。「入荷した」の直後に強制で終わらせる試験も 1 回足す（AC4.3.1、NFR3.8）
- [ ] **Step 20**: `bouquet:perf` に次を足して動かし、結果を残す。2 秒を超えたら、止まって伝える
  - S4 の表示、入荷予定の保存、「入荷した」を 20 回ずつ。入荷予定 500 行（NFR1.4、NFR1.5、PD8）
  - 8 人の同時利用に 2 つの操作を足す（NFR2.4）。在庫 20 行と入荷予定 30 行の花材。送った量も残す（NFR2.5）
  - 強制で終わらせる試験を、2 つの操作で 10 回ずつ（NFR3.8）。U1 の測定もすべてやり直す
- [ ] **Step 21**: 文書を直す
  - 手順書：U2 の版に上げたときの作り直し、作り直しで入るデータ、S4 の使い方。文書の決まり（OKF）の検査も通す
  - 機能の設計：「承認済みの文書に合わせて直したこと」で、足したものと、文を変えたものを分けて書く。0 本のときと、答えが要らないときの扱いを直したことも書く（見直しの指摘）
- [ ] **Step 22**: `bouquet:verify` を最初から通し、要件と決まりの対応表を実際のファイルで確かめる。**止まって依頼者に見てもらう**：届いた花材を在庫に移すと、予定が消え、在庫推移の見込みが増える

## ストーリーとの対応

| 受入条件 | U2 で作る範囲 | Step |
| :--- | :--- | :--- |
| AC4.1.3 在庫の誤り | 欄のすぐ下の表示 | 8 から 11 |
| AC4.1.5 在庫の先の変更 | すべて | 8 から 11 |
| AC4.2.1 入荷予定と見込み | 入力と保存だけ（BR10.3）。見込みは U6 | 4 から 11 |
| AC4.2.2、AC4.2.3 入荷予定の直しと誤り | すべて | 4 から 11 |
| AC4.2.4 入荷予定の先の変更 | すべて | 4 から 11 |
| AC4.3.1 在庫に移す | すべて | 14 から 19 |
| AC4.3.2、AC4.3.3 もう数えたか | 尋ねることと、在庫と予定の反映（BR11.3）。見込みは U6 | 15 から 18 |
| AC4.3.4 から AC4.3.6 | U6 で作る | — |

`arrivalGone` は、ふだんの画面の操作では、入荷予定の保存では返りません。画面が、もうない行を先に除くためです。画面を通さない送信に備えた守りとして試験し、使う人から見える動きは、印の表示（BR12.3）で確かめます。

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
