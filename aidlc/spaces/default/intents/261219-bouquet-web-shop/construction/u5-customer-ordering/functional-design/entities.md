# U5 が扱う情報

前提とした文書: `unit-of-work.md`（U5）、`unit-of-work-story-map.md`、`components.md`（情報の持ち主）、`contract-summary.md`（K2、K4、K5、K7、K8、K9）、`requirements.md`（FR2、FR3、FR10）、`functional-design-questions.md`（Q1 から Q5 の回答は、すべて A）、Unit ① から ④ の `entities.md`。

U5 が新しく持つ保存する情報は、次の 6 つである。得意先（Customer）、得意先のログインの状態（CustomerSession）、受注（Order）、受注の材料の写し（OrderMaterial）、入力の途中の内容（OrderDraft）、注文番号の数え場所（OrderNumberCounter）。使用予定（PlannedUse）は、Unit ① が作った形のまま、注文の確定のときに K7 の `reserveUses` を通して置く。在庫の本数（StockLot）と在庫の増減（StockChange）は、U5 は変えない。

保存しない見え方が 3 つある。届け日の判定（DeliveryJudgement）、暦の 1 日分（DeliveryCalendarDay）、履歴の 1 行（OrderHistoryRow）である。

**持ち主**: Customer と CustomerSession は Accounts、Order と OrderMaterial と OrderDraft と OrderNumberCounter は Ordering が持つ。得意先向けの画面は CustomerWeb で、情報は持たない。

**仮の値**: 氏名とメールアドレスの上限、数え場所の上限、下書きの 24 時間は、要件にない設計者の仮置きまたは確認の回答で、末尾の `rules.md` の「未決の問い」に残している。

## 機械が読む一覧

型の書き方は `contract-summary.md` と同じである。

