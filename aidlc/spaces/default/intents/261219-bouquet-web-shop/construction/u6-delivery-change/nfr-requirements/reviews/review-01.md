## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24T07:41:06Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u6-delivery-change/nfr-requirements/reliability-requirements.md > NFR7.29 合否の基準 | 基準が自己矛盾している。「別の枠を足すなら 2 席以下で、合計 19 本以下」と書く一方で「20 本のうち 3 本以上が残る」とも書く。U5 の最悪は 17 本なので、別の枠を 2 席足すと 19 本で、残りは 1 本になる。基準を同時には満たせない。NFR1.37 の「3 本以上が残る」も同じ前提に頼っている | 別の枠を足す場合の上限を「17 + 枠 ≦ 17 のまま（暦の門 6 席と共有）」または「枠は 0 席。暦の門と共有する」に直す。別の枠を許すなら、その分を引き当てる元（暦の席を 6 から 4 に下げるなど）を基準に書き、「合計 17 本以下」か「残り 3 本以上」のどちらかに統一する | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u6-delivery-change/nfr-requirements/performance-requirements.md > NFR1.31、NFR1.32 の合否の基準 | 測れない言い回しが残っている。NFR1.31 の「暦の 1 日分の判定より遅くなりすぎないこと」は、数も比も無く合否を決められない。NFR1.32 の「確定の取引の中の時間と、後の確定の待ちが伸びないこと」も、何と比べて何秒を超えたら失敗かが無い。NFR7.30 の「超えない」と NFR1.37 の「崩さない」は数があるので問題ない | 「遅くなりすぎない」を、U5 の NFR1.24 の暦 1 日分の判定の測定値に対する倍率（例: 2 倍以内）か秒数に置き換える。NFR1.32 の「伸びない」を、`judgeShipDates` を 2 秒遅らせた場合と遅らせない場合の NFR1.33 の取引の中の時間の差が測定のばらつきの範囲内（例: 95% で 0.05 秒以内）などの数にする。数が決められなければ、仮置きの表に「基準値は未測定。最初の測定値で決める」と書く | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u6-delivery-change/nfr-requirements/security-requirements.md > NFR3.34 | 「範囲の外と形の違いは、判定をせずに拒む」と書くが、機能設計 BR36.1・BR36.2 では、調べる操作は拒みを返さず `out-of-range` / `same-date` を結果として返し、拒みになるのは確定の入口だけ。調べる操作での日付の形の違いの扱いも決まっていない | 調べる操作と確定の入口に分けて書く。調べる = 範囲の外は `out-of-range` の結果、形の違いは `invalid-input` の拒み（など）、確定 = BR36.1 の対応表のとおり、と明記する | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u6-delivery-change/nfr-requirements/observability-requirements.md > NFR10.24 | 動作の記録の出来事 `order.cancelled` が、操作の記録（K3）の種類 `order.cancelled`（BR38.2）と同じ名前になっている。`order.delivery-changed` と `order.delivery-date-changed` は別名にして区別しているのに、取り消しだけ区別が無い | 動作の記録側を `order.cancel-completed` などに変えるか、同名だが別物であることを書く。tech-stack-decisions.md の「記録」の行も合わせる | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u6-delivery-change/nfr-requirements/reliability-requirements.md > NFR7.28 | BR37.1 の「変更の前後で、商品、価格、写した構成、状態、個人情報の 5 つは変わらない」を確かめる基準が無い。NFR7.28 は本数の合計と出荷日だけを見る | NFR7.28 か NFR7.24 の確かめ方に、変更の前後でその 5 つが同じであることを比べるテストを足す | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u6-delivery-change/nfr-requirements/security-requirements.md > NFR3.33、NFR3.35 | 「調べる操作を読み取りにするか合言葉つきの送信にするか」「許可の一覧に入れるか捨てるか」が NFR Design 送りで、決める基準が無い。送り先が明記されているので Major にはしないが、読み取り（GET）にすると新しい届け日が URL に残る | NFR Design で決める際の条件を 1 行足す（URL に残る値は日付だけで個人情報を含まないこと、NFR3.35 の洗い出しに入れること） | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u6-delivery-change/nfr-requirements/performance-requirements.md > NFR1.33、NFR1.34 | 取引の中の時間の 0.1 秒と 0.5 秒は、U5 の確定より段数の多い変更（`reserveUses`、受注の更新、履歴、記録）にそのまま当てた仮置き。未測定と正直に書いてあるが、取り消し（NFR1.34）は数を持たず「NFR1.33 と同じ」とだけ書く | NFR1.34 にも数（または「NFR1.33 と同じ 0.1 秒・0.5 秒」）を明記する | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability.json の手作業の突き合わせ | 15 の上流 ID（NFR1 から NFR15）がすべて coverage に OK で並び、本文の ID と一致。`rule_links` は BR36.1 から BR39.2 のうち BR36.1、BR36.2、BR36.3、BR36.4、BR37.1、BR37.2、BR37.3、BR38.1、BR38.2、BR39.1、BR39.2 のすべてに NFR を結び、`rules_without_nfr` が空であることと整合 | 構造は整合。BR36.1 は NFR3.34、NFR13.8、NFR15.7、NFR10.26 に結ばれている。BR37.2 の担当者氏名が取れないときの表示は NFR に無いが、画面の文言で機能設計の領分 |
| U5 の番号の続き | NFR1.30→31、NFR7.23→24、NFR8.7→8、NFR9.11→12、NFR10.23→24、NFR11.12→13、NFR12.6→7、NFR13.7→8、NFR14.8→9、NFR15.6→7、NFR3.30→31、NFR4.12→13、NFR5.10→11、NFR6.5→6、NFR2.18→19 | 欠番も重複も無い |
| U5 との整合（共通の門 8 席、OrderGate 6 席、接続 17/20） | 共通の門 8 席と待ち 5 秒、OrderGate 6 席（U3、U4 に残り 2 席）、接続 20 本・待ち 5 秒、暦の門 6 席は、U5 の `reliability-requirements.md` NFR7.19 と `reliability-design.md` と一致。押さえる順は U5 の部分集合で向きが同じ。取引の分離水準も変えない | 矛盾は無い。ただし NFR7.29 の 19 本と 3 本残りは別（Major 1 件目） |
| 実装の実在確認 | `planned_use` に `UNIQUE (order_number, item_code)` があり、`removePlannedUses` の受注番号での外しが索引で読める（NFR2.20）。マイグレーションは V5 まであり、履歴の表を V6 とする NFR14.9 は続き番号として成り立つ | 問題なし |

### Summary

機能設計の BR36.1 から BR39.2 はすべて NFR に落ち、U5 の門・接続・番号とも矛盾しない。見積もりの未測定は各所に正直に書かれている。残る Major は 2 件で、NFR7.29 の接続本数の基準の自己矛盾と、NFR1.31、NFR1.32 の測れない言い回しである。いずれも文言の修正で直せるため、Major が 2 件以下で Critical が無いので READY とするが、この 2 件は NFR Design の前に直すことを勧める。
