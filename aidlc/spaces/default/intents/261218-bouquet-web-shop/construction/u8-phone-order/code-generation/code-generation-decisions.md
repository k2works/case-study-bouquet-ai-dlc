# コードの計画で決めたこと：U8 電話注文

依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、どの質問もおすすめ（A）を選びました。最後の承認で、まとめて見直せます。

このファイルは、計画を作るために決めたことの記録です。エンジンが計画の承認に使うファイル（`code-generation-questions.md`）とは別のものです。

新しいライブラリ、有料のサービス、表の形の変更（形の番号 6 から変わるもの）、元に戻せない操作、データの作り直し、本番の jar に試験の口を入れる案は、A に置いていません。

## Q1 試験の印

U8 で足すか書き直す試験を、どう絞って動かせるようにしますか？

A. JUnit の印 `u8` を付ける。U1 から U7 の試験を書き直したときは、元の印（`u4` など）も残す（おすすめ。U3 から U7 と同じ形で、[試験の動かし方](unit-test-instructions.md)のコマンドが 1 つの印で絞れる）
B. クラスの名前の決まりで絞る
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q2 記録の部品に経路を渡す形（OD17）

`shared.operationlog` は業務の部品に頼れないので、`OrderChannel` の型を受け取れません。

A. 経路は文字で受け取る。呼ぶ側は `OrderChannel.code()`（公開にする）の値を渡し、記録の部品は `LogValues.channel` で、小文字の英字 1 から 16 文字のときだけそのまま書き、ほかは `unreadable` と書く（おすすめ。shared が Ordering の値の一覧を持たずに済み、呼ぶ側が誤って欄の値を渡しても、その文字は行に出ない。花束の番号と同じ考え方）
B. shared に経路の列挙を新しく作り、Ordering の `OrderChannel` と 2 か所で同じ値を持つ
C. 文字をそのまま書く
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q3 経路付きの `malformed` と `fault` の形

`malformed` と `fault` は、確定のほかの操作（確認、戻る、花材、花束、ログインほか）も使います。OD17 は、確定の操作の行だけに経路を付けるとしています。

A. 今の 2 つの方法は変えず、経路を受け取る形（`malformed(String, List, String)`、`fault(String, Throwable, String)`）を足す。印の確かめの部品には、確定の操作のための `requireToPlace` を足し、確認と戻る操作は今の `require` のままにする（おすすめ。ほかの操作の行と試験が変わらない）
B. 今の 2 つの方法に経路の引数を足し、ほかの操作は空の値を渡す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q4 S7 の操作の名前（記録の `op=`）

A. C2 と C3 と同じ `checkOrder`、`editOrder`、`placeOrder` にする。電話かどうかは、確定の行の `channel=phone` で分かる（おすすめ。NFR11.28 のとおり確認と戻る操作の行には経路を付けないので、記録の数え方が WEB と同じになる）
B. `checkPhoneOrder` などの別の名前にする
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q5 StaffUI のフォームの読み方とひな型

StaffUI は StorefrontUI に頼れません（部品の境目の検査）。送られた本文を読む部品と、ひな型の部品が要ります。

A. StaffUI に `PhoneOrderForm`（花束の番号、9 つの欄、submissionKey、見積もりを読む。`channel` の欄は作らない）を置く。ひな型は `common/parts` の共通の部品と、StaffUI の `staffui/phone-order-parts.html` だけを使い、`storefrontui/*` のひな型は使わない。同じであることは、欄の属性の比べと入力の例の表の試験（計画の Step 18）で確かめる（おすすめ。Java の矢印だけでなく、ひな型でも部品の境目を守れる）
B. StaffUI のひな型から `storefrontui/parts` の部品を使う。Java の境目の検査には出ないが、2 つの画面の部品が結び付く
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q6 仮の名前の確定と、操作のアドレスを GET で開いたとき

非機能の設計で仮にした名前と、C2 にある「操作のアドレスを開いたら C1 に移す」に当たる動きを決めます。

