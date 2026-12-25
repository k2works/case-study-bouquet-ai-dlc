# 安全の設計：U8 電話注文

[安全の要件](../nfr-requirements/security-requirements.md)（NFR7.35 から NFR7.39、NFR8.15、NFR8.16）を、どう満たすかを決めます。質問の答えは[質問のファイル](nfr-design-questions.md)にあります。

番号は [U7 の SD34 から SD43](../../u7-staff-access/nfr-design/security-design.md) の続きです。U1 から U7 の安全の設計（入り口の確かめ、CSRF、`no-store`、文字を文字として示すこと）は、そのまま続きます。

## SD44 submissionKey の作り方と確かめ（NFR7.36、TSD-15、Q1）

- 作り方と形の確かめを、`storefrontui.SubmissionKeys` から shared（仮に `shared.SubmissionKeys`）に移します。中身は今のまま変えません

```text
SubmissionKeys.create()        -> SecureRandom の 16 バイトを HexFormat で 32 桁の小文字に
SubmissionKeys.isWellFormed(k) -> k が [0-9a-f]{32} に合うか（前後の空白も断る）
```

- 400 を返して記録する部品は、画面の部品ごとに置きます。StorefrontUI は今の `SubmissionKeyCheck`、StaffUI は同じ形の部品（仮に `PhoneOrderKeyCheck`）を足し、確認、戻る、受け付けの 3 つの操作の最初に呼びます。形が違えば、Ordering を呼ばずに `ResponseStatusException(BAD_REQUEST)` を投げ、記録には操作の名前と欄の名前だけを書きます（OD17）
- 移すことは構造の変更なので、動きを変えるコミットと分けます。StorefrontUI の今の試験は、Code Generation の計画で名前を挙げて動かします
- 部品の境目の検査（ArchUnit）は変えません。shared はどこからでも使えるので、矢印は増えません

## SD45 S7 の入力の確かめ（NFR7.35、Q2）

- StaffUI は、`getInputRules` の答えを、C2 と同じ属性の名前と値で S7 の欄に書き出します。欄の名前と 3 つの文は、StaffUI の表（仮に `PhoneOrderField`）に持ちます。StorefrontUI の `EntryField` は動かしません
- 受け取る側の確かめは、Ordering の `checkOrder` と `placeOrder` がします（U4 のまま）。StaffUI は値を確かめ直しません
- 同じであることの試験は、`EntryTestApp` で S7 と C2 を開き、届け日と 7 つの入力の欄で、`data-rule-*` と `data-message-*` の値をすべて比べる画面の試験にします。あわせて U4 の入力の例の表（`order-input-examples.json`）を、S7 と C2 の両方の受け付けに通します
- 名前とメッセージに `<script>` と `"` を含む値は、Thymeleaf の `th:text` と `th:value` で文字として示します。`th:utext` は使いません（U1 のまま）

## SD46 S2 の受け付けの知らせの値（NFR7.37、Q6）

- StaffUI に、知らせの値を読む部品（仮に `PhoneOrderNotice`）を置きます。保存先は読みません

| 値 | 受け付ける形 | ほかの値 |
| :--- | :--- | :--- |
| `order` | U5 の `OrderNumber.parse` と同じ決まり（「A-」と 4 桁から 9 桁の数字で、書き直すと同じになるもの。`A-0014` はよく、`A-00014` と `A-0000000014` は断る）。StaffUI は domain に頼れないので、Ordering の `application` の方法（LC24。中身は `OrderNumber.parse`）で確かめる（Q13） | 無いものとする（U5 の動きのまま） |
| `phoneOrder` | `placed` か `resent` | 無いものとする |
| `differs` | `yes`（`phoneOrder` が `resent` のときだけ読む） | 無いものとする |

- 部品が返すのは、知らせの種類（受け付けました、先に送った内容、一覧を読めない、内容を読めない、なし）だけです。文はひな型が持ち、受注番号だけを `th:text` で入れます
- 「受け付けました」と「先に送った内容」は、`OrdersController` が一覧と内容を読めて、その受注が見つかり、channel が phone のときだけ選びます。見つからない（`A-9999` など）か web のときは「なし」です
- 「一覧を読めない」と「内容を読めない」は、`order` と `phoneOrder` が形に合うときだけ選びます。channel を確かめられないので、文は「受け付けています」にします（機能の設計の Q14）
- 試験の境目の値は、`A-0001`、`A-9999`、`A-10000`、`A-999999999`（9 桁）を受け付け、`A-001`（3 桁）、`A-1000000000`（10 桁）、`A-00014`（余分な 0）、`a-0014`、全角の数字、前後の空白付きを断ることです。断った値では、一覧を読めないときも「受け付けています」が出ないことを確かめます

## SD47 経路の決め方（NFR7.38、Q9）

- `OrderChannel` に `PHONE("phone")` を足します。表の `channel` の列は、すでに `phone` を受け付けます。表の形は変えません
- StaffUI の受け付けは `OrderChannel.PHONE` を固定で渡し、StorefrontUI の確定は今の `OrderChannel.WEB` のままです。どちらも、送られた本文の `channel` の値を読みません。フォームの値を読む部品（`OrderForm` と StaffUI の同じもの）に、`channel` の欄を作りません
- 送り直しで先の受注を返すときは、先の受注の channel のままです（Ordering が保存された値を返すため）

## SD48 入り口と答えのヘッダー（NFR7.39、NFR8.15、Q5）

- S7 のアドレスは `/staff` の下に置きます（`GET /staff/phone-orders/new`、`POST /staff/phone-orders/check`、`/edit`、`/place`）。今の `StaffGateFilter` がログインを確かめ、Spring Security の `CookieCsrfTokenRepository` が POST の確かめの値を確かめます。入り口の例外の一覧（`PublicAddresses`）には足しません
- S7 の答えは、今のスタッフ用の画面と同じく `Cache-Control: no-store` です
- 入力は POST の本文だけで渡します。S2 へ移るアドレスには、`order`、`phoneOrder`、`differs` だけを入れます
- 確認の画面の見えない欄の入力は、U4 の C3 と同じく、送る本文だけで受け渡し、サーバーに保存しません

## SD49 記録に出さないもの（NFR8.16）

- `OperationLog` に渡すのは、操作の名前、経路、受注番号、断りの種類、花束の番号、かかった時間、印だけです。StaffUI は、受けたスタッフのログイン名と表示する名前、submissionKey、欄の値を渡しません
- 花材の番号は、`LogValues` に `materialId`（UUID の正規の形のときだけそのまま、ほかは `unreadable`）を足し、`done`、`received`、`conflict` で使います（OD18）
- 確かめは、`OperationLog` の試験で 3 つの方法に形の違う値を直接渡すことと、画面からの操作で記録のファイルに形の違う番号が出ないことの 2 つで行います（要件の Q13）

## 守り方のまとめ

| 脅威 | 守り方 |
| :--- | :--- |
| 欠けた印で受け付けて、次の空の送りが送り直しとみなされる | SD44（400 で断る） |
| アドレスを書き換えて、別の文や受注番号でない値を出させる | SD46 |
| 本文に `channel=web` を入れて、経路を偽る | SD47 |
| ログインしていない人が電話の注文を作る | SD48 |
| 電話で聞いた個人情報がアドレス、履歴、控え、記録に残る | SD48、SD49 |

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | SD46 の `order` の形を U5 の `OrderNumber.parse` にそろえ、境目の値の試験を足した | 見直し（review-01）の R-05。Q13 |
