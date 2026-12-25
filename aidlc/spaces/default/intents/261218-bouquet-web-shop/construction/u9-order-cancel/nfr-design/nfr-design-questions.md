# 非機能の設計（U9 キャンセル）：質問

[非機能の要件](../nfr-requirements/)（NFR1.30 から NFR14.13）を、どう作るかを決めます。要件で決まったことは尋ねません。

NFR Requirements から引き継いだのは、次の点です。

- `BreakableOrders` に、条件付きの更新と状態の読み直しを別々に壊せる切り替えを足すこと。試験のコードだけに置き、本番の jar には入れない。U8 の `PackagedJarIT` で確かめる
- CT5 の `cancelOrder` の 2 行の変更（cancelled と alreadyCancelled から OrderDetail を除く。要件の Q14）
- ArchUnit の決まりが、違反のある部品で落ちることを確かめる試験の置き方（NFR7.42）
- U8 の BR39.4 の知らせを、受注の状態で選び分けること（BR45.8）

今のコード（`bolt/u9-order-cancel`）を読んで、次のことを確かめました。

- `Ordering` は `placeOrder`（`READ_COMMITTED` のひとまとまり）、`listOrders` と `getOrder`（読み込みだけのひとまとまり）を持つ。`cancelOrder` はまだない。`getOrder` は `OrderNumber.parse` で形を確かめ、`orders.find` で読み、花材の名前を商品の窓口から補う
- `OrderRepository` には、状態だけを変える方法も、状態と出荷日だけを読む方法もない。`find` は受注 1 件と必要な花材を読む。`sumDemand` は `status <> 'cancelled'` で取り消した受注を除く
- 受注の表 `orders` は、`order_number` が主キーで、`shipping_date`、`status`、`cancelled_at` の列がある（表の形 6）。つなぎ方は `LOCK_TIMEOUT` が 3 秒（`DatabaseFile`）
- U3 の「消す」は、ふつうのフォームの POST（`remove-check` と `remove`）で、確認の窓は `<dialog open data-opens-now>` をひな型に書いて返す。全画面用の動きのファイルは、`data-replaces-screen` のないフォームでは、`data-sending` のボタンを押せなくして文を示すだけ
- `OrdersController` は S2 の一覧と内容を組み立て、内容の読み込みの結果（`PhoneOrderNotice.Reading`）で電話の知らせを選ぶ。`Reading` は経路だけを見て、状態を見ない
- `OperationLog` の受注の行は、確定のための方法（`doneForOrder`、`refusedForBouquet`、`slowForOrder`、`slow`、`fault`）だけで、取り消しの行の方法はない。`LogValues` は花束、花材、経路の形を確かめ、受注番号の形は確かめない
- 部品の境目の検査（`ComponentBoundaryTest`）は、試験のクラスを読み込まない（`DO_NOT_INCLUDE_TESTS`）。StorefrontUI は Ordering を呼んでよい
- `PackagedJarIT` は、jar の中に `Breakable` と `Probe` を含む名前がないことを確かめる

依頼者は「最終承認まで全部1で進めて。push とマージはしない」（記録の番号 d7787c0d）と指示しています。そのため、どの質問も、おすすめの案を A に置き、A を選びました。新しいライブラリ、有料のサービス、表の形の変更、元に戻せない操作、データの作り直しが要る案は、A に置いていません。基準を変える案はありません。

## Q1. [アーキテクト] 2 つの POST の送り方（NFR1.30、NFR1.31、NFR10.15）

A. U3 の「消す」と同じく、ふつうのフォームの POST にする。「この受注を取り消す」は確かめの POST で、窓を開いた S2 をひな型に書いて返す（`<dialog open data-opens-now>`）。「はい、取り消す」は取り消しの POST で、303 をブラウザーがたどって S2 に移る。どちらのボタンにも `data-sending` を付け、送っている間は押せなくする（今の全画面用の動きのファイルのまま）。JavaScript がなくても同じ答えになる
B. U8 の受け付けと同じく `data-replaces-screen` で送り、`fetch` で画面を入れ替える。10 秒の待ちと「結果が分からない」の扱い、履歴の扱いを足す必要がある
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q2. [アーキテクト] 取り消しを受け取る部品の分け方

