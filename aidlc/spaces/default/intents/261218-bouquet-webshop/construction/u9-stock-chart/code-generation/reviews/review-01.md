## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-26
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/code-generation/code-generation-plan.md > Step 16 | Step 16 には「グラフの部分を外した状態で S-07 の表が出ること（戻し方）を 1 回見る」とあるが、実際には外して見ていない（code-summary.md の「決めたこと、計画からのずれ」に実装者が明記）。それでも Step 16 は `[x]` になっている。`ProjectionChartTest` はモデルに `chart` が入らないことだけを見ており、`chart` がないときの projection.html を描いて表が出ることは、どのテストも確かめていない（画面テストで `chart` がないのは「数えていない」状態で、表も出ない）。NFR8.71 の「グラフだけ出さず表は出す」の最後の一歩が未確認 | 次のどちらかを行う。(1) `chart` を入れずに `page` だけで projection.html を描き、表の行が 14 行あり、`chart-section` がないことを確かめるテストを足す（Thymeleaf の描画テスト、または失敗を起こす継ぎ目を使った画面テスト）。(2) 実際に 1 回外して表が出るのを見て、その結果を code-summary.md に書く。あわせて Step 16 のチェックを、実際に済んだ内容に合わせて直す | New |
| R-02 | Minor | apps/bouquet/src/e2eTest/java/com/bouquet/StockChartScreenTest.java > マイナスの棒は_0_の線より下に伸び…（最後の assertThat） | 目盛りの「0」の確かめが `text.tick` を `hasText("0")` で絞って `not().hasCount(0)` としている。`hasText` は部分一致なので、「10」「20」「40」でも通り、0 の目盛りがなくても通る。意味のある確かめになっていない | 目盛りの文字が完全に「0」と一致するものが 1 つあること（正規表現 `^0$`）と、その `y` が `line.zero` の `y1` と同じことを確かめる | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/nfr-requirements/security-requirements.md > NFR5.50 の確かめ方 | NFR5.50 の確かめ方にある「S-07 の応答の方針の見出し（CSP）が U6 と同じことを確かめる」を行う U9 のテストがない。`WebSecurityTest` は既存で、S-07 を対象にしているか確認できない。差分には CSP の設定の変更はなく、変えていないことは差分の上では確かめられた | S-07（`/staff/projection`）の応答の CSP の値が `WebSecurityTest` の `HEADERS` と同じことを `StockChartScreenTest` に 1 本足すか、`WebSecurityTest` が S-07 を対象にしていることを code-summary に書く | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/code-generation/code-summary.md > 検査の結果、決めたこと | `verifyAll` の成功は、`StockChartScreenTest` に応答の得意先の情報の確かめを足す前の版のもの。足した後は `e2eTest -Punit=u9` だけで、コミット 1392a27 の時点で全体の検査（lint、カバレッジ）を通した記録がない。テストの追加なので影響は小さい | Pull Request の前（または Build and Test）で、HEAD に対して `verifyAll` を 1 回通し、結果を記録する | New |
| R-05 | Minor | apps/bouquet/src/main/java/com/bouquet/staffconsole/ChartScale.java > fitting | 間隔を `int` で計算しているため、在庫予定数が 10 億を超える極端な値では桁あふれの余地がある（実際の在庫数ではまず起きない）。決まりの範囲外なので指摘にとどめる | 対応は任せる。必要なら、入力の上限を ChartScale のコメントか NFR に書く | New |
| R-06 | Minor | apps/bouquet/src/e2eTest/java/com/bouquet/StockChartScreenTest.java > 幅_1280_px_では… | 狭い枠の確かめは、枠の `maxWidth` を JavaScript で 420 px にして行っている（実装者が code-summary に記載）。枠の中だけがスクロールし、画面全体はあふれず、キーボードで動くことは確かめられており、BR39.5 と NFR3.9 の趣旨には足りる。ただし、実際の狭い画面幅（`setViewportSize`）ではない | 現状のままでよい。画面の幅を変える確かめが欲しくなったら、別途足す | New |

