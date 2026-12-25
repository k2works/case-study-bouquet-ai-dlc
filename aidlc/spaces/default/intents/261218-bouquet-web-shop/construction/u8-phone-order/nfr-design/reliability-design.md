# 正確さと使いやすさの設計：U8 電話注文

[正確さと使いやすさの要件](../nfr-requirements/reliability-requirements.md)（NFR3.25 から NFR3.28、NFR9.23、NFR9.24、NFR10.12、NFR10.13、NFR12.17、NFR13.12、NFR14.12）を、どう満たすかを決めます。質問の答えは[質問のファイル](nfr-design-questions.md)にあります。

番号は [U7 の RD47 から RD56](../../u7-staff-access/nfr-design/reliability-design.md) の続きです。U1 から U7 の設計は、そのまま続きます。

## RD57 確定のひとまとまり（NFR3.25）

- 電話の受け付けは、WEB と同じ `Ordering.placeOrder` の 1 つのひとまとまりの中で、受注、受注番号、必要な花材を保存します（U1 の BR4.6 のまま）。経路は受注の行の値として同じひとまとまりで書きます
- 確かめは、`BreakableOrders` で必要な花材の保存の途中を壊す今の試験を、`OrderChannel.PHONE` でも回すことと、起動し直す試験（`SavedDataSurvivesIT`）に電話の受注を足すことで行います

## RD58 受注を 1 件にする（NFR3.26、Q10）

- 送り直しは、同じ submissionKey で Ordering が見分けます（U1 の BR4.1）。StaffUI は、S7 を新しく開いたときだけ印を作り、確認の画面、戻る操作、断りの画面、結果が分からないときの画面に、同じ印を見えない欄で持ち回ります
- 試験は次の 4 つです

| 場面 | 起こし方 | 確かめること |
| :--- | :--- | :--- |
| 「戻る」で確認の画面に戻って押し直す | 受け付けたあと、ブラウザーの「戻る」（RD60 の履歴） | 同じ受注番号の知らせ（resent）、受注は 1 件 |
| 結果が分からないときに押し直す | `BreakableOrders.DELAY` を 11 秒にして押し、「結果を確かめられませんでした」が出たら 0 に戻して押し直す | 同じ受注番号の知らせ、受注は 1 件 |
| 内容を直して同じ印で送り直す | 受け付けたあと「戻る」で戻り、「入力に戻って直す」で届け先の名前と届け日を直して受け付ける | 受注は 1 件で最初の内容のまま。「先に送った内容で、受け付けています。直した内容は入っていません」。記録に `resent=true differs=true channel=phone` |
| 同じ印で 2 つ同時に送る | Ordering の試験で、2 つのスレッドから同時に `placeOrder` | 受注は 1 件、2 つの答えの受注番号が同じ |

- S7 の入力の画面の先頭に、BR39.8 の案内の文をひな型で置きます

## RD59 受け付けたあとに S2 が読めないとき（NFR3.27）

- `OrdersController` は、一覧を読めないときも、内容を読めないときも、`PhoneOrderNotice`（SD46）の種類を見て、受け付けの文をひな型に渡します
  - 一覧を読めない：S2 の見出しのすぐ下、U5 の故障の文の前に「電話の注文 A-0014 は受け付けています。受注を読み込めないため、内容を示せません。入力し直さないでください」を置き、`data-focus-on-load` を付けます。HTTP の状態は U5 のまま 500 です
  - 内容を読めない：一覧の知らせの場所に同じ文を置き、内容の場所は U5 の故障の文のままです
- 知らせの値があるときの S2 の `main` には、500 でも `data-answer-screen` を付けます。付けないと、全画面用の動きのファイルが「結果が分からない」として扱い、受注番号が出ないためです（RD60）
- 1 つの画面に `data-focus-on-load` は 1 つだけです。知らせがあるときは知らせに付け、U5 の誤りの文には付けません

