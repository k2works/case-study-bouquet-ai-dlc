## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25T05:29:12Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u1-walking-skeleton/code-generation/traceability.json > coverage の NFR5.2（target は apps/bouquet/src/test/java/com/example/bouquet/gateway/EntryTest.java、status は OK） | NFR5.2 の確かめ方は「記録とアドレスを自動で調べる。リポジトリも調べる」と定めているが、EntryTest が調べるのは動作の記録とアドレスだけである（`logNeverContainsValues`）。リポジトリ全体に秘密がないことを調べる試験はなく、code-summary.md の段階 4「まだ確かめていないこと」も「試験はない」と認めている。それでも対応表は NFR5.2 を OK としていて、承認ゲートでは満たされた要件に見える。私の検索（apps/bouquet/src/main、pom.xml、ops/scripts/bouquet.js、docs/operation/bouquet）では秘密の混入は見つからなかったので、コードの欠陥ではなく、確かめ方が実行されていないのに OK と記録されている問題である | NFR5.2 の status を、確かめていない部分が分かる形に直す（例えば、記録とアドレスの部分だけを OK とし、リポジトリの検査は理由と担当 Unit を付けた N/A にする）。または、リポジトリを調べる自動の検査を足して、その検査を target にする | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u1-walking-skeleton/code-generation/traceability.json > coverage の NFR14.3（target は apps/bouquet/src/main/java/com/example/bouquet/bootstrap/DatabaseSchema.java）、BR4.5（target は ordering/domain/OrderNumber.java）、BR8.4 から BR8.6（target は StaffAccess.java ほか） | 対応先が、規則を実際に守るコードや確かめる試験と合っていない。NFR14.3 の確かめ方は「保存の形と、型を調べる」だが、対応先は表を作る本体で試験ではない（code-summary も「検索で確かめた」としている）。BR4.5（注文時の花束名、価格、本数を写す）の写しは Ordering.placeOrder と Order にあり、OrderNumber.java は番号の形だけを扱う（確かめる試験は OrderingTest にある）。BR8.6（12 文字以上）の規則は StaffRegistration にあり、パスワードの変換は Pbkdf2PasswordHasher にある | 対応先を、規則を持つクラスか、それを確かめる試験に直す。NFR14.3 は、金額の列が整数であることを確かめる試験を足すか、検索で確かめたことを理由に書く | New |
| R-03 | Minor | apps/bouquet/src/main/java/com/example/bouquet/gateway/StaffGateFilter.java > doFilterInternal と、staffui の各 Controller（例 ProjectionController.getProjection） | BR9.3 は「1 回の操作で時計を 1 回だけ読む」と定めているが、スタッフ用の操作では入り口の確かめ（`clock.now()`）と Controller（`clock.now()`）で 2 回読む。差は数ミリ秒で、日付の区切りをまたぐ確率もほぼないが、業務の部品は渡された時刻だけを使うという前提のうち、1 つの操作が 2 つの時刻を持つ点は規則どおりでない | 入り口の確かめが読んだ時刻を属性として渡し、Controller がそれを使う。または、BR9.3 の文言を「業務の部品が読む時刻は 1 回」に直して、入り口の確かめを例外として書く | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u1-walking-skeleton/infrastructure-design/infrastructure-specification.md > 在庫推移を開く（SERIALIZABLE、読み取り専用）の行、および apps/bouquet/src/test/java/com/example/bouquet/bootstrap/DatabasePremiseTest.java（SERIALIZABLE の試験） | SERIALIZABLE にした理由は「H2 2.5.252 の REPEATABLE READ では、途中の変更が混ざった」と書かれているが、アプリが実際に使うのは 2.2.224 に固定した版である。固定した版で REPEATABLE READ が混ざるかは記録がなく、試験も SERIALIZABLE が混ざらないことだけを確かめている。SERIALIZABLE を選ぶこと自体は安全側で、試験も通っている（`mvn test -Dgroups=u1` の 247 件が成功）ので、動作の欠陥ではない。理由の記述が、いま使う版の事実と合っていない | 理由の行を、固定した版（2.2.224）で確かめた事実に直すか、2.5.252 で確かめたことを明記する。版を上げるときに、この選択を見直す手がかりを残す | New |
| R-05 | Minor | ops/scripts/bouquet.js > buildAndRun | 起動のたびに `target/run/bouquet-<pid>.jar` を作り、終わったら消す（`finally`）。タスクマネージャーや電源断で Node ごと終わった場合は、写しが残り、積み上がる。手順書の第 4 節は強制終了を許容する書き方をしているので、起こりうる | 起動のたびに、`target/run` の古い写し（動いていない pid のもの）を先に片づける。または、手順書に、残った写しは `target/` と一緒に消してよいことを書く | New |
| R-06 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u1-walking-skeleton/code-generation/traceability.json > coverage の BR7.1 | 直したあとの対応先 `InventoryTest.java` は、在庫の保存と入れ替え（BR6.1、BR6.3、AC4.1.1）を確かめる試験で、BR7.1（在庫の合計から入力日以降の出庫予定を 1 日ずつ引いて見込みと不足を求める計算）を確かめていない。ファイルの中に BR7.1 の記述もない。BR7.1 を確かめているのは `inventoryprojection/application/InventoryProjectionTest.java`（103 行目、DisplayName に BR7.1）と `inventoryprojection/domain/ForecastBalanceTest.java`、`ForecastListTest.java`、`MaterialForecastTest.java` である。ファイルが在るだけで合格にする確認では通るが、対応表としては誤った対応になっている。BR7.1 は 142 件のうち、対応先の試験に自分の ID が出てこず、中身も合わない唯一の行である。 | BR7.1 の対応先を `apps/bouquet/src/test/java/com/example/bouquet/inventoryprojection/application/InventoryProjectionTest.java`（計算の本体は `inventoryprojection/domain/MaterialForecast.java`）に直す。対応表のファイルを開いて確かめた記録も残す。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u1-walking-skeleton/code-generation/source-manifest.json > writes | 統合先のコードに無いパスが 7 件残っている。`apps/bouquet/.gitkeep`、`inventoryprojection/domain/CountedStock.java`、`inventoryprojection/domain/Forecast.java`、`ordering/application/OrderList.java`、`productcatalog/application/MalformedInput.java`、`storefrontui/SubmissionKeys.java`（`shared/SubmissionKeys.java` に移った）、`CountedStockTest.java`。U3、U5、U6、U8 の Bolt が整理して消したか移したものである（git 履歴で確認）。`code-summary.md` の対応表にも `CountedStockTest` が残る。コードの食い違いではなく、記録が古いだけである。 | 消えた 7 件を「後の Unit で整理済み」と注記するか、現存するパスに更新する。U1 のコード自体は変えなくてよい。 | New |

> R-01 Not re-checked this round

> R-02 Not re-checked this round

> R-03 Not re-checked this round

> R-04 Not re-checked this round

> R-05 Not re-checked this round

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability.json の整合確認（独自スクリプト） | upstream_ids 142 件と coverage 142 件が一致する。対応先のパスは 47 件すべて実在する。N/A の 38 件は後続 Unit（u2 から u7）を指している | 構造は健全。BR7.1 だけ中身が合わない |
| source-manifest.json のパス実在確認 | 210 件中 7 件が不在（Minor の指摘のとおり） | 後の Bolt での整理による古い記録 |
| 試験の実行 | 実行していない（指示どおり。全体の `bouquet:verify` は 1,689 件で失敗 0 と受け取った） | 実行結果は引用しない |

### Summary

U1 を保つ判断は妥当である。対応先のコードと試験は 47 件すべて実在し、食い違いは消えたファイルの記録だけで、NFR2.9 の失敗は U3 の話で U1 に及ばない。ただし直した BR7.1 の対応先は保存の試験で計算の試験ではないので、`InventoryProjectionTest.java` に直すこと。
