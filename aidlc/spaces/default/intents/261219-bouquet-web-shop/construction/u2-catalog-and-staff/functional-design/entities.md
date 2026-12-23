# U2 が扱う情報

前提とした文書: `unit-of-work.md`（U2）、`unit-of-work-story-map.md`、`components.md`（情報の持ち主）、`contract-summary.md`（K3、K4、K9）、`decisions.md`（ADR-004、ADR-006）、`requirements.md`、`stories.md` と、U1 の `entities.md`。Q 番号は、この単位の `functional-design-questions.md` の回答を指す。

U2 は、写真と店の連絡先の 2 つの情報を新しく作る。仕入先、単品、商品、担当者、操作の記録は U1 が作った形を使い、U2 で意味が変わる項目と、足す項目だけをここに書く。書いていない項目は、U1 の `entities.md` のままである。

## 機械が読む一覧

型の書き方は `contract-summary.md` と同じである。長さは、前後の空白を除いた後の文字の数で数える。

```yaml
entities:
  - name: ShopContact
    owner: Catalog
    description: 得意先に示す、店の連絡先。仕組みの中に 0 か 1 つだけある
    attributes:
      - { name: phoneNumber, type: text, required: true, constraints: 半角の数字とハイフン。ハイフンを除くと 0 で始まる 10 桁か 11 桁 }
      - { name: receptionHours, type: text, required: true, min: 1, max: 50 }
      - { name: version, type: integer, required: true, default: 1, min: 1 }
      - { name: updatedBy, type: text, required: true }
      - { name: updatedAt, type: datetime, required: true }
    constraints:
      - 2 つ目は作れない。消すことはできない

  - name: ProductPhoto
    owner: Catalog
    description: 商品に付けた写真 1 枚の情報。写真の中身は、業務データとは別の保管場所に置く（ADR-004）
    attributes:
      - { name: photoId, type: text, required: true, unique: true, constraints: 写真を受け取るたびに仕組みが作る無作為の番号。同じ番号の中身は書き換えない }
      - { name: format, type: enum(jpeg | png), required: true }
      - { name: storedAt, type: datetime, required: true }
      - { name: detachedAt, type: datetime, required: false, constraints: 商品から外れた時刻。付いている間は空 }
    constraints:
      - 1 枚の写真が付く商品は、多くても 1 つ
      - detachedAt が空の写真は、ちょうど 1 つの商品の photo が指している
    relationships:
      - { to: Product, cardinality: 0 以上 対 0 か 1, direction: Product の photo が ProductPhoto を指す }

  - name: Supplier
    owner: Catalog
    description: 仕入先（U1 の形に、次の意味を足す）
    attributes:
      - { name: isActive, type: boolean, required: true, default: true, constraints: いいえのときは停止中。停止と解除で変わり、version も 1 増える }
      - { name: isUsed, type: boolean, required: true, default: false, constraints: はいなら削除できない }
    relationships:
      - { to: Item, cardinality: 1 対 0 以上, direction: 停止中の仕入先を指せるのは、停止中の単品だけ }

  - name: Item
    owner: Catalog
    description: 単品（U1 の形に、次の意味を足す）
    attributes:
      - { name: isActive, type: boolean, required: true, default: true, constraints: いいえのときは停止中 }
      - { name: isUsed, type: boolean, required: true, default: false, constraints: はいなら削除できない }
    relationships:
      - { to: Product, cardinality: 1 以上 対 0 以上, direction: 停止中の単品も、前からの商品の構成には残る }

  - name: Product
    owner: Catalog
    description: 商品（U1 の形に、次の意味を足す）
    attributes:
      - { name: photo, type: text, required: false, references: ProductPhoto, constraints: photoId。写真がないときは空 }
      - { name: photoDescription, type: text, required: false, max: 100, constraints: 写真があるときだけ持てる。空なら、示すときに商品の名称を使う }
      - { name: isActive, type: boolean, required: true, default: true, constraints: いいえのときは停止中 }
      - { name: isUsed, type: boolean, required: true, default: false, constraints: はいなら削除できない。U2 では、はいになる操作がない。U5 の注文が印を付ける }

  - name: StaffMember
    owner: Accounts
    description: 社内の担当者（U1 の形に、次の意味と項目を足す）
    attributes:
      - { name: name, type: text, required: true, min: 1, max: 50, constraints: 管理者が変えられる }
      - { name: isAdmin, type: boolean, required: true, default: false, constraints: 管理者が変えられる }
      - { name: isActive, type: boolean, required: true, default: true, constraints: 管理者が停止し、解除する }
      - { name: version, type: integer, required: true, default: 1, min: 1, constraints: 氏名、管理者かどうか、停止、解除、仮のパスワード、本人がパスワードを決めることで 1 増える。ログインの成功と失敗では増えない }
      - { name: updatedBy, type: text, required: false, constraints: 最後に変えた担当者の ID。この PC の命令で変えたときと、U1 が作ったままのときは空 }
      - { name: updatedAt, type: datetime, required: false, constraints: 最後に変えた時刻。U1 が作ったままのときは空 }
    constraints:
      - isActive と isAdmin がどちらも「はい」の担当者（使える管理者）は、最初の管理者を作った後、いつも 1 人以上いる
      - 担当者は削除できない。操作の記録が指しているためである

  - name: OperationEntry
    owner: OperationLog
    description: 操作の記録。項目は U1 のまま。U2 は、探して見る入口を足す
    attributes:
      - { name: operationKind, type: text, required: true, constraints: U2 が足す種類は下の一覧のとおり }

derived_values:
  - name: isOrderable
    of: Product
    description: 注文できるか。保存せず、読むたびに決める
    calculation: 商品が停止中でなく、構成のすべての単品が停止中でない

operation_kinds_added_by_u2:
  - { kind: supplier.stopped, label: 仕入先を停止 }
  - { kind: supplier.resumed, label: 仕入先の停止を解除 }
  - { kind: supplier.deleted, label: 仕入先を削除 }
  - { kind: item.stopped, label: 単品を停止 }
  - { kind: item.resumed, label: 単品の停止を解除 }
  - { kind: item.deleted, label: 単品を削除 }
  - { kind: product.stopped, label: 商品を停止 }
  - { kind: product.resumed, label: 商品の停止を解除 }
  - { kind: product.deleted, label: 商品を削除 }
  - { kind: shop-contact.saved, label: 店の連絡先を保存 }
  - { kind: staff.registered, label: 担当者を登録 }
  - { kind: staff.changed, label: 担当者を変更 }
  - { kind: staff.stopped, label: 担当者を停止 }
  - { kind: staff.resumed, label: 担当者の停止を解除 }

operation_kinds_from_u1:
  - { kind: supplier.registered, label: 仕入先を登録 }
  - { kind: supplier.changed, label: 仕入先を変更 }
  - { kind: item.registered, label: 単品を登録 }
  - { kind: item.changed, label: 単品を変更 }
  - { kind: product.registered, label: 商品を登録 }
  - { kind: product.changed, label: 商品を変更 }
  - { kind: admin.created, label: 最初の管理者を作成 }
  - { kind: temporary-password.issued, label: 仮のパスワードを発行 }
  - { kind: password.decided, label: パスワードを決定 }
  - { kind: check-data.added, label: 確認用のデータを追加 }
  - { kind: check-data.removed, label: 確認用のデータを削除 }
```

## まとめ

| 情報 | 持ち主 | U2 が作る操作 |
|---|---|---|
| 仕入先、単品、商品 | Catalog | 停止、停止の解除、削除、写真、注文できる商品の一覧 |
| 写真 | Catalog | 受け取る、読み出す、使わなくなったものを消す |
| 店の連絡先 | Catalog | 登録、変更、読み取り |
| 担当者 | Accounts | 登録、変更、停止、停止の解除、仮のパスワードを出す |
| 操作の記録 | OperationLog | 探して見る |

## `components.md` との違い

情報の持ち主と意味は変えず、次のものを足した。

| 足したもの | 理由 |
|---|---|
| 写真（ProductPhoto） | 使わなくなってから 31 日を数え、残った写真を消すため（Q4、ADR-004 の「機能の設計で決める」） |
| 担当者の `updatedBy`、`updatedAt` | 2 人の管理者が同じ担当者を変えたとき、先に変えた人と時刻を知らせるため（NFR8、K1 の Conflict） |

`components.md` の 17 の情報のうち、店の連絡先は U2 が初めて作る。
