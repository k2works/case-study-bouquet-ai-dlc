# U3 の論理的な部品

もと: 同じ場所の 5 つの設計の文書、`functional-spec.md`、`contract-summary.md`（K5、K6、K10）、`components.md`。

## 全体

```mermaid
graph TD
    Browser["ブラウザ（この PC）"]
    subgraph App["仕組み（1 つ。U1、U2 と同じ）"]
        Web["staffweb<br/>S2、S3、S3-1、S3-2、S3-3、S3-4、S8 の手元の在庫"]
        Todo["今日の作業の部品<br/>種類の登録、並べて読む、打ち切り"]
        Stock["stockplanning<br/>廃棄、修正、集計、不足、試算"]
        Calc["stockplanning/calculation<br/>保存を知らない計算"]
        Log["operationlog"]
    end
    DB[("PostgreSQL 18")]
    Browser --> Web
    Web --> Todo
    Web --> Stock
    Todo --> Stock
    Stock --> Calc
    Stock --> Log
    App --> DB
```

<!-- Text fallback: ブラウザは staffweb を呼ぶ。staffweb は今日の作業の部品と stockplanning を呼ぶ。今日の作業の部品は stockplanning から不足と期限を読む。stockplanning は保存を知らない計算の部分と operationlog を使う。 -->

## 部品に足すもの

| 部品 | 足す受け持ち | 使う守り |
|---|---|---|
| staffweb | S2、S3-2、S3-3、S3-4 と、S3、S3-1 の廃棄と修正への入口。社内の関門の下に登録 | 社内の関門、合言葉、送信ごとの印 |
| 今日の作業の部品（staffweb の中） | K10 の registerNoticeSource と registerTodayCount。種類ごとに並べて読み、1.5 秒で打ち切る | 打ち切り、失敗の分離 |
| stockplanning | 使い始めの登録、廃棄、修正、廃棄率、listShortages、simulate、期限切れの本数 | 版、単品ごとの順番、1 つの取引 |
| stockplanning/calculation | 不足、発注の最終日、間に合うか、廃棄率の計算 | 保存を知らない（ArchUnit が守る） |
| operationlog | 3 つの操作の種類を足す | 入れる項目の限り（NFR4.8） |

## 失敗の範囲

| 失敗 | 広がる範囲 |
|---|---|
| 今日の作業の 1 つの種類 | その種類だけ |
| 廃棄、修正の取引 | その入荷分だけ。ほかの入荷分と記録は変わらない |
| データベース | 仕組み全体（U1 のまま） |

## 頼り方

staffweb → 今日の作業の部品 → stockplanning → calculation の一方向。U4、U5、U7 は、今日の作業の部品に種類を足し、stockplanning の K5、K6 を呼ぶ。stockplanning は、catalog（単品の読み取り）と operationlog だけを呼ぶ。

## テストの進め方の設計（NFR13.5）

- 失敗するテストを先に書き、通すコードを書き、整える（TDD。チームの進め方）。
- 全体の行の 80% 以上、保存を知らない計算の部分（`stockplanning/calculation`）は 95% 以上を、`./gradlew verify` で確かめる。
- 計算の部分には、不足、発注の最終日、廃棄率の計算を置き、保存や画面を知らない（ArchUnit が守る）。このため、計算の規則は、小さなテストで先に確かめられる。
