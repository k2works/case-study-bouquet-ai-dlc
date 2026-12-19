# データの設計：U1 細く通す

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U1 で保存するデータを決めます。もとにしたのは、[部品の一覧](../../../inception/domain-design/components.md)（components）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）、[要件](../../../inception/requirements-analysis/requirements.md)（requirements）と、[質問の回答](functional-design-questions.md)です。値の決まりの詳しい動きは [rules.md](rules.md) にあります。

使う技術には依りません。下の一覧が正本です。

## Entities

```yaml
entities:
  - name: Material
    term: 花材
    owned_by: ProductCatalog
    description: 花束の材料になる花や葉
    attributes:
      - {name: materialId, type: Id, required: true, unique: true, note: 部品が決め、あとから変えない}
      - {name: name, type: 文字, required: true, constraints: 前後の空白を除いて保存する。重なりと 50 文字までの検査は U3}
      - {name: shelfLifeDays, type: 整数, required: true, min: 1, note: 品質維持日数}
      - {name: registeredOrder, type: 整数, required: true, unique: true, min: 1, note: 登録した順。並べるときだけに使う}
      - {name: version, type: 整数, required: true, default: 1, min: 1}
    constraints: []

  - name: Bouquet
    term: 花束
    owned_by: ProductCatalog
    description: 得意先が選ぶ商品
    attributes:
      - {name: bouquetId, type: Id, required: true, unique: true, note: 部品が決め、あとから変えない}
      - {name: name, type: 文字, required: true, constraints: 前後の空白を除いて保存する。50 文字までの検査は U3}
      - {name: price, type: 整数（税込みの円）, required: true, min: 1}
      - {name: recipe, type: RecipeLine の並び, required: true, min_items: 1}
      - {name: listed, type: はい・いいえ, required: true, note: 商品一覧に出すか}
      - {name: registeredOrder, type: 整数, required: true, unique: true, min: 1}
      - {name: version, type: 整数, required: true, default: 1, min: 1}
    constraints:
      - recipe に、同じ花材は 1 回だけ入る

  - name: RecipeLine
    term: 構成の行
    owned_by: ProductCatalog
    description: 花束の中の値。単独では存在しない
    attributes:
      - {name: materialId, type: Id, required: true, references: Material}
      - {name: quantity, type: 整数, required: true, min: 1}

  - name: Order
    term: 受注
    owned_by: Ordering
    description: 確定した 1 回の注文。確定したあとは、状態と取り消した日時のほかを変えない
    attributes:
      - {name: orderNumber, type: 文字, required: true, unique: true, constraints: 「A-」と 4 桁以上の数字, note: 受注番号}
      - {name: submissionKey, type: 文字, required: true, unique: true, constraints: 推測できない値, note: 1 回の注文を見分ける値}
      - {name: channel, type: 文字, required: true, allowed: [web, phone], note: U1 で作るのは web だけ}
      - {name: orderedAt, type: 日時（日本時間）, required: true}
      - {name: deliveryDate, type: 日付, required: true}
      - {name: shippingDate, type: 日付, required: true, constraints: deliveryDate の前日}
      - {name: recipientName, type: 文字, required: true, personal: true}
      - {name: recipientAddress, type: 文字, required: true, personal: true}
      - {name: recipientPhone, type: 文字, required: true, personal: true}
      - {name: message, type: 文字, required: false, personal: true}
      - {name: customerName, type: 文字, required: true, personal: true}
      - {name: customerPhone, type: 文字, required: true, personal: true}
      - {name: customerEmail, type: 文字, required: false, personal: true}
      - {name: bouquetId, type: Id, required: true, references: Bouquet}
      - {name: bouquetName, type: 文字, required: true, note: 注文時の値の写し}
      - {name: price, type: 整数（税込みの円）, required: true, min: 1, note: 注文時の値の写し}
      - {name: requiredMaterials, type: RequiredMaterial の並び, required: true, min_items: 1, note: 注文時の構成の写し}
      - {name: status, type: 文字, required: true, allowed: [accepted, cancelled], default: accepted, note: U1 で作るのは accepted だけ}
      - {name: cancelledAt, type: 日時（日本時間）, required: false, note: U9 から入る}
    constraints:
      - status が cancelled のときだけ、cancelledAt が入る

  - name: RequiredMaterial
    term: 必要な花材
    owned_by: Ordering
    description: 受注の中の値。名前は写さず、商品の今の名前を示す
    attributes:
      - {name: materialId, type: Id, required: true, references: Material}
      - {name: quantity, type: 整数, required: true, min: 1}

  - name: Stock
    term: 現在の在庫
    owned_by: Inventory
    description: 1 つの花材の、入荷日ごとの残りの本数。記録がないことは「在庫が未入力」を表す
    attributes:
      - {name: materialId, type: Id, required: true, unique: true, references: Material}
      - {name: lots, type: Lot の並び, required: true, min_items: 0, note: 行が 1 つもなければ 0 本}
      - {name: countedAt, type: 日時（日本時間）, required: true, note: 在庫を入力した日時}
      - {name: changedAt, type: 日時（日本時間）, required: true, note: 最後に変えた日時。U1 では countedAt と同じ値になる}
      - {name: version, type: 整数, required: true, default: 1, min: 1}
    constraints:
      - lots に、同じ入荷日は 1 回だけ入る

  - name: Lot
    term: 入荷分
    owned_by: Inventory
    description: 現在の在庫の中の値
    attributes:
      - {name: arrivedOn, type: 日付, required: true, constraints: 保存した日まで}
      - {name: quantity, type: 整数, required: true, min: 0}

  - name: StaffAccount
    term: スタッフ
    owned_by: StaffAccess
    description: スタッフ用の画面を使える人
    attributes:
      - {name: loginName, type: 文字, required: true, unique: true, constraints: 前後の空白を除く。大文字と小文字を区別する}
      - {name: displayName, type: 文字, required: true, constraints: 前後の空白を除く}
      - {name: passwordHash, type: 文字, required: true, secret: true, note: 元に戻せない形にしたパスワード}
      - {name: active, type: はい・いいえ, required: true, default: はい, note: いいえにする操作は U7}

  - name: StaffSession
    term: ログイン中の状態
    owned_by: StaffAccess
    description: ログインしてからログアウトするまでの 1 回
    attributes:
      - {name: sessionId, type: 文字, required: true, unique: true, secret: true, constraints: 推測できない値}
      - {name: loginName, type: 文字, required: true, references: StaffAccount}
      - {name: lastOperatedAt, type: 日時（日本時間）, required: true}

relationships:
  - {from: Bouquet, to: Material, cardinality: 多対多, direction: Bouquet の recipe が Material を指す}
  - {from: Order, to: Bouquet, cardinality: 多対 1, direction: Order が Bouquet を指す}
  - {from: Order, to: Material, cardinality: 多対多, direction: Order の requiredMaterials が Material を指す}
  - {from: Stock, to: Material, cardinality: 0 か 1 対 1, direction: Stock が Material を指す}
  - {from: StaffSession, to: StaffAccount, cardinality: 多対 1, direction: StaffSession が StaffAccount を指す}
```

