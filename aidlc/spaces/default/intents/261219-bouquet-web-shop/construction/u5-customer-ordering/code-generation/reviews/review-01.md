## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24T07:41:06Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | src/main/java/bouquet/ordering/OrderConfirmation.java > decide（catch DuplicateKeyException）と inTransaction（2 回目の RECIPE_CHANGED から try-again） | 二重送信を最後に守る一意制約違反の経路と、構成が 2 回続けて変わったときの try-again の経路に、直接のテストがない（code-summary.md の差 6 が自分で認めている）。確定の「ちょうど 1 回」はこの 2 経路に頼っており、最も壊れやすい所が確かめられていない。 | 同じ送信ごとの番号を 2 つの流れから同時に確定するテストと、取引の間に構成を 2 回書き換えるテストを足し、1 件だけ受注が残ることと try-again が返ることを確かめる。足せないなら、残す理由を code-summary.md に書く。 | New |
| R-02 | Major | src/main/java/bouquet/accounts/CustomerAccounts.java > register、logIn、changePassword（passwords.runForCustomer）と src/integrationTest/java/bouquet/accounts/CustomerAccountsTest.java | パスワードの確かめを取引と接続の外で行う（NFR5.1、NFR3.21）ことは、コードの上では守られている（確かめは取引の前で、取引は後から短く開く）。しかし、確かめの間に取引も接続も持たないことを確かめるテストが、得意先側にもない。取引で包めば確かめが接続を握り、接続 20 本の見積もりが静かに崩れる。 | 確かめの最中に取引が開いていないこと（例えば TransactionSynchronizationManager の状態や、使用中の接続の数）を確かめるテストを足すか、ArchUnit で Passwords の呼び出しが取引の関数の中に入らないことを確かめる。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/nfr-design/performance-design.md > 同時の数の表（担当者のログインの確かめ）と、security-design.md の「確かめ（接続も門もなし）」 | 設計の中で、確かめが接続を持つ（「枠 2 で最大 2 本」で 17 本と数える）と書く所と、持たないと書く所が食い違う。実装は持たない側。接続の見積もりの根拠が一貫しない。 | 実装に合わせて、接続の数え方を 1 つに直す。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/code-generation/source-manifest.json > writes | EntryFilter.java、RequestLog.java、Routes.java、SystemFailure.java（staffweb）が、書いた物として並ぶが、web へ移して削除済みで、存在しない。 | 削除（移動）として別に書くか、一覧から外す。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/code-generation/tdd-evidence.md > 赤を観察できなかったもの | 確定、画面、ログイン、PrivacyLogTest など手順の多くで、失敗するテストを先に見ていない。チームの TDD の約束に届かないが、記録は正直。WebKit の e2e の 1 回の切れも、原因を調べず再実行で通している。 | 次の Unit で、確定に近い所から失敗するテストを先に書く。WebKit の切れは、再発するか見て、原因を記録する。 | New |
| R-06 | Minor | src/main/java/bouquet/ordering/OrderConfirmation.java > log の欄名 waited | order.rejected の待ちの欄が waited で、monitoring-design.md の waitedMillis と食い違う（差 8 で認めている）。 | どちらかに揃え、数え方の手順書も合わせる。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| ./gradlew test --tests bouquet.ArchitectureTest | PASS（出力なし） | 依存の向き（web は shared にだけ頼る、web を使えるのは staffweb と customerweb だけ、ordering と customerweb は在庫予定や操作の記録を足さない、確定は OrderGate と runChangingStock を通る、パッケージの輪なし）を、自分の実行で確かめた。 |
| ./gradlew verify | 実行していない | 約 21 分かかり、共用 PC の負荷が高いため。記録（logs/u5-final-verify4.txt、949 件成功、行 93.9%、計算 4 部分は 95% 以上）は、自分では再確認していない。 |

### Summary

設計との整合は良い。確定のロック順（得意先、単品をコード順、商品、注文番号、使用予定、受注、印、下書き）、OrderGate 6 席、/shop の別の鎖（@Order(1)）、web の切り出しの向き、V5 と連番、24 時間の下書きの掃除、検索語の LIKE 逃がしと記録への非出力は、コードと一致した。速さの未達（NFR1.22、1.24 から 1.27、1.30、4.10）は、code-summary.md、tdd-evidence.md、traceability.json の GAP に正直に書かれ、手順 36、56 から 58、60 も `[ ]` のまま。500 ミリ秒への緩めも、移した厳しい確かめ（perfTest）と共に記録されている。残る懸念は、確定の一意制約と再試行の経路、確かめが取引の外にあることのテストがないことで、2 件の Major は 2 件以下のため READY とする。
