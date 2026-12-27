# 単位の間の取り決め

前提とした文書: `unit-of-work.md`（作業単位）、`unit-of-work-dependency.md`（依存）、`components.md`（部品）、`decisions.md`（ADR 番号）、`requirements.md`（FR と NFR の番号）、`stories.md`（US と AC の番号）。Q 番号は `contract-design-questions.md` の回答を指す。

ある単位が作った機能を、別の単位が使うときの約束を決める。すべて 1 つのプログラムの中の呼び出しである。外のシステムが使う入口はない（Q1）。画面の通信は、この仕組みの画面だけが使い、作る単位の中で決める。

## Contracts

| # | 取り決め | Provider Unit | Consumer | Mechanism | Owner |
|---|---|---|---|---|---|
| K1 | 共通の形と、1 つの処理 | U1 | U2 から U8 | 共通の型 | U1 |
| K2 | 操作する人の確かめ | U1（社内）、U5（得意先） | U2 から U8 | 部品の呼び出し（Accounts） | U1。得意先の分は U5 |
| K3 | 操作の記録 | U1 | U2 から U8 | 部品の呼び出し（OperationLog） | U1。個人情報を消す分は U8 |
| K4 | 基本情報の読み取り | U1、U2 | U3、U4、U5 | 部品の呼び出し（Catalog） | U1。停止、注文できる商品、連絡先は U2 |
| K5 | 在庫、使用予定、入荷予定 | U1 | U2 から U7 | 部品の呼び出しと、共通の保管場所（StockPlanning） | U1 |
| K6 | 不足と試算 | U3 | U4、U5、U6 | 部品の呼び出し（StockPlanning） | U3 |
| K7 | 届け日の判定 | U5 | U6 | 部品の呼び出し（StockPlanning） | U5 |
| K8 | 受注とその状態 | U5 | U6、U7、U8 | 部品の呼び出しと、共通の保管場所（Ordering） | U5 |
| K9 | 仮のパスワードと、得意先の登録 | U2、U5 | U5、U8 | 部品の呼び出し（Accounts） | 決まりは U2、得意先は U5 |
| K10 | 今日の作業の知らせ | U3 | U4、U5、U7 | 画面に種類を足す（StaffWeb） | U3 |
| K11 | 社内の共通の枠 | U1 | U2 から U8 | 画面に項目を足す（StaffWeb） | U1 |

依存の矢印と取り決めの対応は次のとおりである。番号のない依存はない。

| 依存 | 使う取り決め |
|---|---|
| U2 → U1、U3 → U1 | K1、K2、K3、K4、K5、K11 |
| U4 → U2 | K4 |
| U4 → U3 | K6、K10 |
| U5 → U2 | K4、K9 |
| U5 → U3 | K6、K10 |
| U6 → U5 | K7、K8 |
| U7 → U5 | K8 |
| U8 → U5 | K8、K9 |

頼る単位の先にある単位の取り決めも使える。例えば U7 は、U3 の K10 と、U1 の K5 を使う。

## 書き方

- `operations` の `added_by` は、その呼び出しを作る単位で、持ち主でもある（Q3）。書いていないものは、その取り決めの Owner が作る。
- `refusals` は、業務の理由で断るときの種類である。仕組みの失敗は K1 の決まりに従うため、個々には書かない。
- 型は、`text`（文字）、`integer`（整数）、`date`（日付）、`datetime`（日時）、`boolean`（はい／いいえ）、`enum(a | b)`（決まった値のどれか）、`[型]`（並び）とする。`?` は、ないことがある項目を示す。引用符は YAML として読むためのもので、意味はない。
- 名前は仮の書き方で、技術を選んだ後に、その言語の習慣に合わせて型に直す（Q2）。意味は変えない。

## K1 共通の形と、1 つの処理

```yaml
contract: K1
shared_types:
  Actor:            # 操作する人。画面の部品が K2 で確かめてから、業務の部品に渡す
    kind: enum(staff | customer | system)
    id: text        # staffId か customerId。system は処理の名前
    isAdmin: boolean
  Result:           # 業務の部品の、変更する呼び出しが返すもの
    outcome: enum(done | refused)
    value: any?     # done のとき
    refusal: Refusal?
  Refusal:
    reason: text    # 各取り決めの refusals の名前
    details: any    # 足りない単品、日付、本数など、画面に示す材料
    nextActions: [text]
  Conflict:         # reason が changed-by-other のときの details
    changedBy: text
    changedAt: datetime
    currentValue: any
  Page:
    items: [any]
    total: integer
    offset: integer
    limit: integer
common_refusals:
  invalid-input: 項目の名前と、入れられる値を返す
  not-found: 見つからない。ほかの得意先のものも、これだけを返す
  changed-by-other: 読んだときの version と今の version が違う。Conflict を返す
operations:
  - name: runInOneTransaction
    input: { actor: Actor, work: 処理のまとまり }
    output: Result
    rules:
      - 操作を始めた業務の部品だけが使う。呼ばれた部品は、始まっているまとまりに加わり、自分では確定しない
      - done なら全部を確定し、refused か仕組みの失敗なら全部を元に戻す
      - 自動ではやり直さない。仕組みの失敗は記録し（NFR10）、呼んだ側に伝える
  - name: today
    output: date
    rules:
      - 日本時間の今日を返す（NFR15）。日付を使う計算は、必ずこれを使う
      - テストと、最初の版の確かめのときだけ、日付を指定できる。画面からは指定できない
```

変える対象を読む呼び出しは `version` を返し、変える呼び出しは読んだときの `version` を受け取る（NFR8）。K4 の `getItems` と `getProducts` は、ほかの単位が見るためだけのもので、`version` を返さない。S8 で変えるための読み取りは、U1 と U2 の中で別に作る。

## K2 操作する人の確かめ

