# 動くものの分け方：U3 花材と花束

非機能の設計を、どのコードが受け持つかを決めます。

- 業務の部品と頼る向きは、[部品の一覧](../../../inception/domain-design/components.md)にあります。
- 受け渡しは、[契約](../../../inception/contract-design/contract-summary.md)（contract-summary）にあります。
- 技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）にあります。
- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。

[U1 の LC1 から LC5](../../u1-walking-skeleton/nfr-design/logical-components.md)、[U2 の LC6 から LC8](../../u2-inventory/nfr-design/logical-components.md)、[U6 の LC9 から LC11](../../u6-projection/nfr-design/logical-components.md) は、そのまま続きます。番号はその続きです。部品どうしの新しい矢印はありません。Inventory と Ordering は、すでに ProductCatalog に頼っており、その操作が 2 つ増えるだけです。

2026-12-23 依頼者の指示で変更：測った値 プログレッシブの JPEG 5,000 万画素 173.5 MB、1,200 万画素 61.4 MB、2,000 万画素 80.5 MB。LC12 の `productcatalog` の `domain` に、プログレッシブの JPEG の画素数の上限（1,200 万画素）を受け持つことを足した。LC14 の 1 件 64 MB は変えていない。

2026-12-25 Build and Test の戻し（NFR2.9）で変更：1 枚あたりのメモリーが全体の測りで 64.8 MB になり、64 MB の基準を超えたため、プログレッシブの JPEG の画素数の上限を 1,200 万画素（12,000,000）から 1,000 万画素（10,000,000）に下げた。基準の 64 MB、5 MB、ふつうの形式の 5,000 万画素は変えていない。2026-12-23 の記録（案 A、測った値）は、そのときの決定として残す。

## LC12 U3 で足すものと変えるもの

| まとまり | 足すもの、変えるもの | 受け持つ設計 |
| :--- | :--- | :--- |
| `productcatalog` の `domain` | 名前、価格、構成、写真の説明の決まり。形式ごとの写真の確かめ（JPEG とプログレッシブの JPEG の画素数の上限、PNG の CRC、WebP の組み立て） | SD19、PD14、SC8 |
| `productcatalog` の `application` | 直す操作、`checkPhoto`、`lockMaterials`、`lockBouquet`、読み解きの席（2 つ） | RD23、RD24、RD26、RD27、SC7 |
| `productcatalog` の `infrastructure` | 写真の表、行を押さえる読み方、名前の重なりの読み替え | RD26、SC10 |
| `catalogremoval`（名前は Code Generation で決める） | 確かめるだけの操作と削除。1 つのひとまとまり | RD25 |
| `inventory` の `application` | 4 つの操作の始めに `lockMaterials`。花材があるかの確かめを、押さえたあとへ動かす | RD24 |
| `ordering` の `application` | 確定で、番号の行のあとに `lockBouquet` と `lockMaterials` | RD23、RD24 |
| `staffui` | S5、S6、写真の 3 つのスタッフ用のアドレス、預かった写真の入れ物 | SD16、SD18、SD21、SC9 |
| `storefrontui` | C1 の写真、得意先用の写真のアドレス | SD16、PD13、PD15 |
| `gateway` | アドレスごとの送れる量 | SD17 |
| `shared` の記録 | 保存と削除の書き方、断りの理由 `photoBusy` | OD6、OD7 |
| `bootstrap` | 形の番号 6、形の番号 5 からの移し替え（控えの書き切りと元に戻すこと、控えを消すことを含む）、写真の表、名前の制約、送り直しの印の列、Web の受け付けが止まったあとに詰める、作り直しの組み立てにひとまとまりの仕組みを入れる、作り直しの前に控えを消し最後に詰める、架空の写真 | RD24、RD27、RD29、SC10、SD22 |
| 画面のひな型、動きのファイル、見た目のファイル | 写真の欄、画面での確かめ、写真の送り方、確認の窓 | SD18、SD20、RD30 |
| 速さの測り（`bouquet:perf`） | 写真の項目、メモリーの測りの別の処理 | PD17、SC8 |

