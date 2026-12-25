# 動くものの分け方：U8 電話注文

非機能の設計を、どのコードが受け持つかを決めます。

- 業務の部品と頼る向きは、[部品の一覧](../../../inception/domain-design/components.md)にあります。
- 受け渡しは、[契約](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT4 と CT5 にあります。
- 技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）にあります。
- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。

[U1 の LC1 から LC5](../../u1-walking-skeleton/nfr-design/logical-components.md) から [U7 の LC21 から LC23](../../u7-staff-access/nfr-design/logical-components.md) までは、そのまま続きます。番号はその続きです。部品どうしの新しい矢印はありません。StaffUI は今までどおり Ordering と ProductCatalog に頼り、StorefrontUI には頼りません。

## LC24 U8 で足すものと変えるもの

| まとまり | 足すもの、変えるもの | 受け持つ設計 |
| :--- | :--- | :--- |
| `ordering` の `application` の受注番号の形 | U5 の `OrderNumber.parse` と同じ決まりで、文字が受注番号の形かを答える方法（仮に `OrderNumbers.isWellFormed`。中身は `OrderNumber.parse` に任せる） | SD46 |
| `shared` | `SubmissionKeys`（`storefrontui` から移す。中身は変えない）。`operationlog` の確定の行の経路の引数と、`LogValues.materialId` | SD44、OD17、OD18 |
| `ordering` の `application` | `OrderChannel` に `PHONE("phone")`。`placeOrder` の動きは変えない | SD47 |
| `storefrontui` | `SubmissionKeys` の参照先を shared に変える。確定の記録に `web` を渡す | SD44、OD17 |
| `staffui` | S7 の受け付けの部品（仮に `PhoneOrderController`）、S7 の画面の組み立て（仮に `PhoneOrderScreen`。`getInputRules` を 1 回読む）、欄の表（仮に `PhoneOrderField`）、`PhoneOrderKeyCheck`、`PhoneOrderNotice`。`OrdersController` の知らせと目印、読めないときの文。`StaffAddresses` に S7 の 4 つのアドレス | PD32、PD33、SD44 から SD48、RD58、RD59 |
| 画面のひな型 | S7 の入力の画面と確認の画面（スタッフ用の共通の部品を使う）。S2 の知らせ、目印の札、S2 の「電話の注文を入力する」 | SD45、RD59、RD62 |
| 全画面用の動きのファイル | `data-adds-history` の画面で、たどった先のアドレスを `pushState` に使う。`data-drop-address-values` の手順 | RD60 |
| `inventory`、`productcatalog` の記録を書くところ | 花材の番号を `LogValues.materialId` を通して書く（`OperationLog` の中で通すので、呼ぶ側は変えない） | OD18 |
| 試験 | S7 と C2 の属性を比べる画面の試験、入力の例の表の S7 での読み込み、`PerfSeed` の電話の受注 100 件、電話の注文の速さの測り、`ConcurrentUsePerf` の直し、jar の中身の確かめ | PD36、SC19、SD45、RD58、RD61 |

- 変えないもの：表の形と索引（形の番号 6）、`pom.xml` のカバレッジの下限、CT4 と CT5 の操作と答え、`EntryTestApp` の `Probes` の部品、Ordering の業務の規則
- 部品の境目の検査（ArchUnit）は変えません

## LC25 失敗が広がる範囲

| 止まるもの | 影響 | 影響を受けないもの |
| :--- | :--- | :--- |
| 「出す」の花束を読めない | S7 を開けない。故障の文と番号を示す | S2、WEB の注文の受注 |
| 確定の保存に失敗 | 電話の注文が受け付けられない。入力は確認の画面に残る | すでにある受注、WEB の注文 |
| 受け付けたあとに S2 の一覧か内容を読めない | 内容は示せないが、受注番号と「入力し直さないでください」を示す | できた受注 |
| 受注番号の行の押さえを待ちすぎる | 「保存できなかった」の画面（500）と故障の行になる。入力は確認の画面に残り、同じ印で押し直せる（Q12） | 受注の数（重ならない） |
| 全画面用の動きのファイルが動かない | 画面での確かめと知らせの値を除くことが動かない。受け取る側の確かめと受け付けは働く | 受注、知らせ |

## LC26 みんなで使うもの

| もの | 使う部品 | 守り方 |
| :--- | :--- | :--- |
| `orders` の表と受注番号の行 | Ordering だけ | 書き込みは `placeOrder` のひとまとまりの中だけ。押さえる順番は WEB と同じ（SC19） |
| `shared.SubmissionKeys` | StorefrontUI と StaffUI | 状態を持たない。乱数は `SecureRandom` |
| `OperationLog` | すべての部品 | 経路は確定の操作だけが渡す（OD17） |
| 全画面用の動きのファイル | スタッフ用と得意先用のすべての画面 | 足す手順は印のある画面だけで動く（RD60） |

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | LC25 の混み合いの行を、今のコードの動きに直した。LC24 に受注番号の形を答える方法を足した | 見直し（review-01）の R-01、R-05。Q12、Q13 |