A. StaffUI に取り消しの受け取る部品（仮に `OrderCancelController`）を足し、2 つの POST と 2 つの GET（BR45.9）を受け持つ。S2 の一覧と内容の組み立ては、今の `OrdersController` から StaffUI の中の部品（仮に `OrderDeskScreen`）に移し、`OrdersController` と取り消しの部品の両方が使う。移すことは構造の変更なので、動きを変えるコミットと分ける
B. `OrdersController` に 4 つの方法を足す。1 つの部品の分岐が増え、分岐の複雑さの上限（10）に近づく
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q3. [アーキテクト] `cancelOrder` のひとまとまり（NFR3.29、TSD-16、要件の Q14）

A. `cancelOrder` を 1 つのひとまとまり（`READ_COMMITTED`、`placeOrder` と同じ）にする。中で、条件付きの更新を 1 回行い、変わった件数が 1 ならそのまま cancelled を返す。0 なら、同じひとまとまりの中で状態と出荷日だけを読み、alreadyCancelled、tooLate、notFound を決める。答えはひとまとまりが確定してから呼んだ側に届くので、確定に失敗すれば故障になり、取り消しは残らない。取り消したあとの内容は読まない
B. 更新と読み直しを別々のひとまとまりにする。0 件のときの読み直しの前に、ほかの人の取り消しが確定していない場合を考える必要が出る
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q4. [テスト] 状態の読み直しの部品と、試験で壊す切り替え（NFR1.32、NFR3.29、引き継ぎ）

A. `OrderRepository` に 2 つの方法を足す。条件付きの更新（仮に `cancel(number, today, cancelledAt)`。変わった件数を返す）と、状態と出荷日だけを読む方法（仮に `findState(number)`）。`find` は使わない。`BreakableOrders` に、`cancel` を壊す切り替え（仮に `CANCEL_BROKEN`）と、`findState` を壊す切り替え（仮に `STATE_BROKEN`）を足す。`FIND_BROKEN` と `LIST_BROKEN` は、この 2 つの方法を壊さない。どれも `src/test` に置き、`PackagedJarIT` の今の確かめ（名前に `Breakable` がない）で、本番の jar に入らないことを確かめる
B. `find` を壊す切り替えを、要求ごとに切り替える部品にする。試験の起動の土台が複雑になる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q5. [アーキテクト] 取り消せるかの決め方の置き場所（BR43.1、NFR12.18、NFR14.13）

A. Ordering の `domain` に、状態と出荷日と今日の日付から、取り消せるか（possible、tooLate、alreadyCancelled）を返す、時計を読まない部品（仮に `Cancellation`）を置き、90% の対象にする。今日の日付は、受け取る側が 1 回読んだ `now`（日本時間）の日付で、`Ordering` が `now.toLocalDate()` で求める（今の `periodAt` と同じ）。更新の文の条件にも、データベースの今日ではなく、この日付を値として渡す
B. 更新の文の中で、データベースの今日の日付と比べる。時計を差し替えた試験で、0 時の区切りを確かめられない
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q6. [アーキテクト] S2 の知らせの選び方（BR45.5、BR45.8、NFR3.33、NFR7.40）

A. S2 の組み立ては、内容の読み込みの結果を、種類（読めた、見つからない、一覧を読めない、内容を読めない）と、読めたときの内容（経路、状態、取り消せるか）を持つ値（仮に `DetailReading`）で返す。電話の知らせ（`PhoneOrderNotice`）は、読めた内容の経路が phone で状態が cancelled なら BR45.8 の文を選ぶ。取り消しの知らせ（仮に `CancelNotice`）は、`cancel` の値と読めた内容の状態が合うときだけ文を選ぶ。アドレスに `cancel` と `phoneOrder` の両方の値があるときは、取り消しの知らせだけを示す（新しい操作の答えを先にし、`data-focus-on-load` を 1 つにするため）。取り消しの知らせの要素は、`data-drop-address-values="cancel phoneOrder differs"` で、知らせの値をすべて除く
B. 2 つの知らせを並べて示す。操作の場所を移す先が 2 つになる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q7. [セキュリティ] 記録の行の方法と、受注番号の形の確かめ（NFR11.32、NFR11.34、NFR8.17）

