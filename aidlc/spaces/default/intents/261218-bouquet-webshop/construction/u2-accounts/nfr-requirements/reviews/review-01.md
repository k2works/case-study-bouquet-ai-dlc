## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T12:28:02Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-requirements/security-requirements.md > NFR4.8、scalability-requirements.md > NFR1.11 | NFR4.8 は同じアドレスの同時 10 件を 1 つずつ順番に扱うことを求め、NFR1.11 は、その間もほかのアドレスと、ログイン済みの人の操作を待たせないことを求めます。U1 の `apps/bouquet/src/main/resources/application.yml` は接続の上限が 10 本、接続の待ち時間が 3 秒です。順番待ちを、データベースの鎖や行の鎖で行うと、待っている 10 件が接続を全部持ち、ほかの操作は 3 秒で故障になります。2 つの条件は、この設定のままでは同時に満たせません。 | 順番待ちの方法を条件に書きます。たとえば、接続を持たずに待つ。または、待つ数の上限と、接続の本数を決める。NFR1.11 の確かめ方には、同じアドレスで 10 件を待たせた状態で、ほかのアドレスのログインと、ログイン済みの操作が成功することを入れます。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-requirements/reliability-requirements.md > NFR8.7（および performance-requirements.md > NFR1.8）。相手は functional-design/functional-spec.md > WF13 の 1 | NFR8.7 は「失敗の記録のほかは、断っても何も残さない」とし、契約 C0 も「refused のときは何も保存しない。例外は BR9.6 だけ」とします。ところが WF13 の 1 は「3〜5（STAFF_ONLY、CUSTOMER_ONLY、ROLE_MISSING）で断るときも、最後の操作の日時の更新を残す」と書いています。NFR8.7 の自動テストは、断った後の表の中身が変わっていないことを確かめるので、WF13 のとおりに作るとこのテストが落ちます。NFR1.8 の書き込みの回数にも影響します。 | 機能の設計と契約のどちらかに合わせて、1 つに決めます。更新を残すなら、NFR8.7 と契約に第 2 の例外として足します。残さないなら、WF13 を直します。どちらの場合も、断る理由ごとに、書き込みがあるか、ないかを、条件の確かめ方に入れます。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-requirements/performance-requirements.md > NFR2.6、reliability-requirements.md > NFR9.3、tech-stack-decisions.md > 時計を進める自動テスト | 期限の知らせと移動は、画面が、サーバーの時計で決まる期限を読み直して行います（BR10.5）。確かめ方は「ブラウザーの時計を進める」「機器の時計を 1 日ずらす」ですが、Playwright の時計が動かすのは画面の側だけです。U1 の `TestClock` は、`src/test` の中にあり、プロセスの中のテストでしか差し替えられません。画面からのテストでは、サーバーの時計が進まないので、期限を読み直しても「まだ使える」が返り、NFR2.6 と NFR9.3 は成り立ちません。 | 画面からのテストで、サーバーの時計を進める方法を決めて書きます。その方法が、本番の設定では使えないことも、条件に入れます。たとえば、テスト用の設定だけで有効になる入口にする。または、残り時間を短くした設定で待つ。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-requirements/security-requirements.md > NFR6.9、scalability-requirements.md > 条件の下の箇条書き | NFR6.9 は、24 時間たった記録が「次のログインか会員登録で消える」とします。一方、スケーラビリティの条件は、1 件のログインで消す数に上限を置くとします。10,000 件がたまった状態では、1 回のログインで全部は消えないので、NFR6.9 は成り立ちません。 | NFR6.9 を「1 回につき上限の件数まで消え、何回か続ければなくなる」と直します。または上限の値と、確かめ方の件数をそろえます。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-requirements/security-requirements.md > NFR4.9 | 登録のないアドレスでも、同じ時間をかけることは BR9.2 の決まりですが、NFR4.9 はパスワードの計算の回数しか確かめません。計算を少ない設定の見せかけの値で行っても、回数は同じになるので、時間の差が残ります。 | 見せかけの値は、U1 の NFR4.1 と同じ強さ（19 MiB、2 回、並列 1）で作ることを条件に足し、確かめます。時間の測定は、合否に使わず、参考として開発者のパソコンで報告します。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-requirements/security-requirements.md > NFR4.10 | 鍵を混ぜる前の文字列が書かれていません。エンティティでは「前後の空白を除いて小文字にそろえたもの」ですが、NFR では、大文字と小文字の違い、前後の空白があるアドレスが、同じ記録に当たることを確かめていません。当たらないと、アドレスの大文字を変えるだけで、5 回の制限を逃れられます。 | 「前後の空白を除いて小文字にそろえてから変換する」と条件に書き、大文字小文字と空白の違うアドレスが同じ記録になることを、確かめ方に足します。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-requirements/scalability-requirements.md > NFR1.9、NFR1.10 | NFR1.9 の「プログラムを 2 つ動かしても合わせて 5 回で止まる」は、確かめ方が「設計の確認」です。NFR1.10 の索引も「表の定義の確認」で、自動では確かめられません。同時のログインで数え落とさない土台は、組の一意の制約ですが、条件には出てきません。 | 同じデータベースに 2 つのアプリケーションの文脈をつないで、交互に失敗を送るテストにします。組の一意の制約と索引を、表の定義を調べる自動テストで確かめます。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-requirements/security-requirements.md > NFR5.11 | 悪い値の一覧には、戻り先の表の「ない花束の ID」「ほかの人の注文の S-02c」「販売停止の花束」が入っていません。BR10.6 が、これらの扱いを決めているので、本人以外の注文の存在を知らせない条件は、安全の側でも確かめる必要があります。 | 戻り先の表の行ごとに、正しい値と悪い値を 1 本ずつ確かめる、と書きます。ほかの人の注文では「ページが見つかりません」になり、注文の内容が出ないことも入れます。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage nfr-requirements | pass: true、gaps 0、orphans 0 | NFR1〜NFR11 は、すべて追跡できています。条件どうしの食い違いは、この検査では見つかりません。上の指摘は手で調べたものです。 |

### Summary

条件のほとんどは、境目の秒、同時の数え方、鍵、戻り先、移行まで具体的で、開発者のパソコンと CI で確かめられます。ただし、順番待ちと接続の本数、断ったときの書き込み、画面からのテストでのサーバーの時計の 3 点は、条件と、機能の設計または U1 の設定が食い違っているので、NFR Design に進む前に直す必要があります。
