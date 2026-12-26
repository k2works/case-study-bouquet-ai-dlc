## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23T01:20:30Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-design/reliability-design.md > 取り消しの順番、表の手順 | 今の `V3__ordering.sql` の `ordering.customer_order` には、`cancelled_at`、`cancelled_by_staff_id`、`cancelled_by_name` の列がありません。`entities.md` は「新しい項目ではない」と書いていますが、実際の表にはありません。表の手順 V6 の一覧（一意の制約、整合の制約、索引）には列を足す手順がなく、整合の制約も更新の命令も、存在しない列を前提にしています。また、更新の命令は `status = '受注済'` と `'取消'` という日本語の値を直接書いています。今の表の制約は `ACCEPTED` と `CANCELLED` だけを許すので、この形では 0 行にしかならないか、制約違反になります。 | V6 の手順に、取り消しの 3 つの列を足す（すべて null 可）ことを明記する。更新の命令と整合の制約は、保存している値（`ACCEPTED`、`CANCELLED`）で書く。画面の名前（受注済、取消）は表示のためだけとする。NFR8.35 のテストに、列の追加を含めて確かめる。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-design/reliability-design.md > 確定の順番 | 確定の書き込みは `insert … on conflict do nothing` で書くと決めていますが、今の `CustomerOrderRepository` は Spring Data JDBC の `save` だけで、この形は書けません。受注番号の採番（`@Sequence`）と構成の行の書き込みも、新しい書き込みでは手で行う必要があります。この置き換えが設計に書かれていません。 | 確定の受注の書き込みを `JdbcClient` で行い、`save` を使わないことを書く。番号は `nextval` で付け、衝突で欠番になってよいこと（U1 の決まり 4.7）も添える。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-design/reliability-design.md > 確定の順番（同じ番号の受注を先に探す） | 同じ番号の受注を探す段階が、今のコードにある確定用の番号の文字の確かめ（`hasBrokenCharacter`）より先になっています。確かめが残るか書かれていません。NUL などを含む値をそのまま問い合わせに渡すと、断りではなく故障（`failed`）になります。 | 受注を探す前に、確定用の番号の文字と長さの確かめを置くと書く。形が違うときは `INVALID_INPUT`（`submissionKey` の FORMAT）にする。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-design/security-design.md > 個人情報と応答（Cache-Control） | 今の `ResponseHeaders` は、見つかった静的ファイル以外のすべての応答に `Cache-Control: no-store` を付けています。「U4 が加える応答に付ける。応答の部品に画面の組ごとの設定を足す」は、すでにある仕組みと重なり、画面ごとの許可の一覧を新しく持つことになります。新しい画面を足し忘れたときに、付かない危険が増えます。 | 画面ごとの設定は足さず、全体の設定が U4 の応答（確定、取り消し、確認の画面を含む）にも付くことを、テストで確かめると書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-design/scalability-design.md > 古い確定用の番号の削除 ほか | 削除の件数のログについて、`scalability-design.md` は「ログに 1 行で残す」、`observability-design.md` は「0 のときは書かない」としていて、食い違っています。また、確定の問い合わせの回数の表には、確定用の番号の記録の読み取りと、注文した人の連絡先の読み取りが入っていません。 | ログの書き方を 1 つにそろえる（0 のときは書かない）。確定の問い合わせの回数の表に、読み取りの 2 つを足す。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-design/performance-design.md > 一覧の作り方 | 全件数とページを「同じ保存のまとまりの中で読む」としていますが、READ COMMITTED では、中の 2 つの問い合わせの間の追加は見えます。ページが全ページ数より大きいときに最後のページへ直す決まり（BR19.3）には、全件数を先に読んでからページを決める順が必要ですが、その順が書かれていません。条件ごとに問い合わせを組み立てる形も、値を束縛する（文字をつなげない）と書かれていません。 | 全件数、ページの補正、ページの問い合わせの順を書く。同じまとまりの中で読むことは一貫した読み取りを保証しない、と書き直す。条件の値は束縛変数で渡すと書く。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/nfr-design/observability-design.md > 書く時点 | 受注と取り消しのログは「保存のまとまりが終わった後」に書くとしていますが、`Entrance` には保存後に呼ぶ口がありません。U3 の `ProductChanges` のように、`Result` を受け取った後の `map` で書く形が要ります。`EventLog` の項目を「文字を渡せない型」に絞る方法も、今の `String` を取る形を残すか書かれていません。 | 保存後のログは、結果を受け取った後に書く形で行うと書く。`EventLog` の U4 の行は、数と名前の型だけを受け取る専用の関数にすると書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability.json の対応先の確認 | `nfr-requirements` の 51 件の NFR は、すべて `coverage` に載っています。対応先の 5 つの設計文書と節は実在します。 | 欠けはありません。NFR8.22 と NFR10.3 は N/A で、理由が書かれています。 |
| 今のコードとの突き合わせ（`Entrance`、`CustomerOrderRepository`、`V3__ordering.sql`、`ResponseHeaders`、`CatalogParts`） | `Entrance` の 2 段の作りと、断りでの巻き戻し（操作者の確認の直後まで）は、設計の主張と合います。表の定義は、取り消しの列と状態の値の点で、設計と合いません。 | 上の Major と Minor に記録しました。 |
| 検証ツール（ステージ定義のもの）の実行 | 実行していません。この依頼のレビューの範囲は、設計の文書と今のコードの読み取りです。 | 結果の裏づけがない指摘はありません。 |

### Summary

確定の再送（`on conflict do nothing` と読み直し）、取り消しの 1 回の更新と 0 行のあとの読み直し、番号の期限の確かめの順、出庫予定の両端は、READ COMMITTED でも成り立ち、機能設計の決まり（BR17〜BR23）とも矛盾しません。主な問題は、取り消しの列と状態の値が今の表の定義と合わない 1 点（Major）で、V6 に列の追加と保存する値での書き方を足せば直ります。ほかは Minor で、READY とします。