```yaml
contract: K2
operations:
  - name: identifyStaff
    input: { sessionToken: text }
    output: { actor: Actor, mustChangePassword: boolean }
    refusals: [not-logged-in, session-expired, account-stopped, service-suspended]
  - name: requireAdmin
    input: { actor: Actor }
    refusals: [admin-only]
  - name: identifyCustomer
    added_by: U5
    input: { sessionToken: text }
    output: { actor: Actor, mustChangePassword: boolean }
    refusals: [not-logged-in, session-expired, account-stopped, service-suspended]
  - name: requireActiveCustomer
    added_by: U5
    input: { customerId: text }
    refusals: [account-stopped]
    rules:
      - 注文の確定が、同じまとまりの中で最初に呼ぶ。まとまりが終わるまで、その得意先の停止を待たせる
  - name: getDisplayNames
    input: { staffIds: [text] }
    output: [{ staffId: text, name: text }]
  - name: getCustomerNames
    added_by: U5
    input: { customerIds: [text] }
    output: [{ customerId: text, name: "text?", isAnonymized: boolean }]
  - name: findCustomersByName
    added_by: U5
    input: { name: text }
    output: [text]   # customerId の並び
rules:
  - 画面の部品は、すべての操作の受け付ける側で、最初に呼ぶ（NFR3）
  - mustChangePassword のときは、新しいパスワードを決めることと、ログアウトだけを許す
  - 確かめるたびに lastUsedAt を進める。社内は 8 時間、得意先は 60 分で切れる（NFR5）
  - service-suspended は、U8 が休止の操作を足すまで返らない。受け取る側は、最初から扱えるようにしておく
```

## K3 操作の記録

```yaml
contract: K3
operations:
  - name: appendEntry
    input:
      actor: Actor
      operationKind: text        # 操作の種類。作る単位が名前を決める
      targetKind: text
      targetId: text
      orderNumber: text?         # 受注に関わる記録では必ず入れる
      customerId: text?          # 得意先に関わる記録では必ず入れる
      content: text              # 個人情報とパスワードを入れない
      personalContent: text?     # 個人情報はここだけに入れる
    rules:
      - 変更と同じまとまりの中で呼ぶ。記録できなければ、変更も行われない
      - 担当者の操作と、個人情報の処理を記録する。得意先の注文は記録しない（FR16.2）
  - name: searchEntries
    added_by: U2
    input: { from: date, to: date, staffId: "text?", actorKind: "enum(staff | system)?", operationKind: "text?", offset: integer, limit: integer }
    output: Page                 # 新しい順。personalContent が消えた記録は isAnonymized を返す
    rules:
      - actorKind に system を渡すと、この PC の命令による記録だけを返す
      - staffId と actorKind を両方渡したら、両方に当てはまるものを返す
      - 氏名は返さない。画面の側が、K2 の getDisplayNames でまとめて付ける
  - name: anonymizeEntries
    added_by: U8
    input: { orderNumbers: [text], customerId: "text?" }
    output: { count: integer }
    rules:
      - personalContent だけを、元に戻せない形で消す。何度呼んでも結果は同じ
rules:
  - 足すこと、探すこと、個人情報を消すことのほかに、呼び出しを作らない
```

## K4 基本情報の読み取り

```yaml
contract: K4
operations:
  - name: getItems
    input: { itemCodes: "[text]?" }   # なければ全部
    output:
      - itemCode: text
        name: text
        supplierId: text
        supplierName: text
        supplierContact: text
        shelfLifeDays: integer      # 0 以上
        leadTimeDays: integer       # 0 以上
        purchaseUnit: integer       # 1 以上
        isActive: boolean
  - name: getProducts
    input: { productCodes: "[text]?" }
    output:
      - productCode: text
        name: text
        description: text
        priceIncludingTax: integer  # 円
        recipe: [{ itemCode: text, quantity: integer }]   # 1 種類以上、1 本以上
        photo: text?                # 写真の場所。U2 が入れる
        photoDescription: text?
        isActive: boolean
  - name: markUsed
    input: { kind: enum(supplier | item | product), code: text }
    rules:
      - 受注、発注、在庫、構成で初めて使うときに、同じまとまりの中で呼ぶ（ADR-006）
      - 何度呼んでも結果は同じ
  - name: listOrderableProducts
    added_by: U2
    input: {}
    output: getProducts と同じ形
    rules:
      - 停止した商品と、停止した単品を使う商品を含めない
  - name: getShopContact
    added_by: U2
    output: "{ phoneNumber: text, receptionHours: text }?"   # 未登録ならない
rules:
  - 停止は U2 が作るため、U1 と U3 では isActive がいつも「はい」になる
  - 注文の確定は、listOrderableProducts にあることを、まとまりの中でもう一度確かめる
```

## K5 在庫、使用予定、入荷予定

