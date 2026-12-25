# コードの計画で決めたこと：U9 キャンセル

依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、どの質問もおすすめ（A）を選びました。最後の承認で、まとめて見直せます。

このファイルは、計画を作るために決めたことの記録です。エンジンが計画の承認に使うファイル（`code-generation-questions.md`）とは別のものです。

新しいライブラリ、有料のサービス、表の形の変更（形の番号 6 から変わるもの）、元に戻せない操作、データの作り直し、本番の jar に試験の口を入れる案は、A に置いていません。決めた基準（カバレッジ、警告、複雑度、速さ、同時の利用）を緩める案もありません。

## Q1 試験の印

U9 で足すか書き直す試験を、どう絞って動かせるようにしますか？

A. JUnit の印 `u9` を付ける。U1 から U8 の試験を書き直したときと、今のクラスに試験の方法を足したときは、元の印（`u5`、`u8` など）も残す（おすすめ。U3 から U8 と同じ形で、[試験の動かし方](unit-test-instructions.md)のコマンドが 1 つの印で絞れる）
B. クラスの名前の決まりで絞る
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q2 CT5 の 2 行の直し方（計画の Step 1）

NFR Design の Q12 で、CT5 の `cancelOrder` の `cancelled: OrderDetail` と `alreadyCancelled: OrderDetail` を、Code Generation の最初の手順で「なし」にすると決めています。`contract-summary.md` には「変更の記録」の表がありません。また、同じファイルの「Contract ownership rules」は、減らす変更は先に依頼者の承認を得る、としています。

A. 2 行を「なし。受注番号だけを返す。内容は移った先の S2 が getOrder で読む（BR43.5）」に替え、ファイルの末尾に「## 変更の記録」の表を足して、この直しの行を書く。ほかの行は変えない。減らす変更の承認は、依頼者の指示（d7787c0d）で進め、最後の承認で依頼者に見てもらう項目に挙げる（計画の Step 44）。`cancelOrder` は U9 で初めて作る操作で、今使っている部品はないので、使う側を直す変更はない（おすすめ。上流の文書を追加の形で直し、承認の求めも落とさない）
B. 文書を直さず、コードだけを BR43.5 の形にする（文書とコードがずれる）
C. 直す前に止まり、依頼者の承認を待つ
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q3 `OrderDetail` の取り消せるかの型

StaffUI は `ordering.application` だけを見られます（`ComponentBoundaryTest.othersSeeOnlyApplication`）。RD73 は、取り消せるかを決める部品 `Cancellation` を `domain` に置くとしています。今の `OrderStatus` も、`domain` は文字で持ち、`application` に列挙を置く形です。

A. `domain` に決め方を持つ `Cancellation`（`POSSIBLE`、`TOO_LATE`、`ALREADY_CANCELLED`）を置き、`application` に同じ 3 つの値の `OrderCancellation` を置く。`Ordering` が 1 対 1 に写し、写し方は値ごとの `switch` で書いて、値の漏れをコンパイルで見つける（おすすめ。部品の境目を変えず、`OrderStatus` と同じ形になる）
B. `Cancellation` を `application` に置き、決め方も `application` に持つ（RD73 と違い、90% の対象から外れる）
C. StaffUI が `domain` を見られるように、境目の検査に例外を足す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q4 `findState` の答えの形（LC27、PD38）

PD38 は、0 件のときに `status` と `shipping_date` だけを読むとしています。

A. `domain` に、`status` と `shippingDate` だけを持つ値 `OrderState` を置き、`findState` が返す（おすすめ。必要な花材と花材の名前を読まず、答えの形から読むものが分かる）
B. 今の `find` を使い、`FoundOrder` から状態と出荷日を取る（必要な花材の行も読む）
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q5 取り消した日時の読み方（LC27）

LC27 は「`find` で `cancelled_at` も読む」としています。`FoundOrder` は今、受注と状態の 2 つを持ちます。

