## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-requirements/security-requirements.md > NFR5.43、NFR5.46 | 機能設計のレビューの指摘のうち R-04（許可の表に「選べる届け日を読む」を受注スタッフへ足さない）と R-05（注文した人の氏名・電話番号は、前後の空白を除いて検査し、除いた値を写す。空白だけは REQUIRED）が、NFR のどこにも取り込まれていない。NFR5.43 は「許可の表の行が足してある」とだけ書き、足す行を 2 つ（番号の発行、登録）に限ることを確かめる条件がない。NFR5.46 は上限ちょうどと 1 つ超えた入力だけで、空白だけの値と前後の空白を確かめない。受注の表は空白だけの氏名・電話番号を断る（`customer_order_orderer_name_filled`）ので、検査が抜けると画面の誤りではなく保存の故障になる | NFR5.43 に「受注スタッフに足す行は、確定用の番号の発行と登録だけ。選べる届け日を読む入口は、受注スタッフには開かない」を、NFR5.46 に「注文した人の氏名・電話番号は、空白だけを REQUIRED で断り、前後の空白を除いた値を写す」を足し、確かめ方に空白だけの入力を加える | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-requirements/security-requirements.md > NFR5.45、reliability-requirements.md > NFR8.66 | 確定用の番号の取り違えの組み合わせのうち、書いてあるのは「得意先が電話の受注の番号を WEB の確定で使う」と「WEB の受注の番号を電話注文で使う」だけである。受注ができる前の番号（発行の記録だけがある間）で、別の操作者が使う場合が抜けている。たとえば、得意先に発行した番号を S-12 の登録で使う、スタッフに発行した番号を得意先が WEB の確定で使う、別のスタッフが発行した番号を使う、の 3 つである。機能設計のレビューでは、記録がある間は発行先の確かめ（`issuedTo`）が断ると確かめてあるが、NFR の条件としては残っていない | NFR5.45 に、発行先が違う番号（得意先とスタッフ、スタッフ同士）を、発行していない番号と同じに断ることを足し、確かめ方に 3 つの組み合わせを加える | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-requirements/reliability-requirements.md > 共有する登録の処理への分岐 | U8 は、U4 の WEB の確定と共有する登録の処理（同じ番号の受注を探す処理、本人の確かめ）に分岐を足す。これは WEB の確定の動きを変えうる変更だが、「U4 の既存のテスト（NFR8.25 から NFR8.38、NFR5.21 から NFR5.29 の確かめ）が、そのまま通る」という条件がない。NFR11.22 は行カバレッジなどの全体の条件だけである。得意先の本人の確かめが緩むと、AC5.2.4 に関わる漏れになる | NFR8 か NFR11 に「U8 を足した後も、U4 の WEB の確定のテスト（二重の確定、本人の確かめ、断りの理由）が変えずに通る」を 1 行足し、`-Punit=u4` を動かすことを確かめ方にする | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-requirements/scalability-requirements.md > NFR1.43 と performance-requirements.md > NFR1.40 の測り方 | NFR1.43 は「花束 100 件での速さの測定（NFR1.40）」とするが、NFR1.40 と下の注記が決めている測る状態は受注 9,000 件だけで、販売中の花束の件数が書かれていない。NFR1.42 の「受注 9,000 件」と NFR1.43 の「花束 100 件」を同時に満たす状態で測るのかが分からず、測り方が人によって変わる | NFR1.40 の注記に「販売中の花束 100 件、受注 9,000 件の状態で測る」と 1 つの状態にまとめて書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-requirements/observability-requirements.md > NFR10.29 と「ログを残す期間」の注記 | Q2 は、登録したスタッフを受注の表に残さず、ログだけで分かるとした。そのため、ログが残っていることが、誰が登録したかを後で調べる唯一の手段になる。しかし、残す期間も、集める仕組みも本番の環境を決めるときに回している。その間は、開発者のパソコンと CI だけで動かす（チームの決め）ので、今は支障はないが、本番に出す前に決める必要があることが、条件として残っていない | 注記に「ログの保存期間と取り出し方は、本番の環境を決める前に決める。決めるまで、電話注文を本番に出さない」のように、決める時期と持ち主を 1 行で書く。または、決める時期を open question として memory に残す | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-requirements/reliability-requirements.md > NFR8.68、NFR8.69 と NFR8.70 | NFR8.68 の「S-11 の注意書き」と NFR8.69 の「範囲が空の花束の見分け方」は、表示の作りを NFR 設計に回してあるので、今の確かめ方は「戻って送り直す」「範囲が空の花束」という場面の名前だけで、合格の判断（注意書きが出る、書き換えた内容が保存されていないと分かる、選べない、または理由が出る）が書かれていない。また、NFR8.70 の「表の定義のテスト（既存）」は、V8 を足していないことを確かめる条件にならない（既存のテストは、V1 から V7 の形が正しいことを確かめるだけ） | NFR8.68 と NFR8.69 の確かめ方に、合格の判断（画面に出る文言の有無、受注が増えないこと）を 1 行ずつ足す。NFR8.70 の確かめ方は「移行の一覧が V7 までで変わらない」にする | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 検証ツール | この段の定義に挙がっていないため、実行していない | 代わりに、番号の連続、要件の NFR1〜NFR11 との対応、機能設計の指摘の取り込み、既存の実装との突き合わせを手で行った |
| 番号の連続（U1〜U7 の条件の番号との突き合わせ） | 合格 | 直前の最大は、NFR1.39、NFR2.25、NFR3.7、NFR5.42、NFR6.22、NFR7.6、NFR8.64、NFR9.8、NFR10.28、NFR11.21。U8 は、NFR1.40〜1.43、NFR2.26〜2.28、NFR3.8、NFR5.43〜5.48、NFR6.23、NFR7.7、NFR8.65〜8.70、NFR9.9、NFR10.29〜10.31、NFR11.22〜11.24 で、重複も飛びもない。NFR4 は N/A で、理由が書いてある（U2 の認証を使う） |
| 要件の NFR との対応（traceability.json と本文） | 合格 | NFR1〜NFR11 のすべてが traceability.json にあり、各 ID が本文の表に存在する。NFR4 のほかに空の行はない |
| 機能設計のレビューの指摘の取り込み | R-01 は NFR5.45、R-02 は NFR8.68、R-03 は NFR8.69、R-06 は NFR10.29 に取り込まれている。R-04 と R-05 は取り込まれていない（N-1）。R-07 は NFR に関係がない | N-1 を参照 |
| V8 を足さない前提との矛盾 | なし | tech-stack-decisions、NFR1.42、NFR8.70、Q2 が同じ。確かめた実装：`V6` に `customer_order_submission_key_key`（重なりなし）があり、`order_submission` に操作者の種類（CUSTOMER、STAFF）があるので、スタッフの発行に表の変更は要らない。`submissionKey` の発行は今は得意先だけ（`issueSubmissionKey`）なので、Code Generation で分岐を足す必要がある（機能設計の表に書いてあり、矛盾ではない） |
| U4 の条件との食い違い | 食い違いなし | NFR1.40 は U4 の NFR1.18 と、NFR1.41 は NFR1.20（20 人、2 秒、負荷テストは Build and Test で合わせて 1 回）と、NFR10.29 と NFR10.30 は NFR10.13 と NFR10.15 と、NFR10.31 は NFR10.16 と同じ形である。測る量（受注 9,000 件）も合っている。ただし、N-3 と N-4 を参照 |

### Summary

NFR1 から NFR11 のすべてに対応があり、番号は U7 の続きで重複も飛びもなく、速さ・安全・正しさの条件の多くが数値または自動テストで確かめられる形になっている。V8 を足さない前提と U4 の条件とも矛盾しない。Critical と Major はなく、Minor が 6 件ある（機能設計の指摘 R-04 と R-05 の取り込み漏れ、番号の取り違えの組み合わせ、U4 のテストを守る条件、測る状態の統一、ログの保存期間の時期、NFR8.68 から NFR8.70 の合格の判断）。NFR 設計に入る前に直すことを勧めるが、設計を始められる状態なので、READY とする。
