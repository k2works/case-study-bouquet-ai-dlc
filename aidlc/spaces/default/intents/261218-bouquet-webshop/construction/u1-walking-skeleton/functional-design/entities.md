# データの形（Entities）- U1 最初に通す版

U1 で作る 7 つのデータです。持ち主と項目の名前は `components.md` に合わせました。言語やデータベースに依存しない形で書いています。

- `unit` のない項目は U1 で使います。`unit: U2` のように書いた項目は、そのユニットが使い始めるもので、U1 では作りません。
- 型の `date` は日本時間の日付、`dateTime` は日時、`money` は円の整数（税込み）です（契約 C0）。

```yaml
entities:
  - name: StaffMember
    owner: Accounts
    description: スタッフのアカウント。U1 では初期データだけから作る
    attributes:
      - { name: staffId, type: id, required: true, unique: true }
      - { name: name, type: text, required: true, constraints: 前後の空白を除いて 1 文字以上 }
      - { name: email, type: text, required: true, unique: true, constraints: 前後の空白を除き、小文字にそろえた値で比べる }
      - { name: roles, type: set of role, required: true, allowed: [フローリスト, 仕入スタッフ, 受注スタッフ], constraints: 1 つ以上 }
      - { name: passwordHash, type: text, required: true, constraints: 元のパスワードに戻せない値 }
      - { name: active, type: boolean, required: true, default: true, unit: U2 }
      - { name: failedLoginCount, type: integer, required: true, default: 0, min: 0, unit: U2 }
      - { name: lockedUntil, type: dateTime, required: false, unit: U2 }

  - name: Customer
    owner: Accounts
    description: 会員登録をした得意先
    attributes:
      - { name: customerId, type: id, required: true, unique: true }
      - { name: name, type: text, required: true, constraints: 前後の空白を除いて 1 文字以上 }
      - { name: email, type: text, required: true, unique: true, constraints: 前後の空白を除き、小文字にそろえた値で比べる }
      - { name: phone, type: text, required: true, constraints: 前後の空白を除いて 1 文字以上。文字として扱い、先頭の 0 を残す }
      - { name: passwordHash, type: text, required: true, constraints: 元のパスワードに戻せない値 }
      - { name: failedLoginCount, type: integer, required: true, default: 0, min: 0, unit: U2 }
      - { name: lockedUntil, type: dateTime, required: false, unit: U2 }
      - { name: erasedAt, type: dateTime, required: false, unit: U7 }

  - name: LoginSession
    owner: Accounts
    description: ログインの状態。1 つのブラウザーに 1 つだけ
    attributes:
      - { name: sessionId, type: id, required: true, unique: true, constraints: 推測できない番号を SHA-256 で変えた値。元の番号は保存しない。ログインのたびに新しくする }
      - { name: accountKind, type: enum, required: true, allowed: [customer, staff] }
      - { name: accountId, type: id, required: true, references: accountKind が customer なら Customer、staff なら StaffMember }
      - { name: lastActivityAt, type: dateTime, required: true, constraints: U1 はログインした日時を入れる。操作のたびの更新と期限の判断は U2 }

  - name: Item
    owner: Catalog
    description: 花束の材料になる単品
    attributes:
      - { name: itemId, type: id, required: true, unique: true, constraints: 登録した順に増える整数。一覧の並びに使う }
      - { name: name, type: text, required: true, constraints: 前後の空白を除いて 1 文字以上。重複を断るのは U3 }
      - { name: shelfLifeDays, type: integer, required: true, min: 1 }
      - { name: purchaseUnit, type: integer, required: true, min: 1 }
      - { name: leadTimeDays, type: integer, required: true, min: 0 }
      - { name: supplierName, type: text, required: true, constraints: 前後の空白を除いて 1 文字以上 }

  - name: Bouquet
    owner: Catalog
    description: 得意先が選ぶ花束（商品）
    attributes:
      - { name: bouquetId, type: id, required: true, unique: true, constraints: 登録した順に増える整数。一覧の並びに使う }
      - { name: name, type: text, required: true, constraints: 前後の空白を除いて 1 文字以上 }
      - { name: price, type: money, required: true, min: 1 }
      - { name: saleStatus, type: enum, required: true, allowed: [販売中, 販売停止], default: 販売中 }
      - name: composition
        type: list
        required: true
        constraints: 1 行以上。同じ単品の 2 行を断るのは U3
        of:
          - { name: itemId, type: id, required: true, references: Item }
          - { name: quantity, type: integer, required: true, min: 1 }

  - name: OrderSubmission
    owner: Ordering
    description: 確定用の番号を、誰に発行したかの記録
    attributes:
      - { name: submissionKey, type: id, required: true, unique: true, constraints: 推測できない値 }
      - { name: operatorKind, type: enum, required: true, allowed: [customer, staff], constraints: U1 は customer だけ。staff は U8 }
      - { name: operatorId, type: id, required: true, references: operatorKind が customer なら Customer、staff なら StaffMember }
      - { name: issuedAt, type: dateTime, required: true, constraints: 期限は発行から 24 時間。期限の判断と、期限が過ぎて使わない記録を消すことは U4 }

  - name: Order
    owner: Ordering
    description: 受注。注文したときの内容を写して持つ
    attributes:
      - { name: orderNumber, type: integer, required: true, unique: true, min: 1, constraints: 受け付けた順に増える。使った番号は使い直さない }
      - { name: channel, type: enum, required: true, allowed: [WEB, 電話], constraints: U1 は WEB だけ }
      - { name: status, type: enum, required: true, allowed: [受注済, 取消], default: 受注済 }
      - { name: receivedAt, type: dateTime, required: true }
      - { name: submissionKey, type: id, required: true, references: OrderSubmission, constraints: 発行の記録を消した後も値を残す。同じ番号の受注を 1 件に限るのは U4 }
      - { name: customerId, type: id, required: false, references: Customer, constraints: WEB の受注では必須。電話の受注では空 }
      - { name: ordererName, type: text, required: true, constraints: 注文したときの氏名の写し }
      - { name: ordererPhone, type: text, required: true, constraints: 注文したときの電話番号の写し }
      - { name: bouquetId, type: id, required: true, references: Bouquet }
      - { name: bouquetName, type: text, required: true, constraints: 写し }
      - { name: price, type: money, required: true, min: 1, constraints: 写し }
      - name: composition
        type: list
        required: true
        constraints: 1 行以上の写し
        of:
          - { name: itemId, type: id, required: true, references: Item }
          - { name: itemName, type: text, required: true }
          - { name: quantity, type: integer, required: true, min: 1 }
      - { name: deliveryDate, type: date, required: true }
      - { name: shippingDate, type: date, required: true, constraints: deliveryDate の前日 }
      - { name: recipientName, type: text, required: true, constraints: 前後の空白を除いて 1 文字以上 }
      - { name: recipientAddress, type: text, required: true, constraints: 前後の空白を除いて 1 文字以上 }
      - { name: recipientPhone, type: text, required: true, constraints: 前後の空白を除いて 1 文字以上。文字として扱う }
      - { name: message, type: text, required: false, constraints: 空なら、なしとして保存する。200 文字の検査は U4 }
      - { name: cancelledAt, type: dateTime, required: false, unit: U4 }
      - { name: cancelledByStaffId, type: id, required: false, references: StaffMember, unit: U4 }
      - { name: cancelledByName, type: text, required: false, unit: U4 }

relationships:
  - { from: LoginSession, to: Customer, cardinality: 多対 0 または 1, meaning: 得意先のログイン }
  - { from: LoginSession, to: StaffMember, cardinality: 多対 0 または 1, meaning: スタッフのログイン }
  - { from: Bouquet, to: Item, cardinality: 多対多, meaning: 構成の各行が単品 1 つを指し、数量を持つ }
  - { from: OrderSubmission, to: Customer, cardinality: 多対 0 または 1, meaning: 番号を発行した得意先 }
  - { from: Order, to: OrderSubmission, cardinality: U1 では多対 1。U4 から 1 対 1, meaning: 確定に使った番号 }
  - { from: Order, to: Customer, cardinality: 多対 0 または 1, meaning: WEB で注文した得意先 }
  - { from: Order, to: Bouquet, cardinality: 多対 1, meaning: 元になった花束 }
  - { from: Order, to: Item, cardinality: 多対多, meaning: 写した構成の各行が単品 1 つを指す }
```

