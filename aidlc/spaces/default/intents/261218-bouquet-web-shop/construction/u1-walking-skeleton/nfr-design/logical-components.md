# 動くものの分け方：U1 細く通す

非機能の設計を、どのコードが受け持つかを決めます。業務の部品と頼る向きは[部品の一覧](../../../inception/domain-design/components.md)、受け渡しは[契約](../../../inception/contract-design/contract-summary.md)（contract-summary）が正本です。技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）にあります。

## LC1 全体

```mermaid
flowchart LR
    B[ブラウザー] -->|127.0.0.1 だけ| G[入り口]
    G --> SF[StorefrontUI]
    G --> ST[StaffUI]
    CLI[管理用のコマンド] --> SA[StaffAccess]
    ST --> SA
    SF --> OR[Ordering]
    SF --> PC[ProductCatalog]
    ST --> OR
    ST --> PC
    ST --> IN[Inventory]
    ST --> IP[InventoryProjection]
    OR --> PC
    IN --> PC
    IP --> PC
    IP --> OR
    IP --> IN
    OR --> DB[(H2 のファイル)]
    PC --> DB
    IN --> DB
    SA --> DB
```

ブラウザーからの操作は、必ず「入り口」を通ります。入り口は、量、操作の確かめの値、ログイン中かを調べ、得意先用かスタッフ用の画面に渡します。画面は業務の部品を呼び、データを持つ 4 つの部品だけが H2 のファイルを読み書きします。管理用のコマンドは、アプリを止めている間に StaffAccess を直接使います。

## LC2 コードのまとまり（NFR12.3、Q4）

Maven のまとまりは 1 つです。`apps/bouquet/` の中を、部品ごとに分けます。

| まとまり | 中身 |
| :--- | :--- |
| `productcatalog`、`ordering`、`inventory`、`staffaccess` | `domain`（業務の規則）、`application`（操作の手順と、ほかの部品に見せる形）、`infrastructure`（SQL） |
| `inventoryprojection` | `domain`、`application`。保存するものがないので `infrastructure` はない |
| `storefrontui`、`staffui` | 画面の受け付け、画面に渡す値。ひな型は部品ごとに分ける |
| `gateway` | 入り口（SD1、SD3、SD4、SD5） |
| `shared` | CT1 の型、日本時間の時計、記録の部品（OD2） |
| `bootstrap` | 起動、設定の確かめ、管理用のコマンド、作り直し |

`CatalogRemoval` は U3 で足します。

ArchUnit で、次を確かめます。

1. 部品どうしの呼び出しは、LC1 の矢印の向きだけ
2. ほかの部品から使えるのは `application` だけ。`domain` と `infrastructure` は見えない
3. `domain` は、Spring、SQL、画面、時計を使わない
4. SQL は `infrastructure` だけにある。`bootstrap` の、表を作る部分と作り直しは除く
5. 時計を読むのは、画面の部品と `bootstrap` だけ
6. 記録の道具を直接使うのは `shared` の記録の部品だけ

`gateway` から `staffaccess` を呼ぶことは、StaffUI の入り口の確かめ（ADR-009）の一部とみなします。`shared` は、どの部品からも使えますが、業務の部品を使いません。

## LC3 失敗が広がる範囲

| 止まるもの | 影響 | 影響を受けないもの |
| :--- | :--- | :--- |
| アプリ | すべての画面 | 保存した内容（RD4） |
| H2 のファイル | 開く操作と保存のすべて。画面は故障を示す | 見た目と動きのファイル |
| 1 つの操作の例外 | その操作だけ。書きかけは取り消す（RD1） | ほかの人の操作 |
| 番号の行の待ち | 新しい注文の確定だけ。3 秒で故障を示す | 画面を開く操作、在庫の保存 |
| 記録のファイルに書けない | 記録だけ。業務の操作は続ける | すべての画面 |

1 つのアプリなので、部品ごとに止まる範囲を分ける仕組みは作りません。

## LC4 みんなで使うもの

| 対象 | 使う部品 | 決まり |
| :--- | :--- | :--- |
| H2 のファイル | データを持つ 4 つの部品 | 表は部品ごとに持ち、ほかの部品の表を SQL で読まない。部品をまたぐ参照の制約は付けず、番号だけを持つ |
| つなぎ（10 本） | 同じ | 待つ時間は最大 3 秒（PD4） |
| 番号の行 | Ordering | 確定だけが押さえる（RD2） |
| 表の形の番号 | `bootstrap` | 作り直しの最後に書く（RD6） |

部品をまたぐ参照がないことは、呼ばれる部品に確かめて守ります（在庫の保存の前の `materialNotFound` など）。削除と重なる場合の守り方は、削除を作る U3 で決めます。

## LC5 検査をまとめて動かす（NFR12.1、NFR12.2、NFR12.4）

1 つの Maven のコマンドで、書き方の検査、業務の規則の試験、保存の試験、部品の境目の検査、画面の試験、カバレッジの下限、組み立てを順に行い、1 つでも失敗したら止まります。

- カバレッジの対象は `apps/bouquet/` の Java のコードだけとし、`ops/scripts/` は含めない
- 90% の対象は、各部品の `domain` とする。全体は 80% とする
- 速さ（PD5、SC3）と、強制で終わらせる試験の 10 回の繰り返しは、別のコマンドに分ける。ふだんの検査では、強制で終わらせる試験を受注と在庫で 1 回ずつ行う
- 画面の試験は、試験用の別のファイルと、空いている番号を使う。ふだん使うデータに触れない

## 動かす環境の設計に引き継ぐこと

H2 と記録のファイルの場所、待ち受ける番号、店の連絡先の設定の渡し方、起動、登録、作り直し、検査のコマンドの形。
