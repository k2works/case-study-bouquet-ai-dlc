# 正確さと使いやすさの設計：U9 キャンセル

[正確さと使いやすさの要件](../nfr-requirements/reliability-requirements.md)（NFR3.29 から NFR3.33、NFR9.25、NFR9.26、NFR10.14、NFR10.15、NFR12.18、NFR13.13、NFR14.13）を、どう満たすかを決めます。質問の答えは[質問のファイル](nfr-design-questions.md)にあります。

番号は [U8 の RD57 から RD64](../../u8-phone-order/nfr-design/reliability-design.md) の続きです。U1 から U8 の設計は、そのまま続きます。

## RD65 取り消しのひとまとまり（NFR3.29、TSD-16、Q3、Q4、Q5、要件の Q14）

- `Ordering.cancelOrder(orderNumber, now)` を、`placeOrder` と同じ `READ_COMMITTED` のひとまとまりにします。答えは結果の種類と受注番号だけで、内容（OrderDetail）は持ちません（Q12、BR43.5）

```text
@Transactional(READ_COMMITTED)
cancelOrder(text, now):
  number = OrderNumber.parse(text) or return NotFound
  today = now.toLocalDate()                      // 日本時間の now（Q5）
  if orders.cancel(number, today, now 秒に切り捨て) == 1: return Cancelled(number)
  state = orders.findState(number) or return NotFound   // status と shipping_date だけ
  return switch Cancellation.of(state.status, state.shippingDate, today):
    alreadyCancelled -> AlreadyCancelled(number)
    tooLate          -> TooLate(number)
    possible         -> 故障（更新が 0 件なのに取り消せる。起きないはずの状態）
```

- `orders.cancel` は 1 つの更新の文で、`status` を cancelled、`cancelled_at` を取り消した日時に、同時に変えます。条件は、受注番号、`status = 'accepted'`、`shipping_date > 今日` の 3 つです。2 つの列を 1 つの文で変えるので、どちらか一方だけが変わることはありません
- 答えはひとまとまりが確定してから呼んだ側に届きます。確定に失敗したときは故障になり、取り消しは残りません。逆に、cancelled を返したあとに故障を返すことはありません（取り消したあとに読むものがないため）
- 0 件のあとに `findState` が possible を返すのは、条件と決め方がずれたときだけなので、故障として返して記録に残します（黙って cancelled にしない）
- 確かめは次のとおりです

| 場面 | 起こし方 | 確かめること |
| :--- | :--- | :--- |
| 更新が確定しない | `BreakableOrders.CANCEL_BROKEN` | 故障の答え。状態が accepted で、取り消した日時が空のまま |
| 0 件のあとの読み直しが確定しない | すでに取り消した受注で `STATE_BROKEN` | 故障の答え。受注は変わらない（取り消した日時も前のまま） |
| 内容と一覧の読み込みが壊れていても取り消せる | `FIND_BROKEN` と `LIST_BROKEN` を押す前に立てる | `cancelOrder` は cancelled を返し、`op=cancelOrder kind=fault` の行は書かれない。状態は cancelled で、取り消した日時が入ったまま |
| 起動し直しても残る | `SavedDataSurvivesIT` に、取り消した受注を足す | 起動し直したあと、S2 に「取り消し」の目印と取り消した日時付きで載り、S3 の出庫予定からその花材が外れている |

## RD66 移った先の S2 の知らせ（NFR3.33、NFR7.40、Q6）

- S2 の組み立て（`OrderDeskScreen`。LC27）は、内容の読み込みの結果を、種類と、読めたときの内容を持つ値（`DetailReading`）で返します。種類は、読めた、見つからない、一覧を読めない、内容を読めないの 4 つで、今の `PhoneOrderNotice.Reading` の代わりにします
- 取り消しの知らせ（`CancelNotice`。SD51）は、`cancel` の値と `DetailReading` から、次のとおり選びます

| `DetailReading` | done | already | tooLate |
| :--- | :--- | :--- | :--- |
| 読めた、状態が合う | 「受注 A-0012 を取り消しました。…」（成功の色、role=status） | 「…すでに取り消されています」（案内の色、role=status） | 「出荷日の前日を過ぎたため、…取り消せませんでした」（誤りの色、role=alert） |
| 読めた、状態が合わない | なし | なし | なし |
| 見つからない | なし（U5 の「この受注は見つかりません」だけ） | なし | なし |
| 一覧か内容を読めない | 「…取り消しは済んでいます。…」（誤りの色、role=alert） | 同じ | 「受注 A-0012 は取り消していません。…」（誤りの色、role=alert） |