```yaml
contract: K5
shared_schema:
  StockLot:
    lotId: text
    itemCode: text
    arrivalDate: date
    expiryDate: date               # 入荷日 + 入荷したときの品質維持可能日数。後から変えない
    receivedQuantity: integer
    remainingQuantity: integer     # 0 以上
    origin: enum(purchase | initial)   # initial は使い始めに登録した分
    purchaseNumber: text?
    version: integer
  StockChange:
    lotId: text
    kind: enum(received | initial | bundled | disposed | damaged | miscounted)
    quantity: integer              # 増えれば正、減れば負
    quantityBefore: integer
    quantityAfter: integer
    businessDate: date
    orderNumber: text?             # bundled のとき
    staffId: text?
  PlannedUse: { orderNumber: text, itemCode: text, shipDate: date, quantity: integer }
  PlannedArrival: { purchaseNumber: text, itemCode: text, expectedArrivalDate: date, quantity: integer }
operations:
  - name: receiveLot
    input: { itemCode: text, arrivalDate: date, quantity: integer, origin: enum(purchase | initial), purchaseNumber: "text?", actor: Actor }
    output: StockLot
    refusals: [future-arrival-date, invalid-input]
  - name: putPlannedUses
    input: { orderNumber: text, shipDate: date, uses: [{ itemCode: text, quantity: integer }] }
    rules:
      - その受注の使用予定を、全部置き換える。判定はしない
  - name: removePlannedUses
    input: { orderNumber: text }
  - name: putPlannedArrival
    input: PlannedArrival
    rules:
      - 同じ発注番号があれば置き換える
  - name: removePlannedArrival
    input: { purchaseNumber: text }
  - name: getForecast
    input: { itemCodes: "[text]?", from: date, days: integer }   # days は 1 から 90
    output:
      - itemCode: text
        expiredUnrecorded: integer   # 期限を過ぎ、廃棄が記録されていない本数
        days:
          - date: date
            arrivals: integer
            uses: integer
            lots: [{ arrivalDate: date, remaining: integer }]   # その日の作業と廃棄の後
            wasted: integer
            shortage: integer
    refusals: [invalid-input]
    rules:
      - 入荷日の古い順に使う。期限の日の残りを、その日の wasted とする
      - 出荷日が今日以降の使用予定と、予定日が今日以降の入荷予定だけを含める
      - shortage は、その日の使用のうち材料が足りない本数で、次の日に持ち越さない
  - name: getItemCounts
    input: { itemCode: text }
    output: { stock: integer, openOrders: integer, openPurchases: integer }
    rules:
      - openOrders は使用予定の受注番号の数、openPurchases は入荷予定の発注番号の数。重なりは 1 件と数える
      - 出荷日や予定日を過ぎたものも含める
rules:
  - 在庫を変える呼び出しは、必ず StockChange を 1 件残す
  - 同じ単品を変える処理は、順番に行う（NFR7）。いくつもの単品を変えるときは、単品コードの順に押さえる。まとめた結束では、選んだ受注の全部の単品を先に集め、通して単品コードの順に押さえてから始める
  - putPlannedUses と putPlannedArrival は、確認用のデータを入れる命令も使う
```

U3 は廃棄、在庫数の修正、廃棄率を、U7 は入荷分の割り当てと結束による減少を、この形の上に足す。ほかの単位はそれらを呼ばないため、中の設計で決める。`kind` の意味は次のとおりで、廃棄率（FR13）は、`origin` が `purchase` の入荷分だけで計算する。

| kind | 作る単位 | 入荷本数に | 廃棄本数に |
|---|---|---|---|
| received | U1 の入口を U4 が使う | 含める | |
| initial | U1 の入口を U3 が使う | | |
| bundled | U7 | | |
| disposed | U3 | | 含める |
| damaged | U3 | | 減らした分を含める |
| miscounted | U3 | | |

## K6 不足と試算

```yaml
contract: K6
shared_types:
  Shortage:
    itemCode: text
    date: date
    quantity: integer
    orderDeadline: date            # 不足の日 − 発注リードタイム
    inTime: boolean                # 今日が orderDeadline 以前なら「はい」
    affectedOrders: [text]         # その日にその単品を使う受注番号
  PlanChange:                      # もし変えたら、の内容。保存しない
    addUses: [PlannedUse]
    removeUsesOfOrder: text?
    putArrivals: [PlannedArrival]
    removeArrivals: [text]
operations:
  - name: listShortages
    input: { itemCodes: "[text]?", from: date, days: integer }
    output: [Shortage]             # 間に合わないものを先に、次に orderDeadline の近い順
  - name: simulate
    input: { itemCodes: [text], change: PlanChange, from: date, days: integer }
    output:
      - itemCode: text
        before: { shortages: [Shortage], wasted: [{ date: date, quantity: integer }] }
        after: { shortages: [Shortage], wasted: [{ date: date, quantity: integer }] }
    rules:
      - 何も保存しない。K5 の getForecast と同じ計算を使う
users:
  U4: 停止中の単品に不足があるか、入荷予定日を変える前の影響、余りと廃棄の見込み
  U5: K7 の判定
```

## K7 届け日の判定

```yaml
contract: K7
shared_types:
  Judgement:
    acceptable: boolean
    blockers: [{ itemCode: text, date: date, quantity: integer, earliestArrival: date }]
operations:
  - name: judgeShipDate
    input: { uses: [{ itemCode: text, quantity: integer }], shipDate: date, excludeOrderNumber: "text?" }
    output: Judgement
    rules:
      - excludeOrderNumber の使用予定を外し、uses を加えて simulate する
      - 生じる不足と増える不足のすべての日が「今日 + 発注リードタイム」以降なら acceptable（FR3.4）
      - 間に合わない不足だけを blockers に入れる
  - name: judgeShipDates
    input: { uses: [{ itemCode: text, quantity: integer }], from: date, to: date, excludeOrderNumber: "text?" }
    output: [{ shipDate: date, judgement: Judgement }]
    rules:
      - 暦と、近い日の案内に使う。判定は judgeShipDate と同じ
  - name: reserveUses
    input: { orderNumber: text, shipDate: date, uses: [{ itemCode: text, quantity: integer }] }
    refusals: [materials-not-available]   # details は Judgement
    rules:
      - 単品を押さえてから判定し、受けられれば使用予定を置き換える。判定と登録の間に、ほかの操作を入れない
      - 同じ受注の今の使用予定は、外して判定する。U5 の確定と U6 の変更の両方が使う
rules:
  - 入る値は出荷日である。届け日との換算（前日）と、2 日後から 90 日後の範囲は、Ordering が確かめる
  - 暦の表示は NFR1 の 3 秒、確定は 2 秒に収める
```

- U5 が実装で足した（`added_by: U5`）: `StockPlanning.plannedUseTotals(today)`（今日以降の使用予定を、注文番号ごとの行数と本数に集めて返す。`CHECK-` で始まる確認用の使用予定と、過去の日の分は含めない。`check-orders` が受注と比べる）、`DatedJudgement`（`judgeShipDates` の戻り値の要素。出荷日と判定）、`ShipJudgement`（`stockplanning/calculation`。出荷日の判定の組み立て）。

## K8 受注とその状態

