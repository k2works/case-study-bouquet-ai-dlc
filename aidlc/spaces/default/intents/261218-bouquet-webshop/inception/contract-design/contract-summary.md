# 契約のまとめ（Contract Summary）- フレール・メモワール WEB ショップ

ユニットどうしが受け渡すデータの形と、断るときの決まりです。全体は 1 つのプログラムとして動かすので、契約はすべて、プログラムの中で直接呼び出すときの約束です。外のシステムに公開する接続口（API）はありません（Q1）。

出典：`unit-of-work.md`・`unit-of-work-dependency.md`（ユニットと依存）、`components.md`・`decisions.md`（部品、許可の表、ADR）、`requirements.md`（FR・NFR）、`stories.md`（AC）、`contract-design-questions.md`（Qn）。**補足** は、ここで補った決まりです。

## 読み方

- 呼び出しの名前は、約束を指すための名前です。実際の関数の名前や型は、言語を決める構築のステージで決めます（Q2）。
- `by` は入口の種類です。`screen` は画面から呼ぶ入口で、操作者を確かめます。`internal` は部品どうしの入口で、画面からは呼べません。`tool` は手順書の道具だけの入口です（`components.md` の許可の表）。
- `input` は渡すもの、`output` は返すもの、`refuses` は断るときの理由の種類です。`?` の付いた項目は、ないことがあります。
- 同じユニットの中だけで使う呼び出し（在庫の保存、受注の絞り込みなど）は、契約に含めません。機能設計で決めます。

## 契約の一覧

| # | Provider Unit | Consumer | Mechanism | Owner |
| :--- | :--- | :--- | :--- | :--- |
| C0 | 共通 | すべてのユニット | 共通の値の形と、断り方 | U1 |
| C1 | U1（U2 が決まりとメニューの枠を足す） | U2、U3、U4、U5、U6、U8 | 直接の呼び出し（操作者の確認とメニュー） | U1。U2 が終わった後は U2 |
| C2 | U2 | U3、U4、U5、U6、U8 | 直接の呼び出し（ログインの期限） | U2 |
| C3 | U1 | U3、U4、U5、U6、U8 | 直接の呼び出し（商品の内容と日数の計算） | U1。U3 が終わった後は U3 |
| C4 | U1（U4 が決まりを足す） | U4、U8 | 直接の呼び出し（届け日の範囲と受注の作成） | U1。U4 が終わった後は U4 |
| C5 | U4 | U6 | 直接の呼び出し（出庫予定） | U4 |
| C6 | U5 | U6 | 直接の呼び出し（在庫と入荷予定） | U5 |
| C7 | U6 | U9 | 直接の呼び出し（在庫推移） | U6 |
| C8 | U1、U2、U4 | U7 | 共通の保存データ（アカウントと受注） | アカウントは U2、受注は U4。道具の入口は U7 |

## C0 共通の値の形と、断り方

```yaml
shared-schema: common
values:
  date: 日本時間の日付（時刻を含まない）。一日の区切りは 0 時
  dateTime: 日時（日本時間で表示する）
  money: 円の整数（税込み）
  quantity: 整数
  role: フローリスト | 仕入スタッフ | 受注スタッフ
result:
  ok: 成功。output を返す
  refused:
    reason: 断る理由の種類
    errors?: 入力の誤りの一覧（INVALID_INPUT のとき）。1 件につき field、row?、reason、detail? を持つ
    detail?: 画面の文章に使う値（日付、名前など）。得意先や届け先の個人情報は入れない
  failed: 想定外の故障。呼び出した側は、成功とみなさない
commonReasons:
  NOT_LOGGED_IN: ログインしていない。停止したスタッフも同じ
  SESSION_EXPIRED: 最後の操作から 2 時間たち、ログインが切れた
  STAFF_ONLY: 得意先のログインで、スタッフ向けの機能を使おうとした
  CUSTOMER_ONLY: スタッフのログインで、得意先向けの機能を使おうとした
  ROLE_MISSING: スタッフだが、使える役割を持っていない
  NOT_FOUND: 対象がない。ほかの人のものであるときも、同じ理由を返す
  INVALID_INPUT: 入力の誤りがある。見つかった誤りを errors にすべて入れる
  ALREADY_UPDATED: 画面を開いた後に、ほかの人が先に更新した。何も保存しない（U3 の単品と花束、U5 の在庫）
fieldReasons:
  EMPTY: 必須の項目が空
  FORMAT: 形が違う（メールアドレス、整数でない値など）
  OUT_OF_RANGE: 値が範囲の外。上限を超えたときは、detail に上限を入れる
  TOO_SHORT: 短すぎる
  TOO_LONG: 長すぎる。detail に今の長さを入れる
  DUPLICATE: ほかと重なっている（同じ名前、登録済みのメールアドレス、同じ単品の行）
  TOO_EARLY: 日付が早すぎる。detail に選べる最初の日を入れる
  TOO_LATE: 日付が遅すぎる。detail に選べる最後の日を入れる
```