```yaml
entities:
  - name: Customer
    owner: Accounts
    description: 得意先 1 人。氏名、メールアドレス、パスワードで登録する。カード情報は持たない。個人情報を消した後は、氏名、メールアドレス、パスワードの情報がなくなり、ログインできない
    attributes:
      - { name: customerId, type: text, required: true, unique: true, constraints: 重ならない長い無作為の番号。連番にしない。画面や要求で別の値を指定できない }
      - { name: name, type: text, required: false, max: 50, constraints: 登録のときは必須（1 文字以上 50 文字以内）。個人情報を消した後はない }
      - { name: email, type: text, required: false, max: 254, constraints: 前後の空白を除き、小文字にそろえて持つ。使える得意先どうしで重ならない。個人情報を消した後はない }
      - { name: passwordInfo, type: text, required: false, constraints: 元に戻せない形。Accounts の外に渡さない。12 文字以上 64 文字以内のパスワードから作る。仮のパスワードの有効期限（24 時間）を持つ }
      - { name: failedCount, type: integer, required: true, default: 0, min: 0, constraints: 続けて失敗した回数。成功で 0 に戻す。5 に達したら 15 分間ログインできない }
      - { name: lockedUntil, type: datetime, required: false, constraints: 5 回続けて失敗したときの、ログインできない期限 }
      - { name: mustChangePassword, type: boolean, required: true, default: false, constraints: 仮のパスワードでログインした直後は「はい」。新しいパスワードを決めるまで、その決めることとログアウトだけを許す }
      - { name: isActive, type: boolean, required: true, default: true, constraints: 停止中は「いいえ」。U8 の求めの途中の休止と、消去の後も「いいえ」 }
      - { name: anonymizedAt, type: datetime, required: false, constraints: U8 が入れる。入ったら、name、email、passwordInfo はない }
      - { name: version, type: integer, required: true, default: 1, min: 1 }
      - { name: createdAt, type: datetime, required: true }
    constraints:
      - 注文の確定は、得意先の行を更新の押さえで押さえる。同じ得意先の確定は順番になる
      - 同じメールアドレス（そろえた形）で使える得意先は 1 人だけ
      - 個人情報を消した得意先のメールアドレスは、ほかの得意先が新しく使える
    relationships:
      - { to: Order, cardinality: 1 対 多, direction: Order が Customer を指す }
      - { to: CustomerSession, cardinality: 1 対 多, direction: CustomerSession が Customer を指す }
      - { to: OrderDraft, cardinality: 1 対 0 または 1, direction: OrderDraft が Customer を指す }

  - name: CustomerSession
    owner: Accounts
    description: 得意先のログインの状態。社内のログインの状態とは別の表と別の Cookie で持つ。操作がないまま 60 分で切れる
    attributes:
      - { name: sessionId, type: text, required: true, unique: true, constraints: 重ならない長い無作為の番号。Cookie に入る値は、そのまま保存せず、元に戻せない形で保存する }
      - { name: customerId, type: text, required: true, references: Customer }
      - { name: startedAt, type: datetime, required: true }
      - { name: lastUsedAt, type: datetime, required: true, constraints: 確かめるたびに進める。そこから 60 分を過ぎたら切れる }
    constraints:
      - 得意先の状態では、社内向けの画面と操作を使えない
      - 得意先が停止か消去のとき、その得意先の状態はすべて終わる

  - name: Order
    owner: Ordering
    description: 受注 1 件。商品 1 種類を 1 個、届け先 1 か所。確定したときの商品の名前、価格、構成を写して残す。状態は 5 つで、U5 が決める
    attributes:
      - { name: orderNumber, type: text, required: true, unique: true, constraints: 仕組みが決める。「O」と 6 桁の連番。取り消しても、ほかの受注には使わない（Q1 の A） }
      - { name: customerId, type: text, required: true, references: Customer, constraints: 確定したときのログインの状態の得意先。後から変えない }
      - { name: submissionKey, type: text, required: true, unique: true, max: 100, constraints: 確定の送信ごとの番号。画面が開くたびに決める。同じ番号の 2 回目は 1 回目の内容を同じ得意先にだけ返す（Q4 の A） }
      - { name: productCode, type: code, required: true, references: Product }
      - { name: productName, type: text, required: true, constraints: 注文したときの商品の名前の写し。後から変えない }
      - { name: price, type: integer, required: true, min: 0, constraints: 注文したときの税込価格（円）の写し。後から変えない }
      - { name: deliveryDate, type: date, required: true, constraints: 確定のときは、今日 + 2 日から今日 + 90 日（日本時間）。U6 が変えることがある }
      - { name: shipDate, type: date, required: true, constraints: deliveryDate の前日。deliveryDate が変わるときは一緒に変わる }
      - { name: recipientName, type: text, required: false, max: 50, constraints: 届け先の氏名。確定のときは必須。個人情報（U8 が消す） }
      - { name: recipientAddress, type: text, required: false, max: 100, constraints: 届け先の住所。確定のときは必須。個人情報 }
      - { name: recipientPhone, type: text, required: false, constraints: 数字 10 桁か 11 桁（ハイフンは任意）。確定のときは必須。個人情報 }
      - { name: senderName, type: text, required: false, max: 50, constraints: 贈り主の氏名。確定のときは必須。個人情報 }
      - { name: message, type: text, required: false, max: 100, constraints: お届けメッセージ。任意で、空でもよい。個人情報 }
      - { name: status, type: enum(accepted | bundled | shipped | could-not-ship | cancelled), required: true, default: accepted, constraints: 画面では、受付済み、結束済み、出荷済み、出荷できず、取り消し。移れる先は K8 の allowed_transitions のとおり }
      - { name: orderedAt, type: datetime, required: true, constraints: 確定した日時。日本時間で示す }
      - { name: shippedOn, type: date, required: false, constraints: 出荷済みにした日。U7 が入れる }
      - { name: couldNotShipOn, type: date, required: false, constraints: 出荷できずにした日。U7 が入れる }
      - { name: anonymizedAt, type: datetime, required: false, constraints: U8 が入れる。入ったら、個人情報の 5 つはない }
      - { name: version, type: integer, required: true, default: 1, min: 1 }
    constraints:
      - 状態が accepted の間だけ、使用予定（PlannedUse）を持つ。bundled、shipped、could-not-ship、cancelled は持たない
      - 商品の構成と価格を後から変えても、この受注の productName、price、OrderMaterial は変わらない
      - shipDate は deliveryDate の前日
      - 個人情報の 5 つを消した後も、受注の件数、商品、使った材料は残る
    relationships:
      - { to: Customer, cardinality: 多 対 1, direction: Order が Customer を指す }
      - { to: Product, cardinality: 多 対 1, direction: Order が Product を指す }
      - { to: OrderMaterial, cardinality: 1 対 多, direction: OrderMaterial が Order を指す }
      - { to: PlannedUse, cardinality: 1 対 0 または 多, direction: PlannedUse が受注番号で Order を指す。StockPlanning が持つ }

  - name: OrderMaterial
    owner: Ordering
    description: 受注に必要な単品と本数の写し。注文したときの商品の構成。使用予定は、これから作る
    attributes:
      - { name: orderNumber, type: text, required: true, references: Order }
      - { name: itemCode, type: code, required: true, references: Item }
      - { name: quantity, type: integer, required: true, min: 1, constraints: 注文したときの構成の本数。後から変えない }
    constraints:
      - 1 つの受注で、同じ単品は 1 行だけ

  - name: OrderDraft
    owner: Ordering
    description: 注文の入力の途中の内容。得意先ごとに 1 件。最後に変えてから 24 時間で消え、確定したら消える。個人情報を含む（Q2 の A）
    attributes:
      - { name: customerId, type: text, required: true, unique: true, references: Customer, constraints: 得意先ごとに 1 件 }
      - { name: productCode, type: code, required: false, references: Product }
      - { name: deliveryDate, type: date, required: false }
      - { name: recipientName, type: text, required: false, max: 50 }
      - { name: recipientAddress, type: text, required: false, max: 100 }
      - { name: recipientPhone, type: text, required: false, constraints: 入力の途中なので、桁数は確かめない（確定のときに確かめる） }
      - { name: senderName, type: text, required: false, max: 50 }
      - { name: message, type: text, required: false, max: 100 }
      - { name: updatedAt, type: datetime, required: true, constraints: 最後に変えた日時。24 時間の起点 }
    constraints:
      - 24 時間を過ぎたものは、読むとき無いものとして扱う
      - 消す仕組みは 3 つある。読む、保存する、確定するときにその得意先の分を消す。ログイン、保存、確定のたびに全得意先の期限切れを 100 件まで消す。U8 の 1 日 1 回の起動が入口 purgeExpiredDrafts で消す
      - 得意先の個人情報を消すときは、入口 deleteDraftOfCustomer で消す（U8 が呼ぶ）
      - 確定に成功した取引の中で消す
      - 最後に変えた日時に索引を持つ（期限切れの探し方）
      - 操作の記録にも動作の記録にも中身を出さない

  - name: OrderNumberCounter
    owner: Ordering
    description: 注文番号の数え場所。実体は、受注の表と同じ保管場所にある、データベースの連番（シーケンス）である。表の 1 行を更新する作りではない。取引に縛られず進み、押さえを持たない（取引が戻っても、取った番号は戻らない）。そのため、注文番号に欠番が出ることがある
    attributes:
      - { name: orderNumberSequence, type: sequence, required: true, min: 1, max: 999999, constraints: 1 ずつ増える。取引が戻っても、取り消しても戻らない。最大を超えると、データベースが断り、確定を断る。控えから戻すと、控えと一緒に巻き戻る。戻した後は、入口 advanceOrderNumberTo で、今の値と受注の表の最大の番号の大きい方に進めてから使う }
    constraints:
      - 999999 の次は、確定を断る（仮）
      - 確定どうしを、この数え場所で 1 本に並べない
      - 「重ならない」は、戻した後の表に残る受注に対してだけ成り立つ。控えの後に失われた受注の番号は、戻した後の新しい受注に再び使われ得る（未決の問い）

  - name: DeliveryJudgement
    owner: StockPlanning
    description: 保存しない。K7 の判定の結果。届け日を受けられるかと、受けられない原因
    attributes:
      - { name: acceptable, type: boolean, required: true }
      - { name: blockers, type: "list of { itemCode, date, quantity, earliestArrival }", required: true, constraints: 受けられないときだけ。間に合わない不足の単品、日、本数、最短で入荷できる日。得意先には見せない }

  - name: DeliveryCalendarDay
    owner: Ordering
    description: 保存しない。届け日を選ぶ暦の 1 日分
    attributes:
      - { name: deliveryDate, type: date, required: true }
      - { name: shipDate, type: date, required: true, constraints: deliveryDate の前日 }
      - { name: selectable, type: boolean, required: true, constraints: 範囲の中で、判定で受けられるとき「はい」 }
      - { name: reason, type: text, required: false, constraints: 選べない日のときだけ。一言の文。単品の名前と本数は入れない }

  - name: OrderHistoryRow
    owner: Ordering
    description: 保存しない。得意先の履歴の 1 行
    attributes:
      - { name: orderNumber, type: text, required: true }
      - { name: productName, type: text, required: true, constraints: 写した名前 }
      - { name: deliveryDate, type: date, required: true }
      - { name: status, type: enum(accepted | bundled | shipped | could-not-ship | cancelled), required: true }
```