```yaml
contract: K8
shared_schema:
  Order:
    orderNumber: text
    customerId: text
    submissionKey: text            # 同じ確定が重なったことに気づくための番号
    productCode: text
    productName: text              # ここから 3 つは、注文したときの写し
    price: integer
    materials: [{ itemCode: text, quantity: integer }]
    deliveryDate: date
    shipDate: date                 # deliveryDate の前日
    recipientName: text?           # ここから 5 つは個人情報。消した後はない
    recipientAddress: text?
    recipientPhone: text?
    senderName: text?
    message: text?
    status: enum(accepted | bundled | shipped | could-not-ship | cancelled)
    orderedAt: datetime
    shippedOn: date?
    couldNotShipOn: date?          # 出荷できずにした日
    anonymizedAt: datetime?
    version: integer
allowed_transitions:
  - { from: accepted, to: bundled, made_by: U7, when: 出荷日の当日 }
  - { from: accepted, to: could-not-ship, made_by: U7, when: 出荷日の当日以降 }
  - { from: accepted, to: cancelled, made_by: U6, when: いつでも }
  - { from: bundled, to: shipped, made_by: U7, when: いつでも }
operations:
  - name: getOrder
    input: { orderNumber: text, actor: Actor }
    output: Order
    refusals: [not-found]          # 得意先には、自分のものだけを返す
  - name: searchOrders
    input:
      keyword: text?               # 注文番号、得意先の氏名、届け先の氏名のどれか
      deliveryDateFrom: date?
      deliveryDateTo: date?
      shipDateFrom: date?
      shipDateTo: date?
      couldNotShipOnFrom: date?
      couldNotShipOnTo: date?
      statuses: "[text]?"          # いくつでも指定できる
      customerId: text?
      offset: integer
      limit: integer
    output: Page                   # items は Order の並び。materials を含む
    rules:
      - 得意先の履歴では、customerId に自分の番号を必ず入れる
      - 出荷の記録がない受注は、shipDateTo を昨日、statuses を accepted と bundled にして調べる
  - name: changeStatus
    input: { orderNumber: text, to: text, version: integer, actor: Actor }
    output: Order
    refusals: [transition-not-allowed, changed-by-other]   # details は今の状態
    rules:
      - allowed_transitions だけを許す。日付の条件も、ここで確かめる
      - 出荷済みにした日を shippedOn に、出荷できずにした日を couldNotShipOn に入れる
      - 使用予定を消すこと、在庫を減らすこと、操作の記録は、呼んだ単位が同じまとまりで行う
  - name: changeDeliveryDate
    added_by: U6
    input: { orderNumber: text, deliveryDate: date, version: integer, actor: Actor }
    refusals: [transition-not-allowed, out-of-range, materials-not-available, changed-by-other]
  - name: countCouldNotShipByMonth
    added_by: U7
    input: { fromMonth: text, toMonth: text }
    output: [{ month: text, count: integer }]              # couldNotShipOn の月。0 件の月も返す
  - name: listUnshippedOfCustomer
    added_by: U8
    input: { customerId: text }
    output: [text]                 # 受付済みと結束済みの注文番号
  - name: listOrderNumbersOfCustomer
    added_by: U8
    input: { customerId: text }
    output: [text]
  - name: anonymizeOrders
    added_by: U8
    input: { expiredAsOf: "date?", customerId: "text?" }       # どちらか 1 つ
    output: [text]                 # 対象の注文番号。前に消したものも含めて返す
    rules:
      - 出荷済みは shippedOn、それ以外は deliveryDate から 1 年を過ぎたものを対象にする（FR17.1）
      - 個人情報の 5 つだけを消す。何度呼んでも結果は同じ
rules:
  - 状態は、この 5 つを U5 が最初から決める。U6、U7、U8 は、値を足さない
  - U5 は changeStatus を作り、確認用のデータで 5 つの状態の表示まで確かめる
```

`anonymizeOrders` が、前に消した受注の番号も返すのは、途中で止まった後や、控えから戻した後に、操作の記録だけが消されずに残ることを防ぐためである。

## K9 仮のパスワードと、得意先の登録

```yaml
contract: K9
operations:
  - name: issueTemporaryPassword
    owner: U2
    input: { accountKind: enum(staff | customer), accountId: text, version: "integer?", actor: Actor }
    output: { temporaryPassword: text, expiresAt: datetime }   # この 1 回だけ返す
    refusals: [admin-only, not-found, changed-by-other, account-stopped]
    rules:
      - version は、画面を開いたときに読んだ版。今と違えば changed-by-other で断る。同じ送信が 2 回届いても、先に返した値を使えるまま残すためである
      - 停止中の相手には出さず、account-stopped で断る
      - 前のパスワードを、すぐに使えなくする。24 時間で切れる
      - staff は管理者だけ、customer は社内の担当者のだれでも出せる
      - 操作の記録には、出したことだけを残す。返した値は、動作の記録にも残さない（NFR4）
  - name: changePassword
    owner: U1
    input: { actor: Actor, newPassword: text }
    refusals: [invalid-length]     # 12 文字以上 64 文字以内
  - name: suspendCustomer
    owner: U8
    input: { customerId: text }
    rules:
      - ログインの状態をすべて終え、以後のログインと identifyCustomer と requireActiveCustomer を断る
      - 確定の途中の注文があれば、終わるのを待つ。この後に調べる出荷前の受注に、取りこぼしは出ない
  - name: resumeCustomer
    owner: U8
    input: { customerId: text }
    rules:
      - 求めを行わなかったときに、使える状態に戻す。得意先はログインし直す
  - name: anonymizeCustomer
    owner: U8
    input: { customerId: text }
    rules:
      - 氏名、メールアドレス、パスワードの情報を消す。ログインの状態も終える。何度呼んでも結果は同じ
shared_schema:
  Customer:
    owner: U5
    customerId: text               # 重ならない長い無作為の番号。連番にしない
    name: text?
    email: text?                   # 使える得意先どうしで重ならない。消した後はない
    isActive: boolean
    anonymizedAt: datetime?
    version: integer
```