A. 次のとおりにする（おすすめ。名前は非機能の設計のまま。GET の扱いは StorefrontUI の `leaveOperationAddress` と同じ形で、開き直しても注文の内容が見えない）
   - 型：`PhoneOrderController`、`PhoneOrderScreen`、`PhoneOrderField`、`PhoneOrderForm`、`PhoneOrderKeyCheck`、`PhoneOrderNotice`（`staffui`）、`OrderNumbers`（`ordering.application`）、`PackagedJarIT`（試験）
   - ひな型：`staffui/phone-order-entry.html`、`staffui/phone-order-confirmation.html`、`staffui/phone-order-parts.html`
   - アドレスの定数：`StaffAddresses.PHONE_ORDERS_NEW`（`/staff/phone-orders/new`）、`PHONE_ORDERS_CHECK`、`PHONE_ORDERS_EDIT`、`PHONE_ORDERS_PLACE`
   - `GET` で確認、戻る、受け付けのアドレスを開くと、303 で S2 に移る
B. GET の操作のアドレスを 405 にする
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q7 S2 の受け付けの知らせを置く場所

機能の設計は「知らせの場所」、非機能の設計の RD59 は「一覧の知らせの場所」としています。今の S2 には、数の文の `data-part-status` が 1 つだけあり、`OrderDeskScreenIT` がその数を確かめています。

A. 一覧を読めたときは、入れ替える部分（`data-part="orders"`）のいちばん上に置き、一覧を読めないときは、見出しのすぐ下、U5 の故障の文の前に置く。`data-part-status` は増やさない（おすすめ。範囲や絞り込みの一部の入れ替えの答えには知らせの値がないので、入れ替えると知らせが消え、BR39.4 の「変えたときは出ない」と合う。今の S2 の試験は変わらない）
B. 見出しのすぐ下の 1 か所に、いつも置く。一部の入れ替えのあとも知らせが残る
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q8 jar の確かめの置き場所と `pom.xml`

非機能の設計の RD61 は、jar の確かめを failsafe の `*IT`（仮に `PackagedJarIT`）に置き、`pom.xml` の failsafe の対象に足すとしています。今のふだんの failsafe には対象の指定がなく、既定の `**/*IT.java` を動かしています（指定があるのは、`perf` の設定の `**/*Perf.java` と `**/SavedDataSurvivesIT.java` だけ）。

A. `gateway.PackagedJarIT` を、jar を動かす今の `StartupIT` と同じまとまりに置く。既定の対象に入るので、`pom.xml` は変えない。`perf` の設定にも足さない（速さの測りではないため）（おすすめ。RD61 の「failsafe の対象に入れる」は、設定を変えずに満たせる。設定を変えないほうが、ほかの `*IT` の動かし方が変わらない）
B. `pom.xml` のふだんの failsafe に、`PackagedJarIT` を書き足す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q9 S7 の速さの測りの置き場所（PD36）

PD36 は、画面での確かめの速さを「今の画面での確かめの測りに S7 を足す」としています。今の測り（`OrderSpeedPerf`）は U4 の C2 と C3 のものです。

A. 新しい `gateway.PhoneOrderSpeedPerf`（`EntryTestApp`）に、S7 を開く、確認、戻る、受け付け、読めない S2、画面での確かめ（Chrome と Edge）の測りをまとめる。`OrderSpeedPerf` は変えない（おすすめ。書き直す試験を増やさず、U4 の測りの結果の表も変わらない。測り方は `OrderSpeedPerf` と同じにする）
B. `OrderSpeedPerf` に S7 の項目を足す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q10 同時の利用の測り（NFR2.22、SC19）

`ConcurrentUsePerf` の `servesEightPeople` と `servesEightPeopleWithMonthProjection` は、同じ組み立て（`serveEightPeople` とスタッフの `work`）を使います。