## まとめ

| データ | 持ち主の部品 | U1 でできること |
| :--- | :--- | :--- |
| Material（花材） | ProductCatalog | 登録する、一覧にする |
| Bouquet（花束） | ProductCatalog | 登録する、一覧にする |
| Order（受注） | Ordering | 確定したときに作る、一覧にする |
| Stock（現在の在庫） | Inventory | 入れ替える、読む |
| StaffAccount（スタッフ） | StaffAccess | コマンドで登録する |
| StaffSession（ログイン中の状態） | StaffAccess | ログインで作り、ログアウトで消す |

在庫推移の結果は保存しません（components の InventoryProjection、ADR-005）。

### 部品の一覧との違い

| 違い | 理由 |
| :--- | :--- |
| Material と Bouquet に `registeredOrder` を足した | 登録した順に並べるため（質問の Q1） |
| Stock に `changedAt` を足した | 先に変更があったときに、その日時を返すため。U2 の「入荷した」は、在庫を変えても `countedAt` を変えないので、別に持つ |
| Material と Bouquet の `changedAt` は、まだ持たない | 変更する操作がないため。U3 で足す |
| Bouquet の写真と説明は、まだ持たない | 写真は U3 で作るため |
| ArrivalPlan と LoginFailure は、まだ作らない | 入荷予定は U2、5 回の誤りは U7 で作るため |

後の単位がデータの形を足すときは、架空のデータから作り直します。古いデータを移す仕組みは作りません（NFR13）。