- U1 は、最初の管理者のために仮のパスワードと `changePassword` を作る。U2 は、それを出し直す操作（`issueTemporaryPassword`）にする。U5 は、同じ操作に `customer` を足す。
- パスワードの情報は、この表に出さない。Accounts の外に渡さない。
- U5 が実装で足した（`added_by: U5`）: `CustomerAccounts`（登録、ログイン、ログアウト、パスワード変更、`identifyCustomer`、`issueTemporaryPassword`（K9 の customer 側）、`findCustomersByName`、`getCustomers`、`getCustomerNames`、`purgeExpiredSessions`、`purgeExpiredAttempts`）。U8 の入口（`suspendCustomer`、`resumeCustomer`、`anonymizeCustomer`）は、U5 では作っていない。ログインの失敗は、メールアドレスの種類（`unregistered`、`wrong-password`、`unusable`）を `customer.login-failed` の `kind` に残す（画面の文言には出さない）。

## K10 今日の作業の知らせ

```yaml
contract: K10
shared_types:
  TodoNotice:
    kind: text
    order: integer                 # 並べる順。下の表で決める
    severity: enum(critical | attention | info)
    title: text
    detail: text?
    link: "{ label: text, screen: text, params: any }?"
    sortDate: date?                # 同じ kind の中での順
operations:
  - name: registerNoticeSource
    input: { kind: text, order: integer, load: "() -> { total: integer, notices: [TodoNotice] }" }
    rules:
      - load は 10 件までを返す。total には全部の数を入れる
      - 1 つの load が失敗しても、ほかの知らせは出す。失敗した種類は「読み込めませんでした」と示す
  - name: registerTodayCount
    input: { label: text, order: integer, load: "() -> integer", link: any }
```

| order | kind | 作る単位 |
|---|---|---|
| 10 | 間に合わない不足 | U3 |
| 20 | 間に合う不足 | U3 |
| 30 | 未入荷 | U4 |
| 40 | 期限 | U3 |
| 50 | 出荷の記録がない受注 | U7 |
| 90 | 店の連絡先が未登録 | U5 |

今日の予定の件数は、入荷が U4、結束と出荷が U7 である。

## K11 社内の共通の枠

```yaml
contract: K11
operations:
  - name: registerMenuItem
    input: { label: text, screen: text, order: integer, adminOnly: boolean }
  - name: registerBasicInfoTab     # S8 の切り替え
    input: { label: text, key: text, order: integer }
  - name: registerScreenAction     # ほかの単位の画面に、ボタンかリンクを足す
    input: { screen: text, slot: text, label: text, target: "(context) -> link" }
  - name: registerOperationKind   # 操作の記録の画面（S11）に示す、種類の名前
    input: { kind: text, label: text }
rules:
  - 枠は、登録された項目だけを出す。まだない画面へのリンクは出ない
  - メニューの順は mockups.md の「社内向け」に従う
  - adminOnly は見せ方だけの決まりである。受け付ける側では K2 の requireAdmin で確かめる
```

| screen | slot | 足す単位 | 内容 |
|---|---|---|---|
| S3-1 | 見出しの下 | U3、U4 | 廃棄を記録、在庫数を直す、発注する |
| S2、S3-1 | 不足の行 | U4 | この不足から発注する |
| S2、S3、S3-1 | 影響する受注 | U5 | S6 を開く |
| S6 | 受注の内容 | U6 | 届け日の変更、取り消し |
| S9 | 得意先の内容 | U8 | 個人情報を消す |

## Contract ownership rules

- **持ち主**: 情報を持つ部品を作る単位が持ち主である。足した呼び出しは、`added_by` の単位が持つ（Q3）。
- **足す**: 項目や呼び出しを足すことは、いつでもできる。使う側は、知らない項目を無視する。`enum` の値を足すときは、使う側の表示も確かめる。
- **変える、消す**: 名前や意味を変えるか消すときは、この文書と、使う側のコードを、同じコミットで直し、全部のテストを通す（Q4）。版の番号は付けない。
- **確かめ方**: 持ち主は、取り決めの決まりと断る理由のそれぞれにテストを書く。使う側は、本物の呼び出しで、自分の流れを確かめる。
- **並行するとき**: 並行している単位が同じ取り決めを変えたくなったら、先に取り決めだけを直して、両方に取り込む。

## 失敗、待ち時間、安全

| 観点 | 決まり | もと |
|---|---|---|
| 業務の理由で断る | `refused` で、理由と次にできることを返す。何も変わらない | Q5 |
| 仕組みの失敗 | 全部を元に戻し、記録し、画面に「何も変わっていません」と示す。自動ではやり直さない | Q5、NFR7、NFR10 |
| 例外 | 個人情報を消す求めだけは、止まった所からやり直す | ADR-004 |
| 2 回押し | 注文は `submissionKey` で 1 件にする。ほかの変更は `version` で 2 回目を断る | AC5.2.4、NFR8 |
| 待ち時間 | 画面の表示と保存は 2 秒、在庫予定の一覧と届け日の可否は 3 秒に、呼び出しの全部を収める | NFR1 |
| 権限 | 画面の部品が、受け付ける側で K2 を呼んでから、`Actor` を渡す。業務の部品は、得意先の `Actor` に他人の情報を返さない | NFR3 |
| 個人情報 | K3 の `personalContent`、K8 の 5 つの項目、K9 の氏名とメールアドレスだけに置く。ほかの項目と動作の記録に写さない | NFR4、ADR-005 |

## 人が使う手順

次の命令は、動かす人が手元で使う。ほかの単位は呼ばないが、後の単位が足すため、受け持ちを示す。

| 命令 | 作る単位 |
|---|---|
| 起動する、前の版に戻す、動いているかを確かめる | U1 |
| 最初の管理者を作る | U1 |
| 確認用の入荷分、使用予定、入荷予定を足す | U1 |
| 控えを作る、控えから戻す | U8。戻す命令は、個人情報の消し直しが成功するまで、得意先と担当者の入口を開かない |

