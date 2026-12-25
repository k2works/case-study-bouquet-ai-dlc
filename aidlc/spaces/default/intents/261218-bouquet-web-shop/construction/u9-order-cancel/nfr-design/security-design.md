# 安全の設計：U9 キャンセル

[安全の要件](../nfr-requirements/security-requirements.md)（NFR7.40 から NFR7.42、NFR8.17）を、どう満たすかを決めます。質問の答えは[質問のファイル](nfr-design-questions.md)にあります。

番号は [U8 の SD44 から SD49](../../u8-phone-order/nfr-design/security-design.md) の続きです。U1 から U8 の安全の設計（入り口の確かめ、CSRF、`no-store`、文字を文字として示すこと、記録に個人情報を書かないこと）は、そのまま続きます。

取り消しは元に戻せない操作です。そのため、変えてよい受注の条件を受け取る側の 1 つの更新の文に持ち（TSD-16）、画面から送られた値には頼りません。

## SD50 2 つの POST の受注番号の確かめ（NFR7.40、要件の Q15、Q2）

- 取り消しの受け取る部品（`OrderCancelController`）は、送られた本文の `order` が、ちょうど 1 つあり、`OrderNumbers.isWellFormed`（U8 の LC24。中身は `OrderNumber.parse`）に合うときだけ Ordering に渡します
- 合わない（欠けた、空、2 つ以上、`B-1`、長い値、記号、改行）ときは、Ordering を呼ばずに、送られた選び方で一覧だけを読み、内容を開かずに 404 の S2 を返します。取り消しの知らせの要素には、決まった文「この受注は見つかりません。一覧から受注を選び直してください」だけを入れ、送られた値は画面にも記録にも出しません
- Ordering の `cancelOrder` も、`getOrder` と同じく `OrderNumber.parse` で形を確かめ、合わなければ保存先を読まずに notFound を返します（呼ぶ側の誤りへの備え。SD30 と同じ）
- 更新の文と状態の読み直しの文は、受注番号、今日の日付、取り消した日時を、JdbcClient の名前付きの値として渡し、文字をつないで文を作りません（今の `JdbcOrderRepository` の書き方）
- 一覧の選び方（scope、deliveryDate、shippingDate、page）は、今の `OrderChoice` が形を確かめ、合わない値は無いものとします（U5 のまま）

```text
cancel(number, sent, now):
  order = single(sent, "order").filter(OrderNumbers::isWellFormed)
  if order is empty  -> 404 の S2（一覧だけ）。refused notFound unreadable を記録
  outcome = ordering.cancelOrder(order, now)   // 故障は RD67
  -> 303 S2(選び方, order, cancel=値)          // notFound は cancel=notFound（Q13）
```

## SD51 S2 の `cancel` の値（NFR7.40、Q6）

- StaffUI に、取り消しの知らせを選ぶ部品（仮に `CancelNotice`）を置きます。保存先は読みません

| 値 | 受け付ける形 | ほかの値 |
| :--- | :--- | :--- |
| `cancel` | `done`、`already`、`tooLate`、`notFound` のどれか 1 つで、値がちょうど 1 つ（`notFound` は Q13 で足した。文は作らず、操作の場所を移す先を決めるだけ。RD75） | 無いものとする（`cancel=x`、`cancel=done&cancel=done`、長い値） |
| `order` | U8 の SD46 と同じ（`OrderNumbers.isWellFormed`） | 無いものとする |

- 内容を読めたときは、その受注の今の状態が値に合うとき（done と already は cancelled、tooLate は取り消せるかが tooLate）だけ文を選びます。受け付けた受注に `cancel=done` を付けても、知らせは出ません
- 一覧か内容を読めないときは、`order` が形に合うときだけ、BR45.5 の「取り消しは済んでいます」か「取り消していません」の文を選びます。状態を確かめられないので、文は Ordering が返した答えで移ったアドレスを前提にしたものです（BR45.5）
- 形は正しいが無い受注番号（`A-9999`）では、内容が見つからないので知らせを選ばず、U5 の「この受注は見つかりません」だけが出ます。`cancel=notFound` のときは、その文に操作の場所を移します。内容が見つかる受注に `cancel=notFound` を付けても、何も出ず、操作の場所も移りません
- 部品が返すのは、知らせの種類だけです。文はひな型が持ち、受注番号だけを `th:text` で入れます。`th:utext` は使いません
- 試験の境目の値は、U8 の SD46 の受注番号の値と、`cancel` の 3 つの値と大文字の違い（`Done`）、空、2 つの値です

## SD52 入り口と答えのヘッダー（NFR7.41、NFR8.17）