- 業務の理由は `refused` で返し、画面が `interaction-spec.md` の文章にします。`refused` のときは、何も保存しません。例外は 2 つだけで、どちらも Accounts が残します。ログインを断ったときの失敗の記録（U2 の BR9.6）と、ログインしている人の最後の操作の日時（C1、U2 の BR10.2）です。
- ログインの画面（S-08、S-10）と Accounts の間だけで使う理由が 2 つあります。`CREDENTIALS_MISMATCH`（メールアドレスかパスワードが違う）と `LOGIN_STOPPED`（続けて失敗したため停止中）です。ほかの入口は返しません。
- 入力の誤りは、最初の 1 件で止めずに、すべて返します。画面は `errors` の件数で「n か所を直してください」と出し、`row`（何行目か）で行の中の欄を示します。
- 行き先は理由で決まります。`NOT_LOGGED_IN` と `SESSION_EXPIRED` はログインの画面（`SESSION_EXPIRED` のときだけ、時間がたったことを出す）、`STAFF_ONLY` は S-10、`CUSTOMER_ONLY` は S-08、`ROLE_MISSING` は S-13 です。
- この文書の `refuses` にある `LOGIN` は、`NOT_LOGGED_IN` と `SESSION_EXPIRED` の 2 つをまとめた書き方です。`ROLE` は、スタッフ向けの入口では `STAFF_ONLY` と `ROLE_MISSING`、得意先向けの入口では `CUSTOMER_ONLY` を指します。
- 保存先が止まったなどの故障は `failed` とし、日時と場所をログに残します（NFR10）。画面は「保存できませんでした。もう一度お試しください。」または「表示できませんでした」と出します。
- 自動でのやり直しはしません（Q4）。人がやり直しても二重にならないように、受注の作成は C4 の番号で守ります。
- 「今日」は、呼び出しの初めに 1 回だけ求め、その操作の中では同じ日を使います。テストでは日付を指定できるようにします（補足）。

## C1 操作者の確認

```yaml
shared-schema: accounts.operator
operations:
  - name: 操作者を確かめる
    by: internal
    input:
      sessionId: ログインの状態の番号
      require: 必要な種類（customer | staff）と、使える役割の一覧（staff のとき）
    output:
      operator:
        kind: customer | staff
        id: customerId または staffId
        name: 氏名
        roles: 役割の一覧（customer は空）
    refuses: [LOGIN, ROLE]
  - name: 画面に出す操作者を読む
    by: screen
    input: { sessionId: ログインの状態の番号 }
    output: { kind: customer または staff, name: 氏名, roles: 役割の一覧 }
    refuses: [LOGIN]
  - name: 注文する本人の連絡先を読む
    by: internal
    input: { operator: C1 で確かめた操作者（customer だけ） }
    output: { name: 氏名, phone: 電話番号 }
    refuses: [NOT_FOUND]
```

- 業務の部品は、`screen` の入口が呼ばれるたびに確かめます。画面が名乗る操作者は使いません（ADR-006）。
- 役割は、確かめるたびに最新のものを読みます。停止したスタッフは、次の操作から `NOT_LOGGED_IN` になります（US5.3）。
- 確かめるたびに、最後の操作の日時を更新します（FR3.6）。更新と期限の判断は U2 が足します。更新は、確かめた後に業務の理由や入力の誤りで断ったときも残します。`NOT_LOGGED_IN` と `SESSION_EXPIRED` で断るときは、更新しません。項目は U1 のときから変わらず、`SESSION_EXPIRED` が加わります。
- 役割が 1 つでも合えば通します（FR10.1）。
- 「画面に出す操作者を読む」は、メニューと名前の表示のためだけに使います。許可の判断には使いません。最後の操作の日時も更新しません（補足）。