## RD60 受け付けの答えの示し方と、知らせの値を除くこと（NFR3.28、NFR1.26、Q7、Q11）

- S7 の確認の画面の受け付けのフォームは、C3 と同じく `data-replaces-screen` で送ります。`fetch` は 303 をたどって S2 を受け取ります
- S7 の確認の画面のひな型の `main` には、C3 と同じく、いつも `data-answer-screen` を付けます。断りの画面と「保存できなかった」（500）の画面も同じひな型なので印が付き、「結果が分からない」として扱われません。受け付けの答えで入力の画面を返すとき（invalidInput、notOrderable、届け日を選び直す）も、`main` に `data-answer-screen` を付けます（C2 の答えのときと同じ）
- 「入力に戻って直す」と「届け日を選び直す」のフォームは、確認の画面の入力の枠（`data-input-pane`）の中に置きます。枠の中の送りは移るとみなされないので、保存していない入力の確認の窓が開きません（RD62）
- 知らせの値がある S2 の `main` には、`data-answer-screen` と `data-adds-history` を付けます
- 全画面用の動きのファイルは、`data-adds-history` の画面を示すとき、答えがたどった先（`response.url`）があれば、`history.pushState` のアドレスにします。今の C4 の「戻る」の動き（覚えておいた前の画面に戻す）はそのままです

```text
if ('addsHistory' in screen.main.dataset)
  previousScreen = 今の画面; nextScreen = screen
  history.pushState({ nextScreen: true }, '', screen.movedTo ?? '')
showScreen(screen)   // このあと screenshown が出る
```

- 知らせの要素に `data-drop-address-values="phoneOrder differs"` を付けます。全画面用の動きのファイルは、画面を開いたとき、`screenshown` のとき、一部を入れ替えたときに、この印の名前の値をアドレスから除き、`history.replaceState(history.state, '', 除いたアドレス)` で置き換えます。今の `history.state` を渡すので、`pushState` で付けた `nextScreen` の印が残り、「戻る」で確認の画面へ、「進む」で S2 へ戻れます。印のない画面では何もしません
- 入れ替えて示した S2 では、全画面用の動きのファイルが `screenshown` のときに部品の選び方を覚え直します（今の `rememberAllChoices` を `screenshown` でも呼ぶ）。覚え直さないと、範囲や絞り込みの一部の入れ替えが失敗したときに、選び方が元に戻らないためです
- 画面の試験では、受け付けたあと「戻る」で確認の画面が出ること、「進む」で S2 が出てアドレスに `phoneOrder` がないこと、入れ替えて示した S2 で範囲の入れ替えを失敗させて選び方が元に戻ることを確かめます
- 読み直すと `order` だけのアドレスになり、その受注を選んだ S2 が出て、知らせは出ません。JavaScript が動かないときは、ブラウザーが 303 をたどり、読み直すと知らせがもう一度出ます（受注は増えません。NFR10.13）

## RD61 試験のときだけ壊す部品（NFR1.25 から NFR1.28、NFR3.26、NFR3.27、NFR11.30、Q4）

新しい壊せる部品は作りません。今の部品を、試験の起動の土台（`EntryTestApp` の `Probes`）だけで使います。

| 起こすこと | 使う部品と切り替え |
| :--- | :--- |
| S7 で花束を読めない、確認の故障、入力の画面を開けない | U4 の壊せる商品の窓口（花束の一覧、花束 1 つ） |
| 保存できなかった | `BreakableOrders.BROKEN` |
| 結果が分からない | `BreakableOrders.DELAY`（11 秒） |
| 受け付けたあとに一覧を読めない、内容を読めない | `BreakableOrders.LIST_BROKEN`、`FIND_BROKEN`。「この内容で受け付ける」を押す前に入れ、S2 の答えを受け取ったら戻す。`placeOrder` は一覧の 3 つの問い合わせ（`count`、`shippingDates`、`findPage`）も `find` も使わず、送り直しの見分けは `findBySubmissionKey` なので、先に入れても受け付けは壊れない（Q14） |

