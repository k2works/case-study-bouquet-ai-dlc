# U3 が扱う情報

前提とした文書: `unit-of-work.md`（U3）、`unit-of-work-story-map.md`、`components.md`（情報の持ち主）、`contract-summary.md`（K5、K6）、`requirements.md`（FR4、FR9、FR13）、`functional-design-questions.md`（Q1 から Q5 の回答）、Unit ① の `entities.md`。

U3 は、入荷分（StockLot）と在庫の増減（StockChange）を新しく作らない。Unit ① が作った形のまま、種類（`kind`）の `disposed`、`damaged`、`miscounted`、`initial` を、U3 の画面から作る。U3 が新しく持つのは、保存せずに読むたびに決める 3 つの見え方（不足、今日の知らせ、廃棄率の集計）だけである。表は足さない。

## 機械が読む一覧

型の書き方は `contract-summary.md` と同じである。

```yaml
entities:
  - name: StockLot
    owner: StockPlanning
    description: 入荷分。Unit ① が作った形のまま使い、U3 は廃棄と修正で remainingQuantity を減らし、修正で増やす。使い始めの登録で origin が initial の入荷分を作る
    attributes:
      - { name: lotId, type: text, required: true, unique: true }
      - { name: itemCode, type: text, required: true, references: Item }
      - { name: arrivalDate, type: date, required: true, constraints: 今日以前 }
      - { name: expiryDate, type: date, required: true, constraints: 入荷日 + 入荷したときの品質維持可能日数。後から変えない }
      - { name: receivedQuantity, type: integer, required: true, min: 1 }
      - { name: remainingQuantity, type: integer, required: true, min: 0 }
      - { name: origin, type: enum(purchase | initial), required: true }
      - { name: version, type: integer, required: true, default: 1, min: 1 }
    constraints:
      - remainingQuantity は 0 未満にならない
      - 修正で remainingQuantity を receivedQuantity より大きくできる（Q2 の A）。receivedQuantity は変えない
    relationships:
      - { to: Item, cardinality: 多 対 1, direction: StockLot が Item を指す }

  - name: StockChange
    owner: StockPlanning
    description: 在庫の増減 1 件。U3 は disposed、damaged、miscounted、initial を作る。作ったら変えず、消さない
    attributes:
      - { name: lotId, type: text, required: true, references: StockLot }
      - { name: kind, type: enum(received | initial | bundled | disposed | damaged | miscounted), required: true }
      - { name: quantity, type: integer, required: true, constraints: 増えれば正、減れば負。0 にはならない }
      - { name: quantityBefore, type: integer, required: true, min: 0 }
      - { name: quantityAfter, type: integer, required: true, min: 0 }
      - { name: businessDate, type: date, required: true, constraints: 記録した日（日本時間）。選べない（Q4 の A） }
      - { name: staffId, type: text, required: true }
    constraints:
      - quantityAfter = quantityBefore + quantity
      - damaged は、quantity が負のときだけ。miscounted は、正と負のどちらもある
    relationships:
      - { to: StockLot, cardinality: 多 対 1, direction: StockChange が StockLot を指す }

  - name: Shortage
    owner: StockPlanning
    description: 保存しない。getForecast の結果から、不足のある日ごとに決める
    attributes:
      - { name: itemCode, type: text, required: true }
      - { name: date, type: date, required: true }
      - { name: quantity, type: integer, required: true, min: 1 }
      - { name: orderDeadline, type: date, required: true, constraints: 不足の日 − 単品の発注リードタイム }
      - { name: inTime, type: boolean, required: true, constraints: 今日が orderDeadline 以前なら「はい」 }
      - { name: affectedOrders, type: "list of text", required: true, constraints: その日にその単品を使う受注番号。注文番号の順 }

  - name: TodayNotice
    owner: StockPlanning
    description: 保存しない。S2 に示す知らせ 1 件。種類を後から足せる形で持つ（U4、U5、U7 が足す）
    attributes:
      - { name: kind, type: text, required: true, constraints: U3 が作るのは「間に合わない不足」「間に合う不足」「期限」の 3 種類。ほかは U4、U5、U7 が K10 で足す }
      - { name: order, type: integer, required: true, constraints: K10 の表のとおり。間に合わない不足 10、間に合う不足 20、期限 40 }
      - { name: severity, type: enum(critical | attention | info), required: true }
      - { name: title, type: text, required: true }
      - { name: detail, type: text, required: false }
      - { name: link, type: "{ label, screen, params }", required: false }
      - { name: sortDate, type: date, required: false, constraints: 同じ種類の中での順 }

  - name: DisposalRateReport
    owner: StockPlanning
    description: 保存しない。期間と、単品ごとの廃棄率を、入荷分から読むたびに決める
    attributes:
      - { name: from, type: date, required: true }
      - { name: to, type: date, required: true, constraints: from 以上。両端の日を含む }
      - { name: receivedQuantity, type: integer, required: true, constraints: origin が purchase の入荷分だけ }
      - { name: disposedQuantity, type: integer, required: true, constraints: disposed と、damaged で減らした本数。origin が purchase の入荷分だけ }
      - { name: rate, type: decimal, required: false, constraints: 入荷が 0 本のときは空。小数 1 桁 }
```

## 見方

| 情報 | 持ち主 | 保存 | U3 の役割 |
|---|---|---|---|
| StockLot（入荷分） | StockPlanning | する（Unit ① の表） | 廃棄、修正、使い始めの登録で変える |
| StockChange（在庫の増減） | StockPlanning | する（Unit ① の表） | 4 つの種類を作る。操作の記録とは別に、帳簿の跡になる |
| Shortage（不足） | StockPlanning | しない | 画面に示す |
| TodayNotice（今日の知らせ） | StockPlanning | しない | S2 に示す |
| DisposalRateReport（廃棄率の集計） | StockPlanning | しない | S3-4 に示す |