A. `FoundOrder` に `cancelledAt`（`Optional<OffsetDateTime>`）を足す。`OrderListQueriesTest.findsOneOrder` を書き直し、2 つの偽の保存先（`MemoryOrders`）を新しい形にする（おすすめ。読み方を 1 つの問い合わせのまま保ち、試験のためだけの作り方を足さない）
B. `FoundOrder` の形を変えず、取り消した日時を読む方法を別に足す（内容を読むたびに問い合わせが 2 回になる）
C. 2 つの引数の作り方を `FoundOrder` に残す（試験のためだけの作り方が本番のコードに残る）
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q6 目印の形（BR45.2）

BR45.2 は、「電話」と「取り消し」を、それぞれの色の 2 つの印として並べ、間に読点の文字を置くとしています。今の `Row` と `Detail` の目印は、1 つの文字（「電話」か空）です。

A. `Row` と `Detail` の目印を、文字と種類（経路か状態か）を持つ目印の並び（`Mark`）にする。ひな型は、経路の目印に今の `channel-mark`、状態の目印に足す `status-mark` を付け、2 つあるときだけ間に「、」を書く。目印が「電話」だけの受注と、目印のない受注の答えの文字は今と同じにし、`PhoneOrderDeskTest.marksPhoneOrders` を書き換えずに通す（おすすめ。色を分けられ、今の試験を変えない）
B. 目印を「電話、取り消し」の 1 つの文字にする（色を分けられず、BR45.2 に合わない）
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q7 仮の名前の確定

非機能の設計で仮にした名前と、新しい試験の名前を決めます。

A. 次のとおりにする（おすすめ。名前は非機能の設計のまま。試験の名前は U8 と同じ並べ方）
   - 型（本番）：`Cancellation`、`OrderState`（`ordering.domain`）、`CancelOutcome`（`Cancelled`、`AlreadyCancelled`、`TooLate`、`NotFound`）、`OrderCancellation`（`ordering.application`）、`OperationLog.CancelResult`（`shared.operationlog`）、`OrderDeskScreen`、`DetailReading`、`OrderCancelController`、`CancelNotice`、`Mark`（`staffui`）
   - 記録の方法：`doneForCancel`、`refusedForOrder`、`slowForCancel`、`LogValues.orderNumber`
   - アドレスの定数：`StaffAddresses.ORDERS_CANCEL_CHECK`（`/staff/orders/cancel-check`）、`ORDERS_CANCEL`（`/staff/orders/cancel`）
   - 画面の印（`data-testid`）：`order-cancel`（取り消すボタン）、`order-cancel-state`（理由と取り消したの文）、`order-cancelled-at`、`cancel-dialog`、`cancel-back`、`cancel-confirm`、`cancel-notice`
   - 試験：`CancellationTest`、`CancelLogTest`、`CancelNoticeTest`、`OrderCancelSavingTest`、`OrderCancelDeskTest`、`OrderCancelCheckTest`、`OrderCancelTest`、`OrderCancelNoticeTest`、`PhoneOrderCancelledNoticeTest`、`OrderCancelMidnightTest`、`StorefrontCancelAbsenceTest`、`OrderCancelScreenIT`、`PhoneOrderCancelledHistoryIT`、`OrderCancelFlowIT`、`OrderCancelSpeedPerf`。違反の部品は `CancelCallProbe` と `CancelReferenceProbe`
B. 名前を Code Generation の中で、作りながら決める
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q8 取り消しの速さの測りの土台（PD41）

PD41 は、故障の 5 つの場合を `EntryTestApp`、ほかを本番と同じ jar（`RunningApp`）で測るとしています。U8 では、同じ分け方の設計を、1 つの `EntryTestApp` の測り（`PhoneOrderSpeedPerf`）にまとめました（U8 の Q9）。U5 の `OrderDeskSpeedPerf` も `EntryTestApp` です。S7 から送り直したとき（NFR1.33）は、PD41 が「`PhoneOrderSpeedPerf` に足す。`RunningApp`」としていますが、`PhoneOrderSpeedPerf` は `EntryTestApp` の上の測りです。

