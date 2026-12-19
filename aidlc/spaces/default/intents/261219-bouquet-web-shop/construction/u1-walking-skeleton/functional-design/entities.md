# U1 が扱う情報

前提とした文書: `unit-of-work.md`（U1）、`unit-of-work-story-map.md`、`components.md`（情報の持ち主）、`contract-summary.md`（K1 から K5）、`requirements.md`、`stories.md`。Q 番号は `functional-design-questions.md` の回答を指す。

`components.md` の 17 の情報のうち、U1 は 10 を扱う。得意先、店の連絡先、仕組み全体の状態、発注、受注、届け日の変更、個人情報を消す求めは、後の単位が作る。

## 機械が読む一覧

型は `contract-summary.md` の書き方に合わせる。`code` は、半角の英大文字、数字、ハイフンだけの 1 から 20 文字とする。長さは、前後の空白を除いた後の文字の数で数える。

```yaml
entities:
  - name: Supplier
    owner: Catalog
    description: 仕入先。単品を買う相手
    attributes:
      - { name: supplierId, type: text, required: true, unique: true, constraints: 追加のフォームを開くときに仕組みが決める（BR2.8）。画面には見せない }
      - { name: name, type: text, required: true, unique: false, min: 1, max: 50 }
      - { name: contact, type: text, required: true, unique: false, min: 1, max: 100, constraints: 電話番号やメールアドレス。形は問わない }
      - { name: isActive, type: boolean, required: true, default: true, constraints: U1 では変えない。停止は U2 が作る }
      - { name: isUsed, type: boolean, required: true, default: false, constraints: はいからいいえには戻さない }
      - { name: version, type: integer, required: true, default: 1, min: 1 }
      - { name: updatedBy, type: text, required: true, constraints: 最後に変えた担当者の ID }
      - { name: updatedAt, type: datetime, required: true }
    relationships:
      - { to: Item, cardinality: 1 対 0 以上, direction: Item が Supplier を指す }

  - name: Item
    owner: Catalog
    description: 単品。花束の材料になる花
    attributes:
      - { name: itemCode, type: code, required: true, unique: true, constraints: 登録した後は変えられない }
      - { name: name, type: text, required: true, unique: false, min: 1, max: 50 }
      - { name: supplierId, type: text, required: true, references: Supplier }
      - { name: shelfLifeDays, type: integer, required: true, min: 0, max: 365, constraints: 品質維持可能日数 }
      - { name: leadTimeDays, type: integer, required: true, min: 0, max: 365, constraints: 発注リードタイム }
      - { name: purchaseUnit, type: integer, required: true, min: 1, max: 10000, constraints: 購入単位数 }
      - { name: isActive, type: boolean, required: true, default: true }
      - { name: isUsed, type: boolean, required: true, default: false }
      - { name: version, type: integer, required: true, default: 1, min: 1 }
      - { name: updatedBy, type: text, required: true }
      - { name: updatedAt, type: datetime, required: true }
    relationships:
      - { to: Supplier, cardinality: 0 以上 対 1, direction: Item が Supplier を指す }

  - name: Product
    owner: Catalog
    description: 商品。単品の組み合わせを決めた花束
    attributes:
      - { name: productCode, type: code, required: true, unique: true, constraints: 登録した後は変えられない }
      - { name: name, type: text, required: true, unique: false, min: 1, max: 50 }
      - { name: description, type: text, required: false, max: 500, constraints: 改行を入れられる。ないときは空の文字とし、K4 でも空の文字で返す }
      - { name: priceIncludingTax, type: integer, required: true, min: 0, max: 1000000, constraints: 円 }
      - { name: recipe, type: "[RecipeLine]", required: true, min: 1, constraints: 同じ単品は 1 回だけ }
      - { name: photo, type: text, required: false, constraints: U1 ではいつも空。U2 が入れる }
      - { name: photoDescription, type: text, required: false, constraints: U1 ではいつも空。U2 が入れる }
      - { name: isActive, type: boolean, required: true, default: true }
      - { name: isUsed, type: boolean, required: true, default: false }
      - { name: version, type: integer, required: true, default: 1, min: 1 }
      - { name: updatedBy, type: text, required: true }
      - { name: updatedAt, type: datetime, required: true }
    value_objects:
      RecipeLine:
        - { name: itemCode, type: code, required: true, references: Item }
        - { name: quantity, type: integer, required: true, min: 1, max: 999 }
    relationships:
      - { to: Item, cardinality: 0 以上 対 1 以上, direction: Product の構成が Item を指す }

  - name: StaffMember
    owner: Accounts
    description: 社内の担当者。U1 では最初の管理者だけを作る
    attributes:
      - { name: staffId, type: text, required: true, unique: true, min: 1, max: 20, constraints: 半角の英小文字、数字、ハイフン。登録した後は変えられない }
      - { name: name, type: text, required: true, min: 1, max: 50 }
      - { name: isAdmin, type: boolean, required: true, default: false }
      - { name: credential, type: Credential, required: true }
      - { name: failedCount, type: integer, required: true, default: 0, min: 0, max: 5 }
      - { name: lockedUntil, type: datetime, required: false, constraints: この時刻になるまでログインできない }
      - { name: isActive, type: boolean, required: true, default: true, constraints: U1 では変えない。確かめる決まりは U1 が作る }
      - { name: version, type: integer, required: true, default: 1, min: 1 }
    value_objects:
      Credential:
        - { name: passwordProof, type: text, required: true, constraints: 元のパスワードに戻せない形。どこにも表示しない }
        - { name: isTemporary, type: boolean, required: true }
        - { name: temporaryExpiresAt, type: datetime, required: false, constraints: isTemporary のときだけ必ず持つ。出した時刻の 24 時間後 }
    relationships:
      - { to: LoginSession, cardinality: 1 対 0 以上, direction: LoginSession が StaffMember を指す }

  - name: LoginSession
    owner: Accounts
    description: 1 台の機器での、1 回のログイン
    attributes:
      - { name: sessionId, type: text, required: true, unique: true, constraints: 推測できない無作為の値。機器に渡す値と同じものは保存しない }
      - { name: accountKind, type: enum(staff | customer), required: true, constraints: U1 では staff だけ }
      - { name: accountId, type: text, required: true, references: StaffMember }
      - { name: startedAt, type: datetime, required: true }
      - { name: lastUsedAt, type: datetime, required: true, constraints: startedAt 以降 }
    relationships:
      - { to: StaffMember, cardinality: 0 以上 対 1, direction: LoginSession が StaffMember を指す }

  - name: StockLot
    owner: StockPlanning
    description: 入荷分。同じ単品の、同じ日に入荷したひとまとまり。発注が違えば別の入荷分になる
    attributes:
      - { name: lotId, type: text, required: true, unique: true }
      - { name: itemCode, type: code, required: true, references: Item }
      - { name: arrivalDate, type: date, required: true, constraints: 記録する時点の今日以前 }
      - { name: expiryDate, type: date, required: true, constraints: 入荷日に、入荷したときの品質維持可能日数を足した日。後から変えない }
      - { name: receivedQuantity, type: integer, required: true, min: 1 }
      - { name: remainingQuantity, type: integer, required: true, min: 0, constraints: receivedQuantity 以下とは限らない。数え違いの修正で増えることがある }
      - { name: origin, type: enum(purchase | initial), required: true }
      - { name: purchaseNumber, type: text, required: false, constraints: origin が purchase のとき必ず持つ }
      - { name: version, type: integer, required: true, default: 1, min: 1 }
    relationships:
      - { to: Item, cardinality: 0 以上 対 1, direction: StockLot が Item を指す }
      - { to: StockChange, cardinality: 1 対 1 以上, direction: StockChange が StockLot を指す }

  - name: StockChange
    owner: StockPlanning
    description: 在庫の増減の記録
    attributes:
      - { name: stockChangeId, type: text, required: true, unique: true }
      - { name: lotId, type: text, required: true, references: StockLot }
      - { name: kind, type: enum(received | initial | bundled | disposed | damaged | miscounted), required: true, constraints: U1 が作るのは received と initial だけ }
      - { name: quantity, type: integer, required: true, constraints: 増えれば正、減れば負。0 は作らない }
      - { name: quantityBefore, type: integer, required: true, min: 0 }
      - { name: quantityAfter, type: integer, required: true, min: 0, constraints: quantityBefore に quantity を足した数 }
      - { name: businessDate, type: date, required: true }
      - { name: orderNumber, type: text, required: false, constraints: bundled のときだけ }
      - { name: staffId, type: text, required: false, constraints: 命令で作ったときは空 }
      - { name: recordedAt, type: datetime, required: true }
    relationships:
      - { to: StockLot, cardinality: 1 以上 対 1, direction: StockChange が StockLot を指す }

  - name: PlannedUse
    owner: StockPlanning
    description: 使用予定。受付済みの受注が使う単品ごとに 1 つ
    attributes:
      - { name: plannedUseId, type: text, required: true, unique: true }
      - { name: orderNumber, type: text, required: true }
      - { name: itemCode, type: code, required: true, references: Item }
      - { name: shipDate, type: date, required: true }
      - { name: quantity, type: integer, required: true, min: 1 }
    constraints:
      - orderNumber と itemCode の組は 1 つだけ
    relationships:
      - { to: Item, cardinality: 0 以上 対 1, direction: PlannedUse が Item を指す }

  - name: PlannedArrival
    owner: StockPlanning
    description: 入荷予定。まだ入荷していない発注ごとに 1 つ
    attributes:
      - { name: purchaseNumber, type: text, required: true, unique: true }
      - { name: itemCode, type: code, required: true, references: Item }
      - { name: expectedArrivalDate, type: date, required: true }
      - { name: quantity, type: integer, required: true, min: 1 }
    relationships:
      - { to: Item, cardinality: 0 以上 対 1, direction: PlannedArrival が Item を指す }

  - name: OperationEntry
    owner: OperationLog
    description: 操作の記録。足すことと見ることだけができる
    attributes:
      - { name: entryId, type: text, required: true, unique: true, constraints: 後から足したものほど後に並ぶ }
      - { name: occurredAt, type: datetime, required: true }
      - { name: actorKind, type: enum(staff | system), required: true, constraints: system は、この PC で動かした命令 }
      - { name: staffId, type: text, required: false, constraints: actorKind が staff のとき必ず持つ }
      - { name: operationKind, type: text, required: true }
      - { name: targetKind, type: text, required: true }
      - { name: targetId, type: text, required: true }
      - { name: orderNumber, type: text, required: false, constraints: U1 ではいつも空 }
      - { name: customerId, type: text, required: false, constraints: U1 ではいつも空 }
      - { name: content, type: text, required: true, constraints: 個人情報、連絡先の値、パスワードを入れない }
      - { name: personalContent, type: text, required: false, constraints: U1 ではいつも空 }
      - { name: anonymizedAt, type: datetime, required: false, constraints: U1 ではいつも空 }
```

