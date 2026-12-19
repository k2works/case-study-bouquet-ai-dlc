# U1 の論理的な部品

もと: 同じ場所の 5 つの設計の文書、`functional-spec.md` の「部品の分担」、`contract-summary.md`、`tech-stack-decisions.md`（TD-4）。

## 全体

```mermaid
graph TD
    Browser["ブラウザ（この PC）"]
    Cmd["命令（この PC）"]
    subgraph App["仕組み（1 つ）"]
        Web["staffweb<br/>画面と関門"]
        Cli["cli<br/>命令の受け口"]
        Accounts["accounts"]
        Catalog["catalog"]
        Stock["stockplanning<br/>保存と、計算だけの部分"]
        Log["operationlog"]
        Shared["shared<br/>K1、時計、画面の共通の形"]
    end
    DB[("PostgreSQL 18")]
    Files["動作の記録のファイル"]
    Browser --> Web
    Cmd --> Cli
    Web --> Accounts
    Web --> Catalog
    Web --> Stock
    Cli --> Accounts
    Cli --> Stock
    Cli --> Log
    Accounts --> Log
    Catalog --> Log
    Stock --> Catalog
    App --> DB
    App --> Files
```

<!-- Text fallback: ブラウザは staffweb を、命令は cli を呼ぶ。staffweb は accounts、catalog、stockplanning を呼ぶ。cli は accounts、stockplanning、operationlog を呼ぶ。accounts と catalog は operationlog を、stockplanning は catalog を呼ぶ。どの部品も shared を使う。仕組みは PostgreSQL と、動作の記録のファイルを使う。 -->

## 部品

| 部品 | 受け持ち | 使う守り |
|---|---|---|
| shared | K1 の型、まとめての確定、今日、時計、入力をそろえる処理、伏せ字の型 | 待つ時間の上限 |
| staffweb | 関門、画面、K11 の登録、失敗の画面、見た目のファイル | 宛先、合言葉、ログイン、許し、画面の守り |
| cli | 命令の受け口。仕組みと同じ入れ物を、待ち受けなしで起動する | この PC を使える人だけ |
| accounts | 担当者、ログインの状態、K2、K9 の `changePassword` | 回数、Argon2id |
| catalog | 仕入先、単品、商品、K4 | 版の比べ方、重なりの防止 |
| stockplanning | 在庫と予定、K5、計算、確認用のデータ | 単品の行の順番 |
| operationlog | K3 の `appendEntry` | 足すだけの権限 |

部品は、ほかの部品の表を直接読まず、公開された入口だけを使う。ただし、単品の行を押さえることは catalog の入口が行い、stockplanning はそれを呼ぶ。この入口は U1 の中の追加で、K4 を変えない。頼り方は ArchUnit で確かめる。

## 失敗の広がり

| 失敗する所 | 影響 | 影響しないもの |
|---|---|---|
| 保存場所 | すべての画面と命令 | `/health/live`、失敗の画面 |
| 仕組み | すべての画面 | 保存したデータ、命令 |
| 1 つの要求 | その操作だけ。元に戻る | ほかの人の操作 |
| 1 つの単品を長く押さえる | 同じ単品を変える操作が 5 秒で失敗 | 見ること、ほかの単品 |
| 動作の記録を書けない（空きがない） | 調べる手がかりがなくなる。操作は続ける | 業務の操作。操作の記録は保存場所にある |
| 計算の誤り | 在庫予定の画面 | 基本情報 |

見ることは、押さえることを待たない。

## 共に使うもの

| もの | 使う部品 | 取り合いの防ぎ方 |
|---|---|---|
| 保存場所へのつなぎ 10 本 | すべて | 5 秒で諦める。パスワードの確かめの間も 1 本を使うため、10 人の同時のログインを測って確かめる |
| 単品の行 | catalog、stockplanning | 単品コードの順に押さえる |
| PC のメモリ | 仕組み、保存場所 | 上限を、動かす場所の設計で決める |

## 次の段階で決めること

仕組みと保存場所の動かし方、番号、置き場所、メモリの上限、自動の確認の手順。
