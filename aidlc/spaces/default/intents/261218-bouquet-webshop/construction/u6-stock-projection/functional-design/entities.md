# 情報の形（Entities）- U6 在庫推移

U6 は、データを保存しません（FR9.9、ADR-001）。ここに挙げるのは、計算に渡す値と、計算の結果の形で、すべて開くたびに作り、画面に出したら捨てます。単品（U3）、在庫と入荷予定（U5）、受注（U4）は、それぞれの契約（C3、C6、C5）で読みます。表は持たず、新しい表の手順もありません。

```yaml
entities:
  - name: ProjectionInput
    description: 計算に渡す値の全部。計算は、これだけで結果が決まる（データベースにも、ほかのまとまりにも触れない）
    attributes:
      - { name: today, type: 日付, required: true, constraints: 操作の初めに 1 回だけ求めた日本時間の日付。操作の中では同じ日を使う }
      - { name: countedOn, type: 日付, required: false, constraints: 最後に数えた日。なければ、計算しない（BR28.6）。今日以前 }
      - { name: lots, type: 在庫の行の一覧, required: true, constraints: 入荷日、数量（0 以上）、使える最後の日。C6 の lots に、C3 で求めた使える最後の日を付けたもの }
      - { name: arrivals, type: 入荷予定の一覧, required: true, constraints: 入荷する日（数えた日以降）、数量（1 以上）、使える最後の日。C6 の arrivals に、C3 で求めた使える最後の日を付けたもの }
      - { name: outbound, type: 出庫予定の一覧, required: true, constraints: 出荷日、数量（1 以上）。C5 の outbound。数えた日から今日の 13 日後まで }
    relationships: []
  - name: ProjectionDay
    description: 1 日分の計算の結果
    attributes:
      - { name: date, type: 日付, required: true, constraints: 表に出すのは今日から 14 日分。計算は数えた日から }
      - { name: inbound, type: 整数, required: true, min: 0, constraints: その日の入荷予定の合計 }
      - { name: outbound, type: 整数, required: true, min: 0, constraints: その日の出庫予定の合計 }
      - { name: waste, type: 整数, required: true, min: 0, constraints: その日が使える最後の日の在庫の残り }
      - { name: balance, type: 整数, required: true, constraints: 在庫予定数。マイナスがある（足りない分） }
      - { name: shortage, type: 整数, required: true, min: 0, constraints: 足りない数量。balance がマイナスのときだけ、その絶対値。0 のときは不足ではない }
    relationships:
      - { to: Projection, cardinality: "14 : 1", direction: 持たれる }
  - name: Projection
    description: 1 つの単品の在庫推移。S-07 に出す内容
    attributes:
      - { name: itemId, type: 単品の番号, required: true }
      - { name: itemName, type: 文字列, required: true }
      - { name: purchaseUnit, type: 整数, required: true, constraints: 購入単位（C3）。表示だけ }
      - { name: leadTimeDays, type: 整数, required: true, constraints: リードタイム（C3）。表示だけ }
      - { name: arrivesOnIfOrderedToday, type: 日付, required: true, constraints: 今日 + リードタイム（C3）。表示だけ。発注の操作はない }
      - { name: countedOn, type: 日付, required: false, constraints: もとにした在庫を数えた日。なければ days は空 }
      - { name: openingBalance, type: 整数, required: false, constraints: 表の最初の日の前日の在庫予定数。数えた日が今日なら、数えた在庫の合計 }
      - { name: days, type: ProjectionDay の一覧, required: true, constraints: 14 日分。数えた日がなければ空 }
    relationships:
      - { to: ProjectionDay, cardinality: "1 : 0..14", direction: 持つ }
  - name: ItemChoice
    description: S-07 の単品の選択欄の 1 行
    attributes:
      - { name: itemId, type: 単品の番号, required: true }
      - { name: name, type: 文字列, required: true }
    relationships: []
```

## 補足

- 計算は、最後に数えた日から 1 日ずつ進める。数えた日が今日より前のときは、今日の前日までの結果が、openingBalance の元になる（表には出さない）。
- 出庫予定と入荷予定の取りこぼしがないように、入口の部品は、数えた日から今日の 13 日後までを C5 と C6 に渡す。
- Projection は、保存しない。S-07 を開くたびに作る（FR9.9）。

## Sources

- `unit-of-work.md`（U6 在庫推移）、`inception/domain-design/components.md`（StockProjection）、`inception/contract-design/contract-summary.md`（C3、C5、C6、C7）
- `requirements.md` の FR9、`stories.md` の US4.4〜US4.7
- `functional-design-questions.md`（Q1〜Q3）