## 見方

| 情報 | 持ち主 | 保存 | U5 の役割 |
|---|---|---|---|
| Customer（得意先） | Accounts | する（U5 の表） | 登録、ログイン、仮のパスワード、停止の確かめ（U8 が停止と消去を足す） |
| CustomerSession（ログインの状態） | Accounts | する（U5 の表） | 得意先の入口のログイン、60 分で切れる |
| Order（受注） | Ordering | する（U5 の表） | 確定で作る。状態を変える入口（changeStatus）を作る |
| OrderMaterial（材料の写し） | Ordering | する（U5 の表） | 確定で、注文したときの構成を写す |
| OrderDraft（入力の途中の内容） | Ordering | する（U5 の表） | 得意先ごとに 1 件。24 時間で消す |
| OrderNumberCounter（番号の数え場所） | Ordering | する（U5 の表） | 確定で 1 進める |
| PlannedUse（使用予定） | StockPlanning | する（Unit ① の表） | 確定で、K7 の reserveUses を通して置く |
| StockLot、StockChange | StockPlanning | する（Unit ① の表） | 変えない。在庫を減らすのは U7 の結束 |
| DeliveryJudgement | StockPlanning | しない | 暦と確定の判定 |
| DeliveryCalendarDay | Ordering | しない | 届け日を選ぶ暦 |
| OrderHistoryRow | Ordering | しない | 履歴 |
