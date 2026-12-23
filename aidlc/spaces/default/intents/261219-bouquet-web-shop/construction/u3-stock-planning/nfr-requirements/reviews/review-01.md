## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23T01:40:00Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-requirements/performance-requirements.md > 要件（NFR1.10 から NFR1.13） | 他の Unit が呼ぶ `listShortages` と `simulate`（BR17.4、BR17.5、K6）に速さの目標がない。NFR1 の「届け日の可否の表示 3 秒」は、U4 と U5 がこの 2 つを呼んで成り立つ。U3 の NFR は画面（S2、S3）しか測らず、この計算の予算がどこにもない。 | `listShortages`（90 日、単品 100 種）と `simulate` に、画面とは別の、95% の値の目標と測り方を足す。または、可否の表示の 3 秒のうち U3 が使える分を明記する。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-requirements/performance-requirements.md > NFR1.11、reliability-requirements.md > NFR8.5 | 種類ごとの読み込みが互いを待たないとあるが、1 つの種類が止まったとき、いつ失敗とみなして「読み込めませんでした」を出すかの上限（タイムアウト）がない。上限がなければ、S2 の 95% が 2 秒以内という基準と、止まった種類があるときの表示が両立するか測れない。 | 種類ごとの読み込みのタイムアウトを秒で決める（2 秒より短くする）。NFR1.11 と NFR8.5 の合否の基準に、タイムアウトの後も S2 が 2 秒以内に出ることを入れる。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-requirements/performance-requirements.md > NFR1.11 | 「不足が多い規模」の件数が決まっていない。測るデータが人によって変わる。 | 不足の件数と受注の件数を数で決める（例: 単品 100 種のうち 50 種に不足）。`ScaleData` の追加項目に入れる。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-requirements/security-requirements.md > NFR3.15 | 「0 本の修正は断られる」と書いてあるが、BR15.1 では新しい本数 0 は許され、断るのは「今の残りと同じ本数」のとき。基準が業務の決まりと食い違う。 | 「0 本」を、「本数が変わらない修正」と「負の本数」に書き直す。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-requirements/reliability-requirements.md > NFR7.8 | 二重の送信で増減の記録が 1 件になる仕組み（入荷分の版の確かめで 2 回目を断るのか、別の識別子か）が決まっていない。使い始めの登録は版を持たないので、二重の送信で入荷分が 2 つできる恐れがあり、NFR7.8 の対象にも入っていない。 | 二重の送信を防ぐ仕組みを決めて書く。使い始めの登録を NFR7.8 の対象に入れるか、対象外とする理由を書く。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-requirements/reliability-requirements.md > NFR14.6、tech-stack-decisions.md > 保存 | 索引は「必要なら」「作る場合は」と条件つきだが、NFR2.8 は索引があることを合否の基準にしている。索引を作るかどうかで、番号 3 の変更があるのか決まらず、「Unit ② の版が動く」の意味も曖昧。 | NFR2.8 の測定（実行の計画）の結果で決めるなら、その順序を書く。戻す手順の合否の基準を、「戻した後に Unit ② の画面と記録が動く」のように測れる形にする。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-requirements/reliability-requirements.md > NFR15.4 | 日本時間の日の境目の基準が、廃棄と修正の日付だけ。BR13.1（入荷日は今日以前）、BR13.3（期限の判定）、BR17.1（発注の最終日）の「今日」も同じ境目で決まるが、基準に入っていない。 | NFR15.4 の対象に、使い始めの入荷日、期限切れ、発注の最終日の「今日」を足す。時刻を固定したテストを足す。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/nfr-requirements/performance-requirements.md > 性能の要件の前書き | NFR1 は得意先 50 人が同時に使う条件だが、U3 の基準は社内 10 人の同時だけ。得意先の注文（BR18.2）が使用予定を足している間に、S2 と S3 を開く場合の目標がない。 | 得意先 50 人の注文の負荷の下でも NFR1.10 と NFR1.11 を満たすか、満たさなくてよい理由を書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 手作業の照合（`requirements.md` の NFR1 から NFR15 と `traceability.json` の 15 行） | 15 行すべて OK。各行の target の ID が、5 つの要件の文書の ID と一致する。 | 15 行の網羅は妥当。NFR5.5 と NFR6.3 は「U1 のまま」の引き継ぎで、中身は薄いが妥当。 |
| 番号の重複の確認（U3 の文書の中） | NFR1.10 から 1.13、2.7 から 2.9、3.13 から 3.15、4.8、5.5、6.3、7.6 から 7.8、8.4、8.5、9.9、10.10、10.11、11.6、11.7、12.4、13.5、14.6、15.4 が重複なし。 | U2 の番号との重複は、兄弟 Unit の文書を読まない範囲で確かめられない。前書きの「U2 の続き」を信じる。 |
| 規則 BR13 から BR20 への対応 | 主な規則に対応する NFR がある。抜けは、BR17.4 と BR17.5（上の Major）、使い始めの登録の二重送信（上の Minor）。 | |

### Summary

NFR1 の 3 秒と 2 秒、規模（単品 100 種、入荷分 36,500 件）には整合し、番号も重複せず、15 行の対応も妥当。Major が 2 件（他の Unit が使う計算の速さの目標がないこと、止まった読み込みのタイムアウトがないこと）あり、これらは修正した方がよいが、数は 2 件以下のため READY とする。