メニューは、次の形の一覧から作ります。各ユニットは、自分の画面の行を自分の場所に書き、共通の枠（U2）がまとめて並べます。同じファイルを複数のユニットで書き換えずに済みます。

```yaml
shared-schema: staff.menu
menuItem:
  title: メニューに出す名前
  screen: 開く画面の ID（S-nn）
  roles: 使える役割の一覧。1 つでも持っていれば出す
  order: 並び順の数字
```

## C2 ログインの期限

```yaml
shared-schema: accounts.session
operations:
  - name: 期限を読む
    by: screen
    input: { sessionId: ログインの状態の番号 }
    output: { expiresAt: 期限の日時, warnAt: 知らせを出す日時（期限の 5 分前） }
    refuses: [LOGIN]
  - name: 期限を延ばす
    by: screen
    input: { sessionId: ログインの状態の番号 }
    output: { expiresAt: 新しい期限の日時, warnAt: 知らせを出す日時 }
    refuses: [LOGIN]
  - name: 画面を開いたことを伝える
    by: screen
    input: { sessionId: ログインの状態の番号 }
    output: { expiresAt: 新しい期限の日時, warnAt: 知らせを出す日時 }
    refuses: [LOGIN]
```

- 「期限を読む」だけでは、期限は延びません（補足）。
- 「期限を延ばす」は、本人がボタンで行ったときだけ使います。「画面を開いたことを伝える」は、業務の部品の入口を呼ばない画面を開くときに、サーバー側の画面の枠が呼びます。ブラウザーから直接は呼べません（U2 の BR10.2、BR11.2）。
- 3 つとも、ログインの状態がない人と停止されたスタッフには `NOT_LOGGED_IN`、切れたログインには `SESSION_EXPIRED` を返し、期限は延ばしません。
- 知らせの表示は U2 が画面の共通の枠に作ります。ほかのユニットの画面は、この枠を使うだけで済みます。

## C3 商品の内容と日数の計算

```yaml
shared-schema: catalog
types:
  bouquetSnapshot:
    bouquetId: 花束の ID
    name: 名前
    price: money
    saleStatus: 販売中 | 販売停止
    composition: [{ itemId: 単品の ID, itemName: 単品名, quantity: 1 以上 }]
operations:
  - name: 販売中の花束を読む
    by: screen
    input: {}
    output: { bouquets: "[bouquetSnapshot]。販売中だけ" }
    refuses: []
  - name: 単品の一覧を読む
    by: screen
    input: { sessionId: ログインの状態の番号 }
    output: { items: "[{ itemId, name, shelfLifeDays, purchaseUnit, leadTimeDays, supplierName }]" }
    refuses: [LOGIN, ROLE]
  - name: 注文する花束の内容を読む
    by: internal
    input: { bouquetId: 花束の ID, orderedOn: date }
    output: { bouquet: bouquetSnapshot（販売停止も含む）, materialsArriveOn: orderedOn + 使う単品のうち最も長いリードタイム }
    refuses: [NOT_FOUND]
  - name: 使える最後の日を求める
    by: internal
    input: { itemId: 単品の ID, arrivedOn: "[date]" }
    output: { usableUntil: "[{ arrivedOn, usableUntil }]。usableUntil = arrivedOn + 品質維持日数" }
    refuses: [NOT_FOUND]
  - name: 発注の条件を読む
    by: internal
    input: { itemId: 単品の ID, orderedOn: date }
    output: { itemName: 単品名, purchaseUnit: 購入単位, leadTimeDays: リードタイム, arrivesOn: orderedOn + リードタイム }
    refuses: [NOT_FOUND]
```

- 日数の足し算は、ここだけで行います。ほかのユニットは、返った日付をそのまま使います（ADR-005）。C4 は、`materialsArriveOn`（花材がそろう日）に、結束と出荷の 1 日を足して最短の届け日にします。
- 使う側は、いつでも最新の内容を読みます。品質維持日数やリードタイムを直すと、次の呼び出しから変わります（FR1.5）。