A. `serveEightPeople` に、電話の受け付けを入れるかどうかの引数を足し、`servesEightPeople` だけで入れる。スタッフ 3 人は、今の操作の順に、S7 を開く、確認、受け付けを足す。終わったあとに、保存先で、受注番号が重ならず、受注の数が受け付けた数と同じで、channel が経路のとおりであることを確かめる（おすすめ。SC19 の決めた試験だけを書き直し、1 か月の在庫推移の測りは変えない）
B. 2 つの試験の両方に電話の受け付けを入れる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q11 測りのデータの電話の受注（SC20、NFR2.23）

A. `PerfSeed` と `OrderDeskSpeedPerf` の受注 1,000 件のうち 100 件を、`OrderChannel.PHONE` で確定する。`OrderDeskSpeedPerf` は、今の内訳（今日から 7 日間に 400 件、過ぎた 30 日間に 200 件、7 日後から 22 日間に 400 件）ごとに 1 割を電話にし、ページごとに「電話」の目印の行が混ざるようにする（おすすめ。件数と内訳を変えずに、目印のある行が S2 のどのページにも出る）
B. 電話の受注 100 件を、1,000 件に足して 1,100 件にする
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q12 0 時の区切りの試験の形（RD63）

A. U7 の `ClockedScreenTestApp` と `AdjustableClock` を使い、HTTP の送りで、23:59:59 に開いて確認し、0:00:00 に進めて受け付ける（おすすめ。範囲は受け取る側で決まるので、ブラウザーの時計を合わせなくても確かめられる。土台は U7 のものをそのまま使う）
B. ブラウザーの画面の試験にし、`page.clock()` も合わせて進める
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q13 `OrderChannel.PHONE` の Red の確かめ方

列挙の値を足すだけの変更は、試験を先に書くとコンパイルの失敗になり、チームの決まり（コンパイルの失敗は失敗とみなさない）では Red になりません。

A. Red の試験では `OrderChannel.valueOf("PHONE")` で値を得て、実行の失敗（値がない例外）を確かめる。Green のあとの Refactor で、試験を `OrderChannel.PHONE` の参照に直す（おすすめ。試験を先に書く順を守りつつ、値を足す前に試験が本当に失敗することを見られる）
B. 値を足してから試験を書く
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q15 段階 1 と段階 2 の確かめの順（作る中で決めたこと）

Step 2 の確かめの間に、段階 1 と段階 2 の試験を先に書いたため、ツリーに失敗する試験（段階 2 の Red）が入った状態で段階の確かめをすることになりました。

A. 段階 2 の 4 つの試験のクラス（`PlacementLogTest`、`PlacementRecordsTest`、`MaterialLogTest`、`MaterialRecordsTest`）だけを `-Dtest=!...` で除いた `mvn verify` で、Step 2 と Step 8 を確かめる。`npx gulp bouquet:verify` は引数を渡せないので、段階 2 の終わり（Step 15）からは元のとおり使う（おすすめ。除くのはまだ作っていない動きの試験だけで、ほかの試験、書き方の検査、カバレッジの下限、ArchUnit はそのまま通す）
B. 書いた試験をいったん消して `bouquet:verify` を通す
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

追記：Step 2 は A のとおり `mvn verify -DexcludedGroups=u8` で通った（surefire 1,174 件、failsafe 193 件、失敗 0、カバレッジの下限を満たした）。Step 8 で使った `-Dtest=!...` は surefire の対象の決まりを上書きして `*IT` と `*Perf` も動かしてしまったため、段階 1 の確かめは段階 2 の終わりの `npx gulp bouquet:verify`（Step 15）にまとめ、そこで段階 1 と段階 2 を別のコミットにする

## Q16 `PlacementRecordsTest.marksEveryPlacementLineWithChannel` の時間がかかった故障

計画の Step 10 は「時間がかかった受け付けと故障、保存できなかった故障」を起こすとしています。書いた試験は時間がかかった故障の行を数えていたのに、それを起こす送りがありませんでした。

A. 時間がかかって故障する送り（`SteppedMonotonicClock.STEP` を 10 秒にしたまま `whileOrderSavingBreaks`）を 1 つ足し、行の数を 11、故障の行を 2 にする（おすすめ。計画の文のとおり、確かめる強さを上げる）
B. 時間がかかった故障の確かめを外す
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q17 S7 の欄の誤りと誤りの一覧の部品（作る中で決めたこと）