## Open questions

| Contract | Question | Blocks |
|---|---|---|
| K5 | 同じ単品への処理を順番にする方法と、待つ時間の上限 | U5、U7。NFR の設計で決める |
| K7 | 90 日分の暦を 3 秒で返すための計算の工夫 | U5。NFR の設計で決める |
| K8 | 注文番号の形と、控えから戻した後に番号が重ならない方法 | U5、U8。機能の設計で決める |
| K2、K8 | 注文の途中の入力を残す場所と期間 | U5。機能の設計で決める |
| K4 | 写真の場所の形と、読み出す方法 | U2。基盤の設計で決める |

## U3 が足した名前（Code Generation、Unit ③）

今ある名前と意味は変えない。U3 が K5、K6、K10 に足した呼び出しと、確かめた形を書く。コードは `bouquet.stockplanning` と `bouquet.staffweb` にある。

```yaml
contract_additions:
  K5:
    StockChange:
      submissionKey: "text?"          # 送信ごとの 1 回限りの番号。空は NULL。空でないものだけ一意（NFR7.8）
      kind: disposed | damaged | miscounted | initial   # U3 の画面が作る
    operations:
      - name: registerInitialStock
        input: { actor: Actor, itemCode: text, arrivalDate: "date?", quantity: "integer?", submissionKey: "text?" }
        output: Recorded                # 記録した増減と、記録した後の入荷分
        refusals: [invalid-input, duplicate-submission]
      - name: disposeLot
        input: { actor: Actor, lotId: text, quantity: "integer?", readVersion: integer, submissionKey: "text?" }
        output: Recorded
        refusals: [invalid-input, not-found, changed-by-other, duplicate-submission]
      - name: correctLot
        input: { actor: Actor, lotId: text, quantity: "integer?", reason: "enum(damaged | miscounted)?", readVersion: integer, submissionKey: "text?" }
        output: Recorded
        refusals: [invalid-input, not-found, changed-by-other, duplicate-submission]
      - name: getDisposalRates
        input: { from: "date?", to: "date?" }      # 両端の日を含む
        output: { from: date, to: date, total: RateRow, items: [RateRow] }
        refusals: [invalid-input]
      - name: listExpiredLots / countExpiredLots / listLots / findLot   # S3-2、S3-3 が読む
  K6:
    listShortages: { input: { itemCodes: "[text]?", from: date, days: integer }, output: [Shortage], refusals: [invalid-input] }
    simulate: { input: { itemCodes: [text], change: PlanChange, from: date, days: integer }, output: [{ itemCode, before: Outcome, after: Outcome }], refusals: [invalid-input] }
    Shortage.affectedOrders: 間に合わない不足にだけ入れる（BR17.2）。間に合う不足は空
  K10:
    registerNoticeSource: { kind: text, order: integer, load: "() -> NoticeBatch { total, notices }" }   # TodayWork が持つ
    registerTodayCount: { label: text, order: integer, load: "() -> integer", link: "NoticeLink" }
    rules: [種類ごとに別々に並べて読む（上限 4）、1.5 秒で打ち切る、1 つの失敗でほかを止めない]
refusal_reasons_added: [duplicate-submission]    # details は Recorded（1 回目の内容）
operation_kinds_added: [stock.initial-registered, stock.disposed, stock.corrected]
events_added: [todo.source-failed, stock.rejected, stock.duplicate-submission]
```

## U4 が足した名前（Code Generation、Unit ④）

今ある名前と意味は変えない。U4 が足した呼び出しと、確かめた形を書く。コードは `bouquet.purchasing` と `bouquet.purchasing.calculation` と `bouquet.staffweb` にある。

```yaml
contract_additions:
  Purchasing:                      # bouquet.purchasing.Purchasing（社内の画面だけが使う）
    writes:                        # すべて runChangingStock で始まる。単品の行、次に発注の行の順に押さえる
      - name: record
        input: { actor: Actor, input: "NewPurchase { itemCode, requiredQuantity, orderedQuantity?, expectedArrivalDate, submissionKey }" }
        output: PurchaseOrder
        refusals: [invalid-input, duplicate-submission, lock-timeout]
      - name: cancel
        input: { actor: Actor, purchaseNumber: text, readVersion: integer }
        refusals: [invalid-input, not-found, changed-by-other, lock-timeout]
      - name: changeArrival
        input: { actor: Actor, change: "ArrivalChange { purchaseNumber, version, expectedArrivalDate }" }
        refusals: [invalid-input, not-found, changed-by-other, lock-timeout]
      - name: receive
        input: { actor: Actor, receipt: "NewReceipt { purchaseNumber, version, receivedDate, receivedQuantity, submissionKey }" }
        output: Receipt { order, lot, difference }
        refusals: [invalid-input, not-found, changed-by-other, duplicate-submission, lock-timeout]
    reads: [find, list(StatusFilter, afterNumber), openOrdersOf, findItem, activeItems, draft, preview, cancelImpact, arrivalImpact, shortagesOf, compare, isExpiredOnArrival, countOverdue, readOverdue, countArrivingToday]
  PurchaseLimits:                  # 仮の値は 1 か所だけ。持ち主の確認はまだ取っていない
    MAX_QUANTITY: 100000
    NUMBER: "P + 6 桁（P999999 が最大）"
    ARRIVAL_DAYS: 90
  K1:
    Transactions.runChangingStock: 4 つの書き込みが使う（同時の門 8 件、5 秒）
  K5:
    use: [receiveLot, putPlannedArrival, removePlannedArrival, listShortages, simulate, findLot]   # 意味は変えない
  K4:
    use: [getItems, lockItems, markUsed]
  K10:
    TodoNotice.context: "Map<text, text>。ほかの単位が足すリンクの行き先を作る値（7 つの引数の構成子も残る）"
    registered: { kind: 未入荷, order: 30 }, { count: 今日の入荷予定, order: 30 }
  K11:
    registerScreenAction: [{ screen: S2, slot: 不足の行 }, { screen: S3-1, slot: 不足の行 }, { screen: S3-1, slot: 見出しの下 }]
    menu: [{ label: 発注, path: /purchases, order: 30 }, { label: 入荷, path: /receipts, order: 35 }]
  tables_added: [purchase_order, purchase_number_counter]      # V4
refusal_reasons_added: [lock-timeout]    # details は cause（gate、lock、deadlock、connection）
operation_kinds_added: [purchase.recorded, purchase.cancelled, purchase.received, purchase.arrival-changed]
events_added: [purchase.rejected, purchase.duplicate-submission, purchase.compare-skipped, purchase.failed, purchase.forecast-failed]
health: "/health/ready は、更新と、発注の表と数え場所の表の読み取りを 1 つの文で確かめる。失敗の記録（health.failed）に probe を付ける"
```

