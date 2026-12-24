# U5 の見守りと使いやすさの設計

もと: `nfr-requirements/observability-requirements.md`、U1 の見守りの設計（`RequestLog`、`LoginEvents`、`OperationalLogFormat`、`HealthProbe`）、U4 の `observability-design.md`、`security-design.md`（記録に出さないもの）。

## 1 記録（NFR10.16 から NFR10.21）

動作の記録は、U1 の形（1 行、`event`、キーと値）を使う。入れる項目は、出来事ごとの許す一覧だけ（個人情報を入れる場所を作らない。NFR4.11）。氏名、メールアドレス、届け先、パスワード、ログインの値、合言葉、送信ごとの番号、メールアドレスの要約は、どの出来事にも入れない。

| 出来事 | 水準 | 入れる項目 | 出すとき |
|---|---|---|---|
| `order.confirmed` | 情報（2 秒を超えたら警告） | 注文番号、得意先の番号、`millis`（要求を受けてから答えまで）、`waitMillis`（確定の門、共通の門、接続の待ちの合計）、`txMillis`（取引を始めてから確定まで）、材料の種類の数 | 確定したとき |
| `order.rejected` | 情報（`lock-timeout` と上限は警告） | 得意先の番号、`reason`、`cause`（`lock-timeout` のとき `lock`、`connection`、`gate`、`deadlock`、`password-limit` のどれか）、`waitedMillis` | 断ったとき。`reason` は `invalid-input`、`changed-by-other`、`duplicate-submission`、`materials-not-available`、`lock-timeout`、`session-expired`、`not-found`、`order-number-exhausted` |
| `order.duplicate-submission` | 情報 | 注文番号、得意先の番号 | 同じ送信の番号で 1 回目の結果を返したとき |
| `customer.registered` | 情報 | 得意先の番号 | 登録したとき |
| `customer.login-failed` | 情報 | `kind`（`unregistered`、`wrong-password`、`unusable` のどれか。画面の文言には出さない。日ごとの数え方のため）、得意先の番号（登録があるときだけ） | ログインに失敗したとき |
| `customer.account-locked` | 警告 | 得意先の番号（登録があるときだけ）、`kind` | 5 回の失敗で締め出したとき |
| `draft.purged`、`customer-session.purged`、`customer-login-attempt.purged` | 情報 | `count`、`origin`（`confirm`、`login`、`save`、`startup`） | 一括の削除で 1 件以上消したとき |
| `sweep.backlog` | 警告 | 表の名前、行数の見積もり | 一括の削除の後で、ログインの試行かログインの状態が 100,000 行、下書きが 10,000 行を超えているとき |
| `order.number-nearly-exhausted` | 警告 | 取った番号 | 取った番号が 899999 を超えたとき |
| `order.number-exhausted` | エラー | なし | 連番が上限を超えて、確定を断ったとき |
| `order.reconciliation-gap` | エラー | 注文番号、ずれの種類 | 確認用の命令が、受注と使用予定のずれを見つけたとき |

- 取引が途中で失敗して戻ったことも、`order.rejected` ではなく、U1 の失敗の記録（`request.failed`）に、原因の手がかり（例外の種類と起きた場所。値は入れない）と日時を残す。
- `order.confirmed` の `waitMillis` と `txMillis` は、確定の取引を呼ぶ側（`OrderConfirmation`）が、`System.nanoTime()` の差で測る。`runChangingStock` の呼び出しの前から、取引の中の最初の処理が始まるまでが `waitMillis`（確定の門、共通の門、接続の待ちの合計）、そこから呼び出しが戻るまで（確定を含む）が `txMillis`。これが、要件の「0.5 秒の取引の中」と「門の占有」の未測定の見積もりを、実際の動きから確かめる入口（NFR10.17）。
- 2 秒を超えた確定は、`order.confirmed` を警告にする（U1 の遅い要求の扱いと同じ）。

### 1.1 数えるもの（NFR10.18、NFR10.19）

U1 の「見る数」の表（`docs/operations.md`）に、次を足す。

| 数 | 出どころ | 目安 |
|---|---|---|
| 1 日の締め出し | `customer.account-locked` の日ごとの件数 | 3 件以上で、担当者に聞く |
| 1 日のログインの失敗 | `customer.login-failed` の `kind` ごとの件数 | 登録のないメールアドレスの失敗が急に増えたとき、探り当ての疑い |
| 確定の時間 | `order.confirmed` の `millis`、`txMillis`、`waitMillis` | `txMillis` の平均が 0.1 秒を超える、`waitMillis` が 1 秒を超える（`lock-timeout` の前触れ） |
| `lock-timeout` | `order.rejected` の `cause` ごとの件数 | 通常の場合は 0 件 |
| 注文番号の連番 | `order.number-nearly-exhausted` | 出たら、桁数の見直しを本人に相談する |

### 1.2 ずれの確認（NFR10.21）

U1 の確認用の命令（`cli`）に、`CheckOrders` を足す。`Ordering.acceptedTotals(今日)` と `StockPlanning.plannedUseTotals(今日)` を比べ（`reliability-design.md` の 8）、ずれた受注番号と件数を出す。ずれは 0 であるべきで、0 でないとき、`order.reconciliation-gap` をエラーとして記録する。

### 1.3 動いているかの確かめ（NFR10.22）

