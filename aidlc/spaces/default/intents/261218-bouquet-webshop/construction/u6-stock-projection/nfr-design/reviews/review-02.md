## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-design/reliability-design.md > C6 の同じ時点、および scalability-design.md > 20 人が同時に使うとき | 「接続の上限に余裕がある」ことを、外側の取引の中から 20 並列で呼ぶテストで確かめるとしているが、現行の接続の上限は 10 本で、待つ上限は 3 秒（`apps/bouquet/src/main/resources/application.yml` の `maximum-pool-size: 10`、`connection-timeout: 3000`）。外側の取引が接続を持ったまま C6 が 2 本目を求める作りでは、10 人が同時に外側の接続を握った時点で、全員が 2 本目を待って止まり、3 秒後に故障になる。設計は、この上限との関係も、外側の取引がそもそも接続を握るのかも、書いていない。このままでは、計画したテストが通らないか、通すために上限を黙って変えることになる。NFR1.33（20 人で 95% が 2 秒以内）の根拠にもならない | 次のどちらかを設計に書く。(1) S-07 の入口は、C6 を呼ぶ間、外側の取引も接続も持たない（操作者の確認の接続は、読んだら返す）と決め、通常は新しい取引が 1 本だけになることを、接続の数を数えるテストで確かめる。(2) 外側が接続を持つなら、接続の上限を 20 人 × 2 本以上に引き上げる設定の変更と、その根拠を書く（U1 の待つ時間の合計 10 秒との整合も確かめる）。あわせて、「外側の取引の中から 20 並列」のテストが、この上限で通ることを説明する | Resolved (reviewer) |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-design/security-design.md > 足す入口と許可（C3、C5、C6 の読み取り） | 「C3、C5、C6 の読み取りは画面からは呼べない」と書いているが、C3 の「単品の一覧を読む」は契約で `by: screen`（`sessionId` を受け、LOGIN、ROLE を断る）。S-07 の入口はこの一覧を操作者の許可つきで呼ぶはずで、C3 側が受注スタッフに ROLE を返すと、仕入スタッフと受注スタッフに同じ内容を見せる決まり（BR29.1）が崩れる。機能設計は「Code Generation で確かめる」と先送りしており、NFR 設計では許可の表のテストに入っていない | 単品の一覧は、仕入スタッフと受注スタッフの両方に返す入口として使うことを書き、許可の表のテストに「受注スタッフで単品の一覧が返る」行を足す。内部の呼び出し（条件、使える最後の日、C5、C6）と、画面から呼べる一覧を、分けて書く | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-design/performance-design.md > 画面の作り方（NFR2.24）、単品の選択（Q1） | 単品の選択欄の説明に「選ぶだけで切り替わる」と書く設計だが、JavaScript が動かないときは、選んでも切り替わらず「表示する」を押す必要がある（Q1 の A）。説明が、JavaScript なしの利用者には誤りになる | 説明の文を、「選んで「表示する」を押す。JavaScript が動くときは、選ぶだけで切り替わる」の形にする。JavaScript を止めた自動テストで、この文と動きが合うことを確かめる | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-design/reliability-design.md > 表示の順番（NFR8.56） | 10 秒以内に決まった文章を出す根拠を、U1 の待つ時間の上限「そのまま」としているが、1 回の表示は 7〜9 回の読み取りを順に行う。1 回ごとの待つ上限（接続 3 秒、命令 5 秒）の合計は 10 秒を超えうる。データベースを止めるテストでは最初の読み取りで失敗するため、遅いだけのときの上限が確かめられない | 1 回の表示全体の待つ時間の上限（例：入口で期限を持つ）を決めるか、遅いときは 10 秒を超えうることを受け入れると書く。データベースが遅い場合のテストを足すかどうかも書く | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-design/performance-design.md > 出庫予定の読み取り（NFR1.36） | 受注 36,500 件で NFR1.32（2 秒）に収まるかは、U4 の出荷日の索引だけで決まると書くが、C5 は注文したときの構成（1 件に 1〜5 種）を単品で絞って合計する。索引が受注の出荷日だけで、構成の行に単品の索引がないと、範囲内の全受注の構成を読むことになる。索引が足りるかの判断が Infrastructure Design へ先送りされており、足りないときの代案が書かれていない | Infrastructure Design で確かめる対象を、受注の出荷日の索引と、構成の行の単品の索引の両方と明記する。足りないときは新しい番号の手順で足すこと、足した後に 36,500 件で測り直すことを、追跡できる形で書く | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-design/performance-design.md > 出庫予定の読み取り（NFR1.36） | 索引を足した場合に 36,500 件で測り直すことが、この節には書かれていない（scalability-design.md の「1 年前で 2 秒を測る」に頼っている）。 | 索引を足したときは 36,500 件で測り直す、と 1 文足す。 | New |

> R-01 Reviewer note: S-07 の入口は `Entrance.runInSteps` で、操作者の確認だけを 1 つの保存の段で行い、C3、C6、C5 は取引の外で読む。実装（`Entrance.runInSteps` の `save`）がこの形を許すことを確かめた。接続の上限 10 本、待つ時間 3 秒（`application.yml`）との関係も書かれている。外側の取引の中から C6 を呼ぶ別の形は 5 並列に下げて確かめる。

> R-02 Reviewer note: security-design.md に C3 の単品の一覧（`by: screen`）の許可を足し、受注スタッフで選択欄が出ることを許可の表のテストで確かめるとした。

> R-03 Reviewer note: 選択欄の説明を、JavaScript なしでも正しい文に直した。

> R-04 Reviewer note: 10 秒は読み取りごとの上限で、1 回の表示の合計の上限は設けないと明記し、受け入れるとした。

> R-05 Reviewer note: 索引の確認対象に、受注の出荷日の索引と構成の行の単品の索引の両方を入れた。足りないときは新しい番号の手順で足すと書いた。測り直しの明記は弱いが、阻害ではない。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine review-brief context` | 未解決の指摘 R-01 から R-05 を取得 | すべて再確認した |
| `Entrance.java` の確認 | `runInSteps` が段ごとに保存でき、読み取りを取引の外に置ける | R-01 の修正方針は実装と合っている |

### Summary

接続の上限に関する Major は、1 回の操作が握る接続を 1 本にする作りで解消した。実装の `Entrance.runInSteps` もこの作りを許す。残りは Minor 1 件だけで、READY。
