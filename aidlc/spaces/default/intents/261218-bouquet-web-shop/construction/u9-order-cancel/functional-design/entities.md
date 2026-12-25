# データの設計：U9 キャンセル

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U9 で扱うデータを決めます。もとにしたのは次の文書です。

- [部品の一覧](../../../inception/domain-design/components.md)（components）の Ordering と Order
- [受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT5 と CT6
- [要件](../../../inception/requirements-analysis/requirements.md)（requirements）の FR7.1 から FR7.4、NFR8、NFR11、NFR14
- [U1 のデータの設計](../../u1-walking-skeleton/functional-design/entities.md)、[U5 のデータの設計](../../u5-order-desk/functional-design/entities.md)、[U8 のデータの設計](../../u8-phone-order/functional-design/entities.md)
- [質問の回答](functional-design-questions.md)

値の決まりの詳しい動きは [rules.md](rules.md) にあります。

U9 は、保存する表と項目を足しません。表の形の番号は 6 のままで、データの作り直しも要りません。受注の表は U1 から「状態」（`accepted` か `cancelled`）と「取り消した日時」（空でもよい）の 2 つの項目を持っています。取り消しは、この 2 つの値を変えるだけです（Q1）。取り消しの理由と、取り消したスタッフは保存しません。

U9 で決めるのは、取り消せるかどうか（Cancellation）、取り消しの結果（CancelOutcome）、S2 から取り消しを頼む値（CancelRequest）、取り消したあとに S2 に戻すときの値（CancelNotice）です。どれも保存しません。

使う技術には依りません。下の一覧が正本です。

## Entities

```yaml
entities:
  - name: Order
    term: 受注
    owned_by: Ordering
    stored: true
    description: >
      U1 の形のまま。U9 では status と cancelledAt を、取り消すときにだけ変える。ほかの項目は変えない
    attributes:
      - {name: status, type: accepted か cancelled, required: true, default: accepted, constraints: 受け付けたときは accepted。取り消すと cancelled。cancelled から accepted には戻さない（BR43.2、BR44.4）}
      - {name: cancelledAt, type: 日時（秒まで、時差付き）, required: false, constraints: status が cancelled のときだけ値を持つ。取り消した操作で 1 回読んだ now を秒に切り捨てて入れる。あとから変えない（BR43.2）}
      - {name: shippingDate, type: 日付, required: true, constraints: U1 のまま。取り消せるかを決めるのに使う（BR43.1）}
    constraints:
      - status が accepted なら cancelledAt は空、cancelled なら cancelledAt に値がある
      - 取り消した受注も消さない。必要な花材の行も残す（BR44.1、BR44.3）
      - 取り消しの理由、取り消したスタッフの名前は持たない（Q1）

  - name: Cancellation
    term: 取り消せるか
    owned_by: Ordering
    stored: false
    description: >
      受注 1 件を、いま取り消せるかどうか。Ordering が、受注の status と出荷日と、その操作で 1 回読んだ now から決める（CT5 の決まり）。
      StaffUI は日付から計算しない
    attributes:
      - {name: value, type: possible か tooLate か alreadyCancelled, required: true, constraints: 決め方は BR43.1}
    constraints:
      - OrderDetail に入れて返す（CT5 の OrderDetail の cancellation。since U9）

  - name: OrderDetail
    term: 受注 1 件の内容
    owned_by: Ordering
    stored: false
    description: U5 の形に、CT5 が U9 から持つと決めた 2 つの項目を足す
    attributes:
      - {name: cancelledAt, type: 日時, required: false, constraints: 取り消した受注だけ値を持つ。S2 の内容に「取り消した日時」として示す（BR45.1、Q5）}
      - {name: cancellation, type: Cancellation, required: true, constraints: getOrder に渡した now で決める（BR43.1）}

  - name: OrderSummary
    term: 一覧の受注
    owned_by: Ordering
    stored: false
    description: U5 の形のまま。status から、StaffUI が「取り消し」の目印を作る
    attributes:
      - {name: status, type: accepted か cancelled, required: true, constraints: cancelled なら目印の欄に「取り消し」（BR45.2）}

  - name: CancelOutcome
    term: 取り消しの結果
    owned_by: Ordering
    stored: false
    description: CT5 の cancelOrder の答え
    attributes:
      - {name: kind, type: cancelled か alreadyCancelled か tooLate か notFound, required: true, constraints: 決め方は BR43.2、BR43.3}
      - {name: detail, type: OrderDetail, required: false, constraints: cancelled と alreadyCancelled のときだけ持つ（CT5）。NFR Requirements の Q14 で廃した。下の constraints を正とする}
    constraints:
      - 内容（OrderDetail）は持たない。答えは結果の種類と受注番号だけで、内容は 303 で移った先の S2 が getOrder で読む（BR43.5。NFR Requirements の Q14。CT5 の cancelled と alreadyCancelled から OrderDetail を除く）
      - 保存先の故障は、答えではなく故障として呼んだ側に返す（BR45.5）

  - name: CancelRequest
    term: 取り消しの頼み
    owned_by: StaffUI
    stored: false
    description: >
      S2 の「この受注を取り消す」と、確認の窓の「はい、取り消す」が、送る本文で送る値。
      取り消したあとに同じ一覧に戻るため、今の一覧の選び方も一緒に送る（Q4）
    attributes:
      - {name: order, type: 受注番号, required: true, constraints: 「A-」と 4 桁以上の数字。形に合わなければ notFound（U5 の BR31.4）}
      - {name: scope, type: upcoming か past, required: false, constraints: U5 の BR30.2 のアドレスの値と同じ決まりで読む}
      - {name: deliveryDate, type: 日付, required: false, constraints: 同上}
      - {name: shippingDate, type: 日付, required: false, constraints: 同上}
      - {name: page, type: 整数, required: false, constraints: 同上}
    constraints:
      - POST で、ログインのセッションと、偽の送信を見分ける印（CSRF の印）を付けて送る（BR47.2）
      - 個人情報を含まない

  - name: CancelNotice
    term: 取り消しの知らせ
    owned_by: StaffUI
    stored: false
    description: >
      確認の窓の「はい、取り消す」のあと、S2 に移るときにアドレスに入れる値。S2 が知らせの文を作るのに使う（Q4）。
      個人情報を含まない
    attributes:
      - {name: orderNumber, type: 受注番号, required: true, constraints: S2 の order の値（U5 の BR30.2 のまま）}
      - {name: cancel, type: done か already か tooLate, required: true, constraints: done は取り消した、already はすでに取り消されていた、tooLate は期限を過ぎていた（BR45.5）。NFR Design の Q13 で notFound を足した（見つからなかった。文は作らず、操作の場所を移す先を決めるだけ）}
    constraints:
      - アドレスの値の名前は cancel とする。知らせを示したら、全画面用の動きのファイルが、U8 と同じ仕組み（data-drop-address-values）で cancel だけをアドレスから除く（BR45.5、Q4）
      - S2 は、内容を読めて、その受注の今の状態が値に合うときだけ知らせを示す。読めて合わないときは、知らせを示さない（BR45.5）
      - 一覧か内容を読めないときは、受注番号が決まった形なら、値に合わせて「取り消しは済んでいます」か「取り消していません」の文を示す（BR45.5、Q18）
      - 知らせは、件数の文とは別の要素に出す（BR45.5、Q16）

  - name: PhoneOrderOutcome
    term: 電話の注文を受け付けた知らせ
    owned_by: StaffUI
    stored: false
    description: U8 の形のまま。U9 では、知らせを選ぶときに、選んだ受注の status も見る
    constraints:
      - 選んだ電話の受注の status が cancelled なら、「受け付けました」の代わりに「取り消されています」の文を示す（BR45.8、Q14）
```

## 用語の対応

| 業務用語 | コードの名前 | 意味 |
| :--- | :--- | :--- |
| 取り消し | `status` の `cancelled` | 受注を取り消した状態。元に戻さない |
| 取り消した日時 | `cancelledAt` | 受注を取り消した時刻（秒まで） |
| 取り消せるか | `Cancellation`（`possible`、`tooLate`、`alreadyCancelled`） | いま取り消せるか。Ordering が決める |
| 取り消しの結果 | `CancelOutcome` | cancelOrder の答え |
| 取り消しの頼み | `CancelRequest` | S2 から送る受注番号と一覧の選び方 |
| 取り消しの知らせ | `CancelNotice` | 取り消したあとに S2 で示す知らせの値 |
| 取り消しの目印 | 目印の欄の「取り消し」 | 一覧と内容で、取り消した受注と分かる印 |

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | 初めて書いた | U9 の機能の設計 |
| 2026-12-24 | CancelNotice に、読めないときの文と知らせの要素を、PhoneOrderOutcome に status を見ることを足した | 見直し（review-01）の R-01、R-03、R-05 |
| 2026-12-24 | CancelOutcome が内容を持たないことを足した（detail は廃した） | NFR Requirements の見直し（review-01）の R-01（Major）。NFR Requirements の Q14 |
| 2026-12-24 | CancelNotice の cancel に notFound を足した | NFR Design の見直し（review-01）の R-01（Major）。NFR Design の Q13 |