## U6 が足した名前（Code Generation、Unit ⑥）

```yaml
contracts_added_by: U6
  K8:                              # Ordering に 5 つの入口と 1 つの読み取りを足した。担当者の Actor だけが呼べる（得意先と SYSTEM は not-logged-in）
    entries:
      - name: checkDeliveryChange
        input: { actor: Actor, orderNumber: text, newDate: date }
        output: DeliveryChangeCheck { outcome, status, currentDeliveryDate, newDeliveryDate, orderVersion, blockers, nearDates }
        refusals: [not-found, not-logged-in, lock-timeout]    # 範囲外、同じ日、受付済みでないは、断りではなく outcome で返す
      - name: suggestNearDates
        input: { actor: Actor, orderNumber: text, wanted: date }
        output: List<NearDate>      # 最大 3 つ。今の届け日は除く
        refusals: [not-found, not-logged-in, lock-timeout]
      - name: listDeliveryChanges
        input: { actor: Actor, orderNumber: text }
        output: List<OrderDeliveryChange>      # 新しい順。受注（Order）には持たせない
        refusals: [not-found, not-logged-in]
      - name: changeDeliveryDate
        input: { actor: Actor, orderNumber: text, newDate: date, version: int }
        output: Order
        refusals: [not-found, not-logged-in, changed-by-other, transition-not-allowed, out-of-range, invalid-input, materials-not-available, lock-timeout]
      - name: cancelOrder
        input: { actor: Actor, orderNumber: text, version: int }
        output: Order
        refusals: [not-found, not-logged-in, changed-by-other, transition-not-allowed, lock-timeout]
    reads: [deliveryChangeGaps]       # DeliveryChangeGap { orderNumber, kind }。kind は history-mismatch か history-chain-broken（設計書で足した確かめで、要件にはない）
  K7:
    added: [plannedItemsOf]           # 受注の今の使用予定の単品コード。押さえずに読む。呼んだ側が、押さえた単品の集合と比べる（added_by U6）
  K3:
    operation_kinds_added: [order.delivery-date-changed, order.cancelled]   # 内容は注文番号と日付だけ。理由、氏名、住所は入れない
  K1:
    Transactions.runChangingStock: 変更と取り消しも使う（確定の門 OrderGate は使わない）
  calculation_added: [DeliveryChangeRules, DeliveryChangeOutcome, DeliveryDates.rangeMessage]   # 行の通過 95% 以上をクラス単位でも守る
  public_records_added: [OrderDeliveryChange, DeliveryChangeCheck, NearDate, DeliveryChangeGap]
  lock_order: "単品（コード順）、受注の行。確定の取引（得意先、単品、商品、受注）の部分の順と矛盾しない"
  tables_added: [order_delivery_change]      # V6。アプリは SELECT と INSERT だけ
refusal_reasons_added: []                    # lock-timeout、invalid-input、out-of-range は U5 までに決めた名前をそのまま使う（details は cause: gate、lock、deadlock、connection）
operation_kinds_added: [order.delivery-date-changed, order.cancelled]
events_added: [order.delivery-change-checked, order.delivery-changed, order.cancel-completed, order.change-rejected, order.delivery-check-failed, order.history-read-failed, order.change-failed, order.cancel-failed]
cli: "check-orders は、受注と使用予定の確かめに続けて、履歴のずれ（history-mismatch、history-chain-broken）も数える。ずれがなければ、これまでと同じ文を出す"
health: "/health/ready は、履歴の表の読み取りも同じ 1 つの文で確かめる（probe: order_delivery_change）"
web: "S6 の詳細に、確かめ（GET /orders/{n}?newDate=）、確定（POST /orders/{n}/delivery）、取り消しの確かめと確定（GET、POST /orders/{n}/cancel）、履歴の欄を足した。場所に残す問い合わせは newDate（実在する日付だけ）、changed、cancelled"
```

## U7 が足した名前（Code Generation、Unit ⑦）