計画の Step 17 は、スタッフ用の共通の部品（`common/parts` の `errorList` と `fieldError`）を使うとしています。共通の `fieldError` は id が `error-{id}` で、「誤り：」と `data-error-kind` がなく、全画面用の動きのファイルが読む `{id}-error` の形と違います。共通の `errorList` は、届け日を選び直すときに操作の場所の印を外せません。

A. `staffui/phone-order-parts.html` に、C2 と同じ形の `fieldError(id)` と `errorList(errors, focused)` を持つ。`head`、`staffBar('orders')`、`saveProblem` は共通の部品を使う。StorefrontUI のひな型は使わない（おすすめ。BR38.3、BR38.5 と、C2 と同じ文であることを比べる試験が、この形を求める）
B. 共通の部品の形を変える（S4 から S6 の画面と試験にも影響する）
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q18 段階 3 での受け付けのアドレス（作る中で決めたこと）

Step 21 は、確認、戻る、受け付けの 3 つの操作の最初に印の確かめを置きます。受け付けの中身は段階 4（Step 26）で作ります。

A. 段階 3 では、受け付けのアドレスに印の確かめだけを置き、形の合う印では入力の画面に移す。TODO にその理由（Step 26 で作る）を書き、Step 26 で placeOrder を呼ぶ形に置き換える（おすすめ。段階 3 のコミットでも、形の違う印を断る決まりが動く）
B. 受け付けのアドレスを段階 4 まで作らない（段階 3 の印の試験が受け付けを確かめられない）
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q19 確認で、選んだ花束をいま注文できないときの状態の番号（作る中で決めたこと）

A. C2 の notOrderable と同じ 409 にし、画面は入力の画面に「この花束は、いま注文できません。別の花束を選んでください」を示す（おすすめ。U4 と同じ扱い）
B. 誤りの一覧と同じ 200 にする
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q20 電話の受け付けで使う単調な時刻の置き場所（作る中で決めたこと）

Step 26 は、時間がかかったときの注意の行を WEB と同じく 10 秒で書きます。かかった時間を測る `MonotonicClock` は `storefrontui` にあり、`staffui` は `storefrontui` に頼れません（部品の境目の試験）。`shared` は時計を直に読めません（同じ試験の 5）。

A. `MonotonicClock` を `shared` に移し、もとにする時刻（`System::nanoTime`）は、`JapanClock` と同じく `bootstrap` が渡す。構造だけの変更として、受け付けを作る前に別のコミットにする。試験の `SteppedMonotonicClock` は、親の場所と作り方だけが変わり、確かめる中身は変わらない（おすすめ。WEB と電話で同じ測り方を 1 つにし、`EntryTestApp` の替える部品も 1 つのまま）
B. `staffui` に同じ形の部品をもう 1 つ作り、試験にも替える部品を足す
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q21 0 時の区切りの試験の土台（作る中で決めたこと。Q12 を直す）

Q12 は `ClockedScreenTestApp` を使うとしていました。`ClockedScreenTestApp` は、読み込まれたときに記録の置き場所（`bouquet.var-dir`）を自分の一時のフォルダーに替えます。`PhoneOrderMidnightTest` は surefire で動くので、同じ JVM の `EntryTestApp` の試験が記録のファイルを読めなくなるおそれがあります。

A. `EntryTestApp.at` で操作ごとに受け取る側の時計を決め、ログインと確認を 23:59:59、受け付けと選び直しを 0:00:00 に送る（おすすめ。範囲は受け取る側で決まるので、HTTP の送りで確かめられることは Q12 と同じ。記録の置き場所を替えない）
B. `ClockedScreenTestApp` のまま、試験を failsafe の `PhoneOrderMidnightIT` にする
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q22 受け付けの断りの画面の部品（作る中で決めたこと）

Step 26 の断り（quoteChanged、deliveryDateOutOfRange）は、確認の画面に理由と操作を足して示します。WEB の `storefrontui.RefusalScreen` は、`staffui` から使えません（部品の境目の試験）。