- `lockMaterials` と `lockBouquet` は、ひとまとまりの中でだけ動き、ないと誤りにします（RD24）
- 部品の境目の検査（ArchUnit）は変えません。Inventory と Ordering は、今までどおり ProductCatalog の `application` の窓口だけを使います

## LC13 失敗が広がる範囲

| 止まるもの | 影響 | 影響を受けないもの |
| :--- | :--- | :--- |
| 写真の読み解きが混み合う | 写真の預けと花束の保存が `busy` になる | 花材の保存、注文、在庫、在庫推移 |
| 行を押さえて待つ | 同じ花材か花束を指す操作だけ | ほかの花材と花束の操作 |
| 写真のアドレスが開けない | その写真だけ。写真の代わりの文が示される | 一覧、注文、保存 |
| 画面の動きのファイルが動かない | 写真の欄（スクリプトを有効にするように示す） | 写真のほかの登録と変更 |
| メモリーが足りない | アプリ全体が止まるおそれ。SC7 と SC8 で防ぐ | — |

## LC14 みんなで使うもの

| 対象 | 使う部品 | 決まり |
| :--- | :--- | :--- |
| 押さえる順番 | ProductCatalog、CatalogRemoval、Inventory、Ordering | RD23 の順だけを使う。新しい操作で行を押さえるときも、この順の一部にする |
| 読み解きの席（2 つ） | `checkPhoto`、`registerBouquet`、`updateBouquet` | ほかの処理には使わない |
| 保存先とのつなぎ（10 本） | 全部 | 読み解きはつなぎを持たずに行う（PD16） |
| アプリのメモリー（512 MB） | 全部 | 写真の読み解きは 2 件で 128 MB まで。預かりはログイン中の状態ごとに 5 MB まで |

## 直したこと（Code Generation）

作る中で、次のところを直しました。最後の承認で、依頼者に確かめてもらいます。

| 対象 | 直したこと | 理由 |
| :--- | :--- | :--- |
| SC8、SD19、PD14、PD17 | プログレッシブの JPEG の画素数の上限を 1,200 万画素にした。測り直した増え方は 60.8 MB | 2026-12-23 依頼者の指示。5,000 万画素で 173.5 MB になり、64 MB を超えたため |
| RD23 の締め切り | 「始めから 2 秒後」を、押さえる行の数で 2 秒を分け、1 行ごとに `FOR UPDATE WAIT` に渡す形にした。合計は 2 秒を超えない | 業務の部品は時計を読めないため |
| RD23 の待ちきれ | H2 の問い合わせの時間切れを、保存先で行の待ちきれに読み替える | 業務の部品が `busy` と見分けるため |
| RD29 のファイルの鍵 | 元のファイルが開かれていないかの確かめは、ファイルを書き換える前だけにした | 形の番号を読むだけのときに確かめると、同じ処理の中の試験の組み立てとぶつかるため |
| LC12 の部品の境目 | 新しい部品 `catalogremoval` を部品の境目の検査に足し、`staffui` から頼れるようにした。ほかの矢印は変えていない | Code Generation の Q2 |

## 受け渡しへの追加

CT3 に、`lockMaterials` と `lockBouquet`（since U3）を追加として書きました。今ある操作と項目は変えていません。

## 動かす環境の設計に引き継ぐこと

- コマンド、待ち受ける番号、ファイルの場所は変わりません
- 変わるのは次の 3 つです。どれもアプリと運用のタスクの中で変えます
  - 表の形の番号 6、起動のときの形の番号 5 からの移し替え、作り直しで入る架空の写真
  - 止めるときにデータのファイルを詰めること
  - `bouquet:perf` の項目と、メモリーの測りの別の処理
