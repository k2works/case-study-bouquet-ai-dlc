## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25T05:31:30Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | apps/bouquet/src/main/java/com/example/bouquet/staffui/ReceiptController.java > received() の receivedText | 「入荷した」のあとに出す「N 本を在庫に移しました」の N は、入力した文字を空白だけ除いてそのまま使っている。`0007` と入れると、実際に足した本数は 7 なのに「0007 本を在庫に移しました」と出る。同じ入荷日の行に足したときも、足した本数と在庫の本数を区別して示さない。在庫の値は正しく、画面の知らせだけの食い違いである | 知らせには、読み取った整数（`WholeNumber.parse` の結果）を使う。直さない場合は、入力どおりに示すことを手順書か試験に書く | Resolved (reviewer) |
| R-02 | Minor | apps/bouquet/src/main/java/com/example/bouquet/inventory/application/Inventory.java > 2 引数の constructor | 在庫だけを扱う 2 引数の constructor が、入荷予定の保存先に null を渡している。本番のコードに残り、`receiveArrival` と `replaceArrivalPlan` を呼ぶと NullPointerException になる。使っているのは試験だけ（ProjectionSnapshotTest、InventoryTest）。JaCoCo でも、Inventory に未実行の行が 1 行残っている | 試験用の代わりの保存先を渡す形に直して constructor を除くか、試験の側にだけ置く | Resolved (reviewer) |
| R-03 | Minor | apps/bouquet/src/main/java/com/example/bouquet/inventory/domain/Receipt.java > alreadyCounted の扱い | `arrivedOn` と `quantity` は空白除去と null 対応をしているが、`alreadyCounted` は record のまま保持し、`decide` で switch に渡す。null が渡れば NullPointerException、` yes`（空白付き）は「答えなし」として尋ね直す。いまの入り口（ReceiptPane.read）は null を返さないので、実害はない | Receipt の constructor で `InputText.strip` を通し、SD9 のとおり yes と no だけを答えとする試験を足す | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u2-inventory/code-generation/traceability.json > coverage NFR11.6 | NFR11.6 は「保存していない入力がある画面から移る前に確かめる」（reliability-requirements の NFR11.6、設計では RD13、BR13.3）です。対応先は `screen/ReceiveArrivalScreenIT.java` ですが、この試験は入荷の窓を確かめるもので、移る前の確かめの窓（花材の切り替え、リンク、ログアウト）は確かめていません。実際に確かめているのは `screen/ArrivalPlanScreenIT.java` の 155 行目と 195 行目（BR13.3）です。同じ ArrivalPlanScreenIT の 277 行目の表示名は、別の内容（答えが届かない場合）に `NFR11.6` を付けています。確かめる試験は実在し、通っているので、コードの欠けではなく、記録の対応先の誤りです。 | 対応先を `ArrivalPlanScreenIT.java` に直す。277 行目の表示名の ID は、内容に合う ID（NFR11.5 か RD の番号）に直すか、外す。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u2-inventory/code-generation/traceability.json > coverage NFR10.3 | NFR10.3（Chrome と Edge、幅 1,280 と 768 の並び）の対応先が `ReceiveArrivalScreenIT.java` です。この試験は chrome と msedge を回し、幅 1,280 は使いますが、768 の並びの確かめは持ちません。幅 768 と 1,280 の確かめは `ArrivalPlanScreenIT.java` の 363 行目にあります。 | 対応先を `ArrivalPlanScreenIT.java` に直す（両方を並べてもよい）。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u2-inventory/code-generation/source-manifest.json > writes | 一覧に `inventoryprojection/application/InventoryProjectionTest.java`（U6 の試験）や、のちの Unit が広げた `ScreenSpeedPerf`、`Inventory.java`、`SaveProblems.java` などが含まれ、U2 の書いたものだけの記録にはなっていません。載っているパスはすべて実在し、U1 のレビューで出た「消えたり移ったりしたパスが残る」状態ではありません。コードとの食い違いではなく、記録の粒度の問題です。 | 直さなくても、U2 を保つ判断は変わりません。直すなら、のちの Unit の試験を外すか、所有が分かる注記を足す。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u2-inventory/code-generation/code-summary.md > 検査の結果（2026-12-20） | 試験の件数（495 件など）と行カバレッジの数字は、U2 の段階の値です。全体は 1,689 件で失敗 0 に変わっています。履歴としては正しいですが、今の値と読み違えるおそれがあります。 | 「U2 の段階の値」と分かる一言を足すか、そのままにする。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability.json の対応先パスの実在確認（70 件と source-manifest.json の全パス） | 欠けなし | 記録のパスは今の統合先に全部ある。 |
| 対応先ファイルが ID を名指しするかの照合（OK 59 件） | 53 件が名指し。6 件は名指しなし（AC4.1.5、NFR11.6、NFR10.3、NFR12.5、NFR12.1、NFR12.4） | AC4.1.5 は `StockScreenTest.showsConflict`（BR6.5）が内容として確かめる。NFR12.x は pom.xml（checkstyle、jacoco）と `bouquet:verify` の定義で足りる。NFR11.6 と NFR10.3 は上の Minor 2 件のとおり、対応先の試験が違う。 |
| U2 の対象コードの、U2 のコミット（8a39628）から統合先までの差分 | `inventory` と `staffui` は、U3 から U6 の足しだけ（`RemainingView` の追加、リポジトリへの読み取りの追加、`Inventory` の操作の追加） | U2 の動きを変える差分は見当たらず、U2 の試験は変わっていない。U3 の直しは写真の上限で、U2 に触れない。全体の `bouquet:verify`（1,689 件、失敗 0）が通っており、食い違いの根拠はない。試験は動かしていない。 |

### Summary

U2 を保つ判断は妥当です。U2 の対象コードは、U3 から U6 の足しだけで、U2 の動きを変える差分がなく、全体の検査も通っています。見つかったのは、記録の対応先の誤り 2 件（NFR11.6 と NFR10.3 が、確かめていない試験を指す）と、古い記録 2 件の Minor で、どれも U2 のコードの直しを求めません。
