# コードの計画：U6 在庫推移

## Summary

- Builds: 廃棄、入荷予定、期限切れ、確認待ちまで入れた在庫推移の計算と、その画面。30 日間への切り替え、絞り込み、花材ごとの内訳を足す。2 つの段階に分け、段階ごとに止まって、動くものを見てもらう
- Touches: `apps/bouquet/` の在庫推移の部品と画面、全画面用の動きと見た目のファイル、作り直しで入る架空のデータ、試験。ほかに `docs/operation/bouquet/` の手順書、`docs/log.md`、U6 の設計の文書の補い。表の形は変えないので、今あるデータはそのまま使える。新しいライブラリはない
- Tests: 自動の試験を約 85 件足す。計算と並びの規則が約 40、読み取りと受け付けが約 25、Chrome と Edge で動かす画面の試験が約 20。ほかに、でたらめなデータ 1,000 通りの確かめと、速さと同時利用の測定

## 進め方

- 試験を先に書き、失敗を確かめてから実装する。失敗したときの出力は、あとで `code-summary.md` に残す
- **段階の終わりごとに止まる。** 動くものを依頼者が確かめてから、次に進む
- `bolt/u6-projection` ブランチを統合先から作って進める。コミットは、依頼者が段階を確かめたあとに PC の中だけで行う。U6 が承認されたら、1 つのコミットにまとめて統合先に入れる。push は、そのときに改めて聞く
- 構造だけの変更は、動きの変更と別のコミットにする
- 決めた基準（カバレッジ、警告、速さ）は緩めない。届かないときは、止まって伝える

正本は、[手順](../functional-design/functional-spec.md)、[決まり](../functional-design/rules.md)、[データの形](../functional-design/entities.md)、[受け渡し](../../../inception/contract-design/contract-summary.md)の CT8、[非機能の設計](../nfr-design/reliability-design.md)、[画面](../../../inception/refined-mockups/mockups.md)の S3、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)です。

### 今の動きから変わること

| 今の動き | U6 での動き | 理由 |
| :--- | :--- | :--- |
| 見込みに、廃棄と入荷予定が入らない。画面にその断りが出る | 両方を入れて計算し、断りの文を消す | BR14.1 から BR14.5 |
| 花材を登録した順に並ぶ | 不足、廃棄、そのほかの順に並ぶ | BR16.1 |
| 在庫の行を合計して計算する | 入荷分ごとに、古いものから使う | BR14.3 |
| 在庫推移の答えは、花材の一覧だけ | 花材の一覧と、未入力の花材の数の組 | CT8（機能の設計で了承済み） |

U1 と U2 の試験のうち、上の動きを確かめているものだけを書き直します。対象は、在庫推移の計算、画面、読み取りのひとまとまりの試験、注文や入荷から在庫推移までの通しの試験、架空のデータの試験です。ほかの試験は変えずに通します。

## 段階 1：計算と 7 日間の表（US4.2、US4.3、US4.4、US4.5）

### 土台

- [x] **Step 1**: `npx gulp bouquet:verify` と同じ検査が、変える前に通ることを確かめる。U6 の試験の印 `u6` で絞って動かせることを、1 つの試験で確かめる

### 業務の規則

- [x] **Step 2**（Red）: 要件の計算の例 1 を、最初の失敗する試験にする。日ごとの出庫予定、入荷予定、廃棄予定、見込み、不足を、すべて表と比べる（NFR3.9、AC4.5.1）
- [x] **Step 3**（Green、Refactor）: 例 1 を通す最小の計算を `inventoryprojection` の `domain` に作る（RD17）
- [x] **Step 4**（Red、Green、Refactor を 1 つずつ）: 次の順に試験を足して、通す
  - 例 2（不足の持ち越し）、例 3（入力が古いとき）、例 4、例 5
  - 廃棄の境目の 3 つ、品質維持日数を変えたとき（AC4.5.2 から AC4.5.5）
  - 確認待ち、期限切れ、内訳に残る入荷分、「入力が古い」（BR15.1 から BR15.5、AC4.3.4、AC4.6.2）
  - 在庫が未入力、0 本、在庫の入力日が今日より後（BR15.6、RD17）
  - 0 時の前後、月末、年末、2028 年のうるう日（NFR14.6、NFR14.7）
