## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T11:20:37Z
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

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage code-generation --output-path .../code-generation/traceability.json` | PASS（gaps、orphans、invalid_entries、invalid_targets はすべて空） | 形式と ID の対応は合っている。ただし、この検査は対応先が実際に規則を守っているかまでは見ない（上の Major と Minor を参照） |
| `mvn -B -ntp -f apps/bouquet/pom.xml test -Dgroups=u1` | BUILD SUCCESS。247 件、失敗 0、エラー 0、スキップ 0（1 分 7 秒） | 業務の規則、保存、入り口の試験は通る。target/failsafe-reports の合計 50 件（失敗 0）と合わせて 297 件になり、code-summary の「297 件」と一致する |
| `npx gulp bouquet:verify`、`bouquet:perf` | 動かしていない | 約 9 分と 5〜6 分かかるため。画面の試験（Chrome、Edge）、カバレッジの下限、速さの測定は、すでにある target/failsafe-reports と target/perf/*.md（19:52 から 20:12 に作成）を読んだだけで、自分では再現していない |

### Summary

業務の規則、確定の分離（番号の行の `FOR UPDATE` と送り直しの確かめ）、入り口の守り（一覧にないアドレスは断る、CSRF、100 KB の上限、返事の設定）、ログに値を出さない作りは、読んだコードと試験で上流の決まりと合っていた。動かした 247 件も成功し、critical な欠陥は見つからなかった。残る主な問題は、NFR5.2 のリポジトリの検査が実行されていないのに対応表で OK になっていること（Major）と、いくつかの対応先の合っていなさである。確かめられなかったのは、本物の端末での Ctrl+C と「はい」「いいえ」の入力、画面の試験と速さの測定の再現、H2 の強制終了の消失の再現、読み上げソフトでの聞こえ方である。