A. `OperationLog` に、取り消しの行の方法を 3 つ足す（取り消した、断った、時間がかかった）。受注番号は、StaffUI が `OrderNumbers.isWellFormed` で確かめてから渡し、形が違えば `unreadable` を渡す。`LogValues` には、受注番号の形（「A-」と 4 桁から 9 桁の数字）でなければ `unreadable` にする方法（仮に `LogValues.orderNumber`）を足し、記録の側でも、決まった形の文字しか書かない（shared は Ordering に頼れないので、記録の安全のための形だけを持つ）。故障は今の `fault` の方法を使う
B. StaffUI が確かめた値をそのまま書き、記録の側では確かめない。呼ぶ側を間違えると、送られた値が記録に出る
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q8. [テスト] ArchUnit の決まりと、違反で落ちることの確かめ（NFR7.42、引き継ぎ）

A. `ComponentBoundaryTest` に、StorefrontUI のクラスが `Ordering.cancelOrder` を呼ばない決まりを、名前の付いた値（`ArchRule`）として足す。本番のクラスに当てて通ることと、試験のコードだけに置いた違反の部品（仮に `storefrontui` のパッケージの `CancelCallProbe`。`cancelOrder` を 1 回呼ぶ）だけを読み込んで当て、違反が 1 つ出ることを、2 つの試験で確かめる。違反の部品の名前に `Probe` を含めるので、`PackagedJarIT` の今の確かめで本番の jar に入らないことが分かる。今の決まりは、試験のクラスを読み込まないので、違反の部品に引っかからない
B. 違反の部品を作らず、決まりの文字を目で確かめる。呼び出しの名前の取り違えを見逃す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q9. [テスト] 速さと同時の利用の測りの置き方（NFR1.30 から NFR1.33、NFR2.24、NFR2.25）

A. 取り消しの速さの測りを 1 つ足す（名前は Code Generation で決める。`OrderDeskSpeedPerf` と同じ形）。故障を起こす回は `EntryTestApp`、ほかは本番と同じ jar（`RunningApp`）で回す。`PerfSeed` に、1,000 件のうち 100 件を取り消した受注（そのうち 10 件は電話の受注）として入れ、取り消す受注として出荷日が明日以降の受け付けた受注を 20 件以上用意する。`ConcurrentUsePerf` の `servesEightPeople` に、スタッフ 3 人が、回ごとに別の受け付けた受注で、確かめと取り消しを行う操作を足す。件数は、測りの前と後に `orders` の表を数えて、増えた数で比べる
B. 今ある測りに混ぜずに、手で 20 回押して測る。結果が残らない
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q10. [テスト] 同じ受注の同時の取り消しの確かめ（NFR3.30、TSD-16）

A. Ordering の試験で、ファイルの H2 に置いた同じ受け付けた受注を、2 つのスレッドから同時に（`CountDownLatch` で合わせて）`cancelOrder` し、cancelled が 1 つ、alreadyCancelled が 1 つで、取り消した日時が先の答えの時刻のままであることを確かめる。後の更新は、先の更新の行の押さえが外れるのを待ってから条件を見直すので、0 件になる（H2 の `READ_COMMITTED` の動き）。この試験が通らなかったときは、作りを勝手に変えず、NFR Design に戻って決め直す
B. 確かめずに、H2 の動きを信じる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q11. [アーキテクト] 取り消しの故障のときの S2 の組み立て（BR45.5、NFR11.33）

A. `cancelOrder` が故障したら、取り消しの部品が `op=cancelOrder kind=fault` を書いたあと、同じ要求の中で S2 の組み立て（Q2）を使って、送られた選び方の一覧と、送られた受注番号の内容を読み直し、HTTP の状態 500 で示す。取り消しの知らせの要素には、誤りの文と、今の要求の問い合わせの番号（`operationLog.currentId()`）を入れる。読み直しも故障すれば、`listOrders` か `getOrder` の故障の行が同じ番号で残り、画面のどの文も同じ番号になる
B. 故障の画面だけを返し、一覧と内容を示さない。BR45.5 と合わない
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q12. [アーキテクト] CT5 の変更を、いつ文書に入れるか（要件の Q14、引き継ぎ）

