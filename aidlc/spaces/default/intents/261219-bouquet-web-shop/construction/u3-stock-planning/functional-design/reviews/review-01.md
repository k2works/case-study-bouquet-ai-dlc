## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23T01:23:24Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/functional-design/entities.md > entity TodayNotice、rules.md > BR18.3 | 今日の知らせの形が、U3 が提供元である K10（TodoNotice、order、severity、link、sortDate、registerNoticeSource、registerTodayCount、1 つの読み込みが失敗しても他を出す）と食い違う。TodayNotice は kind の列挙に未入荷や今日の入荷予定まで入れ、order、severity、title、link を持たない。BR18.3 は「件数と先頭の数件を返す部品」とだけ書き、K10 の登録口、10 件と total の約束、失敗時の「読み込めませんでした」を決めていない。U4、U5、U7 が足す側の前提が定まらない | TodayNotice を K10 の TodoNotice と揃える。BR18.3 に、登録口、order 10 と 20 と 40 の割り当て、10 件と total、失敗した種類だけ「読み込めませんでした」と示す規則を足す | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/functional-design/rules.md、functional-spec.md > K6 | K6 は U3 が提供元だが、simulate（もし変えたら）と PlanChange、listShortages の入力と出力を扱う規則も情報も機能の仕様もない。U4、U5、U6 が頼る操作で、BR17.x は画面の不足だけを扱う。getForecast と同じ計算を使い何も保存しないことも書かれていない | simulate と listShortages を、BR17 の続きの規則として足す（before と after、PlanChange の中身、保存しないこと、並び順は K6 のとおり）。PlanChange を entities.md に足す | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/functional-design/traceability.json > AC3.2.4 | AC3.2.4（期限切れで廃棄が未記録なら使えず、促す）が BR19.4（画面のリンク）に結ばれている。内容は BR13.3 のもの。BR13.3 の source にも AC3.2.4 がない | AC3.2.4 の行き先を BR13.3 にし、BR13.3 の source に足す。BR19.4 の source から外す | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/functional-design/traceability.json > AC3.4.5、AC3.4.4 | AC3.4.5（今日の入荷予定と出荷日が今日の受注の件数）が u7 だけに N/A とされている。件数を並べる口（registerTodayCount）は U3 の K10 であり、入荷予定は U4 が足す。AC3.4.4 は BR18.3 に結ばれているが、3 種のうち U3 が作るのは期限だけ | AC3.4.5 の行き先を「U3 が口を作り、U4 と U7 が件数を足す」と書き直す。BR18.3 に件数の口を含める | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/functional-design/rules.md > BR19.4 | statement に「廃棄の最終日、廃棄への案内」とあり、logic の廃棄率の集計へのリンクと合わない | 「廃棄率の集計」へのリンクに直す | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/functional-design/rules.md > BR16.1 | 廃棄本数は記録した日、入荷本数は入荷日で期間を決める。期間より前に入荷した入荷分の廃棄は、分母に入らず分子に入る。要件の文面どおりだが、仕様にその旨がなく、実装者が迷う。BR13.1 の本数 1 以上の断り文もない。StockChange に lotId が書かれていない（関係の線だけ） | BR16.1 に、期間の外の入荷分の廃棄も数えることを一文で明記する。BR13.1 に本数の断り文を足す。StockChange に lotId を足す | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 手作業の突き合わせ（31 件の AC と traceability） | 全件に行き先あり。N/A は AC3.2.1 から AC3.2.3 が u1、AC3.4.5 が u7 | AC3.2.1 から AC3.2.3 は story-map の U1 の持ち分で妥当。AC3.4.5 は上の Minor を参照。AC3.2.4 は結び先が不正確 |
| 廃棄率の数え方（damaged、initial） | BR16.1 から BR16.4 は K5 の kind 表と一致。damaged は減らした分だけ、miscounted と initial は除外、origin が purchase に限る | 矛盾なし |
| コードや SQL の混入 | なし | 問題なし |

### Summary

廃棄、修正、廃棄率、不足の規則は AC と FR4、FR13、K5 に沿っており、内部の矛盾も見当たらない。ただし U3 が提供元の K10（今日の知らせの形）と K6 の simulate が設計に落ちておらず、U4、U5、U7 が頼る側の前提が欠けているため、次の工程までに 2 件の Major を直すことを勧める。Major は 2 件で READY の基準内。
