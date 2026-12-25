# 動くものの分け方：U5 受注の確認

非機能の設計を、どのコードが受け持つかを決めます。

- 業務の部品と頼る向きは、[部品の一覧](../../../inception/domain-design/components.md)にあります。
- 受け渡しは、[契約](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT5 と CT2 にあります。
- 技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）にあります。
- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。

[U1 の LC1 から LC5](../../u1-walking-skeleton/nfr-design/logical-components.md) から [U4 の LC15 から LC17](../../u4-web-order/nfr-design/logical-components.md) までは、そのまま続きます。番号はその続きです。部品どうしの新しい矢印はありません。StaffUI は、今までどおり Ordering の `application` の窓口だけを使います。Ordering は、今までどおり ProductCatalog の `application` の窓口（`listMaterials`）を使います。

## LC18 U5 で足すものと変えるもの

| まとまり | 足すもの、変えるもの | 受け持つ設計 |
| :--- | :--- | :--- |
| `ordering` の `domain` | 受注を探す条件（仮に `OrderSearch`。範囲、出荷日の始まりと終わり、届け日の読み替え、範囲に入らない日、ページの丸め、1 ページの 50 件を書く唯一の定数と、そこから作る読む行の上限と読み始める位置、並びの向き）。`OrderNumber.parse`（形の確かめ）。`OrderRepository` に、件数、選べる出荷日、1 ページ、1 件と必要な花材の読み取りを足す | PD23、PD24、SD29、SD30、RD40、RD45 |
| `ordering` の `application` | `listOrders` を CT5 の形（OrderQuery、OrderPage）に広げる。`OrderScope` に `PAST`。`getOrder` と OrderDetail。読むだけのひとまとまり | PD23、PD25、SD31、RD41 |
| `ordering` の `infrastructure` | `JdbcOrderRepository` に、PD23 の 3 つの問い合わせと、PD25 の 2 つの読み取りを足す。今の `findShippingFrom` は、`listOrders` の新しい読み方に置き換える | PD23、PD25、SC15、RD45 |
| `staffui` | `OrdersController` で、アドレスの値を型に直す、page を必ず渡す、選んだ日を並びに足す、内容を読む、故障と見つからないときの答え。日付の書き方は今の `DateTexts` | SD29、SD33、OD12、OD13、RD44 |
| 画面のひな型 | `staffui/orders.html` を、選ぶ部品、知らせの場所、入れ替える部分、一覧、ページの移動、内容の場所、0 件の文、故障の形に広げる | RD44、SD32 |
| 全画面用の動きのファイル | 一部の入れ替えに、選択欄を覚える、答えに合わせる、戻す、を足す | PD26、RD42 |
| 最初の状態（`SampleData`） | 過去の架空の受注 3 件 | RD46 |
| 試験用の設定 | `BreakableOrders` と `BreakableCatalog` に、読み取りの故障を足す | RD43 |
| 速さの測り（`bouquet:perf`） | S2 の項目、同時の試験の S2 の操作、過去 5,000 件の測り | PD27、SC14、SC15 |

- 変えないもの：表の形と索引（形の番号 6）、`EntryFilter`、`StaffGateFilter`、`RequestSizeFilter`、`ErrorScreenController`、受け取る側の上限（8 KB）、`pom.xml` のカバレッジの下限
- 部品の境目の検査（ArchUnit）は変えません

## LC19 失敗が広がる範囲

| 止まるもの | 影響 | 影響を受けないもの |
| :--- | :--- | :--- |
| 受注の一覧を読めない | S2 が故障の文と番号だけを示す（500） | 得意先の注文、在庫、在庫推移、花材と花束 |
| 受注 1 件を読めない | S2 の内容の場所だけが故障の文を示す（500）。一覧は示す | 一覧、ほかの画面 |
| 花材の名前を読めない | 内容の場所だけが故障の文を示す（500）。一覧は示す | 一覧、得意先の注文の確認（U4 の故障の文になる） |
| 一部の入れ替えの答えが届かない | 前の一覧と部品の状態が残り、失敗の文を示す | 受け取る側 |
| 画面の動きのファイルが動かない | 「表示する」のボタンとふつうのリンクで、画面全体を開き直す（NFR10.9） | 示す内容 |
| `app.js` の選択欄の動きの誤り | S2 の選択欄が答えと合わなくなる。S3 はラジオボタンとチェックボックスだけなので、処理を分けておけば影響しない（NFR12.15 で確かめる） | 受け取る側の答え |

## LC20 みんなで使うもの

| 対象 | 使う部品 | 決まり |
| :--- | :--- | :--- |
| 受注の表と出荷日の索引 | Ordering の確定（U1、U4）、一覧と内容（U5）、出庫予定（U6）、件数（U3） | 一覧と内容は読むだけで、行を押さえない（SD31）。索引は足さない |
| 一部の入れ替えの仕組み（`app.js`） | S3（U6）、S2（U5） | 選択欄の処理を足すだけで、ラジオボタンとチェックボックスの処理は変えない |
| 故障の記録の書き方（`OperationLog.fault`） | どの画面も | 操作の名前、原因、番号だけを残す |
| 時計（`now`） | どの操作も | 1 回の操作で 1 回だけ読む（U1 の BR9.3） |

## 受け渡しへの追加

ありません。CT5 の `page`、`appliedDeliveryDate`、`appliedShippingDate` は、機能の設計で足してあります。`listOrders` の 1 ページの大きさ（50 件）と、`getOrder` の必要な花材の並びも、CT5 の決まりのとおりです。

## 動かす環境の設計に引き継ぐこと

ありません。U5 は、新しい待ち受け、保存先、外のサービスを足しません。

## 変更の記録

- 2026-12-24 見直し（review-01）を受けて、LC18 の `domain` の行に、1 ページの 50 件を書く場所はこの定数 1 つだけで、上限と位置もそこから作ることを書いた（R-04、Q11）。StaffUI の「51 から 100 件」の文は、`ordering.application` の一覧の答えの型に置く、この定数を指す公開の定数から作る