A. `staffui` に `PhoneOrderRefusal`（確認の画面に、理由、前と今の値、「届け日を選び直す」だけを置く印を足す小さな部品）を足す。前と今の値の文の作り方は `RefusalScreen` と同じにする。notOrderable は入力の画面で示すので、この部品には入れない（おすすめ。`PhoneOrderController` の方法を短く保てる）
B. `PhoneOrderController` の中に、断りの画面を作る方法を足す
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q23 在庫推移の試験の日付（作る中で決めたこと）

計画の Step 25 は「今日が 12/19 として、届け日 12/22 で受け付けると、12/21 の出庫予定が 5 本増える（`EntryTestApp.at` で日時を決める）」としています。`PhoneOrderPlacementTest.addsDemandToProjection` は、ほかの試験と同じく本当の今日を使い、届け日を今日から 3 日後、出荷日を 2 日後として、出荷日の出庫予定が 5 本増えることを確かめます。

A. 本当の今日で確かめる。届け日と出荷日の差（1 日）と、増える本数（5 本）は計画と同じ（おすすめ。届け日の範囲は今日から決まるので、`at` で日時を決めると、試験の中でスタッフのログインと確認と受け付けのすべてを同じ日時で送る必要があり、確かめる中身は変わらない）
B. `at` で 12/19 に決めて送る
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q24 「電話」の目印の札のクラスの名前（作る中で決めたこと）

段階 4 の `bouquet:verify` で、S2 の「電話」の札に付けた `class="mark"` と、その CSS（`.mark`）が、在庫推移の画面で今使っている `.mark`（廃棄の札、入荷の確認待ちのリンク）と重なり、在庫推移の廃棄の札の並び方が変わって `OrderToProjectionScreenIT` が落ちました。

A. 電話の札のクラスを `channel-mark` にし、今の `.mark` には触らない（おすすめ。在庫推移の画面の見え方は U6 のまま。札の文字と色は変わらない）
B. 今の `.mark` の決まりに合わせて、電話の札の見え方を変える
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q25 S2 に「電話の注文を入力する」を置いたことによる、今の画面の試験の直し（作る中で決めたこと）

`LoginScreenIT.worksWithKeyboardOnly` は、ログインしたあとの S2 で、Tab で移る 7 つ目の場所を、名前のない場所（`""`）と比べていました。U8 で見出しのすぐあとに「電話の注文を入力する」（BR38.1）を置いたので、7 つ目は `phone-order-new` になります。

A. 7 つ目の期待を `phone-order-new` にする。数える場所の数（7）と、前の 6 つは変えない（おすすめ。確かめる強さは変わらず、新しいボタンがキーボードで届くことも確かめる）
B. 数える場所を 6 つに減らす
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q26 作り直しのあとの電話の受注の確かめ方（作る中で決めたこと）

計画の Step 40 は、`ResetCommandTest` で「S7 で 1 件受け付け、S2 に「電話」の目印付きで載る」としています。`ResetCommandTest` は画面を持たない試験（Spring の部品だけを開く）です。

A. `ResetCommandTest` では、作り直したあとの架空の受注がすべて `web` であることと、`Ordering.placeOrder` を `OrderChannel.PHONE` で呼んだ受注が、`getOrder` の要約で `PHONE`、表で `phone` になることを確かめる。S2 の目印の見え方は、`PhoneOrderDeskTest`、`SavedDataSurvivesIT`（起動し直したあとの S2）、`PhoneOrderFlowIT` が確かめる（おすすめ。今の試験の土台を変えずに、作り直したデータの上で電話の受注が保存され読めることを確かめる）
B. `ResetCommandTest` でアプリを起動し、画面から受け付ける
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q27 S7 の速さの測り方（作る中で決めたこと）

計画の Step 42 は、受け付け placed を「`request.timing()` で 303 の答えまでと S2 の答えまでを分けて」としています。`OrderSpeedPerf` と同じく、答えの速さは HTTP の呼び出し（`EntryClient`）で測ります。

