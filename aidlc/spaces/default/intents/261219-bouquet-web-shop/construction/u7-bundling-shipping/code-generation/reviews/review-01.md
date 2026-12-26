## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-26T00:10:11Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/code-generation/tdd-evidence.md > 測定の節（未達 手順 32、未達 手順 36、行 119 と 120）、code-generation-plan.md > Step 32、Step 36 | 共通の門と結束の列の目標が、実測で満たされていない。暦の門を得意先 50 人が埋めている間の結束指示は、3 回すべてで待ちきれて 503 になった（6、3、4 件。NFR1.38、NFR7.36）。確定専用の門を埋めた状態の社内 10 人の操作は、回 3 で `lock-timeout` が 1 件、結束の列の待ちが最大 5,074 ms で 5 秒を超えた（NFR7.35、NFR7.40）。退き道の (1)、(2) は「効かない見込み」として試さず、(3)、(4) も未実施で、原因（暦の門が満席になること）への手当てがない。目標は緩めておらず、記録は正直だが、この Unit の構成のままでは本番で結束指示が断られる。 | 退き道を `reliability-design.md` の 5.4 の順に実際に試し（暦の席を 4 に下げる、`StaffReadGate` を 3 席に上げる、結束指示を暦の門から外す）、3 回で目標を満たすか、満たせないなら本人（調整役）が目標を変える決定を記録する。それまで Step 32 と 36 は `[ ]` のままにして完了としない。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/code-generation/tdd-evidence.md > 未達 手順 36(b)、code-summary.md > 測定の結果 | 通しの負荷（NFR1.46）は、回 2 と回 3 で「操作の種類ごとの回数の下限（出荷できず 3 件以上）に 2 件しか当たらず」失敗している。その中身の再測定をしておらず、接続 20 本以内、`lock-timeout` 0、門の待ちが 3 回で成り立ったかが、回 1 以外では確かめられていない。接続の最大は 19、20 本で上限ぎりぎり。これは測定の道具の不具合であり、製品の目標を満たした証拠にはならない。 | 操作の混ぜ方を乱数でなく件数で決める直しを入れ、通しの負荷を 3 回再測定する。接続の最大が 20 本に貼り付く回の原因（結束の事前の読み取りが門の外で接続を使うこと、下の Minor を参照）を調べる。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/code-generation/traceability.json > AC3.4.3、BR41.2、NFR3.43（GAP）、code-generation-plan.md > Step 14（追跡に BR41.2、AC5.3.2）、Step 16（NFR3.38） | 利用者から見える安全性の 3 件に、覆うテストがない。(1) 得意先の画面と応答に、結束した日や担当者、在庫の情報が出ないこと（NFR3.43）。(2) 出荷済みの得意先への見え方（BR41.2、AC5.3.2）。(3) 得意先の注文で生じた不足が今日の作業に加わること（AC3.4.3）。GAP の記録は正直だが、Step 14 は追跡に BR41.2 と AC5.3.2 を持ったまま `[x]` で、`code-summary.md` の「未了の手順」にも載っていない。`ArchitectureTest.bundlingStaysInsideStaffSide` は型への依存を止めるだけで、実際の応答に在庫の情報が出ないことの確かめにならない。 | 得意先の注文の画面と履歴の応答に、結束の日、担当者、入荷分、在庫の本数が出ないことを確かめる統合テストを足す。出荷済みの履歴の見え方と、得意先の注文が今日の作業の不足に加わることを確かめるテストを足す。足せないなら、Step 14 の追跡から外す決定を記録し、`code-summary.md` の未了の手順に載せる。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/code-generation/code-generation-plan.md > Step 13（`[x]`）、Step 18（`[x]`）、tdd-evidence.md > 続きの作業（行 23、24） | Step 13 の計画は P1 から P12 の全段の失敗の差し込みだが、実際は DB のトリガーで 4 段（入荷分の更新、在庫の増減の挿入、使用予定の削除、受注の状態の更新）と、既存の `allOrNothing` だけ。Java 側の途中の例外、受注の `FOR UPDATE` の段、`lock-timeout` を 1 つの段で起こす差し込みは未確認と、証拠自身が書いている。差は `code-summary.md` の差 2 と 10 に書かれているが、Step 13 は `[x]` のまま。Step 18 も、行 23 は「未了」、行 77 は `[x]` と食い違う。全部かゼロの保証は 1 つの取引と `runInOneTransaction` の「断りで戻す」に依るため、実害は小さい。 | Step 13 の完了条件を、実際に確かめた段の一覧に書き直す。残りの段は未確認として明記するか、`Transactions` の「断り、例外で戻す」の単体の確かめで根拠を示す。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/code-generation/tdd-evidence.md > 続きの作業（行 23）、目標を満たしたが `[x]` にしなかった理由（行 87 から 92）、手順 31（行 81）、結果（行 124 の古い verify の数） | 後の測定で解消した記述が残り、`[x]` の最終状態と食い違う。「手順 33 から 36 は着手していない」「手順 31 は規模のデータで未測定」「最終の verify は 251、639、191」などが、`code-summary.md` の 34 / 38 や `u7-verify8.log` の 259、680、197 と並んでいる。読み手が証拠から最終状態を取り違える。 | 古い節を「その時点の記録」と日付つきで区別するか、最終状態の節を先頭に足す。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/code-generation/tdd-evidence.md > 赤を観察できなかったもの | 赤を観察できなかったものは正直に書かれている（`LotAllocator`、`BundlingRules`、`MonthlyCounts`、`BundlingInstructionRules`、V7、`Bundling`、`Shipping`、`CouldNotShipping`、`BundlingReader`、`BundlingController` など。実装を先に書いた test-after）。ただしチームの進め方は TDD で、ここは方法の違反である。後から実装を壊して赤を確かめたのは 4 件ほど（席数、`<` と `<=`、判定の弱め、出荷の上限）にとどまり、`Bundling` の割り当て、鍵の順、`Shipping` の状態判定の変異は確かめていない。80% の行の割合（約 93.0%）は満たすが、テストが実装の誤りを捕まえる力は未確認。 | 結束の割り当て、版と状態の判定、`Shipping` の状態判定に、実装を壊して赤を確かめる確認を足し、結果を証拠に書く。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/code-generation/code-summary.md > 設計からの差 1、src/main/java/bouquet/ordering/Ordering.java > `requireStaff`（行 85） | 設計の `Accounts.identifyStaff(actor)` を、U6 と同じ `actor.isStaff()` の確かめに置き換えた。これは渡された `Actor` の種類を見るだけで、停止済みの担当者や、記録のない担当者を取引の前に確かめない。調整役の決めで U6 と型は揃うが、結束と出荷は在庫を変える操作なので、ここの確かめが弱いことは設計との差としてもう少し目立たせるべき。 | 画面の層が毎回、担当者の有効性を確かめていることを根拠として `code-summary.md` に書くか、`identifyStaff` を呼ぶ。 | New |
| R-08 | Minor | src/main/java/bouquet/ordering/Bundling.java > `bundle`（行 98 から 105、`orders.listByShipDate` と `itemsOf` の `orders.find`）、aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/code-generation/tdd-evidence.md > 未達 手順 36 | 結束の事前の読み取り（今日の受付済みの全受注の読み込みと、選んだ受注ごとの `orders.find`、最大 50 回）は、`BundlingLane` と `StaffReadGate` のどちらの門にも入らない。結束を何人かが同時に押すと、門に入る前に接続を使う（列の待ち 5 秒の間も続く）。接続が 19、20 本に貼り付く原因の候補で、予算の見積もりに入っていない。 | 事前の読み取りを列の中に入れるか、1 回の問い合わせにまとめ、接続の最悪の本数を再計算して `infrastructure-design` の予算の表に反映する。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/code-generation/code-summary.md > 設計からの差 6、7、事業責任者への確認 | `MAX_TARGETS` を 100 から 50 にしたのは、5 回の測定（負荷の平均 12 から 24）で 95% が 1.5 秒に収まった最大の件数で、NFR1.40 が求めた手順に沿う。出荷の `MAX_SHIP_TARGETS = 100`（測定で 422 になって見つけた）も、赤と緑が記録されている。ただし結束 50 件の上限は 1 日 100 件の規模だと 2 回に分ける運用になり、機能設計の「1 日分を 1 回で」と違う。事業責任者への確認が未了のまま。 | 事業責任者の確認を取り、確認前は `MAX_TARGETS` が 50 であることを画面と `docs/operations.md` に載せる。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| source-manifest.json の writes 78 件の存在確認（自分で実行） | 全件が存在（欠落 0） | 一覧は実物と一致。ただし `reviewed-source` との照合は自分では行っていない。 |
| logs/u7-verify8.log（読んだ。再実行はしていない） | BUILD SUCCESSFUL in 8m 31s | 証拠の `:test` 259、`:integrationTest` 680、`:e2eTest` 197、失敗 0 と整合。再実行していないため、成功はログの記述に依る。 |
| logs/u7-docker5.log（読んだ。再実行はしていない） | 成功 404、失敗 0 | 要約の数と一致。 |
| 計画の `[x]` の数（自分で数えた） | `[x]` 34、`[ ]` 4（17、32、36、38） | `code-summary.md` の 34 / 38 と一致。`[ ]` の扱いは正直に記録されている。 |
| traceability.json の GAP | 8 件（NFR1.38、NFR1.46、NFR7.35、NFR7.36、NFR7.40、AC3.4.3、BR41.2、NFR3.43） | 要約と一致。GAP のうち 3 件（AC3.4.3、BR41.2、NFR3.43）は測定ではなくテストの欠落で、上の Major。 |

### Summary

実装の取引の構成（単品をコードの順、受注を注文番号の順に押さえ、全部かゼロ、再読込と再割り当て）は筋が通っていて、ArchUnit の例外、`calculationTargetsExist`、出荷の上限 100、結束の上限 50 の差も根拠と赤が記録されている。個人情報は出来事に出ていない。一方、共通の門と結束の列の目標（NFR1.38、NFR7.35、NFR7.36、NFR7.40、NFR1.46）が 3 回で満たされておらず退き道も未実施であること、得意先に在庫や結束の情報が出ないことなど 3 件の確かめにテストがないことの 2 点で Major が 3 件となり、NOT-READY と判定する。記録の正直さ自体は良好で、緩められた目標はない。