A. 新しい `gateway.OrderCancelSpeedPerf`（`EntryTestApp`）に、確かめと取り消しと故障をまとめて測る。NFR1.33 は、今の `PhoneOrderSpeedPerf`（`EntryTestApp`）の画面の測りに足す。基準（20 回のうち 19 回以上が 2 秒以内）、回の数、測る区間は PD39 と PD41 のまま変えない。測りの土台を変えたことは、PD41 に追加の形で書き、変更の記録に行を足す（計画の Step 43）（おすすめ。U5 と U8 の測りと同じ土台で、結果を比べられる。基準は緩めない）
B. 故障の測りを `EntryTestApp`、ほかを `RunningApp` の 2 つのクラスに分ける。NFR1.33 のために `RunningApp` の測りを新しく作る
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q9 書いた時点で通る試験の扱い

部品の境目の検査の 1 つ目（本番のクラスに違反がない）、jar の確かめ、`app.js` を変えないで作る画面の試験は、書いた時点で通ることがあります。TDD の決まりは、失敗を確かめてから実装に進むことです。

A. U8 と同じく「見張りの試験」として扱い、比べる値を一度変えて失敗することを確かめてから戻し、そのことを `code-summary.md` に残す。部品の境目の検査は、違反の部品を読み込む 2 つの試験で、決まりが違反を見分けることを確かめる（おすすめ。試験が何も確かめていない状態を残さない）
B. 書いた時点で通る試験は、失敗の確かめをしない
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q10 構造の変更の分け方（RD74）

A. 2 つのコミットに分ける。1 つ目は S2 の組み立てを `OrderDeskScreen` に移すこと（試験は 1 行も変えない）、2 つ目は `Reading` を `DetailReading` に替えること。2 つ目は `PhoneOrderNotice.of` の引数が変わるので、`PhoneOrderNoticeTest` の 7 つを、期待する文と値を変えずに引数の形だけ書き直し、同じコミットに入れる。どちらも動きの変更（段階 2 から）より前に行う（おすすめ。構造の変更が答えを変えないことを、今の試験で別々に確かめられる）
B. 1 つのコミットにまとめる
C. 取り消しを足すコミットと一緒に行う（チームの決まりに反する）
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q11 測りのデータの取り消した受注の作り方（PD41、SC22）

PD41 は、1,000 件のうち 100 件を取り消した受注にし、そのうち 10 件を電話の受注にするとしています。`PerfSeed` は今、10 件に 1 件を電話の受注にしています（`PerfSeed.channel`）。過去の範囲の受注は、出荷日を過ぎているので `cancelOrder` では取り消せません。

A. `PerfSeed` に、受注の番号から取り消すかを決める方法を足し、100 件ごとに 1 件の電話の受注（10 件）と、10 件ごとに 1 件の WEB の受注のうち 90 件を取り消した受注にする。`status` と `cancelled_at` は、試験のデータとして SQL で入れる。`OrderDeskSpeedPerf` の受注を入れる部分も、同じ割合で、確定したあとに試験のデータの 2 つの列を SQL で変える（おすすめ。表の形と本番のコードは変えず、過去の範囲にも取り消した受注を混ぜられる）
B. 出荷日が明日以降の受注だけを `cancelOrder` で取り消す（過去の範囲に取り消した受注が入らない）
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q12 同時の取り消しの試験の置き場所（RD70）

RD70 は「Ordering の試験で、ファイルの H2 に置いた同じ受注を、2 つのスレッドから」としています。`OrderingTest` は偽の保存先を使うので、行の押さえを確かめられません。

A. `gateway.OrderCancelSavingTest`（`EntryTestApp`。ファイルの H2 と本物の `JdbcOrderRepository`）に置き、`Ordering.cancelOrder` を 2 つのスレッドから直接呼ぶ。U8 の `PhoneOrderSavingTest` と同じ形。壊したときと出庫予定の確かめも同じクラスに置く。この試験が通らなければ、計画の Step 11 で止まって NFR Design に戻る（おすすめ。本物の押さえ方で確かめられる）
B. `OrderingTest` の偽の保存先に押さえを作って確かめる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q13 画面の設計の見本の文（mockups.md の S2、interaction-spec.md の「確認の窓」）