### 確かめたこと（問題なし）

- 縦の幅（BR39.3）：`ChartScale` は、0 を含めた最大と最小から 1、2、5 に 10 の冪を掛けた間隔を小さい順に試し、5 区間以下で止まる。機能設計の 5 つの例（35/0 から 40/0/10、40/−6 から 40/−10/10、4/−6 から 4/−6/2、すべて 0 から 5/0/5、−2/−26 から 0/−30/10）を手で追って一致した。`ChartScaleTest` に 5 つの例と、5 区間ちょうど、6 区間の境目、空の入力がある。
- 棒の座標（BR39.4）：0 の線、プラスは上、マイナスは下、0 は高さ 0 で数値が線の上、数値の余白（上下に 20）、幅 48 ごとの 14 本。値のない日が 14 日より少なくても、ある分だけ描く。`balance` と日付以外は使っていない（BR39.1）。
- 代わりの文章（BR39.5）：最も多い日（最大がマイナスや 0 でも、日付の早い日）、不足は絶対値、3 日まで、「ほか N 日」、ない日は「不足する日はありません」。単品の名前を入れていない。
- NFR5.50：テンプレートは `th:attr` と `th:class` だけで、`style` 属性、`<style>`、JavaScript、`href` がない。要素は `svg`、`g`、`rect`、`line`、`text` で、属性は `security-design.md` の許した一覧の中。`StockChartScreenTest` が実際の DOM から要素と属性の一覧を集めて、一覧との差を確かめ、`style` 属性がないことと CSP 違反 0 件も確かめている。`th:utext` もない。
- CSP、ライブラリ、build.gradle.kts：差分に設定、Security 関連、`build.gradle.kts` の変更がない。V8 のデータベースの手順もない（`SourceRulesTest` が検査）。
- NFR8.71：2 引数の `@Autowired` コンストラクターと 3 引数の継ぎ目。`NORMAL` のときだけ作り、`RuntimeException` を `EventLog.fault("projection.open", …)` に渡す。`EventLog.fault` は、種類、型名、場所、sqlState だけを書く。`ProjectionChartTest` が、1 行だけ記録されること、秘密の文字列、単品の名前、日付が出ないことを確かめている。
- NFR11.25：`SourceRulesTest` が 4 つの部品の import を `java.*` と `projection.screen` の型に限り、検査自体が外の import を見つけられることも確かめている（常に通るテストではない）。
- AC4.8.1：表の `balance` 14 個の文字と SVG の `text.value` 14 個の文字が `containsExactlyElementsOf` で一致し、U+2212 もそろえている。
- 手順書の追記：`docs/operation/bouquet/` の手順書と `index.md` は実在し、手順書にある `--tests` の名前は `SpeedTest` の実際のメソッド名と一致する。
- 計画にない `ChartText`：`StockChart` と `ChartSummary` の同じ書き方を除く小さな部品で、`manifest` にも載り、import の検査の対象。許容する。
- 実装者が `python3`、`sed`、`cat >>` でソースを書いた点：最終のソースと `app.css` を読み、内容に問題（余計な出力、壊れた書き方、秘密）はなかった。作業の規律上の逸脱で、成果物への影響はない。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| テストの実行 | 実行していない（指示により。実装者が `verifyAll` 成功、`e2eTest -Punit=u9` 成功を報告） | 報告の数字（1,202 件、111 件、97.03%）は、この審査では独自に確かめていない。HEAD に対する `verifyAll` の記録は Minor に記した |
| git diff e8f00e6..HEAD の範囲 | 16 ファイル、build と CSP と DB の変更なし | code-summary の一覧と manifest の writes が一致した |

### Summary

縦の幅、座標、代わりの文章、NFR5.50、NFR8.71、NFR11.25 は、コードと設計がそろっていて、テストも意味のある確かめになっている。Major は 1 件で、Step 16 の「グラフを外した状態で表が出ること」が実際には確かめられていないのにチェックが付いている点。上限（2 件）以内なので READY とするが、この点は Pull Request の前に直してほしい。
