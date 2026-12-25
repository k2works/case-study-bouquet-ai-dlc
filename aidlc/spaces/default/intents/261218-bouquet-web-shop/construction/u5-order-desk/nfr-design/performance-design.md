# 速さの設計：U5 受注の確認

[速さの要件](../nfr-requirements/performance-requirements.md)（performance-requirements）をどう満たすかを決めます。

- 技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）にあります。
- 受け渡しは[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT5 と CT2 にあります。
- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。
- [U1 の PD1 から PD4](../../u1-walking-skeleton/nfr-design/performance-design.md) から [U4 の PD18 から PD22](../../u4-web-order/nfr-design/performance-design.md) までは、そのまま続きます。番号はその続きです。

## PD23 一覧は 3 つの問い合わせで読む（NFR1.17、NFR1.18、NFR2.16、NFR2.18）

1 回の一覧（`listOrders`）は、保存先に次の 3 つを問い合わせます（Q1）。

| 順 | 問い合わせ | 読む行 |
| :--- | :--- | :--- |
| 1 | 範囲と絞り込みに合う受注の `COUNT(*)` | 1 行（件数） |
| 2 | 範囲に合う出荷日の `SELECT DISTINCT shipping_date`（範囲の向きに並べる） | 出荷日の種類の数だけ |
| 3 | 範囲と絞り込みに合う受注を、決まりの順に並べて `LIMIT 50 OFFSET (page − 1) × 50`（50 は LC18 の定数 1 つから作り、引数で渡す。SC15） | 50 行まで |

- 範囲は、出荷日の範囲（今日以降は `shipping_date >= 今日`、過去は `shipping_date < 今日`）に直してから渡します。届け日の絞り込みは、前日の出荷日の等しさに直します（PD24）。そのため、どの問い合わせも出荷日の索引（U1 の PD1 の `orders_shipping_date`）が使えます
- ページの番号は、1 の件数で丸めてから 3 に使います（BR29.5）
- 2 は、もう一方の絞り込みに左右されないので、絞り込みを付けずに範囲だけで読みます（BR29.4）
- 並びは、今日以降が `shipping_date, ordered_at, LENGTH(order_number), order_number`（U1 のまま）、過去が `shipping_date DESC, ordered_at, LENGTH(order_number), order_number` です（BR29.2）
- 表の形と索引は変えません（NFR13.10）。過去 5,000 件で OFFSET が遅いときの扱いは、SC15 にあります

## PD24 決まりは保存先を読む前に計算する（NFR1.17、NFR12.14）

- 受注を探す条件の決まり（LC18 の仮に `OrderSearch`）は、範囲、届け日の読み替え、範囲に入らない日、並びの向きを、保存先を読まずに計算します（Q4）
- 受け取る側の 1 秒の多くは、PD23 の 3 つの問い合わせに使えます

## PD25 内容は 3 つの読み取りで作る（NFR1.18、NFR1.20）

`getOrder` は、次の 3 つを読みます（Q3）。

- 受注の表：主キー（受注番号）で 1 行
- 必要な花材の表：受注番号で読む（主キーの先頭なので、索引が使える）
- 花材の名前：ProductCatalog の `listMaterials` を 1 回だけ呼ぶ（花材は 100 種類まで）

内容を開いた S2 は、一覧の 3 つの問い合わせと合わせて、保存先を 6 回読みます。形の合わない受注番号は、保存先を読まずに見つからない扱いにします（SD30）。

## PD26 画面は答えの部分だけを入れ替える（NFR1.18）

- 一部の入れ替えは、U6 の仕組み（`app.js` の `replacePart`）を使います。答えは S2 全体の HTML ですが、ブラウザーは入れ替える部分だけを差し込みます（Q5）
- 選択欄は、要素を置き換えず、`option` を写すだけにします。選択欄の並びは出荷日の種類の数（今日以降の測りのデータで 30 前後）なので、写す時間は短い見込みです

## PD27 測る項目（NFR1.17 から NFR1.20、NFR2.18）

U4 の PD22 の測り（`OrderSpeedPerf` など）に、S2 の項目を足します（名前は Code Generation で決める。仮に `OrderDeskSpeedPerf`）。

| 項目 | 測るところ | 回数 |
| :--- | :--- | :--- |
| S2 を開く（今日以降の 1 ページ目、16 ページ目、過去の 1 ページ目、内容を開いた S2） | 開く操作から、表と選択欄と件数の文が操作できるまで | 20 回ずつ |
| 一部の入れ替え（範囲、届け日、出荷日、ページの移動 2 通り、受注番号、「絞り込みを解く」） | 選んでから、入れ替えた部分と選択欄と件数の文が見えるまで | 20 回ずつ |
| JavaScript を止めたとき（「表示する」、受注番号、ページの移動） | 押してから S2 全体が操作できるまで | 20 回ずつ |
| 故障と見つからないとき（一覧、内容の受注、内容の花材の名前、404） | 開く操作か受注番号を押してから、文と番号が見えるまで | 20 回ずつ |
| 過去 5,000 件（過去の 1 ページ目と最後のページ） | 開く操作から操作できるまで | 20 回ずつ。データは SC15 のとおりで、ほかの測りとは別の起動で測る |

測る時間は、Playwright で、操作の直前から、見える条件が満たされるまでを測ります。U4 の PD22 と同じ書き方で、結果の表に残します。

## 変更の記録

- 2026-12-24 見直し（review-01）を受けて、PD23 の問い合わせ 3 の 50 は、LC18 の定数 1 つから作って引数で渡すと書き足した（R-04、Q11）