## C4 届け日の範囲と受注の作成

```yaml
shared-schema: ordering.create
types:
  orderInput:
    submissionKey: 確定用の番号
    bouquetId: 花束の ID
    deliveryDate: date
    recipient: { name: 氏名, address: 住所, phone: 電話番号 }
    message?: 200 文字以内
operations:
  - name: 選べる届け日の範囲を読む
    by: screen
    input: { sessionId: ログインの状態の番号, bouquetId: 花束の ID }
    output: { earliest: materialsArriveOn + 1 日, latest: 今日 + 90 日 }
    refuses: [LOGIN, ROLE, NOT_FOUND, BOUQUET_STOPPED]
  - name: 確定用の番号を発行する
    by: screen
    input: { sessionId: ログインの状態の番号 }
    output: { submissionKey: 確定用の番号 }
    refuses: [LOGIN, ROLE]
  - name: WEB の注文を確定する
    by: screen
    input: { sessionId: 得意先のログインの状態の番号, order: orderInput }
    output: { orderNumber: 注文番号, created: 新しく作ったか }
    refuses: [LOGIN, ROLE, INVALID_INPUT, NOT_FOUND, BOUQUET_STOPPED]
  - name: 電話注文を登録する
    by: screen
    input: { sessionId: 受注スタッフのログインの状態の番号, submissionKey: 確定用の番号（S-12 を開いたときに発行）, order: orderInput, orderer: "{ name: 氏名, phone: 電話番号 }" }
    output: { orderNumber: 注文番号, created: 新しく作ったか }
    refuses: [LOGIN, ROLE, INVALID_INPUT, NOT_FOUND, BOUQUET_STOPPED]
  - name: 自分の注文を読む
    by: screen
    input: { sessionId: 得意先のログインの状態の番号, orderNumber: 注文番号 }
    output:
      orderNumber: 注文番号
      bouquetName: 花束の名前
      price: money
      deliveryDate: date
      recipient: { name: 氏名, address: 住所, phone: 電話番号 }
      message?: お届けメッセージ
    refuses: [LOGIN, ROLE, NOT_FOUND]
reasons:
  BOUQUET_STOPPED: 花束が販売停止になっている
orderListRow:
  channel: 受注一覧（S-03）の各行が必ず持つ受付方法。WEB | 電話
```

- 同じ操作者と同じ `submissionKey` での 2 回目以降の確定は、内容を見ずに、最初の受注の注文番号と `created: いいえ` を返します（FR4.7）。同時に 2 回届いたときも、受注は 1 件だけです。
- 届け日が範囲の外のときは、`INVALID_INPUT` の `deliveryDate` に `TOO_EARLY` か `TOO_LATE` を入れて返します。
- ほかの操作者に発行した番号や、発行していない番号は `INVALID_INPUT` とします。断られたときは、同じ番号でもう一度確定できます（補足）。発行した番号は、発行した相手と日時とともに Ordering に保存して確かめます。期限は発行から 24 時間です（U1 の機能設計の Q1）。U1 は発行と本人の確かめを作り、期限と 2 回目の扱いは U4 が足します。
- 受注一覧の `channel` は U4 が返し、「電話」の印は U8 が付けます。
- 確定のときに、販売状態と届け日の範囲をもう一度確かめます（FR4.10）。出荷日は届け日の前日、受注は「受注済」で作ります。
- 花束の名前・価格・構成と、注文した人の氏名・電話番号を受注に写します（ADR-003）。WEB の注文した人の情報は C1 から読みます。
- 花材が足りない見込みかどうかは見ません（FR4.5）。
- 確定用の番号の発行は、受注スタッフにも使えます（S-12 を開くとき。U8 の機能設計の Q1）。「電話注文を登録する」は、同じ番号での 2 回目以降を、最初の注文番号と `created: いいえ` で返します。電話の受注の本人の確かめは、受注スタッフであることで足ります（電話の受注は会員の番号を持たず、受注スタッフはすべての受注を読めるため）。WEB の受注の番号を電話注文の登録で使ったときは、発行していない番号と同じに断ります。
- U1 は、番号の発行、確定、自分の注文を読む呼び出しを、この形で作ります。届け日の範囲、二重の確定、確定のときの確かめ直しは U4 が足します。「電話注文を登録する」は、決まりの部分を U4 のものと共有し、入口を U8 が作ります。

