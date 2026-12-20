## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-20T00:01:34Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-requirements/reliability-requirements.md > NFR8.19、NFR8.20（花束の修正と確定が重なるとき） | 花束の修正は、構成の行を消して入れ直して置き換えます。一方、確定は、花束の行と構成の行を別々の問い合わせで読みます（今のコード `CatalogReader` も複数の問い合わせです）。修正の保存と確定が重なると、確定が古い価格に新しい構成を組み合わせた内容や、構成のない内容を受注に写すおそれがあります。NFR8.19 は販売停止との重なりだけ、NFR8.20 は「できあがった受注が後で変わらない」ことだけを決めており、受注に写す内容がある 1 時点の花束と一致する条件がありません。読み取りの分離の水準も、どの文書にも書かれていません | 「確定が写す花束の名前、価格、構成、販売状態は、ある 1 時点の内容と一致する」を条件に足します。修正と確定を同時に送る自動テストで、写った内容が修正の前か後のどちらかと一致することを確かめます。販売状態の確かめ（NFR8.19）も、同じ読み取りで行うことを書きます。読み取りを 1 つの取引にまとめるか、分離の水準を決めるかは、実現の選び方として tech-stack-decisions.md に書きます | Resolved (reviewer) |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-requirements/performance-requirements.md > NFR2.9 | 「表全体の誤りでは、使う単品の最初の行の欄に移る」とありますが、`rules.md` の BR14.3 は、同じ単品の誤りを 2 行目以降の欄の誤りとして示し、「n か所」にも欄ごとに数えます。同じ単品が 3 行目にだけ重なるとき、最初の誤りの欄が 1 行目か 3 行目かで、条件と決まりが食い違います | 表全体の誤りに数えるものを「単品が 1 行もない」「50 行より多い」に限り、同じ単品の誤りは 2 行目以降の欄に移る、と書き分けます。確かめるテストにも、同じ単品の場合を足します | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-requirements/reliability-requirements.md > NFR8.19 | 「確定用の番号も使わない」は、確かめられません。U1 の決まり 4.3、4.4 では確定用の番号は使い切りではなく、「使う」ことが起きないためです。確かめ方も、断ることだけを見ています | 何を守るかを具体的にします。たとえば、断った後に販売中へ戻した同じ番号で確定できること、または受注の表と確定用の番号の記録が増えず変わらないこと。確かめ方にも足します | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-requirements/reliability-requirements.md > NFR8.18 | 「修正は、切り替えの後に扱われたら ALREADY_UPDATED になる」は、BR15.1 が同じ状態への切り替えで更新の回数を増やさないため、常には成り立ちません。切り替えが修正に負けて断られない条件は、切り替えを更新の回数の検査なしの 1 回の更新文で行う実現を前提にしますが、Spring Data JDBC の集約の保存では更新の回数の検査が付き、条件を破ります。同時に送って 20 回くり返すだけでは、両方の順を通す保証がありません | 「状態が実際に変わった切り替えの後に扱われた修正」と書き直します。切り替えは、更新の回数を見ない、状態と更新の回数だけを変える 1 回の更新で行うことを tech-stack-decisions.md に書きます。順番を固定した 2 通りのテストを足します | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-requirements/reliability-requirements.md > NFR8.22、scalability-requirements.md > NFR1.15 | NFR8.22 は「1 つの花束の中の同じ単品」でも止めますが、NFR1.15 と tech-stack-decisions.md には、その一意の制約を足す条件がありません（今の `V2__catalog.sql` にもありません）。また、名前の比べ方は BR13.2 で前後の空白（全角を含む）を除きますが、手順で重なりを探すときに同じ比べ方をするか書かれておらず、除いていない古いデータの重なりを制約が見逃すおそれがあります。手順書に書く直し方も、条件や確かめにありません | NFR1.15 に、（花束、単品）の一意の制約を加えます。手順の重なりの探し方は、空白を除いた名前で比べることを書きます。手順書への記載は、インフラ設計の項目として担当を書くか、確かめを付けた条件にします | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-requirements/scalability-requirements.md > NFR1.15 | 「名前で探すときは、その制約の索引を使う」は、確かめ方が「制約を調べる」だけで、索引が使われることを確かめられません | 制約があることの確認に絞るか、探す問い合わせの実行計画を確かめる方法を書きます | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-requirements/performance-requirements.md > NFR1.12、測る場所の注記 | U3 で変える S-02b の表示が NFR1.12 の画面の一覧にありません（NFR2.8 と NFR3.4 には入っています）。また、オーナーが決めた Q3 は「花束 1 つに単品 50 行」ですが、この文書は「花束のどれにも 50 行」（5,000 行）で測るとし、決めた内容より厳しくしています。一覧の画面でその量が 1 秒に収まるかは示されていません | S-02b を一覧に足します。測る状態は、Q3 のとおりにするか、厳しい側で測る理由と、未達のときの扱いを書きます | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-requirements/security-requirements.md > NFR5.19 | 確定を断る画面で、得意先がすでに見ていた花束の名前と価格を出してよいとしますが、確定用の番号は花束に結び付かず（U1 の決まり 4.3）、作り変えた送信で、見ていない販売停止の花束の番号を送れます。そのとき ない番号と違う応答になり、販売停止の花束の有無や名前と価格が分かります。NFR5.15 は、その場合を含めていません | 断る画面に出す名前と価格は、確定用の番号を発行した花束に限る、または送られた番号が販売停止の花束でも、ない花束と同じ応答にする、のどちらかを条件にします。作り変えた送信のテストを足します | Resolved (reviewer) |

> R-01 Reviewer note: NFR8.24 を足し、tech-stack-decisions.md に 1 回の問い合わせで読むことを書いた。今のコード `CatalogReader.findBouquet` は、花束、構成、単品の名前、販売状態を 1 回の問い合わせで読んでおり、説明は正しい（別の問い合わせはリードタイムの最大値だけ）。確かめも、終わる直前で止めるテストと同時 20 回のテストで、実現できる

> R-02 Reviewer note: 表全体の誤りを 2 つに限り、同じ単品の移る先を書き、3 つの場合を確かめる。BR14.3 と食い違わない

> R-03 Reviewer note: 2 つの表が変わらないことと、同じ番号で確定し直せることに具体化した。確かめ方も合っている

> R-04 Reviewer note: 状態が実際に変わった場合に書き直し、順番を決めたテスト 3 本にした。切り替えの作り（状態が違うときだけ更新する 1 回の命令）も書いた

> R-05 Reviewer note: NFR1.15 に花束の中の単品の制約を足し、NFR8.22 に空白の扱いと手順書の探し方・直し方を使うテストを足した。書く時期と場所も書いた

> R-06 Reviewer note: 索引の話を外し、制約の確かめに絞った

> R-07 Reviewer note: S-02b を足し、測る状態を Q3 に合わせた

> R-08 Reviewer note: 断る画面は送られてきた文字だけを出し、保存したデータから読まない。すり替えた送信のテストも足した。番号の有無が分かることは、契約 C4 が理由を分けているため、残る危険として受け入れた。受け入れの理由は妥当

### Validation Tool Results

| Tool | Result | Interpretation |
| --- | --- | --- |
| aidlc engine sensor-traceability --stage nfr-requirements | pass: true（gaps、orphans、invalid はすべて 0） | NFR8.24 を足した後も、対応は取れている。条件の番号は U1・U2 と重ならない |

### Summary

前の指摘 8 件はすべて直っており、直したことによる新しい食い違いは見つかりませんでした。Critical と Major は残っていないため、READY です。
