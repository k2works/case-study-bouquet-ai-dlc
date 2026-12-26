## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23T00:51:50Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/functional-design/rules.md > BR18.1、BR18.2、BR18.3（順 3 と 4） | 期限切れの番号の扱いが食い違っています。BR18.3 は「3 番号（BR18.1）」を「4 同じ番号の受注（BR18.2）」より先に確かめます。BR18.1 は 24 時間を過ぎた番号を「発行していない番号と同じ」に断ります。一方、functional-spec.md の「知っておくこと」と状態図は、発行の記録が消えた後も、同じ番号で再確定すると最初の注文番号を返すとしています。この順では、24 時間後の再送は 4 に届く前に断られます。また、発行の記録を消した後に「本人の番号か」を何で確かめるかも書かれていません。WEB の注文は受注の得意先で確かめられますが、電話注文（U8）の受注には、操作したスタッフを持つ項目が entities.md にありません。 | 受注が既にある番号は期限に関係なく最初の注文番号を返す、と順を決めます。具体的には、4 を 3 より先にするか、3 を「受注がない番号にだけ期限を適用する」と書きます。本人かどうかを確かめる材料（受注の得意先、電話注文では操作したスタッフ）を entities.md に足します。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/functional-design/rules.md > BR21.1、BR21.3、entities.md > OrderDetail.cancelRefusalReason | 取り消しの断りの理由 ALREADY_CANCELLED と CANCEL_TOO_LATE は、契約 C0 の commonReasons と interaction-spec のどちらにもありません。C0 は、同じ種類の「ほかの人が先に更新した」に ALREADY_UPDATED を定めています。また、すでに取消の受注で今日が出荷日以降のとき、どちらの理由を返すかも決まっていません。取り消しの入口自体も C4 にありません。 | C0 に 2 つの理由を足すか、ALREADY_UPDATED を使うかを決め、契約と interaction-spec の文章に反映します。取り消しの確かめの順（役割、受注の有無、取消済み、遅すぎ）を BR21.1 に 1 行で決めます。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/functional-design/rules.md > BR18.3 順 2、BR17.2 | 契約 C4 は、2 回目以降の確定を「内容を見ずに」最初の注文番号で返すとしています。BR18.2 は「入力と操作者を確かめた後」に探すので、同じ番号で入力が空などの再送は、最初の注文番号ではなく断りになります。また、順 2 は届け日の範囲を除くので、範囲の誤りと他の欄の誤りは同時に返らず、C0 の「誤りをすべて返す」と合いません。 | 契約に合わせて、同じ番号の受注がある場合は入力の検査より先に返すと決めます。範囲の外の誤りを他の欄の誤りと一緒に返すか、返さないなら理由を書き、C0 との差を記録します。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/functional-design/rules.md > BR19.1、BR20.1、entities.md > OrderListPage.rows | 個人情報を消した受注（NFR7）で、一覧の行の得意先の氏名と届け先の氏名をどう出すかが決まっていません。「消去済み」は詳細（BR20.1）にだけあります。 | BR19.1 に、消した項目は「消去済み」と出すと足します。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/functional-design/functional-spec.md > ER 図、entities.md > relationships | ER 図は OrderSubmission から Order への線を「Order は番号を必ず 1 つ持つ」形で書いています。entities.md は「1 対 0 または 1」で、発行の記録を消した後も受注は番号を持ち続けると書いています。外部キーのような拘束か、値の写しかがあいまいです。 | 記録が消えても受注の番号は拘束されない（値の写しである）ことを、ER 図の注記に書きます。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/functional-design/rules.md > BR17.1、BR17.2、BR22.1 | 角の決まりが足りません。(1) リードタイムが大きく、最短の日が最長の日（今日 + 90 日）を超えるとき。(2) 届け日と絞り込みの日付で、存在しない日（2 月 30 日）。(3) お届けメッセージの前後の空白の扱い。entities.md は「前後の空白を除いて」と書きますが、BR17.2 にはありません。(4) 出庫予定で to が from より前のとき。 | 4 つそれぞれの扱いを 1 行ずつ決めます。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/functional-design/rules.md > BR19.3 | 技術に依存しないステージなのに、「JavaScript が動かなくても使える」と技術名が入っています。 | 「スクリプトなしでも前へ・次へが使える」のように、技術名を使わず書き直します。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability.json の対応先の読み合わせ | 32 件の受入条件がすべて決まりか N/A（担当ユニット）に結びついている | 対応先の決まりは、条件の内容を満たします。AC3.3.4 は出庫予定の数量を返す側（BR22.1）までで、減る計算そのものは U6 です |
| 契約 C0、C4、C5、C8 との突き合わせ | C5 の両端、戻り値、個人情報を返さない決まりは一致。C0 の理由の名前と、C4 の「内容を見ずに」には食い違いがある（上の指摘） | 取り消しの理由の名前と確定の順を直せば、契約と整合します |
| U1 の決まり（4.x、5.x） | 今回は確かめられなかった | U1 のディレクトリは、読む範囲の外のため開いていません。BR18.2 の「U1 の決まり 5.4」、BR18.3 の「5.1」「4.6」「4.7」は、中身を確認できませんでした |

### Summary

取り消しの 1 方向の状態、取り消しの同時操作、出庫予定の両端、個人情報の扱いは、データの制約と合っています。壊せませんでした。Major は 2 件で、期限切れの番号と最初の注文番号の矛盾と、取り消しの理由の名前が契約にないことです。どちらも実装前に直せる範囲なので、READY とします（Major が 2 件以下のため）。