機能の設計の「承認済みの文書に合わせて直したこと」で、確認の窓の本文と、取り消した受注の内容の示し方は、rules.md の文を正とし、見本を直すかは最後の承認で決めるとしています。

A. コードは rules.md の文で作り、見本は直さない。最後の承認で、見本も合わせて直すかを依頼者に聞く（計画の Step 44）（おすすめ。U8 の Q14 と同じ扱いで、承認済みの文書を勝手に書き換えない）
B. Code Generation の中で、見本を rules.md に合わせて直す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q14 運用のタスクと手順書（ops と docs）

A. 運用のタスク（`ops/scripts/`）は足さない。新しい運用の操作がなく、`bouquet:verify`、`bouquet:perf`、データの作り直しは今のまま使えるため。手順書は、変更を入れるたびに確かめる最小の流れに取り消しを足し、記録のファイルで取り消した受注を数える方法を書く。架空のデータ（`SampleData`）には取り消した受注を足さない（RD74）（おすすめ。手順書に無い操作を増やさない）
B. 取り消した受注を数える運用のタスクを足す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q15 書き直すと決めていない画面の試験が、全体の verify の中で Edge だけ落ちたとき

作る前の verify（Step 1）と Step 2 の verify で、`OrderDeskScreenIT.keepsListWhenAnswerMissing(String)[2]`（Edge）だけが「Clicking the checkbox did not change its state」で落ちました。作る前の verify は U9 のコードが入る前に動いたもので、この試験だけを動かすと 12 件すべて通りました。Step 3 の verify では、225 件すべて通りました。計画の止まる条件「書き直すと決めていない試験が落ちたとき」に当たるかを決める必要があります。

A. U9 の変更による失敗ではなく、全体を動かしたときの重さで起きる、前からの不安定さとみなして進める。試験は書き直さない。最後の verify で落ちたら、この試験だけを動かし直して結果を code-summary.md に書き、最後の承認で依頼者に見てもらう（おすすめ。変更の前から落ち、単独では通り、のちの verify では通った）
B. 止まって返す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q16 0 時の区切りの試験の土台

Step 26 は、0 時の区切りの試験 `OrderCancelMidnightTest` を `ClockedScreenTestApp` で書くとしています。`ClockedScreenTestApp` はブラウザーで画面を動かす試験の土台で、時計を進める口は画面の試験のためのものです。Step 26 の確かめは HTTP の答えと保存先だけで足り、U8 の 0 時の区切りの試験 `PhoneOrderMidnightTest` も、`EntryTestApp` の時計を決める方法（`EntryTestApp#at`）で書いています。

A. `EntryTestApp#at` で書く。U8 の `PhoneOrderMidnightTest` と同じ作りで、確かめる内容（23:59:59 で取り消せる、0:00:00 で理由の文と `cancel=tooLate`、窓を開いたあとに 0 時を過ぎると `cancel=tooLate` で受注は変わらない、12/31 と 1/1）は計画のとおり（おすすめ。ブラウザーを使わずに速く、同じ確かめができる）
B. 計画のとおり `ClockedScreenTestApp` で書く
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q17 故障を起こしている間の試験の送り方

`OrderCancelCheckTest` と `OrderCancelTest` の、一覧や内容を壊している間に送る試験は、送る前に CSRF の値を読むために一覧を開きます。壊している間に一覧を開くと、その分の `listOrders` の故障の行も書かれ、「故障の行は 1 行」の確かめが 2 行になりました。試験の書き方の誤りで、作るものの誤りではありません。

A. 壊す前に CSRF の値を読み、壊している間は POST だけを送るように、試験を直す。確かめる内容は変えない（おすすめ）
B. 止まって返す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q18 U9 の入り口の試験の受注が、U1 の一覧の試験を崩したとき