```yaml
contracts_added_by: U7
  K8:                              # Ordering に 8 つの入口と 1 つの確認を足した。社内の入口は担当者の Actor だけが呼べる（得意先と SYSTEM は not-logged-in）。確かめは Ordering.requireStaff（U6 と同じ型。設計書の Accounts.identifyStaff(actor) とは違う）
    entries:
      - name: getBundlingInstruction
        input: { actor: Actor, shipDate: date }
        output: BundlingInstruction { today, products, itemTotals, sufficient, insufficient, lotUses, overdue }
        refusals: [not-logged-in, lock-timeout]      # 今日以外は入荷分を読まない
      - name: bundleOrders
        input: { actor: Actor, targets: List<BundlingTarget { orderNumber, version }> }      # 1 回 50 件まで（BundlingRules.MAX_TARGETS。測って決めた）
        output: List<Order>
        refusals: [not-logged-in, not-found, invalid-input, changed-by-other, transition-not-allowed, date-passed, not-yet, materials-not-available, lock-timeout]
      - name: shipOrders
        input: { actor: Actor, targets: List<BundlingTarget> }
        output: List<Order>
        refusals: [not-logged-in, not-found, invalid-input, changed-by-other, transition-not-allowed, lock-timeout]
      - name: markCouldNotShip
        input: { actor: Actor, orderNumber: text, version: int }
        output: Order
        refusals: [not-logged-in, not-found, changed-by-other, transition-not-allowed, not-yet, lock-timeout]
      - name: countCouldNotShipByMonth
        input: { actor: Actor, fromMonth: month?, toMonth: month? }
        output: List<MonthCount>      # 0 件の月を含む。既定は過去 12 か月、最大 36 か月
        refusals: [not-logged-in, invalid-input, lock-timeout]
      - name: listCouldNotShipOfMonth
        input: { actor: Actor, month: month }
        output: List<Order>
        refusals: [not-logged-in, lock-timeout]
      - name: listBundledOrders
        input: { actor: Actor, shipDate: date }
        output: List<Order>
        refusals: [not-logged-in, lock-timeout]
    reads: [readShipmentSummary, bundlingGaps]      # 担当者を持たない。ShipmentSummary { unrecordedTotal, unrecorded（10 件まで）, openToday }、BundlingGap { orderNumber, kind }。kind は bundle-record-missing、bundle-quantity-mismatch、bundle-record-orphan、planned-use-left
  K5:
    added: [planLotAllocation, consumeLotsForBundling]      # 前者は読み取り（取引を使わない）、後者は呼んだ取引の中だけ
    stock_change_kind_added: bundled                          # 受注番号つき（order_number）
  K3:
    operation_kinds_added: [order.bundled, order.shipped, order.could-not-ship]      # 内容は注文番号と結果の言葉だけ
  K10:
    notice_kinds_added: [shipment-unrecorded]                 # 出荷日が過ぎても出荷も出荷できずも記録がない受注。順序 50
    today_counts_added: ["結束と出荷"]
  K1:
    gates_added: [StaffReadGate（2 席、待ち 3 秒）, BundlingLane（1 席、待ち 5 秒）]      # 結束は列を通ってから共通の門（runChangingStock）へ入る。出荷は StaffReadGate と 1 つの取引だけ
  calculation_added: [LotAllocator, BundlingRules, BundlingInstructionRules, MonthlyCounts]   # 行の通過 95% 以上をクラス単位でも守る
  lock_order: "単品（コード順）、受注の行（注文番号順）"
  tables_added: []
  indexes_added: [shop_order_could_not_ship_idx, stock_change_order_idx]      # V7
refusal_reasons_added: [date-passed, not-yet]
operation_kinds_added: [order.bundled, order.shipped, order.could-not-ship]
events_added: [order.bundle-completed, order.bundle-rejected, order.bundle-failed, order.ship-completed, order.ship-failed, order.could-not-ship-completed, order.bundling-instruction-read, order.could-not-ship-counted]
cli: "check-orders は、結束の整合の 4 種類のずれも数える"
web: "S7: GET /bundling、POST /bundling/bundle、GET /bundling/shipping、POST /bundling/ship、GET/POST /bundling/could-not-ship/{orderNumber}、GET /bundling/could-not-ship-counts と /{month}。場所に残す問い合わせは shipDate、fromMonth、toMonth、month、bundledCount、shippedCount、couldNotShipped（target は残さない）"
```

## U8 が足した名前（Code Generation、Unit ⑧）

```yaml
contracts_added_by: U8
  K8:                              # 呼び元は privacy だけ（手順 18 の ArchUnit で確かめる）
    entries:
      - name: anonymizeOrders
        added_by: U8
        input: { expiredAsOf: "date?", customerId: "text?", limit: "int?", after: "text?" }   # Java では 2 つの入口に分けた: anonymizeExpiredOrders(today, limit, after)、anonymizeOrdersOfCustomer(customerId)
        output: "{ orderNumbers: [text], next: text? }（期限の側）、[text]（得意先の側）"
        rules: [期限は RetentionCutoff を 1 か所で呼ぶ, 今回消した番号だけを返す（期限の側）, 版を進めない]
      - name: listUnshippedOfCustomer
        added_by: U8
        output: "[UnshippedOrder { orderNumber, status }]"       # 契約の初版は [text]。状態も要るため、計画のとおり番号と状態にした
      - name: listOrderNumbersOfCustomer
        added_by: U8
        output: [text]
      - name: advanceOrderNumberTo
        added_by: U8
        input: { atLeast: "long?" }                              # なしは今までどおり
  U5:
    note: "advanceOrderNumberTo の atLeast は K8 と同じ入口"
  K9:
    entries: [suspendCustomer, resumeCustomer, anonymizeCustomer, suspendService, resumeService, getServiceState, endAllSessions]   # 呼び元は privacy だけ
  K3:
    entries: [anonymizeEntries]                                  # bouquet_app の列の権限（personal_content、anonymized_at）で動く
    operation_kinds_added: [customer.erasure-completed, customer.erasure-declined, system.daily-run, system.restored, system.service-suspended, system.service-resumed]   # 内容は件数と結果の言葉だけ
  privacy:
    entries: [previewErasure, requestErasure, listStalledRequests, resumeErasureOfCustomer, resumeStalledRequests, runRetention, runDaily, redoAfterRestore]   # PrivacyProtection の入口 8 つ
  calculation_added: [RetentionCutoff, ErasureProgress, ErasureLimits, ErasureRules, LedgerLines, LedgerRetention, ServiceStateRules, DailySchedule, StatusRules, BackupNames, BackupRetention, RestoreGuards]   # 行の通過 95% 以上をクラス単位でも守る
  tables_added: [service_state]                                  # V8
  indexes_added: [shop_order_unerased_shipped_idx, shop_order_unerased_other_idx, operation_entry_personal_order_idx, operation_entry_personal_customer_idx]   # V8
  roles_added: [bouquet_backup]                                  # V8。パスワードは移行のたびに afterMigrate.sql が置き換える
operation_kinds_added: [customer.erasure-completed, customer.erasure-declined, system.daily-run, system.restored, system.service-suspended, system.service-resumed]
```