A. Code Generation の計画の最初の手順で、`inception/contract-design/contract-summary.md` の CT5 の `cancelOrder.outcomes` の `cancelled: OrderDetail` と `alreadyCancelled: OrderDetail` を、どちらも「なし」に直し、直した理由（U9 の NFR Requirements の Q14）を書く。コードの `CancelOutcome` は、はじめから内容を持たない形で作る。この設計では、変える 2 行を書くだけにする
B. 契約の文書を直さずに、コードだけを違う形にする。契約とコードがずれる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## 見直し（review-01）で足した質問

見直しの指摘 R-01 から R-04 で、新しく決めることが出たので足しました。Q15 は Q6 の一部を決め直します。

## Q13. [アーキテクト] 知らせ以外の結果で、操作の場所をどこに移すか（R-01。NFR1.30 から NFR1.32）

今の全画面用の動きのファイルは、画面を開いたときに `[data-focus-on-load]` の要素にだけ操作の場所を移します。S2 の「この受注は見つかりません」（`order-not-found`）、「受注の内容を読み込めませんでした」（`order-detail-failed`）、「受注を読み込めませんでした」（`orders-failed`）には、この印がありません。また、「はい、取り消す」の notFound は `cancel` を付けずに移るので、移った先の S2 は、一覧から開いた S2 と区別できません。

A. S2 の組み立て（`OrderDeskScreen`）が、操作の場所を移す先を 1 つだけ決めて、ひな型に値（仮に `focusTarget`）で渡す。ひな型は、その値に合う要素にだけ `data-focus-on-load` を付ける。決め方は RD75 の表のとおり。「はい、取り消す」の notFound は、303 のアドレスに `cancel=notFound` を付けて移り、移った先の S2 が、内容が見つからないときだけ `order-not-found` に操作の場所を移し、その要素に `data-drop-address-values="cancel"` を付ける。値がないふつうの S2 の GET では、今のとおり印を付けない（U5 の動きを変えない）。機能の設計の BR45.5 と entities.md の CancelNotice に、`notFound` の値を追加の形で足す
B. 「はい、取り消す」の notFound も、移らずに 404 で S2 を示す（BR45.5 の 303 を置き換える）。答えを 2 つの作り方に分けることになる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q14. [テスト] 「戻る」を使う試験の手順（R-02。NFR1.33、NFR3.30、NFR3.32）

取り消しの 2 つの POST は、ふつうの全画面の移動で、答えは `Cache-Control: no-store` です。同じタブの「戻る」で POST の答えに戻ると、Chrome は再送信の確認の画面を出し、窓には戻れません。また、U8 の確認の画面に「戻る」で戻れるのは、全画面用の動きのファイルが、受け付けの答え（`data-adds-history`）を示すときに `history.pushState` で履歴を足し、`popstate` で、メモリーに持っている前の画面（`previousScreen`）を示し直すためです（`app.js` の受け付けの送り方と `popstate` の手順。U8 の RD60）。同じタブで全画面の移動をすると、このメモリーは消えます。

A. 今の作りで確実に起こせる、2 つのタブ（同じログインの、同じブラウザーの文脈の 2 つのページ）の手順にする。S7 の場面は、元のタブで S7 から受け付けて S2 を示したまま、別のタブでその受注を取り消し、元のタブで「戻る」を押して確認の画面に戻り（U8 の仕組みのまま）、「この内容で受け付ける」を押し直す。窓の場面は、同じ受注の窓を 2 つのタブで開き、片方で取り消してから、もう片方で「はい、取り消す」を押す。同じタブで「戻る」から押し直す場面は試験に置かず、起きないことを設計に書く（POST の答えは控えに残らず、再送信しても確かめの POST は読むだけで、取り消してある受注には窓を開かない）。要件の NFR1.33、NFR3.30、NFR3.32 の確かめ方と、機能の設計の BR45.6 を、追加の形で合わせる。基準は変えない（確かめ方を変えた）
B. 同じタブの「戻る」が窓に戻れる前提を残し、Chrome で確かめる手順を計画の初めに置く。戻れないと分かったときに、もう一度決め直すことになる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q15. [アーキテクト] 電話の知らせと取り消しの知らせを並べるときの扱い（R-03。Q6 を決め直す）

機能の設計の BR45.5 は、取り消しの知らせを「電話の知らせがあれば、その下」に置き、除く値を `data-drop-address-values="cancel"` としています。Q6 の A は、両方の値があるときは取り消しの知らせだけを示し、3 つの値を除くとしていて、BR45.5 と合いません。