U1 の `HealthProbe` の「データを読み書きできるか」に、`customer` の 1 行の読み取り（`LIMIT 1`）、`shop_order` の 1 行の読み取り、`order_number_seq` の `last_value` の読み取りを足す（読み取りだけ。連番は進めない）。確かめ専用の接続（1 本、待ち 1 秒、`statement_timeout` 1 秒）は変えない。読めなければ、ほかと同じ失敗の答えを返す。表を壊したテストを足す。連番の読み取りに `SELECT` の権限が要る（V5 で付けた）。

### 1.4 今日の作業の、店の連絡先の知らせ（NFR10.23）

U3 の K10 に、「店の連絡先が未登録」の知らせの種類を、U5 が登録する（`registerNoticeSource`。社内の枠の中。順は、U3 の表のとおり 5 番目以降、仮の値）。読み込みに失敗したら、`todo.source-failed` に、種類（`shop-contact`）、原因の手がかり、日時を残し、ほかの知らせは出す（U3 の失敗の分離）。確かめるテストを足す。

## 2 画面と経路

| 画面 | 経路 | 備考 |
|---|---|---|
| C1 ログインと登録 | `/shop/login`、`/shop/register` | ログインなしで開く |
| C1-2 新しいパスワード | `/shop/password` | 仮のパスワードの後に使う |
| C2 花束を選ぶ（一覧、詳細、暦） | `/shop/products`、`/shop/products/{productCode}` | 暦は、詳細の画面の中 |
| C3 注文の入力と確認 | `/shop/order`、`/shop/order/draft`（保存）、`/shop/order/review`（確かめ）、`/shop/order/confirm`（確定）、`/shop/order/copy-last`（前回の届け先を写す） | 確かめの画面は、別の画面として出す（小窓にしない）ので、閉じ込めの確かめは要らない。確定のとき、入力はこの画面から送る（`reliability-design.md` の段 0 から段 1） |
| C4 完了と履歴 | `/shop/orders`（履歴）、`/shop/orders/{orderNumber}`（完了、1 件の表示） | 自分の注文だけ（NFR3.21） |
| 得意先向けの枠 | すべての `/shop/**` | 店の連絡先、ログアウト。社内の枠とは別の部品 |
| S6 受注の検索と表示 | `/orders`、`/orders/{orderNumber}` | 社内の枠。登録は K11（`registerMenuItem`「受注」） |
| S9 得意先の検索と仮のパスワード | `/customers`、`/customers/{customerId}`、`/customers/{customerId}/temporary-password` | 社内の枠。メニュー「得意先」 |

操作の種類の名前（K11 の `registerOperationKind`）は、`customer.temporary-password-issued`（仮のパスワードを発行。得意先）の 1 つを足す。

## 3 使いやすさ（NFR11.10 から NFR11.12、NFR12.6）

| 要件 | 設計 |
|---|---|
| NFR11.10 | 自動の検査（axe）を、得意先の画面（C1、C1-2、C2、C3、C4）に足す（U1 から U4 の画面の検査と同じ作り。`src/e2eTest`）。選べない届け日、状態（5 つ）、断りと入力の誤りは、色だけで区別せず、文字と記号（「×」「受付済み」など）を付ける。誤りは項目のそばに示し、入力は残る。暦は、日ごとのラジオボタンで、`fieldset` と `legend`、日付と理由を `label` にする。表示の言葉は日本語 |
| NFR11.11 | 主な流れを、キーボードだけで終えられる。暦は、ラジオボタンの矢印、Enter。Tab の順は、読む順（画面の並びと同じ）。画面の JavaScript を使わない（CSP のため）。確かめは別の画面で、小窓の閉じ込めは要らない。ブラウザのテスト（Playwright）で、登録、ログイン、花束を選ぶ、届け日を選ぶ、届け先を入れる、確かめる、確定、履歴、前回の届け先を写すを、キーボードだけで終える |
| NFR11.12 | S6 と S9 を、キーボードだけで使える。仮のパスワードの値は、発行の応答の 1 回だけ、読める文字（`<output>` ではなく、通常の文字）で示す |
| NFR12.6 | 得意先の画面は、幅 360、768、1,280 で、横に動かさず使える（暦は、幅 360 で、週ごとの折り返し）。自分の場所の CSS だけで作る（`/assets/`）。S6 と S9 は PC（幅 1,280）。対象は、Chrome、Safari、Edge の最新版とその 1 つ前 |

## 4 時刻と文言（NFR15.6）

| 項目 | 設計 |
|---|---|
| 今日 | `Clock`（渡された時計）から、日本時間の日付を、共通の `BusinessCalendar` で求める。`Instant.now` などは使わない（既存の ArchUnit の規則が守る） |
| 届け日の範囲 | 今日 + 2 日から今日 + 90 日（日本時間）。出荷日は届け日の前日（保存を知らない計算の部品 `ordering/calculation` の `DeliveryDates`。日本時間の 23 時 59 分と 0 時 0 分で、選べる最初の届け日、出荷日が分かれることを、時刻を固定して確かめる） |
| 60 分、15 分、24 時間 | `Duration` の差で数える（日付の境目に影響されない）。ログインの状態 60 分、締め出し 15 分、仮のパスワード 24 時間、下書き 24 時間 |
| 表示 | 受注を確定した日時は、日本時間で示す。金額は、円の整数（税込価格をそのまま。送料と合計はない）。断りの文言も日本語 |
| テスト | 時刻を固定したテスト（`TestClock`）で、23 時 59 分と 0 時 0 分、60 分ちょうどと 1 秒前、15 分、24 時間 |