Step 28 の verify で、書き直すと決めていない U1 の `OrderListScreenTest.ordersByShippingDate` が落ちました（81 行のはずが 50 行）。この試験は、今日以降の受注がすべて 1 ページ（50 件）に収まることを前提にしています。U9 の入り口の試験が、同じ保存先に取り消せる今日以降の受注を足したため、50 件を超えました。単独では通ります。

A. U9 の入り口の試験（`OrderCancelCheckTest`、`OrderCancelTest`、`OrderCancelNoticeTest`、`OrderCancelDeskTest`、`OrderCancelSavingTest`、`OrderCancelMidnightTest`、`PhoneOrderCancelledNoticeTest`、`StorefrontCancelAbsenceTest`）の時計を 2005 年の決まった時刻に固定し、受注が今日以降の一覧に残らないようにする。`EntryTestApp` に、試験の方法の間だけ時計を固定する `fixClock` と `releaseClock` を足す。U1 の試験は書き直さず、確かめる内容も変えない（おすすめ。U5 の使いやすさの試験と同じやり方）
B. U1 の試験を、ほかの試験の受注があっても成り立つ形に書き直す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q19 スクリプトを止めたときの「取り消さずに戻る」

確認の窓の「取り消さずに戻る」は、U3 の「消さずに戻る」と同じく `type="button"` の `data-closes-dialog` で、スクリプトが閉じます。Step 29 は、スクリプトを止めた文脈で「取り消さずに戻る」が行えることを確かめるとしていますが、スクリプトがなければ押しても窓は閉じません。ひな型の形は、Step 18 の試験で決めたとおりです。

A. ひな型は変えない。スクリプトを止めた文脈では、「取り消さずに戻る」を押しても何も送られず受注が変わらないことと、ブラウザーの「戻る」で S2 に戻れることを確かめる（おすすめ。U3 と同じ作りで、取り消しの操作は送られない）
B. スクリプトがなくても戻れるように、ひな型にリンクを足す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q20 取り消しのフォームの見えない欄が、範囲の選択欄のロケーターにも当たったとき

段階 4 と 5 の verify で、書き直すと決めていない U8 の `PhoneOrderHistoryIT.restoresChoicesAfterFailedPart` が落ちました。S2 の内容に足した取り消しのフォームの見えない欄 `scope` が、試験の `input[name=scope][value=upcoming]` にも当たり、Playwright の strict mode の違反になります。

A. 試験のロケーターを、範囲の選択欄（`#order-choice`）に絞って書き直す。同じ形の `OrderDeskScreenIT`、`OrderDeskUsabilityIT`、`OrderDeskSpeedPerf` も同じように絞る。確かめる内容と製品のコードは変えない。構造の変更として別の `test(...)` コミットにする（おすすめ）
B. 取り消しのフォームの見えない欄の名前を変える
C. 取り消しのフォームから `scope` を除き、移った先の範囲を出荷日から決める
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q21 スクリプトがないときの「取り消さずに戻る」の注記の置き場所

コードの見直し（review-01）の R-01 で、code-summary.md が、スクリプトがないときの「取り消さずに戻る」を「フォームの送信で戻る」と、事実と逆に書いていると指摘されました。ボタンは `type="button"` の `data-closes-dialog` のままで、Q19 のとおりひな型は変えていません。NFR10.15 の確かめ方、計画の Step 29、`reliability-design.md` の RD72 にも注記がありません。ただし、このステージの決まりでは、計画（`code-generation-plan.md`）で変えてよいのはチェックの印だけです。

A. code-summary.md の 2 か所を事実に合わせて直す。NFR10.15（`reliability-requirements.md`）と RD72（`reliability-design.md`）に、追加の形で注記と変更の記録を足す。計画の Step 29 の注記は、計画を直さずに、ここに書く：Step 29 の「NFR10.15」の確かめは、スクリプトを止めた文脈で、「取り消さずに戻る」を押しても受注が変わらないことを見てから、ブラウザーの「戻る」で S2 に戻る形で行う（`OrderCancelScreenIT.worksWithoutScripts`）。ひな型は変えない（おすすめ）
B. ひな型を変え、スクリプトがなくても「取り消さずに戻る」で S2 に戻れるようにし、試験を足す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q22 移った先の操作の場所の画面の試験（R-05）