A. placed は、303 の答えまでと、移った先の S2 の答えまでを、それぞれ別の項目として HTTP の呼び出しで測る。画面での確かめ（花束を選ばない、上限いっぱいの入力）だけを Chrome と Edge のページの中の時刻で測る（おすすめ。`OrderSpeedPerf` と測り方がそろい、分けて残す中身は計画と同じ）
B. Playwright の `request.timing()` で測る
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

**決め直し（2026-12-24、コードの見直し review-01 の R-01）**：「両方で測る」に決め直しました。HTTP の呼び出しの測りはそのまま残し、Chrome の画面で、押してから結果が見えて操作できるまで（知らせと文は、操作の場所が移るまで）を測る項目を足しました。placed の 2 つの区間（確定の 303 の答えまでと、たどった S2 の 200 の答えまで）は、PD34 のとおり `request.timing()` で残します。依頼者からの直し（調整役を通した指示）による決め直しです。

## Q28 画面での確かめで送るのを止めたあとの、保存していない入力の確認（作る中で決めたこと）

全画面用の動きのファイルは、入力の枠の中のフォームを送ると、移るものとして確認を止めます（`leaving = true`）。S7 の入力の画面は、同じフォームが画面での確かめ（`data-checks-entry`）を持つので、確かめで送るのを止めたあとも確認が止まったままになり、メニューを押すと確認の窓を出さずに移っていました。

A. 入力の枠の中のフォームの送りが、ほかの手順で止められた（`defaultPrevented`）ときは、確認を元に戻す。画面の名前を持たない、どの画面にも同じ手順にする（おすすめ。S7 のための手順を足さず、今の画面の動きは変わらない。`PhoneOrderScreenIT.confirmsLeavingUnsavedInput` に、止めたあとも確認の窓が出ることを足した）
B. S7 の入力の画面だけ、画面での確かめを入力の枠の外に置く
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q29 全画面用の動きのファイルの見張りの試験の「電話」（作る中で決めたこと）

Step 31 の見張りの試験は、`app.js` に「電話」がないことを確かめます。`app.js` には U4 からの「形の電話番号」という説明の行があり、試験が落ちました。「電話番号」は C2 と S7 に共通の欄の名前で、S7 だけの文ではありません。

A. 「電話」のうち、すぐあとに「番号」が続くものだけを除く。「電話」「電話の注文」「電話の目印」は今までどおり見つける（おすすめ。見つける場合の試験に「電話」だけの行と「電話番号と電話の目印」の行を足し、「電話番号」だけの行を見つけない試験を足した）
B. `app.js` の説明の行を書き換える
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q30 S7 の速さの測りで送る確認の画面の値（作る中で決めたこと）

最初の `bouquet:perf` で、`PhoneOrderSpeedPerf` の「受け付け placed」が 303 ではなく 409 になりました。確認の画面の見えない欄を名前ごとの表に読み込んでいたため、構成の行（`materialId`、`materialName`、`quantity`）が 10 行から 1 行になり、受け付けで見積もりが変わったと断られていました。アプリではなく試験の誤りです。

A. 確認の画面の受け付けと戻る操作のフォームを、そのまま見えない欄の並びで送る（`EntryClient.sendBack`）。値を替える場合は、そのフォームの中の 1 つの欄だけを替える（おすすめ。基準と測る操作は変えない。単独で動かして通った）
B. 構成の行を試験の中で組み立て直して送る
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q31 確認で誤りや断りを示すときに花束を読めない場合（コードの見直しの R-03）

`checkOrder` の誤り、断り、花束を選んでいないときの分かれで、「出す」の花束の読み込みを守っていませんでした。読めないと共通の故障の画面になり、入力が消えます（BR39.6 に反する）。

A. 確認の故障と同じ扱いにする。故障を記録し、500 で「確認に進めませんでした。もう一度お試しください」と問い合わせの番号を示し、入力と印を残した入力の画面を返す（おすすめ。同じ操作の故障の道とそろう。失敗する試験 `PhoneOrderCheckTest.explainsUnreadableBouquetsWithErrors` を先に書いた）
B. 花束を並べずに、誤りだけを示した入力の画面を返す
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q32 作り直したあとの S7 と S2 の画面の試験の置き場所（コードの見直しの R-05）

