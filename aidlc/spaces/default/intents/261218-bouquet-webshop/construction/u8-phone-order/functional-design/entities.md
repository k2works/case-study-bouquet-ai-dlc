# 情報の形（Entities）- U8 電話注文の代行登録

U8 は、自分のデータを持ちません（`components.md` の Ordering の受注と確定用の番号を、U4 の部品どおりに使います）。表の変更（V8）もありません。受注の表は、受付方法「電話」と、会員の番号が空の受注を、U1 の時点から受け入れる形で作ってあります（`customer_order_customer_by_channel`）。ここには、U8 が使う項目と、入口の入力の形を決めます。

```yaml
entities: []
touched_entities:
  - name: Order
    owned_by: Ordering
    changes:
      - { operation: 電話注文を登録する, fields: [orderNumber, channel, status, receivedAt, submissionKey, customerId, ordererName, ordererPhone, bouquetId, bouquetName, price, deliveryDate, shippingDate, recipientName, recipientAddress, recipientPhone, message], effect: 受付方法を「電話」、状態を「受注済」、会員の番号を空にして新しく作る。注文した人の氏名・電話番号は、画面で入れた値を写す。花束の名前・価格は、そのとき読んだ内容を写す }
  - name: OrderComponent
    owned_by: Ordering
    changes:
      - { operation: 電話注文を登録する, effect: そのとき読んだ花束の構成を、行ごとに写す。WEB の注文と同じ }
  - name: OrderSubmission
    owned_by: Ordering
    changes:
      - { operation: 確定用の番号を発行する, fields: [submissionKey, operatorKind, operatorId, issuedAt], effect: 操作者の種類を「スタッフ」、操作者の番号を受注スタッフの番号にして新しく作る。24 時間を過ぎた記録は、発行のときに消す（U4 のとおり） }
phoneOrderInput:
  submissionKey: S-12 を開いたときに発行した確定用の番号
  orderer: { name: 氏名（100 文字以内）, phone: 電話番号（20 文字以内） }
  order: orderInput（U4 の入力。bouquetId、deliveryDate、recipient { name, address, phone }、message?）
phoneOrderOutput:
  orderNumber: 注文番号
  created: 新しく作ったか（2 回目以降は、いいえ）
```

U8 が新しく持つ情報は、ありません。入力の形は、WEB の注文の入力（U4）に、注文した人の氏名・電話番号と、確定用の番号を足したものです。WEB の注文は、注文した人を会員の情報から読みますが、電話注文は、画面で入れた値を使います。

## Sources

- `inception/domain-design/components.md`（Ordering）、`inception/contract-design/contract-summary.md`（C4）
- `construction/u1-walking-skeleton/functional-design/entities.md`、`construction/u4-ordering/functional-design/entities.md`
- `functional-design-questions.md`（Q1、Q2）
