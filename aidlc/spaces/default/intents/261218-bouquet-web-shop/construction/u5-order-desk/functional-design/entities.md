# データの設計：U5 受注の確認

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U5 で扱うデータを決めます。もとにしたのは次の文書です。

- [部品の一覧](../../../inception/domain-design/components.md)（components）
- [受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT5
- [要件](../../../inception/requirements-analysis/requirements.md)（requirements）の FR3.1 から FR3.4
- [判断の記録](../../../inception/domain-design/decisions.md)の ADR-006
- [U1 のデータの設計](../../u1-walking-skeleton/functional-design/entities.md)
- [質問の回答](functional-design-questions.md)

値の決まりの詳しい動きは [rules.md](rules.md) にあります。

U5 は、保存する表と項目を足しません。受注（Order）と必要な花材（RequiredMaterial）は、U1 の形のままです。U5 で決めるのは、受注を探す条件、一覧の 1 ページ、受注 1 件の内容の形です。どれも保存しません。

使う技術には依りません。下の一覧が正本です。

## Entities

```yaml
entities:
  - name: OrderQuery
    term: 受注を探す条件
    owned_by: Ordering
    stored: false
    description: >
      S2 で受注を探す条件。CT5 の listOrders の input と同じ形。
      StaffUI が S2 のアドレスの値から作り、Ordering が一覧を返す。個人情報を含まない
    attributes:
      - {name: scope, type: upcoming か past, required: true, constraints: 省くか読めなければ upcoming}
      - {name: deliveryDate, type: 日付, required: false, constraints: 省けば「すべて」。前日の出荷日が範囲に入らない日は「すべて」。日付として読めない値は、StaffUI が省いて渡す（Q5、Q13）}
      - {name: shippingDate, type: 日付, required: false, constraints: 省けば「すべて」。範囲に入らない日は「すべて」。読めない値は StaffUI が省いて渡す}
      - {name: page, type: 整数, required: false, constraints: 1 から数える。1 ページは 50 件。CT5 では省くと全件。S2 では StaffUI が必ず渡し、アドレスにないとき、読めないとき、0 以下のときは 1 を渡す。Ordering は 0 以下を 1 に、最後より大きい値を最後のページにする（Q4、Q11）}
      - {name: now, type: 日時, required: true, constraints: 受け取る側の時計を日本時間で読む（U1 の BR9.3）}
    constraints:
      - upcoming は出荷日が今日以降、past は出荷日が昨日まで
      - 届け日の絞り込みは、出荷日が届け日の前日の受注を探すことに読み替える（Q3）

  - name: OrderPage
    term: 受注の一覧の 1 ページ
    owned_by: Ordering
    stored: false
    description: >
      CT5 の listOrders の ok の答え。条件に合う受注のうち、示すページの分と、件数と、選べる日の並び
    attributes:
      - {name: orders, type: OrderSummary の並び, required: true, constraints: page を受け取ったときは 50 件まで。省いたときは全件。並びの決まりは BR29.2}
      - {name: totalCount, type: 0 以上の整数, required: true, constraints: 絞り込んだあとの全件数}
      - {name: page, type: 整数, required: false, constraints: page を受け取ったときだけ返す。実際に示すページ。最後のページより大きい値を受けたときは最後のページ（Q4、Q11）}
      - {name: appliedDeliveryDate, type: 日付, required: false, constraints: 実際に使った届け日の絞り込み。「すべて」として扱ったときは返さない（Q13）}
      - {name: appliedShippingDate, type: 日付, required: false, constraints: 実際に使った出荷日の絞り込み。「すべて」として扱ったときは返さない（Q13）}
      - {name: selectableDeliveryDates, type: 日付の並び, required: true, constraints: その範囲に受注がある届け日。範囲の並びの順}
      - {name: selectableShippingDates, type: 日付の並び, required: true, constraints: その範囲に受注がある出荷日。範囲の並びの順}
    constraints:
      - 選べる日の並びは、範囲（今日以降か過去）だけで決め、もう一方の絞り込みには左右されない
      - 選べる日の並びには、受注がある日だけを入れる。選んだ日に受注がなくなったときに、その日を並びに足すのは StaffUI（Q13）

  - name: OrderSummary
    term: 一覧の受注
    owned_by: Ordering
    stored: false
    description: >
      U1 の形のまま。CT5 の OrderSummary。届け先の名前を含むので、文字にしたときは受注番号だけを出す（U1 の BR9.1）
    attributes:
      - {name: orderNumber, type: 受注番号, required: true}
      - {name: orderedAt, type: 日時, required: true}
      - {name: bouquetName, type: 文字, required: true, constraints: 注文時の花束名（ADR-006）}
      - {name: shippingDate, type: 日付, required: true}
      - {name: deliveryDate, type: 日付, required: true}
      - {name: recipientName, type: 文字, required: true, personal: true}
      - {name: channel, type: web か phone, required: true, constraints: U5 では web だけができる}
      - {name: status, type: accepted か cancelled, required: true, constraints: U5 では accepted だけができる}

  - name: OrderDetail
    term: 受注 1 件の内容
    owned_by: Ordering
    stored: false
    description: >
      CT5 の getOrder の ok の答え。受注の表と必要な花材の表から作り、花材の名前だけを ProductCatalog の今の値で補う（ADR-006）。
      個人情報を含むので、文字にしたときは受注番号だけを出す
    attributes:
      - {name: summary, type: OrderSummary, required: true}
      - {name: recipient, type: 名前と住所と電話番号, required: true, personal: true, constraints: 保存した値のまま。住所の改行も残す}
      - {name: message, type: 文字, required: false, personal: true, constraints: なければ空}
      - {name: customer, type: 名前と電話番号とメールアドレス, required: true, personal: true, constraints: メールアドレスは、なければ空}
      - {name: price, type: 円, required: true, constraints: 注文時の値}
      - {name: requiredMaterials, type: 必要な花材の並び, required: true, constraints: 1 件以上。花材の番号、今の名前、注文時の本数。並びは BR31.3}
      - {name: cancelledAt, type: 日時, required: false, constraints: U9 で使う。U5 では空}
    constraints:
      - 価格、花束名、本数は、注文時の値を示し、花束を直しても変わらない（FR1.7、ADR-006）
```

## データのつながり

```mermaid
erDiagram
    ORDER ||--|{ REQUIRED_MATERIAL : "必要な花材"
    MATERIAL ||--o{ REQUIRED_MATERIAL : "今の名前を補う"
    ORDER {
        string orderNumber
        datetime orderedAt
        date deliveryDate
        date shippingDate
        string bouquetName
        int price
    }
    REQUIRED_MATERIAL {
        string materialId
        int quantity
    }
    MATERIAL {
        string materialId
        string name
    }
```

文章で表すと、受注 1 件は 1 件以上の必要な花材を持ちます。必要な花材は、花材の番号と注文時の本数を持ち、名前は花材の今の名前で補います。どれも U1 の形のままです。

## まとめ

| データ | 保存するか | U5 で決めたこと |
| :--- | :--- | :--- |
| 受注を探す条件（OrderQuery） | しない | 範囲、届け日、出荷日、ページと、読めない値の扱い |
| 受注の一覧の 1 ページ（OrderPage） | しない | 50 件ずつ、件数、選べる日の並び |
| 一覧の受注（OrderSummary） | しない | 変えない。U1 のまま |
| 受注 1 件の内容（OrderDetail） | しない | 示す項目と、必要な花材の名前の補い方 |
| 受注（Order）、必要な花材（RequiredMaterial） | する | 変えない。U1 のまま |

### 部品の一覧との違い

ありません。OrderQuery、OrderPage、OrderDetail は CT5 にある形です。Ordering は、花材の名前を ProductCatalog の窓口（CT2 の `listMaterials`）から読みます。Ordering は、もとから ProductCatalog に頼っているので、部品どうしの新しい矢印はありません。

CT5 の `listOrders` の答えの名前は、`orders`、`totalCount`、`selectableDeliveryDates`、`selectableShippingDates` です。U5 は、任意の項目を 3 つ足します。どれも任意の項目を足すだけなので、受け渡しの決まりの「足す変更」に当たります。

| 項目 | 足す理由 |
| :--- | :--- |
| `page` | 示したページの番号。最後のページより大きい値を受けたときに、どのページを示したかを画面に伝えるため（Q4） |
| `appliedDeliveryDate`、`appliedShippingDate` | 実際に使った絞り込みの日。選んだ日を選択欄に残すかどうかを、画面が範囲の決まりを持たずに決めるため（Q13） |

CT5 の「page を省くと全件を返す」は変えません。S2 からは、StaffUI が page を必ず渡します（Q11）。