## C5 出庫予定

```yaml
shared-schema: ordering.outbound
operations:
  - name: 出庫予定を読む
    by: internal
    input: { itemId: 単品の ID, from: date, to: date }
    output: { outbound: "[{ shippingDate: date, quantity: 1 以上 }]。出荷日の早い順" }
    refuses: []
```

- 両端の日を含みます。`from` は、最後に数えた日で、今日より前のことがあります（AC4.4.5）。
- 取り消していない受注だけを、注文したときの構成から合計します（FR9.3）。出庫のない日は、行を返しません。
- 数量だけを返し、注文番号や得意先の情報は返しません。
- 該当する受注がなければ、空の一覧を返します。

## C6 在庫と入荷予定

```yaml
shared-schema: inventory.read
operations:
  - name: 単品の在庫と入荷予定を読む
    by: internal
    input: { itemId: 単品の ID, to: date }
    output:
      countedOn?: 最後に数えた日。一度も数えていなければ、なし
      lots: "[{ arrivedOn: date, quantity: 0 以上 }]。すべて countedOn より前"
      arrivals: "[{ arrivesOn: date, quantity: 1 以上 }]。countedOn 以降、to まで"
    refuses: []
```

- `countedOn` がないときは、`lots` と `arrivals` も空で返します。使う側は計算せず、在庫の入力への案内を出します（FR9.8）。
- 数えた日より前の入荷予定は返しません（FR8.7）。数えた日の当日の入荷予定は返します（FR8.2）。
- 在庫と入荷予定は、同じ時点の内容を返します。保存の途中の内容は返しません（NFR8）。

## C7 在庫推移

```yaml
shared-schema: projection
operations:
  - name: 在庫推移を読む
    by: screen
    input: { sessionId: ログインの状態の番号, itemId: 単品の ID }
    output:
      item: { itemId: 単品の ID, name: 単品名, purchaseUnit: 購入単位, leadTimeDays: リードタイム, arrivesOnIfOrderedToday: date }
      countedOn?: もとにした在庫を数えた日。なければ days は空
      openingBalance?: 最初の日の前日の在庫予定数。数えた日が今日なら、数えた在庫の合計
      days:
        - date: 今日から 14 日分
          inbound: 入荷予定
          outbound: 出庫予定
          waste: 廃棄予定
          balance: 在庫予定数（マイナスがある）
          shortage: 足りない数量。足りていれば 0
    refuses: [LOGIN, ROLE, NOT_FOUND]
```

- どの日も `balance = 前日の balance + inbound − outbound − waste` になります（FR9.2）。最初の日の「前日の balance」は `openingBalance` です。`balance` がマイナスのとき、`shortage` はその大きさです（補足）。
- 14 日分は、入荷や出庫がない日も含めて、日付の順に返します。
- 表（U6）とグラフ（U9）は、同じ 1 回の結果から描きます。U9 は値を計算し直しません。

## C8 手順書の道具が使う保存データ

