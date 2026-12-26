# データの形（Entities）- U4 注文と受注

U4 では、新しい表は作りません。U1 で作った受注（Order）と確定用の番号の発行の記録（OrderSubmission）に、決まりと索引を足します。U1 で「U4 で使う」と書いた取り消しの 3 項目を、このユニットから使います。ここに書いていない項目は、U1 の `entities.md` のままです。

```yaml
entities:
  - name: Order
    owner: Ordering
    change: 決まりと索引を足す。取り消しの記録を使い始める
    description: 受注。注文したときの内容を写して持つ
    attributes:
      - { name: submissionKey, type: id, required: true, unique: true, constraints: 同じ番号の受注は 1 件だけ（BR18.2）。発行の記録を消した後も値を残す。同時に 2 つ届いても、データベースの決まりで 1 件だけが残る }
      - { name: message, type: text, required: false, constraints: 前後の空白を除いて 1 文字以上、200 文字以内（見える文字で数える）。空なら、なしとして保存する }
      - { name: status, type: enum, required: true, allowed: [受注済, 取消], default: 受注済, constraints: 受注済から取消への 1 方向だけ。取消から戻せない（BR21.2） }
      - { name: cancelledAt, type: dateTime, required: false, constraints: 取消のときだけ必須。受注済では空 }
      - { name: cancelledByStaffId, type: id, required: false, references: StaffMember, constraints: 取消のときだけ必須。受注済では空。スタッフが消えても残るので、外部キーにはしない }
      - { name: cancelledByName, type: text, required: false, constraints: 取消のときだけ必須。取り消した時点のスタッフの氏名の写し。得意先の情報ではない }
    constraints:
      - 状態が取消のときは、cancelledAt、cancelledByStaffId、cancelledByName の 3 つがすべてある。受注済のときは、3 つともない
      - 受注済から取消に変える更新は、状態がまだ受注済のときだけ通る（同時の取り消しで 1 回だけ成功する。BR21.3）
      - 取り消した受注の、注文したときの内容（花束の名前・価格・構成、届け日、出荷日、届け先、注文した人）は変わらない
    indexes:
      - { name: 出荷日の順、同じ日は注文番号の順, on: [shippingDate, orderNumber], reason: 一覧の並びと、出荷日の絞り込み（BR19.1、BR19.2） }
      - { name: 届け日, on: [deliveryDate], reason: 届け日の絞り込み（BR19.2） }
      - { name: 出庫予定の集計, on: [shippingDate, status], reason: 出荷日の範囲で、取り消していない受注を読む（BR22.1） }

  - name: OrderSubmission
    owner: Ordering
    change: 期限の決まりと、古い記録を消す決まりを足す
    description: 確定用の番号を、誰に発行したかの記録
    attributes:
      - { name: issuedAt, type: dateTime, required: true, constraints: 発行から 24 時間を過ぎた番号は使えない（BR18.1）。24 時間を過ぎた記録は、新しい番号を発行するときに消す }
    indexes:
      - { name: 発行の日時, on: [issuedAt], reason: 古い記録を消す（BR18.1） }

relationships:
  - { from: Order, to: OrderSubmission, cardinality: 1 対 0 または 1, meaning: 確定に使った番号。発行の記録が消えた後も、受注は番号を持ち続ける }
```

## 画面に出す形（保存しない）

画面と、Ordering の入口の間だけで使う形です。契約 C4 の項目に、次のものを足します。足すだけなので、使う側は影響を受けません。

```yaml
views:
  - name: OrderListPage
    description: 受注一覧の 1 ページ分（S-03）
    attributes:
      - { name: rows, type: list, constraints: 1 ページ 50 件以内。各行は、注文番号、受付方法（WEB または 電話）、得意先の氏名、花束の名前、届け先の氏名、出荷日、届け日、状態 }
      - { name: totalCount, type: integer, constraints: 条件に合う受注の全件数。0 以上 }
      - { name: page, type: integer, constraints: 今のページ。1 から }
      - { name: pageCount, type: integer, constraints: 全ページ数。0 件のときは 0 }
      - { name: filter, type: object, constraints: 出荷日、届け日、状態の 3 つ。どれも空にできる。アドレスに残す }
  - name: OrderDetail
    description: 受注の詳細（S-11）
    attributes:
      - { name: order, type: object, constraints: 受注のすべての項目。注文したときの構成を含む。消去した項目は「消去済み」と出す }
      - { name: cancellable, type: boolean, constraints: 今日が出荷日より前で、状態が受注済のとき真 }
      - { name: cancelRefusalReason, type: enum, required: false, allowed: [ALREADY_UPDATED, CANCEL_TOO_LATE], constraints: 取り消せないときの理由 }
  - name: OwnOrderStatus
    description: 得意先が自分の注文を読むときに、契約 C4 の戻り値へ足す項目
    attributes:
      - { name: status, type: enum, allowed: [受注済, 取消], constraints: 取消のときは、cancelledOn（取り消した日）も返す。取り消したスタッフの名前は返さない（BR23.1） }
      - { name: cancelledOn, type: date, required: false, constraints: 取消のときだけ }
  - name: ShippingOutbound
    description: 出庫予定（契約 C5）
    attributes:
      - { name: outbound, type: list, constraints: 出荷日の早い順。各行は、出荷日と 1 以上の数量。出庫のない日の行は返さない。注文番号と得意先の情報は返さない }
```

## まとめ

| データ | 日本語 | U4 での変更 |
| :--- | :--- | :--- |
| Order | 受注 | 確定用の番号の重なりなし、メッセージの文字数、取り消しの 3 項目と状態の決まり、索引 3 つを足す |
| OrderSubmission | 確定用の番号の発行の記録 | 24 時間の期限と、古い記録を消す決まり、索引を足す |

- 取り消しの 3 項目（cancelledAt、cancelledByStaffId、cancelledByName）は、U1 の `entities.md` と契約 C8 の「残す項目」に書いてあり、新しい項目ではありません。U4 から使い始めます。
- 取り消した人の名前は、取り消した時点の写しを持ちます。あとでスタッフの氏名が変わっても、取り消した記録は変わりません（FR6.3）。
- 索引は、データの項目ではなく、速さのために足します。NFR1 の「90 日分およそ 9,000 件」で、一覧と出庫予定の集計を 2 秒以内に保つためです。
- 重なりなしの決まりを足す前から、同じ確定用の番号の受注があると、足せません。本番のデータはまだなく、あるとすれば開発者の手元のデータだけです（U3 と同じ）。

## Sources

- `construction/u1-walking-skeleton/functional-design/entities.md`
- `inception/domain-design/components.md`、`inception/contract-design/contract-summary.md`（C0、C4、C5、C8）
- `inception/requirements-analysis/requirements.md`（FR4〜FR6、FR9.3、NFR1、NFR7、NFR8）
- `functional-design-questions.md`（Q1、Q2）
