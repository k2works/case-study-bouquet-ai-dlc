## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-requirements/reliability-requirements.md > NFR8.55 | 「数えた日が今日より後になる不正なデータ」を「決まった案内（BR28.6、BR29.3）」で答えるとあるが、BR28.6 は「一度も数えていない」、BR29.3 は「単品がない」だけの案内で、数えた日が未来の場合は決めていない。機能設計（BR28.1）は「数えた日は今日以前（入力で保証される）」とし、違反時の動きは書いていない。何を返せば合格かが決まらず、確かめ方（該当のデータを作って開く自動テスト）の期待値が書けない | 数えた日が今日より後のときの動きを決める。例：BR28.6 と同じ案内を出す、または NFR8.56 の「表示できませんでした」を出す。どれを選ぶかを NFR8.55 に書く。機能設計に決まりを足す必要があれば、その差し戻しを記録する | Resolved (reviewer) |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-requirements/tech-stack-decisions.md > 用途「日付の扱い」の行 | 「NFR8.54」を参照しているが、U6 の条件には NFR8.54 がない（reliability は NFR8.53 の次が NFR8.55）。「今日は操作の初めに 1 回だけ求める」は NFR9.7 に書かれている。nfr-requirements-questions.md の「NFR8.48 と同じ考え方」も U5 の ID で、読み手が混同しやすい | 参照を NFR9.7 に直す。U6 の NFR8 の番号の欠け（54）の理由を書くか、詰める。U5 の ID を指すときは「U5 の」と明記する | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-requirements/reliability-requirements.md > NFR8.52、performance-requirements.md > NFR2.22 | NFR8.52 の最後の「同じ日に不足と廃棄が両方出ない場合」は意味が取れない。BR28.5 は「不足が続く間は廃棄は出ない」、手持ちは使える最後の日が近い順に引くので、同じ日に不足と廃棄が両方出る状態は作れないように読める。一方、NFR2.22 は「同じ日に両方」の状態を自動検査の対象にしており、BR28.9 も両方出す場合を書いている。作れない状態を検査の対象にしている疑いがある | 両方が出る日があり得るかを決める。あり得るなら、その入力例（数値）を NFR8.52 に書く。あり得ないなら、NFR8.52 の文を直し、NFR2.22 の対象から外す（BR28.9 の差し戻しも検討する） | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-requirements/scalability-requirements.md > NFR1.34 | 「C3、C6、C5 の読み取りの回数が増えない」とあるが、機能設計の手順 9 は在庫の行と入荷予定ごとの「使える最後の日」を C3 に求める。在庫の行 50、入荷予定 50 件の想定で、C3 の呼び出しが行数に比例するのか 1 回なのかが決まっておらず、回数の固定が確かめられない。また C6 は同じ時点の内容だが、C5 と C3 は別の時点で読むため、1 回の表示の中で在庫と受注が食い違い得る点が書かれていない | C3 の呼び出しを 1 回にまとめる（または回数の上限を決める）ことを NFR1.34 に書く。C6 と C5 の時点の違いは、受け入れる残る危険として書くか、1 つの取引で読む条件にする | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-requirements/performance-requirements.md > NFR1.31〜NFR1.32、scalability-requirements.md > NFR1.35 | 数えた日の古さに上限がない（BR28.7）のに、速さは 14 日前と 1 年前だけで確かめる。1 年を超える場合の扱い（保証しない、測らない）が書かれていない。NFR1.31 は「切り替える」も測るが、NFR1.32 は「開く」だけで、1 年前の単品の切り替えが対象外になっている | 保証する範囲を「数えた日が 1 年前まで」と明記し、それ以前は保証しない（または警告する）ことを書く。NFR1.32 に切り替えも含めるか、含めない理由を書く | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/nfr-requirements/reliability-requirements.md > NFR8.52 と functional-design/rules.md > BR28.9 | NFR8.52 と NFR2.22 は「不足と廃棄が同じ日に出ない」と書くが、BR28.9 は不足と廃棄の両方を出す場合を書いている。意味が食い違って見える。画面の部品の確かめとしては成り立つので、ブロックはしない | Code Generation の前に、BR28.9 の「両方」が画面の部品の都合の書き方であることを 1 文で注記する。または次回の機能設計の更新で直す | New |

> R-01 Reviewer note: rules.md の BR28.1 と BR28.6 に、数えた日が今日より後のときは表を出さず、一度も数えていないときと同じ案内にすると書かれた。NFR8.55 の参照も BR28.6 と合っている。確かめ方の期待値を書ける

> R-02 Reviewer note: tech-stack-decisions の参照は NFR9.7 に直った。NFR8.54 の番号の欠けの理由は書かれていないが、参照が壊れてはいないので、これ以上は求めない

> R-03 Reviewer note: NFR8.52 は「不足と廃棄が同じ日に出ないこと」に直った。NFR2.22 も、同じ日に両方は計算では起きないので画面の部品に直接値を渡して確かめる、と補足された

> R-04 Reviewer note: NFR1.34 に、C3 を 1 回の呼び出しで求め、C5 も 1 回で読むと書かれた。C6 と C5、C3 の時点の違いは NFR8.53 に、受け入れる危険として書かれた

> R-05 Reviewer note: NFR1.32 に 1 年を超える古さは保証しないと書かれ、切り替えも測る対象に入った。NFR1.35 に 2 年前の計算の測定も入った

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| review-brief context | 未解決の指摘は R-01〜R-05 の 5 件 | すべて、現在のファイルの記述で確かめ、解消を確認した |

### Summary

1 回目の Major（数えた日が未来の場合の動き）は、機能設計の BR28.1 と BR28.6 と NFR8.55 がそろって解消した。Minor 4 件も直っている。残るのは、BR28.9 の書き方に関する Minor 1 件だけで、実装を妨げない。