- 2 つの POST のアドレスは `/staff/orders` の下に置きます（仮に `POST /staff/orders/cancel-check` と `POST /staff/orders/cancel`。U3 の `remove-check` と `remove` と同じ名付け）。今の `StaffGateFilter` がログインを確かめ、ログインがなければログインの画面に移します。Spring Security の `CookieCsrfTokenRepository` が、確かめの値のない POST と違う値の POST を 403 で断ります。入り口の例外の一覧（`PublicAddresses`）には足しません
- 2 つのアドレスの GET は、取り消しの受け取る部品が何も読まずに `SeeOther.to(StaffAddresses.ORDERS)` を返します（U8 の S7 の GET と同じ。BR45.9）
- 2 つの POST の答えと S2 の答えは、今のスタッフ用の画面と同じく `Cache-Control: no-store` です
- 受注番号と一覧の選び方は、送る本文だけで渡します。S2 へ移るアドレスには、U5 の値（scope、deliveryDate、shippingDate、page、order）と `cancel` だけを入れます。アドレスを作るのは今の `OrderChoice.address` の作り方で、`cancel` の値は部品が持つ 3 つの決まった文字だけです
- 取り消せるスタッフを分ける役割はありません（要件のまま）

## SD53 得意先の画面から取り消しを呼ばないこと（NFR7.42、Q8）

- `ComponentBoundaryTest` に、StorefrontUI のクラスが `Ordering` の `cancelOrder` を呼ばない決まりを足します。決まりは名前の付いた値（`ArchRule`）にして、2 つの試験で使います

```text
NO_STOREFRONT_CANCEL = classes().that().resideInAPackage("..storefrontui..")
    .should(notUseCancelOrder)   // 名前の付いた ArchCondition（Q16）
notUseCancelOrder(cls):
  for use in cls.getMethodCallsFromSelf() + cls.getMethodReferencesFromSelf():
    if use.target owner is Ordering and name is "cancelOrder": 違反
試験 1：本番のクラス（今の読み込み。試験のクラスは入らない）に当てて、違反 0
試験 2：CancelCallProbe だけを読み込んで当て、違反がちょうど 1 つ
試験 3：CancelReferenceProbe だけを読み込んで当て、違反がちょうど 1 つ
```

- `callMethodWhere` は呼び出しだけを見て、`ordering::cancelOrder` のようなメソッド参照を見逃すので使いません（Q16）。StorefrontUI は Ordering のほかの操作を使うので、Ordering のクラスに頼らないという決まりにはしません
- 違反の部品は 2 つで、どちらも `src/test` の `com.example.bouquet.storefrontui` のパッケージに置きます。`CancelCallProbe` は `Ordering.cancelOrder` を 1 回直接呼び、`CancelReferenceProbe` は `ordering::cancelOrder` をメソッド参照で持ちます。動かさず、読み込むだけです。今の決まりは試験のクラスを読み込まない（`DO_NOT_INCLUDE_TESTS`）ので、ほかの決まりには引っかかりません
- どちらも名前に `Probe` を含めるので、`PackagedJarIT` の今の確かめ（jar の中に `Breakable` と `Probe` を含む名前がない）で、本番の jar に入らないことが分かります
- 画面の試験で、C1 から C4 の答えに「取り消」の文字のボタンとリンクがないことを確かめます。StorefrontUI のひな型には何も足しません

## SD54 記録とアドレスに出さないもの（NFR8.17、Q7）

- `OperationLog` に渡すのは、操作の名前、結果、受注番号、かかった時間だけです。届け先と注文者の名前、住所、電話番号、メールアドレス、メッセージ、花束の名前、スタッフのログイン名は渡しません
- 受注番号は、StaffUI が `OrderNumbers.isWellFormed` で確かめた値か `unreadable` を渡し、記録の側でも `LogValues.orderNumber`（「A-」と 4 桁から 9 桁の数字でなければ `unreadable`）を通して書きます（OD20）
- 確かめは、`OperationLog` の試験で、取り消しの行の方法に形の違う値（空、長い値、記号、改行）を直接渡すことと、目印になる架空の名前などを持つ受注で、窓を開く、取り消す、断り、故障を行い、アドレスの履歴と記録のファイルにその文字がないことの 2 つで行います

## 守り方のまとめ

| 脅威 | 守り方 |
| :--- | :--- |
| ほかのサイトから取り消しを送らせる | SD52（CSRF、GET では変えない） |
| 形の違う受注番号や記号で、保存先の読み方を変える、記録に値を出す | SD50、SD54 |
| アドレスの `cancel` を書き換えて、取り消していない受注に「取り消しました」と出す | SD51 |
| 得意先が受注を取り消す | SD52（ログイン）、SD53（StorefrontUI から呼ばない） |
| 取り消しの操作で個人情報がアドレス、履歴、控え、記録に残る | SD52、SD54 |

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | 初めて書いた | U9 の非機能の設計 |
| 2026-12-24 | SD50 と SD51 に `cancel=notFound` を足した。SD53 の決まりを、呼び出しとメソッド参照の両方を見る条件にし、違反の部品を 2 つにした | 見直し（review-01）の R-01（Major）、R-04。Q13、Q16 |