- 知らせの要素は、件数の文（`data-part-status`）とは別の要素です。一覧を読めたときは入れ替える部分の先頭、一覧を読めないときは見出しのすぐ下、U5 の故障の文の前に置きます。電話の知らせも示すときは、その下に置きます（BR45.5。Q15）
- 電話の知らせと取り消しの知らせは、それぞれの値と `DetailReading` だけで、互いを見ずに示すかどうかを決めます（Q15。Q6 の「取り消しの知らせだけを示す」を置き換えた）
- 操作の場所を移す先（`data-focus-on-load`）は、1 つの画面に 1 つだけで、RD75 の表で決めます
- 取り消しの知らせの要素に `data-drop-address-values="cancel"` を付けます（BR45.5）。電話の知らせの要素は、今のとおり `phoneOrder differs` です。今の全画面用の動きのファイルの `dropAddressValues` が、印のある要素の名前をすべて集めて、開いたとき、`screenshown` のとき、一部を入れ替えたときにアドレスから除きます。手順は足しません。読み直すと `order` だけのアドレスになり、知らせは出ません
- 一部の入れ替えの答えには `cancel` の値がないので、範囲や絞り込みを変えると知らせは消えます
- 試験は、移った先の S2 だけを壊す 2 つの場合（RD69）それぞれで、done、already、tooLate の文を確かめ、tooLate では受注が受け付けたままであることを確かめます。壊すのをやめて開き直すと、done と already の受注が取り消してあることも確かめます

## RD67 取り消しの故障のときの答え（NFR1.32、NFR11.33、BR45.5、Q11）

- 取り消しの受け取る部品は、`cancelOrder` の例外を受けて `operationLog.fault("cancelOrder", fault)` を書き、同じ要求の中で S2 の組み立てを使って、送られた選び方の一覧と、送られた受注番号の内容を読み直します。HTTP の状態は 500 です
- 取り消しの知らせの要素に、誤りの色、role=alert で「受注を取り消せませんでした。もう一度お試しください」と、今の要求の問い合わせの番号（`operationLog.currentId()`）を入れ、そこに操作の場所を移します
- 内容を読めれば、BR45.1 のとおり今の状態のボタンか文が出ます。窓は開きません
- 読み直しも故障すれば、U5 の故障の文と `listOrders` か `getOrder` の故障の行が加わります。番号は 1 回の要求で 1 つなので、画面のどの文も、記録のどの行も同じ番号です
- 確かめの POST の故障は、U5 の S2 の故障の答えのままで、窓を開かず、`listOrders` か `getOrder` の故障の行を残します（読むだけの操作でも残す。BR47.1）

## RD68 S7 から送り直して、取り消した受注が返ったとき（NFR3.32、BR45.8）

- `PhoneOrderNotice` は、`DetailReading` の読めた内容の経路が phone で、状態が cancelled なら、`phoneOrder` の値（placed か resent）にかかわらず、BR45.8 の文「受注 A-0012 は取り消されています。この内容は受け付けていません。新しく受け付けるときは、『電話の注文を入力する』から入力し直してください」を、誤りの色、role=alert で選びます。状態が accepted なら、今の U8 の文のままです
- 読めないときは、U8 の「受け付けています」の文のままです（状態を確かめられないため。BR45.8 の前提の外）
- 受注は増えません。`placeOrder` は同じ送り直しの印で、状態を見ずに先の受注を resent で返すので（U8 の BR39.2）、Ordering は変えません
- 今の `PhoneOrderNotice` の試験のうち、`Reading` を渡しているものは、Code Generation の計画で名前を挙げて `DetailReading` に書き直します。受け付けた電話の受注の送り直しで、今の文のままであることも確かめます
- 画面の試験は、同じログインの同じブラウザーの文脈に 2 つのページを開いて行います（Q14）。元のページで S7 から受け付けて S2 を示したまま、別のページでその受注を取り消します。元のページでブラウザーの「戻る」を押すと、U8 の仕組み（受け付けの答えの S2 を示すときの `history.pushState` と、`popstate` でメモリーの前の画面を示し直すこと。U8 の RD60）で確認の画面が出るので、「この内容で受け付ける」を押し直し、受注の数が変わらず BR45.8 の文が出ることを確かめます。取り消しを同じページで行うと、全画面の移動でメモリーの確認の画面が消え、「戻る」で戻れないため、別のページで行います

