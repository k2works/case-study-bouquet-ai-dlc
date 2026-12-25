# データの設計：U8 電話注文

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U8 で扱うデータを決めます。もとにしたのは次の文書です。

- [部品の一覧](../../../inception/domain-design/components.md)（components）
- [受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT4 と CT5
- [要件](../../../inception/requirements-analysis/requirements.md)（requirements）の FR6.1、FR6.2、NFR7、NFR8、NFR11
- [U1 のデータの設計](../../u1-walking-skeleton/functional-design/entities.md)、[U4 のデータの設計](../../u4-web-order/functional-design/entities.md)、[U5 のデータの設計](../../u5-order-desk/functional-design/entities.md)
- [質問の回答](functional-design-questions.md)

値の決まりの詳しい動きは [rules.md](rules.md) にあります。

U8 は、保存する表と項目を足しません。表の形の番号は 6 のままです。受注（Order）の `channel` は U1 から `web` と `phone` の 2 つを持つので、電話の受注は `phone` を入れて保存するだけです（Q7）。受けたスタッフの名前と、電話を受けた時刻は保存しません。

U8 で決めるのは、S7 の入力（PhoneOrderInput）と、S7 から S2 に戻すときの値（PhoneOrderOutcome）です。どちらも保存しません。

使う技術には依りません。下の一覧が正本です。

## Entities

```yaml
entities:
  - name: PhoneOrderInput
    term: 電話の注文の入力
    owned_by: StaffUI
    stored: false
    description: >
      S7 でスタッフが入力する値。花束の選択と、U4 の OrderInput と同じ欄でできている。
      StaffUI が受け取り、花束の番号と OrderInput に分けて、CT4 の checkOrder と placeOrder に渡す（Q1）。
      個人情報を含むので、アドレスと記録に出さない（U4 の BR28.3）
    attributes:
      - {name: bouquetId, type: 花束の番号, required: true, constraints: 「出す」の花束のどれか。選ばれていなければ「花束を選んでください」（BR38.2）。決まった形（UUID の正規の形）でない値は、選ばれていないとみなす}
      - {name: order, type: OrderInput（U1、U4）, required: true, constraints: 欄と決まりは U4 の BR23.1 から BR23.6 のまま。CT4 の getInputRules で読む（BR38.1）}
      - {name: submissionKey, type: 文字, required: true, constraints: S7 の入力の画面を開いたときに StaffUI が作る。16 進の小文字 32 桁。形が違えば 400 で断る。確認の画面、入力に戻る操作、送り直しで同じ値を使う（BR39.2）}
      - {name: quote, type: Quote（U1）, required: false, constraints: 確認の画面で受け取った価格と構成。確定のときに送る}
    constraints:
      - S7 の欄の並びは、花束、届け日、届け先の名前、住所、電話番号、お届けメッセージ、注文者の名前、電話番号、メールアドレスとする（BR38.3）
      - 入力は、入力の画面と確認の画面の間を、送る本文の見えない欄で受け渡す。サーバーには保存しない（U4 の BR25.1 と同じ）

  - name: Order
    term: 受注
    owned_by: Ordering
    stored: true
    description: >
      U1 の形のまま。U8 では、電話で受けた受注にも同じ形を使う
    attributes:
      - {name: channel, type: web か phone, required: true, constraints: S7 から受け付けた受注は phone。C3 から受け付けた受注は web。あとから変えない（BR40.1）}
      - {name: orderedAt, type: 日時, required: true, constraints: 受け取る側が受け付けた時刻。電話を受けた時刻ではない（Q7）}
    constraints:
      - ほかの項目、受注番号の付け方、必要な花材の作り方は、WEB の受注と同じ（U1 の BR4.1 から BR4.7）
      - 電話の受注も、受注一覧と在庫推移に、WEB の受注と同じように入る（FR6.2、BR40.2）

  - name: OrderSummary
    term: 一覧の受注
    owned_by: Ordering
    stored: false
    description: U5 の形のまま。channel から、StaffUI が目印の文を作る
    attributes:
      - {name: channel, type: web か phone, required: true, constraints: phone なら目印の欄に「電話」（BR40.3）}

  - name: PhoneOrderOutcome
    term: 電話の注文を受け付けた知らせ
    owned_by: StaffUI
    stored: false
    description: >
      S7 で受け付けたあと、S2 に移るときにアドレスに入れる値。S2 が知らせの文を作るのに使う（Q5）。
      個人情報と submissionKey を含まない
    attributes:
      - {name: orderNumber, type: 受注番号, required: true, constraints: 「A-」と 4 桁以上の数字。S2 の `order` の値に入れる（U5 の BR30.2 のまま）}
      - {name: accepted, type: placed か resent, required: true, constraints: placed は新しく受け付けたとき、resent は送り直しで先の受注を返したとき（BR39.3）}
      - {name: differsFromAccepted, type: はい・いいえ, required: true, constraints: resent のときだけ意味を持つ。送り直した内容が、先に受け付けた内容と違うか（CT4 の placed の differsFromAccepted）}
    constraints:
      - アドレスの値の名前は、`order`（受注番号）、`phoneOrder`（placed か resent）、`differs`（違うときだけ yes）とする（BR39.4）
      - S2 は、一覧と内容を読めて、その受注番号の受注が見つかり、channel が phone のときだけ「受け付けました」の知らせを示す。見つからないか web のときは、知らせを示さず、U5 の動きのままにする（BR39.4）
      - S2 が一覧か内容を読めないときは、受注番号が決まった形なら「電話の注文 A-0014 は受け付けています。受注を読み込めないため、内容を示せません。入力し直さないでください」を示す（BR39.4、Q14）
      - 知らせを示したら、全画面用の動きのファイルが、アドレスから `phoneOrder` と `differs` を除く。読み直しても知らせは出ない。JavaScript が動かないときは、読み直すと同じ知らせが出る（BR39.4、Q16）
```

## 用語の対応

| 業務用語 | コードの名前 | 意味 |
| :--- | :--- | :--- |
| 電話の注文 | `channel` の `phone` | スタッフが S7 で入力して受け付けた受注 |
| 電話の注文の入力 | `PhoneOrderInput` | S7 の花束の選択と、注文の入力の欄 |
| 電話の注文を受け付けた知らせ | `PhoneOrderOutcome` | S2 に戻ったときに示す知らせの値 |
| 電話の目印 | 目印の欄の「電話」 | 一覧と内容で、電話の注文と分かる印 |

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | PhoneOrderInput の submissionKey に形を、PhoneOrderOutcome の制約に、アドレスの値の名前、読めないときの知らせ、読み直しで出さない仕組みを足した | 見直し（review-01）の R-01、R-02、R-03 |