```yaml
shared-schema: operations
operations:
  - name: スタッフを追加する
    by: tool
    input: { name: 氏名, email: メールアドレス, roles: "[role]。1 つ以上", password: 12 文字以上 }
    output: { staffId: スタッフの ID }
    refuses: [INVALID_INPUT]
  - name: スタッフを停止する
    by: tool
    input: { email: メールアドレス }
    output: {}
    refuses: [NOT_FOUND, LAST_ACTIVE_STAFF]
  - name: パスワードを再設定する
    by: tool
    input: { kind: customer | staff, email: メールアドレス, password: 12 文字以上 }
    output: {}
    refuses: [NOT_FOUND, INVALID_INPUT]
  - name: 会員の本人を照合する
    by: tool
    input: { email: 会員のメールアドレス, name: 電話で聞いた氏名, phone: 電話で聞いた電話番号 }
    output: { matched: 登録済みの氏名と電話番号の両方が一致したか。違う理由は返さない }
    refuses: [INVALID_INPUT]
  - name: 会員の個人情報を消す
    by: tool
    input: { email: 会員のメールアドレス }
    output: { customerId: 会員の ID, orderNumbers: "[消した受注の注文番号]" }
    refuses: [NOT_FOUND, OPEN_ORDER_EXISTS]
  - name: 受注の個人情報を消す
    by: tool
    input: { orderNumber: 注文番号, target: recipient | orderer | both }
    output: {}
    refuses: [NOT_FOUND, INVALID_INPUT, OPEN_ORDER_EXISTS]
  - name: 残っていないことを確かめる
    by: tool
    input:
      orderNumbers: "[注文番号]"
      customerId?: 会員の ID
      target?: recipient | orderer | both。受注の確かめに使う。customerId があれば both
    output: { remaining: "[{ 場所, 項目 }]。なければ空。値そのものは出さない" }
    refuses: []
reasons:
  OPEN_ORDER_EXISTS: 出荷日が今日以降の「受注済」の受注がある。detail に注文番号をすべて入れる
  LAST_ACTIVE_STAFF: 停止すると、有効なスタッフが 0 人になる（U7 の機能設計の Q4）
erasedFields:
  Customer: [name, email, phone, passwordHash]
  Order.orderer: [ordererName, ordererPhone]
  Order.recipient: [recipientName, recipientAddress, recipientPhone, message]
keptFields:
  Order: [orderNumber, status, receivedAt, channel, submissionKey, customerId, bouquetId, bouquetName, price, composition, deliveryDate, shippingDate, cancelledAt, cancelledByStaffId, cancelledByName]
```

- 会員の消去は、会員と、その会員のすべての受注から、1 回の保存でまとめて行います。途中で失敗したら、何も消えていない状態に戻ります（Q5、NFR8）。`OPEN_ORDER_EXISTS` のときも、何も消しません。
- 消した結果の `customerId` と `orderNumbers` を、そのまま「残っていないことを確かめる」に渡します。どちらも個人情報ではないので、手順の記録に残せます。
- `orderer`（注文した人だけ）と `both` は、会員でない電話注文の受注だけに使えます。会員の受注に指定したら `INVALID_INPUT` とし、会員の消去を案内します（補足）。
- 会員を消すと、その人のログインの状態もすべて切ります。同じメールアドレスで、新しく会員登録ができます（補足）。
- 残す `customerId` は、消した後の会員を指す番号で、氏名などにはたどれません。`cancelledByName` はスタッフの名前で、得意先の情報ではありません。
- お届けメッセージには名前などが入りうるので、届け先の情報と一緒に消します（NFR7）。
- 消した受注も、件数、出庫予定、在庫推移には残ります（NFR7）。画面には、消した項目を「消去済み」と出します（補足）。
- スタッフを停止する、またはパスワードを再設定すると、そのアカウントのログインの状態をすべて切ります。再設定のときは、失敗の回数を 0 に戻し、15 分間の停止も解きます（補足）。
- パスワードは、コマンドの引数、画面の出力、ログに残さない方法で受け取ります（ADR-008）。

## 契約の持ち主と、変えるときの決まり

- 契約は、一覧の Owner のユニットが持ちます。形を決めるコードとテストも、そのユニットに置きます。
- U1 が最初に作り、後のユニットが決まりを足す契約（C1、C3、C4）は、項目の名前と意味を変えずに、断る理由と確かめを足していきます。
- 項目や断る理由を足すのは自由です。使う側は、知らない項目を無視し、知らない断る理由は「断られた」として扱います。
- 項目を消す、意味を変える、必須にするときは、使う側のコードとテストも同じ Pull Request で直します。版の番号は付けません（Q3）。
- 契約ごとに、作る側の自動テストで、返すものと断る理由を確かめます。使う側は、まだ作られていない契約を、この文書の形のテスト用のデータで代わりにします。

## Open Questions

| Contract | Question | Blocks |
| :--- | :--- | :--- |
| C0〜C8 | 画面とサーバーの間の通信の形。構築の Functional Design と NFR Requirements で、言語とあわせて決める | U1 |

## Sources

- `inception/units-generation/unit-of-work.md`、`inception/units-generation/unit-of-work-dependency.md`
- `inception/domain-design/components.md`、`inception/domain-design/decisions.md`
- `inception/requirements-analysis/requirements.md`、`inception/user-stories/stories.md`
- `inception/refined-mockups/interaction-spec.md`、`inception/contract-design/contract-design-questions.md`
