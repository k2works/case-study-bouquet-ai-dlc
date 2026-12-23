# U2 の論理的な部品

もと: 同じ場所の 5 つの設計の文書、`functional-spec.md` の「部品の分担」、`contract-summary.md`、`tech-stack-decisions.md`。

## 全体

```mermaid
graph TD
    Browser["ブラウザ（この PC）"]
    subgraph App["仕組み（1 つ。U1 と同じ）"]
        Web["staffweb<br/>S8、S10、S11、管理者の関門"]
        Accounts["accounts<br/>担当者の操作"]
        Catalog["catalog<br/>停止、削除、店の連絡先"]
        Photo["catalog の中の写真の部分<br/>確かめ、縮小、置き場所、片付け"]
        Stock["stockplanning"]
        Log["operationlog<br/>探す"]
    end
    DB[("PostgreSQL 18")]
    Store["写真の置き場所"]
    Browser --> Web
    Web --> Accounts
    Web --> Catalog
    Web --> Stock
    Web --> Log
    Catalog --> Photo
    Photo --> Store
    Accounts --> Log
    Catalog --> Log
    Stock --> Catalog
    App --> DB
```

<!-- Text fallback: ブラウザは staffweb を呼ぶ。staffweb は accounts、catalog、stockplanning、operationlog を呼ぶ。catalog は中の写真の部分を使い、写真の部分だけが写真の置き場所に触る。accounts と catalog は operationlog を、stockplanning は catalog を呼ぶ。仕組みは PostgreSQL を使う。 -->

## 部品に足すもの

| 部品 | 足す受け持ち | 使う守り |
|---|---|---|
| staffweb | S8 の停止、削除、写真、店の連絡先。S10、S11。`/staff-members` の関門。小窓。操作の種類の名前の登録（`registerOperationKind`） | 入口ごとの大きさの上限、合言葉、管理者の確かめ |
| accounts | 担当者の一覧、登録、変更、停止、解除、`issueTemporaryPassword` | 全体で 1 つの鍵、版 |
| catalog | 停止、解除、削除、`listOrderableProducts`、`getShopContact` | 押さえる順番、版 |
| catalog の写真の部分 | 受け取った中身から写真を作る、置く、読む、片付ける | 1 つずつの処理、画素の上限 |
| operationlog | `searchEntries` | 見るだけの権限 |

写真の部分は、catalog のパッケージの中に置き、外からは catalog の入口だけで使う。操作の種類の名前は、画面の言葉なので staffweb が持つ。operationlog は、種類の名前の意味を知らない。

## 失敗の広がり

| 失敗する所 | 影響 | 影響しないもの |
|---|---|---|
| 写真の置き場所 | 写真を選んだ保存、写真の表示、片付け | ほかのすべて |
| 写真の処理が混む | 写真を選んだ保存が 10 秒で失敗 | ほかの保存。保存場所へのつなぎを使わずに待つため |
| 写真の処理のメモリ | 上限の中に収める。足りなければ仕組みが終わり、入れ物の外からは `./bouquet start` で戻す | 保存したデータ |
| 管理者の操作の鍵 | ほかの管理者の操作が待つ。5 秒で失敗 | ログイン、基本情報 |
| 片付けの失敗 | 消えるのが 1 日遅れる | すべての画面 |

## 共に使うもの

| もの | 使う部品 | 取り合いの防ぎ方 |
|---|---|---|
| 基本情報の行 | catalog、stockplanning | 仕入先、単品、商品の順に押さえる |
| 仕組みのメモリ | 写真の処理、ほかのすべて | 写真は 1 枚ずつ、間引いて広げる |
| パスワードの計算の同時の数 4 | ログイン、担当者の操作 | U1 の仕組みのまま |

## 次の段階で決めること

写真の置き場所の形と、入れ物のメモリの上限。JPEG の読み方によっては、Java の外のメモリも 300 MB ほど使うため、今の 1 GB を見直す。