- 切り替えは、試験の中で壊す操作の前に入れ、終わったら必ず戻します（U3 の `whilePhotoHoldingBreaks` と同じ形）
- どれも `src/test` にあり、本番の jar に入りません。本番の jar には試験の口を足しません（U7 と同じ）。確かめは、今のアドレスの一覧の検査（試験のためのアドレスがないこと）と、jar の中の名前の一覧に `Breakable` と `Probe` がないことの確かめです。jar の確かめは、jar を作ったあとに動く試験（failsafe の `*IT`。仮に `PackagedJarIT`）に置き、`pom.xml` の failsafe の対象に足します。単体の試験には置きません（jar がないか、前の回の古い jar を見るため）

## RD62 使いやすさ（NFR9.23、NFR9.24、NFR10.12、NFR10.13）

- S7 は、C2 と C3 のひな型の作り方（誤りの一覧、欄の下の文、`aria-describedby`、届け日を選び直すときの `data-focus-on-load`）を、スタッフ用の画面の共通の部品で使います。誤りの一覧は `common/parts` の `errorList` をそのまま使います
- 保存していない入力の確認は、S4 と同じく、`main` の `data-confirms-leaving="unsaved-dialog"` と、入力の枠の `data-input-pane` で動かします。確認の画面は、`data-always-unsaved` を付けて、いつも保存していないとみなします
- 「電話」の目印は、文字の部品（`知らせ` の色の小さな札）で示し、色だけで見分けさせません
- axe の検査は、今のスタッフ用の画面の検査に、S7 の 5 つの状態と S2 の 4 つの知らせと目印を足します。キーボードの確かめは、確認の表に S7 の行を足します
- 幅 1,280 と 768 ピクセルは、S7 の欄を縦 1 列に並べる CSS（今のスタッフ用の画面の並べ方）で満たします。Chrome と Edge で確かめます
- JavaScript を止めた試験は、Playwright の `javaScriptEnabled(false)` の文脈で、誤り、確認、受け付け、読み直しを行います

## RD63 0 時の区切り（NFR14.12）

- 範囲は、S7 を開くとき、確認、受け付けのそれぞれで、その操作で 1 回読んだ `now` で決めます（U1 の BR9.3）
- 試験は、U7 の進められる時計（`AdjustableClock` と `ClockedScreenTestApp`）で、23:59:59 に S7 を開いて確認し、0:00:00 に進めて受け付け、`deliveryDateOutOfRange` の画面になることを確かめます。12/31 と 1/1 でも同じです

## RD64 保守と戻しやすさ（NFR12.17、NFR13.12）

- `pom.xml` のカバレッジの下限は変えません。S7 の受け付け、`PhoneOrderNotice`、`PhoneOrderKeyCheck`、`LogValues.materialId` は、全体の 80% の対象です。Ordering の業務の規則は足さないので、90% の対象は変わりません
- 分岐の複雑さを関数ごとに 10 以下にするため、S7 の受け付けの答えの読み分け（7 つの結果）は、U4 の `OrderPlacementController` と同じく、結果ごとの小さな方法に分けます
- データの作り直しのあとの確かめ（今の作り直しの試験）に、S7 で 1 件受け付け、S2 に「電話」の目印付きで載ることを足します。架空のデータは変えません

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | RD61 の S2 を壊す切り替えを、押す前に入れる形に直した。jar の確かめを failsafe の `*IT` に置くと書いた | 見直し（review-01）の R-02（Major）、R-06。Q14 |
| 2026-12-24 | RD60 に、S7 の画面の `data-answer-screen`、戻るフォームを `data-input-pane` に置くこと、`screenshown` で選び方を覚え直すこと、`replaceState` で `history.state` を保つことと、「戻る」と「進む」の試験を足した | R-03、R-04 |