## RD69 試験のときだけ壊す部品（NFR1.32、NFR3.29、NFR3.33、NFR11.33、Q4、引き継ぎ）

`BreakableOrders` に 2 つの切り替えを足します。ほかの壊せる部品は作りません。

| 起こすこと | 使う部品と切り替え |
| :--- | :--- |
| 確かめの POST で一覧を読めない、内容を読めない | `BreakableOrders.LIST_BROKEN`、`FIND_BROKEN`（今のまま）。「この受注を取り消す」を押す前に立てる |
| 取り消しの更新が確定しない | `BreakableOrders.CANCEL_BROKEN`（足す）。`cancel` を壊す |
| 0 件のあとの状態の読み直しが確定しない | `BreakableOrders.STATE_BROKEN`（足す）。`findState` を壊す |
| 取り消したあとに移った S2 が一覧を読めない、内容を読めない | `LIST_BROKEN`、`FIND_BROKEN`。「はい、取り消す」を押す前に立て、S2 の答えを受け取ったら戻す。`cancelOrder` は一覧の 3 つの問い合わせも `find` も使わないので、先に立てても取り消しは壊れない |

- `LIST_BROKEN` と `FIND_BROKEN` は、`cancel` と `findState` を壊しません。`CANCEL_BROKEN` と `STATE_BROKEN` は、一覧と内容の読み込みを壊しません
- 切り替えは、試験の中で壊す操作の前に立て、終わったら必ず戻します（U3 の `whilePhotoHoldingBreaks` と同じ形）
- どれも `src/test` にあり、本番の jar に入りません。本番の jar には試験の口を足しません。確かめは、U8 の `PackagedJarIT`（jar の中に `Breakable` と `Probe` を含む名前がない）のままで足ります。`BreakableOrders` は今も確かめの対象で、足すのは同じクラスの切り替えだからです

## RD70 1 回だけ取り消す（NFR3.30、Q10）

- 1 回だけになるのは、更新の条件に `status = 'accepted'` があるためです。2 回目の更新は 0 件で、読み直すと alreadyCancelled になり、取り消した日時は変わりません
- 試験は次の 3 つです

| 場面 | 起こし方 | 確かめること |
| :--- | :--- | :--- |
| 2 つの処理から同時に取り消す | Ordering の試験で、ファイルの H2 に置いた同じ受注を、2 つのスレッドから `CountDownLatch` で合わせて `cancelOrder` | cancelled が 1 つ、alreadyCancelled が 1 つ。取り消した日時は cancelled の答えの時刻のまま |
| 「はい、取り消す」を 2 回押す | 画面の試験で、ボタンを続けて 2 回押す | `data-sending` で 2 回目は押せず、POST は 1 回だけ届く。「取り消しました」が出る |
| 開いていた窓から、取り消したあとに押す | 同じログインの同じブラウザーの文脈に 2 つのページを開き、同じ受注の窓を両方で開く。片方で「はい、取り消す」を押してから、もう片方で押す（Q14） | 後のページは「すでに取り消されています」。取り消した日時は先の時刻のまま |

- 同じページの「戻る」で窓に戻って押し直す場面は、試験に置きません。確かめの POST の答えは `no-store` で控えに残らないので、Chrome と Edge は「戻る」で再送信の確認を出し、窓には戻れません。再送信しても、確かめの POST は読むだけで、取り消してある受注には窓を開かず「この受注は取り消しました」を示すので、2 回目の取り消しは起きません（機能の設計の BR45.6 に、この違いを追加の形で書いた）。開いていた窓から押し直す場面は、上の 2 つのページの試験で確かめます

- 同時の試験が通らなかったとき（2 つとも cancelled になるとき）は、作りを勝手に変えず、NFR Design に戻って決め直します（Q10）

## RD71 取り消したあとの足し合わせ（NFR3.31）