作り直しのコマンドの試験（`ResetCommandTest`）は画面を持ちません。作り直しと同じ架空のデータ（`StaffSeed.insertSampleData`）で本番の jar を起動して画面を確かめる試験は、`screen/EntryFlowScreenIT`、`screen/OrderDeskScreenIT` などにあります。

A. S2 の画面の試験 `screen/OrderDeskScreenIT` に、`@Tag("u8")` を付けた `acceptsPhoneOrderAfterRebuilding` を足す。Chrome と Edge で、架空のデータの受注に目印がないこと、S2 から S7 で受け付けると知らせと「電話」の目印が出ることを確かめる（おすすめ。今の作り直しのデータの画面の試験と同じ土台）
B. 新しい画面の試験のファイルを作る
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q33 traceability の NFR12.17 の対象（コードの見直しの R-04）

NFR12.17 は、カバレッジの下限と書き方の検査を変えないという要件で、確かめるのは `npx gulp bouquet:verify` が通ることです。下限は `pom.xml` にあり、`pom.xml` は変えない決まりです。

A. traceability の対象を、verify の結果を NFR12.17 の番号付きで書いた `code-summary.md` にする（おすすめ。`pom.xml` を変えない）
B. `pom.xml` の下限の近くに注記を書く
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q34 ブラウザーで測る項目の範囲（コードの見直しの R-01）

A. Chrome（NFR1.25 の測る場所）で、S7 を開く 3 種、確認の ok、notOrderable、故障、戻る操作 3 種（入力に戻る、届け日を選び直す、開けなかった）、受け付けの 7 種（placed、resent、quoteChanged、notOrderable、deliveryDateOutOfRange、invalidInput、保存できなかった）、受け付けたあとに読めない 2 種を測る。確認の「9 つの欄の誤り」と「花束を選んでいない」は、ブラウザーでは画面での確かめで止まって送らないので、NFR1.29 の測りと HTTP の測りで見る。deliveryDateOutOfRange と invalidInput は、確認の画面の見えない欄の値を替えて起こす（おすすめ）
B. Chrome と Edge の両方で測る
X. Other (please specify)

[Answer]: A
依頼者の指示（最終承認まで全部 1 で進める）により A で決めた

## Q35 同時の利用の測りで、強制で止めたあとにデータのファイルを開くと壊れていることがある

見直しの直しのあとの `bouquet:perf` で、`ConcurrentUsePerf.servesEightPeople` が 1 回落ちました。経路を数えるため（`PerfSeed.orderChannels`）にデータのファイルを開いたところで、`MVStoreException: Double mark`（ファイルの破損）になりました。アプリは `RunningApp.close` で強制で止めています。単独で動かし直すと通りました。

1. 試験の側の `RunningApp` に、穏やかに止める手順を足す。強制で止める前にアプリを普通に終わらせ、データのファイルが閉じたことを待ってから、`PerfSeed.orderChannels` が開く。本番のコードと jar には何も足さない（おすすめ）
2. 経路を S2 の画面の目印で確かめる
3. 今のまま、動かし直しで扱う

[Answer]: 1
依頼者の指示（d7787c0d）により、おすすめの 1 で決めた（調整役を通した指示）。3 は、ときどき落ちる試験を残すことになるため選ばない

## Q14 画面の設計の見本の文（mockups.md の S2 と S7）

機能の設計は、見本の「電話注文の登録」「登録しました」を BR41.2 の文に替えるかを、最後の承認で決めるとしています。

A. Code Generation では、コードとひな型だけを BR41.2 の文にし、承認済みの mockups.md、stories.md、unit-of-work.md は直さない。違いの一覧を `code-summary.md` に書き、最後の承認で依頼者に直すかを聞く（おすすめ。承認済みの文書を、依頼者の判断の前に書き換えない）
B. 作るときに mockups.md の文も直す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた
