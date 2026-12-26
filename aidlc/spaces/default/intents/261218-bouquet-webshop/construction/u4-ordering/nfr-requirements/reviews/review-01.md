## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23T01:09:25Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-requirements/scalability-requirements.md > NFR1.22 | NFR1.22 は「3 つの索引で足りる」「実行の計画で全件の走査にならないこと」を確かめるとしていますが、成り立ちません。(1) 一覧は全件数（totalCount）を別の問い合わせで数えます（tech-stack-decisions.md）。条件なし、または状態だけの絞り込みでは、数えるために 9,000 件すべての索引項目を読みます。(2) PostgreSQL は 9,000 行ほどの表だと、索引があっても全件走査を選ぶことが多く、計画を調べるテストは不安定になるか、常に失敗します。(3) 出庫予定の集計（BR22.1）は、受注に写した構成の行を単品で絞って合計します。`entities.md` の 3 つの索引はすべて Order の索引で、構成の行の索引（受注の番号、単品）が条件にも `entities.md` にもありません。 | NFR1.22 を、測れる形に書き直す。たとえば、条件なしの 1 ページ目と最後のページ、出荷日の絞り込み、出庫予定の集計を 9,000 件で測り、NFR1.17〜1.19 の秒数に収まること、とする。全件の数え上げは例外として明記する。構成の行に、出庫予定の集計を支える索引が要るかどうかを決め、必要なら `entities.md` と条件に足す。計画を調べるテストを残すなら、行数を増やすか、計画の判定を緩めない方法を条件に書く。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-requirements/performance-requirements.md > 測る場所の注記（「CI では測りません」）と reliability-requirements.md > NFR8.37、scalability-requirements.md > NFR1.24 | 速さは開発者のパソコンで測り、CI では測らないとしています。一方、NFR1.24（古い番号 10,000 件で発行が 1 秒以内）は「測る自動テスト」、NFR8.37（10 秒以内に知らせる）は「データベースを止める自動テスト」です。自動テストは CI で動くため、時間を確かめるテストを CI に置くのか、手元だけで行うのかが決まっていません。 | 時間を確かめる条件ごとに、CI に置くか、開発者のパソコンの測定だけにするかを書く。CI に置くなら余裕を持たせた上限にする。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-requirements/tech-stack-decisions.md > 同じ確定用の番号の受注を 1 件に限る（NFR8.25 の実現） | 「負けた方は、探し直して最初の注文番号を返す」とありますが、PostgreSQL は一意の制約に違反すると、その取引が失敗の状態になり、同じ取引の中でもう一度読めません。確かめ直し（BR18.3 の 5〜7）と書き込みを 1 回の取引にしているため、負けた側の探し直しの場所が決まっていません。NFR8.25（同時 10 件が故障にならない）の成否は、ここで決まります。 | 負けた側の探し直しは、制約の違反を受けた後に、新しい取引で行うか、衝突しても失敗にしない書き込みで行う、と条件に書く。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-requirements/security-requirements.md > 残る危険（3 行目）と NFR5.23 | 「確定用の番号を作り変えて送ると、使われているかどうかを見分けられる」と危険を書いたあと、扱いの欄では「同じに断るので、使われているかは分からない」と書いています。危険の文と対策が逆を向いています。 | 危険の文を実際の残る危険に合わせる。たとえば、断りの速さの違いで見分けられる余地があること、または危険はなくなったこと。書き直したうえで、受け入れるか、なくなったかを決める。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-requirements/security-requirements.md > NFR5.25 と NFR5.21 | NFR5.25 は「数字でないページ」を、`rules.md` の断り方で答える悪い値に入れています。しかし BR19.3 は、数でないページは断らず 1 ページ目を出します。NFR5.21 は出庫予定（C5）も、ログインなしや各役割のスタッフで呼んで断るとしていますが、BR23.3 では C5 は画面から呼べない部品どうしの入口で、呼ぶ人の役割がありません。どちらも、テストが期待する結果が決まりません。 | NFR5.25 は、ページの値を断る対象から外し、1 ページ目になることを確かめる条件にする。NFR5.21 は、C5 を役割の表から外し、画面やアドレスから呼べないことを確かめる条件にする。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-requirements/reliability-requirements.md > NFR8.29、performance-requirements.md > NFR1.18、observability-requirements.md > NFR10.16 | 確定の断りの一覧に、BR18.3 の 5（花束がない。NOT_FOUND）と、1（許可）が入っていません。NFR8.29（受注が変わらず、同じ番号でやり直せる）、NFR1.18（速さ）、NFR10.16（理由の名前、故障の件数に入れない）が、この場合を覆っていません。 | 3 つの条件の断りの一覧に、花束がない場合と許可の断りを足す。足さないなら、除く理由を書く。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-requirements/reliability-requirements.md > NFR8.30、NFR8.32 | 24 時間の境目は、23 時間 59 分と 24 時間 1 分だけで、BR18.1 の「24 時間を過ぎ」にあたるちょうど 24 時間が、決まっていません。範囲が空になる境目も、リードタイム 365 日だけで、BR17.5 の境目（89 日で 1 日だけ選べる、90 日で空）を確かめません。 | NFR8.30 にちょうど 24 時間、NFR8.32 にリードタイム 89 日と 90 日を足す。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-requirements/security-requirements.md > NFR6.11〜NFR6.13、traceability.json > NFR6 | 要件 NFR6 にある「開発者のパソコンの外で動かすときの通信の暗号化」と、メールアドレスをログに出さないことが、条件にも、対象外の理由にもありません。NFR6.13 の `no-store` は、確認と完了の画面だけで、誤りを出して入力を戻す S-02a と S-12 を含みません。これらの画面には氏名、住所、電話番号が入ります。 | NFR6 の対応先に、暗号化をどこで扱うか（本番の環境を決めるとき、など）を書く。NFR6.12 にメールアドレスを足す。NFR6.13 に、入力を戻す画面を足す。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-requirements/security-requirements.md > NFR5.29、reliability-requirements.md > NFR8.30 | 「確定用の番号は、推測できない値のままにする」の「推測できない」に、基準がありません。「ままに」は U1 の仕組みを指すはずですが、この文書からは確かめられません。 | 基準を数で書く（たとえば、暗号用の乱数からの 128 ビット以上）か、U1 の条件の ID を引く。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-requirements/performance-requirements.md、security-requirements.md、observability-requirements.md > 「番号は U3 の続き」と、U1 の条件への参照 | 「番号は U3 の続き」（NFR1.17、NFR5.21、NFR10.13 など）、NFR10.3、NFR8.22、U1 の上限の表を、この Unit の外の条件に頼っています。U1〜U3 のディレクトリは読めないため、番号の続き方と参照先の存在を、このレビューでは確かめていません。要件 NFR2 の「主要な流れの手動確認」も、U4 の条件にありません（自動検査だけ）。 | 作成者が、U3 の最後の番号と、参照している条件の ID が存在することを確認して、結果を書く。NFR2 の手動確認を、Build and Test で行うなら、その旨を対応表に書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability.json の対応先の突き合わせ（NFR1〜NFR11） | 11 件すべて、対応先の ID が 5 つの条件の文書に存在する。NFR4 は N/A（理由あり） | 対応表は整っている。NFR6 の暗号化の扱い（上の Minor）だけが、対応先に出ていない |
| 数値の突き合わせ（9,000 件、1 秒、2 秒、0.5 秒、24 時間、50 件、90 日） | 要件 NFR1、`rules.md`、`entities.md` と矛盾なし。範囲が空になる境目（リードタイム 90 日以上）も BR17.1、BR17.5 と一致する | 数のそろいは問題なし。取り消し（今日 < 出荷日）、確かめの順（BR18.3）、理由の名前（ALREADY_UPDATED、CANCEL_TOO_LATE）も、BR17〜BR23 と矛盾なし |

### Summary

要件 NFR1〜NFR11 の条件への結び付き、BR17〜BR23 との整合、数のそろいは問題ありません。開いている Major は NFR1.22 の 1 件だけです（全件の数え上げと計画の判定が、9,000 件で成り立たない。出庫予定の構成の行の索引もない）。Minor が 9 件あり、いずれも実装の前に条件を書き直せば足ります。Major は 2 件以下なので、READY です。