## まとめ

| データ | 日本語 | 持ち主 | U1 で作る方法 |
| :--- | :--- | :--- | :--- |
| StaffMember | スタッフ | Accounts | 初期データ |
| Customer | 得意先 | Accounts | S-09 会員登録 |
| LoginSession | ログインの状態 | Accounts | S-08、S-10 のログインと、会員登録の直後 |
| Item | 単品 | Catalog | S-04b |
| Bouquet | 花束 | Catalog | S-05b |
| OrderSubmission | 確定用の番号の発行の記録 | Ordering | S-02b を開いたとき |
| Order | 受注 | Ordering | S-02b の確定 |

- **OrderSubmission は、このステージで足したデータです**（Q1）。`components.md` にも足しました。得意先の ID だけを持ち、氏名などの個人情報は持ちません。
- 得意先とスタッフで同じメールアドレスを使うことはできます。重複を許さないのは、得意先どうし、スタッフどうしです。
- 在庫と入荷予定（ItemStock、ExpectedArrival）は U5 が作ります。

## Sources

- `inception/domain-design/components.md`、`inception/contract-design/contract-summary.md`
- `inception/requirements-analysis/requirements.md`、`inception/units-generation/unit-of-work.md`
- `functional-design-questions.md`（Q1〜Q5）