- [x] **Step 5**（Red、Green）: 並べ替え、絞り込み、未入力で出庫予定のある花材の数（BR16.1 から BR16.3、AC4.4.5）
- [x] **Step 6**: でたらめなデータ 1,000 通りで、4 つの式を確かめる試験を足す。種の値は固定する。計算の 1 か所をわざと誤らせて、試験が失敗することを確かめ、元に戻す（NFR3.11）

### 読み取り

- [x] **Step 7**（Red）: 読み取りの試験を書き、失敗を確かめる
  - 花材、在庫、入荷予定を読んだ直後のそれぞれに「入荷した」と注文の確定を差し込んでも、すべて前の内容で計算される。差し込んだ操作は待たない（NFR3.10、RD18）
  - 水準を 1 つ下げると、この試験が失敗する（確かめたら元に戻す）
  - 「入荷した」と同時に 20 回読んでも、本数が二重にも、抜けにもならない
- [x] **Step 8**（Green、Refactor）: 4 つの読み取りを、計算と別の部品に分ける。CT8 の答えの形を、`ProjectionResult`、`MaterialProjection`、`DayFigure`、`LotFigure`、`UnconfirmedArrival` に変える（entities、PD9、SC6）。U1 の簡単な計算（`CountedStock`、`Forecast`）は消す
- [x] **Step 9**（Red、Green）: 部品の境目の試験に 2 つ足す。在庫推移が使う受注の型は、出庫予定の答えと窓口だけ（SD15）。読み取りの部品は外から見えない（LC9）

### 画面

- [x] **Step 10**（Red）: 7 日間の表の、受け付けの試験を書き、失敗を確かめる
  - 「不足 4」「廃棄 10」「期限切れ 8 本」「入荷の確認待ち 15 本（12/18）」「入力が古い」「在庫が未入力」を文字で示す（BR17.4、AC4.4.1 から AC4.4.4）
  - 並び、確認待ちと未入力から S4 へのリンク（BR17.5）
  - 4 つの読み取りのどれが失敗しても、本数を示さず、番号と記録を残す。見ただけでは記録しない（NFR11.10、NFR11.11）
  - 個人情報と受注番号が、返事にも、開いたあとに増えた記録にもない（NFR8.4）
- [x] **Step 11**（Green、Refactor）: S3 の表と見た目を作る（RD20）
- [x] **Step 12**（Red、Green）: 作り直しで入る架空のデータを変える。不足、廃棄、期限切れ、確認待ち、在庫が未入力で出庫予定のある花材が、作り直した日をもとに、いつも見えるようにする。未入力の花材に出庫予定を作るため、その花材を使う花束と受注を足す（RD22、NFR13.5）。今あるデータのファイルには触れない
- [x] **Step 13**: U1 と U2 の通しの試験を、入荷予定が見込みに入る動きに合わせて書き直す。Chrome と Edge で、axe、はみ出し、キーボードを確かめる（NFR9.6、NFR10.4）
- [x] **Step 14**: `bouquet:verify` を通し、**止まって依頼者に見てもらう**：例 1 から例 3 と同じ状態の画面の写しを、要件の表と並べて示す。作り直した架空のデータの画面も示す

## 段階 2：切り替え、絞り込み、内訳（US4.4、US4.6）

### 受け付け