## まとめ

| 情報 | 持ち主 | U1 が作る操作 |
|---|---|---|
| 仕入先、単品、商品 | Catalog | 登録、変更、一覧、使われた印 |
| 担当者 | Accounts | 最初の管理者を作る、仮のパスワードを出し直す、パスワードを決める |
| ログインの状態 | Accounts | 作る、確かめる、終える |
| 入荷分、在庫の増減 | StockPlanning | 入荷分を足す |
| 使用予定、入荷予定 | StockPlanning | 置き換える、消す |
| 操作の記録 | OperationLog | 足す |

## `components.md` に足した項目

情報の持ち主と意味は変えず、次の項目を足した。

| 情報 | 足した項目 | 理由 |
|---|---|---|
| 仕入先、単品、商品 | `updatedBy`、`updatedAt` | 先に変えた人と時刻を知らせるため（K1 の Conflict、AC1.3.4） |
| 担当者 | `credential` の中の、仮かどうかと期限 | 24 時間で切れ、入った直後に新しいパスワードを求めるため（FR2.5、FR2.7） |
| 操作の記録 | `actorKind` | この PC で動かした命令による記録を、担当者の操作と分けるため（K1 の Actor） |

## 確認用のデータの見分け方

確認用の入荷分、入荷予定、使用予定は、発注番号または注文番号が `CHECK-` で始まる（Q6）。新しい情報は増やさない。U4 の発注番号と U5 の注文番号は、`CHECK-` で始まる番号を使わない。
