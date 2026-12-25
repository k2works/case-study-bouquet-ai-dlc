## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-20T04:41:53Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/functional-design/functional-spec.md > W16 の 2、W20 の 1、rules.md > BR17.5 | 「入荷の確認待ち」と「在庫を入力する」を押すと「その花材を選んだ状態で S4 を開く」とあるが、完了済みの U2 の W10 は「S4 を開き、花材を選ぶ」だけで、花材を指定して開く入り口を持たない。contract-summary にも CT7 にもその受け渡しがない。「承認済みの文書に合わせて直したこと」の表にも U2 の変更は載っていない。実装すると U2 の画面に手を入れる必要があるのに、U6 の設計はそれを宣言していない | U2 の S4 が、アドレスなどで花材を受け取って開くことを U6 の設計に明記する。U2 の W10 に足す変更として「直したこと」の表に載せ、受け取る値（花材の番号）と、花材が存在しないときの動きを決める。変更を U6 で作らないなら、BR17.5 を「S4 を開く」だけに弱める | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/functional-design/functional-spec.md > W16 の 2「同じ時点の内容で読む」 | 在庫、入荷予定、出庫予定を「同じ時点の内容で読む」とあるが、渡せる手段が決まっていない。CT7 の `listStocks` と `listArrivalPlans`、CT6 の `getDemand` は別々の呼び出しで、読み取りをまとめる決まりがない。contract-summary の「残っている質問」でも CT3、CT4、CT7 のまとめ方は未決のまま。読む間に別の人が「入荷した」を押すと、在庫を足す前の在庫と、予定を消したあとの入荷予定を読んで 15 本が消える。逆の順なら二重に入る。表示だけの誤りで開き直せば直るが、「同じ時点」と書いている以上、その保証の出どころが要る | 「同じ時点」の保証をどう作るかを決める。読む順番を決めて起こりうるずれの向きを書くか、読み取りをまとめる方法を NFR Design に持ち越す。持ち越す場合は「後のステージに引き継ぐこと」の表に足し、いまの文は「ほぼ同じ時点」など、実際に保証できる書き方に直す | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/functional-design/functional-spec.md > W20 の 3 と rules.md > BR17.3 | BR17.3 は「開き直すと、同じ選び方で示す」と決めるが、W20 の 3 は S4 から「在庫推移に戻る」と、期間、絞り込み、選んだ花材がすべて初期値に戻る。30 日間で内訳を見ていた人は、入荷を 1 件直すたびに 7 日間と内訳なしからやり直す。戻る操作と開き直す操作で扱いが違う理由が書かれていない | 戻るときも直前の選び方を引き継ぐか、初期値に戻す理由を W20 に 1 文で書く | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability（functional-design、u6-projection の traceability.json） | pass、gaps なし、orphans なし、invalid なし | 受入条件 24 件がすべて対応づいている。逆向きの 4 件（BR15.5、BR16.3、BR17.3、BR17.5）は N/A の理由つき |
| 手計算（requirements の例 1 から例 3、受入条件 AC4.3.2、AC4.3.3、AC4.3.5、AC4.3.6、AC4.5.1 から AC4.5.5、AC4.6.2） | 一致 | BR14.1 から BR14.5、BR15.4 だけで、要件の表と受入条件の数字が再現できた。AC4.5.5 は品質維持日数 4 日で廃棄が 12/22 になる。AC4.3.6 は入荷日 12/20 の 15 本が「12/25 まで」になる |
| 手計算（functional-spec の例 4、例 5、廃棄の境目の 3 行、W20 の例） | 一致 | 例 4 は 12/20 の 45 本から 12/25 の 0 本まで、廃棄 25 と 15 を含めて正しい。例 5 は 1、不足 2、不足 3、7、7 で正しい。境目は 12/19 除く（期限切れ 8 本）、12/20 除く、入力日に除くの 3 行とも要件の受入条件と合う。「今日の見込み ＝ 現在の在庫 − 廃棄 ＋ 入荷予定 − 出庫」の式も、例 1、例 3、例 4 と、出庫が超える場合で成り立つ |
| 上流との整合（contract-summary の CT6、CT7、CT8、mockups の S3、stories の US4.2 から US4.6） | 食い違いなし | CT8 の `materials` と `unenteredWithDemand`、`lots` の本数の読み方は、直した上流の文と U6 の entities.md、rules.md が一致している。U2 の Stock が同じ入荷日を 1 回だけ持つことは、LotFigure の一意の決まりと矛盾しない |

### Summary

計算の決まり（BR14 から BR15）と計算の例は、手で計算し直して要件と受入条件に一致し、対応づけの検査も通ったので、実装の土台として使えます。残る懸念は、U2 の S4 に花材を指定して開く入り口がないこと（Major）と、「同じ時点で読む」の保証の出どころが決まっていないこと（Major）の 2 点で、どちらも U6 の設計を直す範囲です。Major は 2 件で、READY の条件（2 件まで）に収まるため READY とします。