- [x] **Step 15**（Red）: 選び方の受け付けの試験を書き、失敗を確かめる
  - 7 日間と 30 日間、絞り込み、内訳。選び方の組み合わせが、リンクと部品に残る（BR16.4、BR17.1 から BR17.3、AC4.4.6、AC4.6.1、AC4.6.3）
  - 絞り込みで外れた花材の内訳は閉じる。残る花材がないときの文と「絞り込みを解く」
  - ログインなしでは何も見えない（NFR7.10）。正しくない値、2 回の指定、長い文字では、決めた値で示し、届いた文字を写さない。花材名は文字として出る（NFR7.11、NFR7.12）
- [x] **Step 16**（Green、Refactor）: アドレスの値の読み方と、選ぶ部分、内訳を作る（SD13、SD14）。JavaScript なしでも、「表示する」と花材名で同じ結果になる

### 画面の動き

- [x] **Step 17**（Red）: 画面の試験を書き、失敗を確かめる
  - 選ぶと、表と内訳だけが入れ替わる。操作の場所が RD19 の表のとおりに移り、示している花材の数が読み上げの部品に入る（NFR9.7、NFR9.8）
  - 続けて選ぶと、最後に選んだ内容だけが残る。「戻る」は前の画面に戻る。S4 から「戻る」と、選び方が残る
  - 10 秒で答えがない、つながらない、故障、ログインが切れた、のそれぞれの動き
  - 30 日間の表で、花材名の列が止まり、左右の矢印で動く。7 日間は幅 1,280 で横に動かさずに見える（NFR10.4）
  - 要件の 6 つの状態の axe。JavaScript なしの操作（NFR9.6）
- [x] **Step 18**（Green、Refactor）: 一部だけを入れ替える動きを、全画面用のファイルに作る。在庫推移の名前、アドレス、文を書かない。自動の検査に在庫推移の言葉を足す（RD19）
- [x] **Step 19**（Red、Green）: 受け入れの流れを 1 本の画面の試験にする。確認待ちを押して S4 へ進み、「入荷した」を押して戻ると、見込みが増え、確認待ちが消える（W20、AC4.3.5、AC4.3.6）

### 測定と仕上げ

- [x] **Step 20**: `bouquet:perf` に次を足して動かし、結果を残す。2 秒を超えたら、止まって伝える
  - 7 日間と 30 日間の表示、切り替え、絞り込み、内訳を 20 回ずつ。入力日が 365 日前のデータで 1 回（NFR1.6 から NFR1.8、PD12）
  - 8 人の同時利用に、30 日間の表示を足す（NFR2.6、NFR2.7、SC6）。U1 と U2 の測定もやり直す
- [x] **Step 21**: 文書を直す
  - 手順書：作り直しで入るデータ、在庫推移の見方。文書の決まり（OKF）の検査も通し、`docs/log.md` に 1 行足す
  - 機能の設計：作る中で文を直したところがあれば、「直したこと」に書く
- [x] **Step 22**: `bouquet:verify` を最初から通し、要件と決まりの対応表を実際のファイルで確かめる。**止まって依頼者に見てもらう**：30 日間への切り替え、絞り込み、例 1 の内訳を要件の表と見比べる。そのうえで、実際の判断に使えるかを聞く

## ストーリーとの対応

| 受入条件 | U6 で作る範囲 | Step |
| :--- | :--- | :--- |
| AC4.2.1 入荷予定と見込み | 在庫推移への反映 | 2 から 4、13 |
| AC4.3.2、AC4.3.3 もう数えたか | 見込みの本数 | 4、13 |
| AC4.3.4 確認待ち | すべて | 4、10、11 |
| AC4.3.5、AC4.3.6 入荷したあとの見込み | 見込みと内訳 | 4、19 |
| AC4.4.1 から AC4.4.5 見込み、不足、並び | すべて | 2 から 5、10、11 |
| AC4.4.6 7 日間と 30 日間 | 30 日間への切り替え | 15 から 18 |
| AC4.5.1 から AC4.5.5 廃棄と期限切れ | すべて | 2 から 4、10、11 |
| AC4.6.1 から AC4.6.3 内訳 | すべて | 4、15 から 18 |

保存する表と項目は、足しません。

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