A. BR45.5 のとおりにする。電話の知らせと取り消しの知らせは、それぞれの値と内容の読み込みの結果だけで、互いを見ずに示すかどうかを決める。両方を示すときは、取り消しの知らせを電話の知らせの下に置く。除く値は、電話の知らせが `phoneOrder differs`（U8 のまま）、取り消しの知らせが `cancel` で、それぞれの要素に付ける。操作の場所を移すのは 1 つだけで、取り消しの知らせを示すときはそちらにし、電話の知らせには `data-focus-on-load` を付けない（Q13 の決め方）。`cancel` が形に合わないか、状態が合わないときは取り消しの知らせを示さないので、電話の知らせは今の決まりのまま示し、操作の場所もそこに移す。Q6 の「取り消しの知らせだけを示す」と「3 つの値を除く」は、この答えで置き換える
B. Q6 の A のままにし、BR45.5 を直す。機能の設計を変えることになる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q16. [テスト] ArchUnit の決まりでメソッド参照も捕まえる（R-04。NFR7.42）

`callMethodWhere` は呼び出しだけを見るので、`ordering::cancelOrder` のようなメソッド参照を見逃します。StorefrontUI は Ordering の `placeOrder` などを使うので、Ordering のクラスに頼らないという決まりにはできません。

A. 決まりの条件を、クラスごとに、メソッドの呼び出し（`getMethodCallsFromSelf()`）とメソッドの参照（`getMethodReferencesFromSelf()`）の両方を調べ、対象が `Ordering` の `cancelOrder` なら違反とする、名前の付いた条件（`ArchCondition`）にする。違反の部品は 2 つにする（直接呼ぶ `CancelCallProbe` と、メソッド参照で持つ `CancelReferenceProbe`）。それぞれだけを読み込んで当て、違反がちょうど 1 つずつ出ることを確かめる。どちらも名前に `Probe` を含むので、`PackagedJarIT` で本番の jar に入らないことが分かる
B. `callMethodWhere` のままにし、メソッド参照は見ないと書く
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## あいまいさの確かめ

- Q1 でふつうのフォームの POST にしたので、U8 の 10 秒の待ちと「結果が分からない」の扱い（`data-replaces-screen`）は、取り消しには当てはまらない。2 回押しは、`data-sending` で押せなくすることと、BR43.2 の条件付きの更新の両方で防ぐ
- Q3 は、要件の Q14 の「同じトランザクションに入れる必要はない」と矛盾しない。入れなくてもよいが、1 つのひとまとまりにすると、答えが確定のあとにしか届かないことが分かりやすい。読み直しは内容を読まないので、要件の Q14 の「取り消しが済んだのに『取り消せませんでした』と示さない」は保たれる
- Q4 の `findState` は `FIND_BROKEN` の対象に入れない（要件の「故障の起こし方」のまま）
- Q6 で `cancel` と `phoneOrder` の両方があるのは、アドレスを書き換えたときだけ。取り消しの POST の答えは `phoneOrder` を付けない
- Q7 の `LogValues.orderNumber` は、記録に出してよい文字かを見るだけで、受注番号として正しいか（書き直すと同じになるか）は StaffUI が `OrderNumbers.isWellFormed` で決める。2 つは役目が違う
- Q9 の 20 件以上の取り消す受注は、測りの中で使い切る試験用のデータで、データの作り直し（NFR13）の架空のデータは変えない
- 基準は、どの質問でも変えていない。Q14 は確かめ方を変えたが、確かめる中身（受注が増えないこと、取り消しが 1 回だけのこと）は変えていない
- Q6 の「取り消しの知らせだけを示す」と「3 つの値を除く」は、Q15 で置き換えた。知らせの値の読み方（`DetailReading` と `CancelNotice`）と、BR45.8 の文の選び方は、Q6 のまま
- Q13 の `cancel=notFound` で、`CancelNotice` が受け付ける値は 4 つになる。notFound は知らせの文を作らず、操作の場所を移す先を決めるためだけに読む

## 本人に聞くこと

ありません。どれも、最後の承認でまとめて確かめていただきます。

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | 初めて書いた | U9 の非機能の設計 |
| 2026-12-24 | Q13 から Q16 を足し、Q6 の一部を Q15 で置き換えた | 見直し（review-01）の R-01（Major）、R-02（Major）、R-03、R-04 |
