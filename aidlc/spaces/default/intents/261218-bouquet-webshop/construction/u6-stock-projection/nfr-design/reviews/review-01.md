## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-design/reliability-design.md > C6 の同じ時点、および scalability-design.md > 20 人が同時に使うとき | 「接続の上限に余裕がある」ことを、外側の取引の中から 20 並列で呼ぶテストで確かめるとしているが、現行の接続の上限は 10 本で、待つ上限は 3 秒（`apps/bouquet/src/main/resources/application.yml` の `maximum-pool-size: 10`、`connection-timeout: 3000`）。外側の取引が接続を持ったまま C6 が 2 本目を求める作りでは、10 人が同時に外側の接続を握った時点で、全員が 2 本目を待って止まり、3 秒後に故障になる。設計は、この上限との関係も、外側の取引がそもそも接続を握るのかも、書いていない。このままでは、計画したテストが通らないか、通すために上限を黙って変えることになる。NFR1.33（20 人で 95% が 2 秒以内）の根拠にもならない | 次のどちらかを設計に書く。(1) S-07 の入口は、C6 を呼ぶ間、外側の取引も接続も持たない（操作者の確認の接続は、読んだら返す）と決め、通常は新しい取引が 1 本だけになることを、接続の数を数えるテストで確かめる。(2) 外側が接続を持つなら、接続の上限を 20 人 × 2 本以上に引き上げる設定の変更と、その根拠を書く（U1 の待つ時間の合計 10 秒との整合も確かめる）。あわせて、「外側の取引の中から 20 並列」のテストが、この上限で通ることを説明する | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-design/security-design.md > 足す入口と許可（C3、C5、C6 の読み取り） | 「C3、C5、C6 の読み取りは画面からは呼べない」と書いているが、C3 の「単品の一覧を読む」は契約で `by: screen`（`sessionId` を受け、LOGIN、ROLE を断る）。S-07 の入口はこの一覧を操作者の許可つきで呼ぶはずで、C3 側が受注スタッフに ROLE を返すと、仕入スタッフと受注スタッフに同じ内容を見せる決まり（BR29.1）が崩れる。機能設計は「Code Generation で確かめる」と先送りしており、NFR 設計では許可の表のテストに入っていない | 単品の一覧は、仕入スタッフと受注スタッフの両方に返す入口として使うことを書き、許可の表のテストに「受注スタッフで単品の一覧が返る」行を足す。内部の呼び出し（条件、使える最後の日、C5、C6）と、画面から呼べる一覧を、分けて書く | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-design/performance-design.md > 画面の作り方（NFR2.24）、単品の選択（Q1） | 単品の選択欄の説明に「選ぶだけで切り替わる」と書く設計だが、JavaScript が動かないときは、選んでも切り替わらず「表示する」を押す必要がある（Q1 の A）。説明が、JavaScript なしの利用者には誤りになる | 説明の文を、「選んで「表示する」を押す。JavaScript が動くときは、選ぶだけで切り替わる」の形にする。JavaScript を止めた自動テストで、この文と動きが合うことを確かめる | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-design/reliability-design.md > 表示の順番（NFR8.56） | 10 秒以内に決まった文章を出す根拠を、U1 の待つ時間の上限「そのまま」としているが、1 回の表示は 7〜9 回の読み取りを順に行う。1 回ごとの待つ上限（接続 3 秒、命令 5 秒）の合計は 10 秒を超えうる。データベースを止めるテストでは最初の読み取りで失敗するため、遅いだけのときの上限が確かめられない | 1 回の表示全体の待つ時間の上限（例：入口で期限を持つ）を決めるか、遅いときは 10 秒を超えうることを受け入れると書く。データベースが遅い場合のテストを足すかどうかも書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-design/performance-design.md > 出庫予定の読み取り（NFR1.36） | 受注 36,500 件で NFR1.32（2 秒）に収まるかは、U4 の出荷日の索引だけで決まると書くが、C5 は注文したときの構成（1 件に 1〜5 種）を単品で絞って合計する。索引が受注の出荷日だけで、構成の行に単品の索引がないと、範囲内の全受注の構成を読むことになる。索引が足りるかの判断が Infrastructure Design へ先送りされており、足りないときの代案が書かれていない | Infrastructure Design で確かめる対象を、受注の出荷日の索引と、構成の行の単品の索引の両方と明記する。足りないときは新しい番号の手順で足すこと、足した後に 36,500 件で測り直すことを、追跡できる形で書く | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability.json の参照先の確認（目視） | 33 件すべてが、実在する節を指している。依頼された NFR1.31〜1.36、2.22〜2.25、3.7、5.35〜5.38、6.17〜6.19、8.50〜8.53、8.55〜8.57、9.7、10.23〜10.25、11.16〜11.18 に漏れはない（8.47 も追加で対応） | 対応表としては問題なし。ただし NFR1.33 と NFR8.53 の設計の中身は、上の Major の点が残る |
| 接続の上限の確認（`application.yml`） | `maximum-pool-size: 10`、`connection-timeout: 3000` | Major の根拠 |
| 計算の独立性（ADR-001） | 計算の入力は今日、数えた日、在庫の行、入荷予定、出庫予定だけ。時計は `JapanClock` で入口が 1 回求める。import の検査も NFR11.17 に入っている | 矛盾なし |

### Summary

NFR との対応表と、計算を読み取りと時計から切り離す設計は、ADR-001 と整合しており、問い合わせの回数も受注の数で増えません。ただし、C6 を新しい取引で読む設計は、現行の接続の上限 10 本のもとでは、20 並列の確かめも 20 人の同時利用の根拠も成り立たないため、外側が接続を握らない形にするか、上限を引き上げる根拠を設計に書き足すまで、NOT-READY とします。
