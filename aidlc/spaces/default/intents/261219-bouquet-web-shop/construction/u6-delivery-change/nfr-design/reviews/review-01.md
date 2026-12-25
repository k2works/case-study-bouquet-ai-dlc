## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24T07:41:06Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u6-delivery-change/nfr-design/performance-design.md > 2 可否の調べ、8 通しの負荷 | 性能の設計は、可否の調べを「基準の約 10 分の 1 で余裕が大きい」と書き、通しの負荷では NFR1.24 から NFR1.35 を満たすと言い切っている。ところが reliability-design.md の 3 と traceability.json の NFR7.29 は、得意先が 45 種類の商品を同時に開く最悪の場合、社内の可否の調べが約 2.3 秒待ち、95% が 2 秒以内（NFR1.31）を満たさないことがあると認めている。性能の文書だけを読む人には、この恐れが見えない。9 の「未測定の見積もり」の表にも載っていない | performance-design.md の 2、8、9 に、暦の門が埋まった最悪の場合は NFR1.31 を外す恐れがある、という一文と退き道（暦の席を得意先 4 と社内 2 に分ける案、取り置きを 30 秒に延ばす案）への参照を足す。8 の「合わないときの直す順」は、reliability-design.md の 3 の退き道（席の分割を含む）に合わせる。測定の 2 つ目の観点として、暦の門を得意先で埋めた状態の社内の可否の調べの 95% を足す | New |
| R-02 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u6-delivery-change/nfr-design/reliability-design.md > 2.3 取り消し（最終段落）、logical-components.md > 5 実装の順 0 | 「`OrderStates.canMove` が、出荷日を過ぎた受付済みの受注の取り消しを許すかは未決」と書いているが、実コードの `OrderingCalculationTest` が `canMove("accepted", "cancelled", TODAY.minusDays(30), ship)` を真としており、今日と出荷日に関係なく許す作りで、すでに答えが出ている。未決のまま残すと、不要な `OrderStates` の変更の余地を残す | 未決を閉じる。「許す。`OrderStates` は変えない」と書き、取り消しの出荷日を過ぎた受注のテストを 1 つ足す | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u6-delivery-change/nfr-design/reliability-design.md > 7.1 V6 の内容、logical-components.md > 5 実装の順 1 | V6 は履歴の表から `shop_order` への外部キーを持つ。テストの下ごしらえ（`Fixtures` の `DELETE FROM shop_order`）と、表を空にする処理は、履歴の表を先に消さないと外部キーで落ちる。設計は「受注を落とすときは先に履歴を落とす」としか書かず、テストの道具の直しを実装の順に載せていない | 実装の順 1 に、`Fixtures` などのテストの掃除で `order_delivery_change` を `shop_order` より先に消す直しを足す | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u6-delivery-change/nfr-design/reliability-design.md > 2.1 押さえる順 | 取引の前に読む単品の一覧（材料の写し）と、`reserveUses` と `removePlannedUses` の中で `lockForOrder` が押さえる単品（使用予定の今の単品）が、同じ集合であることに頼っている。ずれがあると、取引の中で単品が受注の後に押さえられ、順が逆になる。ずれの見張りは確認用の命令だけ（事後）で、取引の中では確かめない | 取引の中の段 2 の後に、使用予定の今の単品が押さえた集合に含まれることを確かめ、含まれなければ全部を戻して失敗にする（または、押さえる集合を材料の写しと使用予定の単品の和集合にする）。順のテストに、この食い違いの場合を足す | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u6-delivery-change/nfr-design/reliability-design.md > 4 共通の門 8 席の取り合い | 見積もり「4 × 0.1 ÷ 2 = 0.2 秒」は、前の行の「7 件が 2 席を取り合う」と、7 × t の考え方と数が合わず、導き方が読み取れない。結論（0.2 秒、基準内）は、測るまで確かめられない | 見積もりの式を、同時の件数、席の数、1 件の時間から書き直す。または、導き方を示せないなら、数を外して測定（NFR7.30）に任せると書く | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u6-delivery-change/nfr-design/traceability.json > deviations | deviations 4 件（NFR3.35、NFR7.29、NFR1.31、NFR10.28）は、どれも要件の文を直さずに設計で読み替えており、理由と退き道も書いてあり、隠してはいない。ただし 4 件すべてで `human_judgment` が「未確認」のまま。履歴の表示の読み取りが失敗すると受注の画面ごと落ちる、という簡単さを優先した決め（reliability-design の 3 の失敗の範囲）は、deviations にも載っていない | 承認のゲートで 4 件の判断を受ける。履歴の読み取りの失敗で受注の画面全体が落ちる決めを 5 件目の逸脱として足すか、履歴だけを欠く作りに改める | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 実コードとの突き合わせ（`Catalog.lockItems`、`StockPlanning.reserveUses` と `removePlannedUses` と `lockForOrder`、`Ordering.changeStatus`、`OrderStates.canMove`） | 一致 | `lockItems` は `ORDER BY item_code FOR UPDATE` で、コードの順に押さえる。`removePlannedUses` は `lockForOrder(受注番号, 空)` で単品を押さえる。`reserveUses` は `runChangingStock` の中で単品を押さえてから判定し、`putPlannedUses` に入る。`changeStatus` は `runInOneTransaction` の中で受注の行を押さえ、版と移りを確かめる。設計の前提は実物と合う |
| 押さえる順の対策の検討 | 妥当 | 取引の最初に `Catalog.lockItems` で単品をコードの順に押さえ、その後に受注の行を押さえる。`reserveUses` と `removePlannedUses` の中の押さえは、すでに持つ押さえに加わるので待たない。U5 の確定（単品、商品、受注）と U7 の結束（単品、受注）と同じ向きで、輪にならない。未解決は、上の Minor（単品の集合の一致）だけ |
| 他の接続の整合 | 整合 | 共通の門 8 席（確定専用の `OrderGate` は最大 6 席。U6 は通さない）、暦の門 6 席の共有（追加の席なし）、接続の最悪 17 本で残り 3 本、web パッケージの `SafeLocation` への追加、`customerweb` から U6 の入口を呼ばない ArchUnit の規則は、U5 の設計と食い違わない |
| V6 の設計の検討 | 妥当 | 主キー `(order_number, change_no)`、`shop_order` への外部キー、`bouquet_app` に `SELECT, INSERT` だけの権限、担当者の ID に外部キーを持たない決め、同じ日の変更を断る `CHECK`、戻しと上げ直しの手順は筋が通る。通し番号は受注の行を押さえた後の `max + 1` で、主キーが後ろ盾 |
| 可否の GET と確定の POST | 妥当 | GET は副作用が動作の記録 1 行だけで、`no-store` と `SafeLocation` の名前の分類で守る。POST は合言葉、リダイレクト、版の確かめで二重の送信を防ぐ。公開前の見直しに `Sec-Fetch-Site` を残している |

### Summary

押さえる順の逆転を取引の最初の `lockItems` で直す対策は、実コードに照らして妥当で、V6 の表、GET と POST の安全性、U5 との整合も大きな欠陥はない。直したいのは、社内の可否の調べが 2 秒を外す恐れが reliability-design.md と deviations には書かれているのに、performance-design.md では「余裕が大きい」とだけ書かれている食い違いで、読み手に恐れが伝わるよう揃える必要がある。そのほかは Minor で、Critical と、ほかの Major はない。