コードの見直しの R-05 で、移った先の `already`、`tooLate`、取り消したあとに一覧や内容を読めないときの操作の場所を、ブラウザーで確かめていないと指摘されました。機能はすでにあるので、試験を足すと最初から通ります。

A. `secondPageSeesAlreadyCancelled` に操作の場所の確かめを 1 行足し、`tooLate` と取り消したあとに読めない 2 つの場合を、新しい `movesFocusAfterCancel` で確かめる。Red は、比べる値を一時的に変えて、足した 4 つの確かめのどれもが落ちることを確かめてから戻す。`movesFocusAsDecided` の説明は、実際に確かめている範囲に合わせる（おすすめ）
B. `movesFocusAsDecided` の説明を直すだけにする
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q23 ときどき落ちる `OrderDeskScreenIT.keepsListWhenAnswerMissing` の直し方

依頼者の答え（2619c392 の Q3 = 1）で、この試験は落ちたら動かし直して通す扱いにせず、原因を調べて直すことになりました（Q15 の扱いを置き換える）。

原因：試験は、答えが届かないようにしてから（`page.route(..., Route::abort)`）、範囲の「過去」を Playwright の `check()` で押していました。`check()` は、押したあとにその部品が選ばれていることを確かめ、選ばれていなければ「Clicking the checkbox did not change its state」で落ちます。一方、`app.js` は、選んだ時点（`change`）で一部の入れ替えを送り、答えが届かなければ `failPart` で選び方を元（「今日以降」）に戻します。これは RD42 の決めたとおりの動きです。答えを止める往復（ブラウザーから Java の試験への経路の処理）が、`check()` の確かめの往復より先に終わると、`check()` が見る前に選び方が戻り、試験が落ちます。どちらが先になるかは、PC の重さで変わるので、単独ではほとんど通り、全体の verify の中でときどき落ちていました（U9 の前の Edge で落ちたときも同じ文です）。製品のコードの誤りではありません。

確かめたこと：試験を単独で 10 回流すと 10 回とも通りました（落ちる様子は単独では出ない）。答えを止める往復をなくすため、一時的に `window.fetch` をすぐ失敗するものに替えると、Chrome と Edge の両方で 3 回とも同じ文で落ちました。この状態で `check()` を `click()` に替えると、3 回とも通りました。一時的な替えは元に戻しました。

A. 試験の作りを直す。「過去」は `check()` ではなく `click()` で押し、選び方が元に戻ったことは今の確かめ（「今日以降」が選ばれている）で見る。確かめる内容は変えない。同じ作りの `PhoneOrderHistoryIT.restoresChoicesAfterFailedPart` も同じように直す。`ProjectionScreenIT` の答えを止める場合は、すでに `click()` で押している（おすすめ）
B. `app.js` を変え、選び方を戻すのを遅らせる
X. Other (please specify)

[Answer]: A
依頼者の答え（2619c392 の Q3 = 1：原因を調べて直す）と、依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | 初めて書いた | U9 のコードの計画 |
| 2026-12-25 | Q15 を足した | 作る中で決めた小さな判断 |
| 2026-12-25 | Q16、Q17 を足した | 作る中で決めた小さな判断 |
| 2026-12-25 | Q18、Q19 を足した | 作る中で決めた小さな判断 |
| 2026-12-25 | Q20 を足した | 作る中で決めた小さな判断 |
| 2026-12-25 | Q21、Q22 を足した | コードの見直し（review-01）の R-01、R-05 |
| 2026-12-25 | Q23 を足した（Q15 の扱いを置き換える） | 依頼者の答え 2619c392 の Q3 |
