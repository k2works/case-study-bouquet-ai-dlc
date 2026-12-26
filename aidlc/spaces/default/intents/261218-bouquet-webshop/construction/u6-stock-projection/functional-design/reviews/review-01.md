## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/functional-design/rules.md > BR28.4 と functional-spec.md > 3. 1 日ずつの計算（冒頭の「数えた日の最初に…廃棄として手持ちから外す」） | 数えた日より前に使える最後の日を過ぎていた行について、rules.md は「数えた日の終わりに廃棄として引く」、functional-spec.md は「数えた日の最初に手持ちから外す」と書いている。前者だと数えた日の出庫予定がその行から引かれ、後者だと引かれない。不足の有無が変わる。在庫予定数の合計と廃棄の数量は同じになる。 | どちらかに揃える。使えない在庫から出庫を引かないので、「数えた日の最初に外し、その数量を数えた日の廃棄にする」に統一するのがよい。BR28.4 の文言を直す。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/functional-design/functional-spec.md > 3. 手順 3〜5 と rules.md > BR28.5 | 「入荷した分は、まず持ち越した不足に充てる」の充て方が 2 通りに読める。手持ちから不足の数量を引くのか、不足の数量を入荷の数量だけ減らすのか。後者だと、同じ日の出庫予定が入荷を使い切ったときに二重に引く。また、不足を埋める入荷の行が複数あるとき、どの使える最後の日の行から充てるかも書いていない。AC4.6.2 の例（20、不足 6、入荷 10、出庫 0 で 4）はどちらの読み方でも再現できるが、廃棄の数量が変わりうる。 | 手順 4 を「手持ち（使える最後の日が近い順）から不足の数量を引く」と書く。手順 3 と 4 の順番は、結果が同じことを 1 行で述べる。出庫と不足の充てが重なる日の例を 1 つ足す（出庫予定が入荷を超える日）。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/functional-design/rules.md > BR29.3 と inception/contract-design/contract-summary.md > C7 入力 | C7 の入力は `itemId` が必須だが、BR29.3 は単品を選ばずに開くと一覧の先頭を出す。誰が先頭を決めるのかが書かれていない。functional-spec.md の手順 3、4 は入口の部品が C3 から一覧を読んで先頭を選ぶとしている。画面が先頭を選んで C7 に渡す形（契約どおり）と、入口が選ぶ形（契約の入力に `itemId` なしを足す）のどちらかが残っている。 | 先頭の単品の一覧を、C3 の一覧で画面が得て、C7 に渡す形に揃える。あるいは、C7 の `itemId` を任意にする契約の変更を示す。選んだ方を functional-spec.md の手順 3、4 に書く。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/functional-design/functional-spec.md > 2. 手順 3 と inception/contract-design/contract-summary.md > C3「単品の一覧を読む」 | C3 の「単品の一覧を読む」は `sessionId` を取り、LOGIN、ROLE を断る。仕入スタッフと受注スタッフのどちらにも一覧を返すことが、C3 側に書かれていない。受注スタッフが断られると、AC4.4.6 が満たせない。 | U3 の実装時に、一覧が受注スタッフにも返ることを確かめる。または、functional-spec.md に、この前提と確かめる手段（U3 の許可の表）を書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 検証ツール | 今回の依頼では指定なし。実行していない | 数値例は、手計算で追った。AC4.4.1（21 日 20、22 日 35）、AC4.5.1（30 本の使える最後の日は 23 日、22 日の入荷分は 27 日。23 日に出庫 8 を引いて残り 7 本が廃棄、在庫予定数 35 − 8 − 7 = 20）、AC4.6.1〜AC4.6.3（−6、4、0）、AC4.2.6（40）、AC4.4.5（数えた日の 20 日から計算し、21 日の前日の在庫予定数から始まる）は、rules.md と functional-spec.md の手順で再現できた。 |

### Summary

数値例は、決まりと計算の手順で再現でき、計算がデータベースにもほかのまとまりにも触れない形（ADR-001）、C5、C6 の範囲（数えた日から今日の 13 日後まで）、traceability.json の対応も整っている。ブロックする指摘はない。数えた日より前に使える最後の日を過ぎた行の扱い、不足の充て方の書き方、C7 の単品の指定の 3 点は、Code Generation に入る前に揃えるとよい。
