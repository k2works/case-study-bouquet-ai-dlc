# 動くものの分け方：U4 WEB 注文

非機能の設計を、どのコードが受け持つかを決めます。

- 業務の部品と頼る向きは、[部品の一覧](../../../inception/domain-design/components.md)にあります。
- 受け渡しは、[契約](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT4 にあります。
- 技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）にあります。
- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。

[U1 の LC1 から LC5](../../u1-walking-skeleton/nfr-design/logical-components.md) から [U3 の LC12 から LC14](../../u3-catalog/nfr-design/logical-components.md) までは、そのまま続きます。番号はその続きです。部品どうしの新しい矢印はありません。StorefrontUI は、今までどおり Ordering と ProductCatalog の `application` の窓口だけを使い、Ordering の操作が 1 つ（`getInputRules`）と、`placed` の任意の項目が 1 つ（`resent`）増えるだけです。

## LC15 U4 で足すものと変えるもの

| まとまり | 足すもの、変えるもの | 受け持つ設計 |
| :--- | :--- | :--- |
| `ordering` の `domain` | 注文の入力の決まり（仮に `OrderInputRules`。FieldRule の値、欄の形ごとの確かめ）。`OrderText` の前後の空白を White_Space に広げる | SD23、PD18、RD38 |
| `ordering` の `application` | `getInputRules`、FieldRule の型。`checkOrder` と `placeOrder` で同じ確かめを呼ぶ。確定の確かめ直しの場所。`PlacementResult.Placed` に `resent` を足す | SD23、PD20、RD32、OD11 |
| `shared` | FieldError の種類に `BAD_FORMAT` を足す。`OperationLog` に、確定の断り（花束の番号を決まった形で確かめ、合わなければ `unreadable`）、確定に時間がかかった、送り直しの印の書き方を足す | SD23、SD28、OD9、OD10、OD11 |
| `storefrontui` | 欄ごとの誤りの文の表、C2 に決まりと文の属性を書き出す、戻る操作（`/order/edit`、`purpose`）、確定の答えごとの画面、確定の時間を測る、届け日の範囲の確かめ（BR24.6）、`resent` と `differsFromAccepted` から記録の印を書く | SD25、SD26、RD35、RD37、OD8、OD10、OD11 |
| 画面のひな型 | C2 の属性、誤りの文の要素の `data-error-kind`、C3 の 2 つのフォームと `data-sending-group`、断りの画面、操作の場所（`storefrontui/parts` に、移すかを引数で受け取る誤りの一覧を置く） | SD24、SD26、RD37 |
| 全画面用の動きのファイル | 画面での確かめ、送るまとまり、`pageshow` で戻す | PD19、RD37、TSD-11 |
| 見た目のファイル | 長い文字の折り返し、quoteChanged の前と今 | RD37 |
| 試験の資料と試験用の設定 | 入力の例の表（`order-input-examples.json`）、壊せる受注の保存先、壊せる商品の窓口 | SD24、RD36 |
| 速さの測り（`bouquet:perf`） | 注文の項目、上限いっぱいの受注 1,000 件 | PD22、SC13 |

- 変えないもの：表の形（形の番号 6）、押さえる順番（U3 の RD23）、`shared` の `InputText`、送れる量（`RequestSizeFilter`）、控えに残させない設定（`EntryFilter`）
- 部品の境目の検査（ArchUnit）は変えません

## LC16 失敗が広がる範囲

| 止まるもの | 影響 | 影響を受けないもの |
| :--- | :--- | :--- |
| 花束が読めない | 商品一覧、確認、確定、戻る操作が故障の文を示す。入力は残る | スタッフの画面の受注一覧、在庫、在庫推移 |
| 受注を保存できない | 確定が故障の文を示す。入力は残る | 確認、戻る操作、スタッフの画面 |
| 番号の行で待つ | 同時の確定が 1 件ずつ進む | 確認、戻る操作、スタッフの画面 |
| 画面の動きのファイルが動かない | 画面での確かめと、送っている間の文がなくなる。受け取る側の確かめで同じ文が出て、注文は最後までできる（NFR10.7） | 受け取る側の確かめ |
| 画面と受け取る側の決まりがずれる | 画面で通って受け取る側で断られるか、その逆。受け取る側の答えが正（TSD-12） | 受注の正しさ |

## LC17 みんなで使うもの

| 対象 | 使う部品 | 決まり |
| :--- | :--- | :--- |
| 注文の入力の決まり | Ordering（U4、U8）、StorefrontUI（属性として） | 決まりの値は Ordering だけに書く。U8 の電話注文も同じものを使う |
| 押さえる順番 | Ordering、ProductCatalog、CatalogRemoval、Inventory | U3 の RD23 のまま |
| 入力の例の表 | Ordering の試験、StorefrontUI の試験、画面の試験 | 1 つのファイルだけを正とする（SD24） |
| 答えを待つ 10 秒 | 全画面用の動きのファイル、確定の時間の記録 | 2 か所で同じ値にする（OD10） |

## 受け渡しへの追加

CT4 の `placeOrder` の `placed` に、任意の項目 `resent`（since U4）を足しました（Q7）。同じ submissionKey の受注を見つけて返したとき「はい」になり、新しい受注のときは付きません。任意の項目を足す「足す変更」なので、[受け渡し](../../../inception/contract-design/contract-summary.md)の CT4 の決まりの終わりに書き足し、コードと同じ変更で直します。使う側は、知らない項目を無視します。

ほかは足していません。`getInputRules` と FieldRule は、機能の設計で CT4 に足してあります。`purpose` と `data-*` の属性は、StorefrontUI の中だけの決まりです。

## 動かす環境の設計に引き継ぐこと

ありません。U4 は、新しい待ち受け、保存先、外のサービスを足しません。