- 出庫予定は、今の `sumDemand`（`status <> 'cancelled'`）がそのまま除きます。一覧、件数、選べる日、消せるかの確かめ（`countUsingBouquet`、`countUsingMaterial`）は、今のとおり状態で絞らず、取り消した受注も数えます。問い合わせは変えません
- 試験は、AC7.1.2 の例（12/21 のバラ（赤）8 本のうち 5 本の受注を取り消すと 3 本）を、CT6 の `getDemand` と S3 の答えで確かめ、S2 の件数が変わらないこと、取り消した受注の花材と花束が「受注で使われています」で消せないことを確かめます

## RD72 使いやすさ（NFR9.25、NFR9.26、NFR10.14、NFR10.15、Q1）

- 確認の窓は、U3 の「消す」と同じ作りです。ひな型が `<dialog open data-opens-now aria-labelledby aria-describedby data-returns-focus-to="order-cancel">` を書き、「取り消さずに戻る」に `autofocus` と `data-closes-dialog`、「はい、取り消す」に `formaction` と `data-sending="取り消しています…"` を付けます。今の全画面用の動きのファイルが、窓を開き、Tab を窓の中だけで回し、Esc で閉じ、閉じたら「この受注を取り消す」に操作の場所を戻します。窓の外を押しても閉じません（今の動きのまま）
- 2 つの POST はふつうのフォームの POST なので、JavaScript が動かなくても、窓は開いたままの `<dialog open>` として示され、「はい、取り消す」で取り消せ、303 で知らせが出ます。このときは `cancel` がアドレスに残り、読み直すと同じ知らせが出ますが、受注は変わりません
- 目印（「取り消し」「電話、取り消し」）、理由の文、知らせは文字で示し、色だけで見分けさせません。目印は U8 の文字の札の部品を使います
- axe の検査は、今のスタッフ用の画面の検査（`OrderDeskUsabilityIT`）に、内容の 3 つの状態、確認の窓、3 つの知らせ、故障の文と読めないときの文、BR45.8 の電話の知らせ、2 つの目印を足します。キーボードの確かめは、確認の表に S2 の取り消しの行を足します
- 幅 1,280 と 768 ピクセル、200% の拡大は、今の S2 の並べ方と U3 の窓の CSS で満たします。Chrome と Edge で確かめます
- JavaScript を止めた試験は、Playwright の `javaScriptEnabled(false)` の文脈で、窓を開く、取り消さずに戻る、取り消す、読み直すを行います
- 注記（作る中で決めたこと、Code Generation の Q19 と Q21）：「取り消さずに戻る」は `type="button"` の `data-closes-dialog` のボタンで、ひな型は変えていません。JavaScript が動かないときは、押しても窓は閉じず、何も送りません。ブラウザーの「戻る」か、ほかのリンクで S2 に戻ります。そのため、JavaScript を止めた試験の「取り消さずに戻る」は、押しても受注が変わらないことを確かめてから、ブラウザーの「戻る」で戻ります

## RD73 0 時の区切り（NFR14.13、Q5）

- 取り消せるかは、`Cancellation`（Ordering の `domain`。時計を読まない）が、状態、出荷日、今日の日付から決めます。今日の日付は、受け取る側が 1 回読んだ `now`（日本時間）の日付で、`getOrder`、確かめの POST、取り消しの POST のそれぞれで、その操作の `now` を使います（U1 の BR9.3）。更新の文の条件にも、この日付を値として渡します
- 取り消した日時は、その操作の `now` を秒に切り捨てて、時差付きで保存します。画面には、今の `DateTexts` で日本時間で示します
- 試験は、`Cancellation` の単体の試験で境目（出荷日の前日、当日、翌日、取り消してある）を確かめることと、U7 の進められる時計（`AdjustableClock` と `ClockedScreenTestApp`）で、出荷日 12/21 の受注を 12/20 23:59:59 に取り消せること、12/21 0:00:00 に取り消せないこと、23:59:59 に窓を開いて 0:00:00 に進めてから押すと tooLate になることを確かめることです。12/31 と 1/1 でも同じです

## RD75 操作の場所を移す先（NFR1.30 から NFR1.32、NFR9.26、Q13）

