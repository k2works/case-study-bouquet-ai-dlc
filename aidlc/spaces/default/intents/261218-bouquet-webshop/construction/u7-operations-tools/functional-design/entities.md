# 情報の形（Entities）- U7 手順書の道具

U7 は、自分のデータを持ちません（`components.md` の OperationsTools の entities は空です）。アカウントは U2、受注は U4 の情報で、U7 は、道具だけの入口を通して、それらを書き換えます。ここには、U7 が書き換える項目と、消したあとに入れる値と、道具の入力と出力の形を決めます。

```yaml
entities: []
touched_entities:
  - name: StaffMember
    owned_by: Accounts
    changes:
      - { operation: スタッフを追加する, fields: [name, email, roles, passwordHash, active], effect: active を true で新しく作る }
      - { operation: スタッフを停止する, fields: [active], effect: active を false にする。元に戻す道具は作らない（Q5） }
      - { operation: パスワードを再設定する, fields: [passwordHash], effect: 新しい値に置き換える。active は変えない }
  - name: Customer
    owned_by: Accounts
    changes:
      - { operation: パスワードを再設定する, fields: [passwordHash], effect: 新しい値に置き換える }
      - { operation: 会員の個人情報を消す, fields: [name, email, phone, passwordHash], effect: 消した後の値（下の erasedValues）に置き換える。行は残し、customerId は変えない }
  - name: LoginSession
    owned_by: Accounts
    changes:
      - { operation: スタッフを停止する・パスワードを再設定する・会員の個人情報を消す, effect: そのアカウントの行をすべて消す }
  - name: LoginFailure
    owned_by: Accounts
    changes:
      - { operation: パスワードを再設定する, effect: 失敗の回数を 0 に戻し、停止の期限を解く。記録がなければ何もしない }
  - name: Order
    owned_by: Ordering
    changes:
      - { operation: 会員の個人情報を消す, fields: [ordererName, ordererPhone, recipientName, recipientAddress, recipientPhone, message], effect: その会員のすべての受注（取り消し済みも）で、消した後の値に置き換える }
      - { operation: 受注の個人情報を消す, fields: "target による（recipient: recipientName、recipientAddress、recipientPhone、message。orderer: ordererName、ordererPhone）", effect: 指定した受注 1 件で、消した後の値に置き換える }
erasedValues:
  text: 消去済み
  customerEmail: "erased-{customerId}@erased.invalid"
  customerPasswordHash: Argon2id の形ではない固定の値。どのパスワードとも合わない
  rules:
    - 氏名、電話番号、住所、お届けメッセージは、固定の文言「消去済み」に置き換える
    - お届けメッセージが元からない（空）ときは、そのまま空にしておく。「消去済み」にしない
    - 会員のメールアドレスは、会員ごとに重ならない値にする（重なりなしの制約があるため）。「@erased.invalid」は、実在しないドメインで、元のメールアドレスにたどれない
    - 消した値で、表の制約（空でない、小文字、長さの上限）を守る。表の定義は変えない（V8 は作らない。Q3）
keptFields:
  Order: [orderNumber, status, receivedAt, channel, submissionKey, customerId, bouquetId, bouquetName, price, composition, deliveryDate, shippingDate, cancelledAt, cancelledByStaffId, cancelledByName]
  Customer: [customerId]
```

## 見る形（保存しない）

| 形 | 持つもの | 使う所 |
| :--- | :--- | :--- |
| スタッフ追加の入力 | 氏名、メールアドレス、役割（1 つ以上）、パスワード（標準入力） | スタッフを追加する |
| 停止・再設定・照合の入力 | メールアドレス（引数）。再設定はパスワード、照合は氏名と電話番号を、標準入力から | スタッフを停止する、パスワードを再設定する、本人を照合する |
| 会員の消去の入力 | 会員のメールアドレス（引数） | 会員の個人情報を消す |
| 受注の消去の入力 | 注文番号、対象（recipient、orderer、both） | 受注の個人情報を消す |
| 確かめの入力 | 注文番号の一覧、会員の番号（任意）、対象（受注の確かめに使う。会員の番号があれば both） | 残っていないことを確かめる |
| 道具の結果 | 操作の名前、結果（成功、断り、故障）、断りの理由、会員の番号、注文番号の一覧、残っている場所と項目の名前の一覧 | すべての道具の出力 |

## 補足

- 道具の結果に、パスワード、氏名、電話番号、住所、メッセージ、メールアドレスの値を入れない。残っている場所は、「受注 12 の届け先の電話番号」のように、場所と項目の名前だけを示す（BR30.2、BR35.1）。
- 消した会員の行が残るので、消した後の受注の `customerId` は、消した会員を指したままです。氏名などにはたどれません（契約 C8）。

## Sources

- `inception/domain-design/components.md`（OperationsTools、Accounts、Ordering）、`inception/contract-design/contract-summary.md`（C8）
- `construction/u2-accounts/functional-design/entities.md`、`construction/u4-ordering/functional-design/entities.md`
- `apps/bouquet/src/main/resources/db/migration/V1__accounts.sql`、`V3__ordering.sql`（表の制約）
- `functional-design-questions.md`（Q1〜Q5）