- `OrderDeskScreen` は、答えごとに、操作の場所を移す先を 1 つだけ決めて、ひな型に値（`focusTarget`）で渡します。ひな型は、その値に合う要素にだけ `data-focus-on-load` を付けます。今の全画面用の動きのファイルが、開いたときにその要素へ移します（手順は足さない）
- 上の行ほど先に選びます

| 答え | 移す先 | 決め方 |
| :--- | :--- | :--- |
| 「はい、取り消す」の故障（500）、受注番号を読めない（404） | 取り消しの知らせ | 取り消しの部品が知らせを渡したとき |
| 移った先の S2 で、取り消しの知らせを示す（done、already、tooLate。読めないときの文を含む） | 取り消しの知らせ | `CancelNotice` が文を選んだとき |
| 移った先の S2 で、`cancel=notFound` で、内容が見つからない | 「この受注は見つかりません」（`order-not-found`）。この要素に `data-drop-address-values="cancel"` も付ける | `CancelNotice` が notFound を読み、`DetailReading` が見つからないとき |
| 電話の知らせを示す | 電話の知らせ | U8 のまま |
| 確かめの POST で、窓を開く（possible） | 窓の「取り消さずに戻る」（`autofocus`。`data-opens-now` の手順） | `data-focus-on-load` は付けない |
| 確かめの POST で、tooLate か alreadyCancelled | 内容の取り消しの文（BR45.1 の文） | 確かめの部品が渡す |
| 確かめの POST で、見つからない（形は正しいが無い受注番号） | 「この受注は見つかりません」（`order-not-found`） | 確かめの部品が渡す |
| 確かめの POST で、一覧を読めない | 「受注を読み込めませんでした」（`orders-failed`） | 確かめの部品が渡す |
| 確かめの POST で、内容を読めない | 「受注の内容を読み込めませんでした」（`order-detail-failed`） | 確かめの部品が渡す |
| ふつうの S2 の GET（知らせの値がない、または値が合わない） | なし（今のまま） | U5 の動きを変えない |

- `cancel=notFound` で、内容が見つかったとき（アドレスを書き換えたとき）や一覧を読めないときは、notFound の値を無いものとし、ふつうの S2 として扱います（下の行に進む）
- 画面の試験は、上の表の行ごとに、開いたときの操作の場所（`document.activeElement` の `data-testid`）を確かめます。ふつうの S2 の GET で、操作の場所が移らないことも確かめます。速さの測り（PD41）の「操作の場所が移るまで」は、この表の移す先を待ちます

## RD74 保守と戻しやすさ（NFR12.18、NFR13.13）

- `pom.xml` のカバレッジの下限は変えません。`Cancellation` は Ordering の業務の規則の部品なので、90% の対象です。`cancelOrder`、`JdbcOrderRepository` の 2 つの方法、取り消しの受け取る部品、`CancelNotice`、`DetailReading`、`OrderDeskScreen`、記録の方法は、全体の 80% の対象です
- 分岐の複雑さを関数ごとに 10 以下にするため、取り消しの答えの読み分け（4 つの結果と故障と受注番号を読めないとき）は、結果ごとの小さな方法に分けます。S2 の組み立てを `OrderDeskScreen` に移すのも、`OrdersController` の分岐を増やさないためです（Q2）
- 構造の変更（S2 の組み立てを移すこと、`Reading` を `DetailReading` に替えること）と、動きの変更（取り消しを足すこと）は、別のコミットにします
- データの作り直しのあとの確かめ（今の作り直しの試験）に、受注を 1 件取り消し、S2 に「取り消し」の目印付きで残り、S3 の出庫予定から外れることを足します。架空のデータには取り消した受注を足しません

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | 初めて書いた | U9 の非機能の設計 |
| 2026-12-24 | RD75 を足し、RD66 の知らせの置き方と除く値を BR45.5 に合わせた。RD68 と RD70 の試験の手順を 2 つのページで行う形にし、同じページの「戻る」が起きないことを書いた | 見直し（review-01）の R-01（Major）、R-02（Major）、R-03。Q13 から Q15 |
| 2026-12-25 | RD72 に、JavaScript が動かないときの「取り消さずに戻る」の注記を、追加の形で足した | Code Generation のコードの見直し（review-01）の R-01。Code Generation の Q19、Q21 |
