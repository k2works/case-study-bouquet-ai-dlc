# 試験の動かし方：U9 キャンセル

## 道具

U1 で整えたものをそのまま使います。

- JUnit 6、AssertJ、Spring Boot の試験の部品
- 本物の H2 のファイル
- Playwright の Java 版（1.66.1）と axe（4.14.1）
- ArchUnit（1.5.1）、JaCoCo

足すものはありません（TSD-16）。取り消せるかの決め方、条件付きの更新、知らせの選び方、記録の値の確かめは、Java の標準と今の部品（JdbcClient、`OrderNumber.parse`、`OrderNumbers.isWellFormed`、`MonotonicClock`）で作ります。

要るものは、JDK 25、Maven、Chrome、Edge です。U9 で足すか書き直す試験には、JUnit の印 `u9` を付けます（[Q1](code-generation-decisions.md)）。U1 から U8 の試験を書き直したときと、今のクラスに試験の方法を足したときは、元の印（`u5`、`u8` など）も残します。

Java の処理は、内部の通信に使う一時ファイルを `-Djdk.net.unixdomain.tmpdir` の場所に作ります。`apps/bouquet/pom.xml` の surefire と failsafe の `argLine` に、`apps/bouquet/target` を指す設定がすでにあるので、下のコマンドに足す必要はありません。

## 動かすコマンド

リポジトリの最上位で動かします。

Ordering、記録、S2 の取り消しの試験（`*Test`）：

```bash
mvn -B -ntp -f apps/bouquet/pom.xml test -Dgroups=u9 -Djacoco.skip=true "-Djacoco.argLine="
```

画面の試験まで（`*IT`。Chrome と Edge の両方で動かす）：

```bash
mvn -B -ntp -f apps/bouquet/pom.xml verify -Dgroups=u9 -Djacoco.skip=true "-Djacoco.argLine="
```

1 つの試験だけを動かすとき（Red と Green の確かめ。クラスの名前を替える）：

```bash
mvn -B -ntp -f apps/bouquet/pom.xml test -Dgroups=u9 -Dtest=CancellationTest -Djacoco.skip=true "-Djacoco.argLine="
```

計画の Step 4 では、U9 の試験がまだない状態で最初のコマンドを動かし、0 件で終わってビルドが通ることを確かめます。Step 5 の Red から、このコマンドで動かします。

どのコマンドも、カバレッジを測りません。下限はアプリ全体に対するもので、U9 の試験だけでは正しく比べられないためです。下限は、すべての試験を動かす `npx gulp bouquet:verify` で、段階の終わりごとに確かめます。

## 構造の変更の確かめ

計画の Step 2（S2 の組み立てを `OrderDeskScreen` に移す）では、U9 の試験はまだないので、今の S2 の試験と部品の境目の試験を、名前を挙げて動かします。試験は 1 行も変えません。

```bash
mvn -B -ntp -f apps/bouquet/pom.xml test "-Dtest=OrderDeskScreenTest,OrderListScreenTest,OrderDeskAddressTest,PhoneOrderDeskTest,PhoneOrderPlacementTest,PhoneOrderNoticeTest,ComponentBoundaryTest" -Djacoco.skip=true "-Djacoco.argLine="
```

計画の Step 3（`Reading` を `DetailReading` に替える）では、同じコマンドを動かします。`PhoneOrderNoticeTest` の 7 つは `DetailReading` を渡す形に書き直しますが、期待する文と値は変えません。

どちらの Step も、続けて `npx gulp bouquet:verify` を通し、S2 の画面の試験（`OrderDeskScreenIT`、`OrderDeskUsabilityIT`、`PhoneOrderHistoryIT`、`PhoneOrderScreenIT`）も変わらずに通ることを確かめてから、コミットします。

## 画面の試験

- S2 の取り消しの画面の試験（`OrderCancelScreenIT`、`PhoneOrderCancelledHistoryIT`、`OrderDeskUsabilityIT` に足す方法、`OrderCancelFlowIT`）は、試験の中で起動したアプリ（`EntryTestApp`。`@SpringBootTest`）を使います。壊せる部品（`BreakableOrders`）が試験の起動の土台にしかないためです（RD69）
- Chrome と Edge を 1 つずつ動かし、どちらかが入っていなければ失敗にします（飛ばしません）。`OrderCancelFlowIT` は Chrome だけです
- 2 つのページの試験（すでに取り消されていた、S7 から送り直したとき）は、同じログインの同じブラウザーの文脈（`BrowserContext`）に 2 つのページを開いて行います（RD68、RD70、Q14（NFR Design））
- 取り消したあとに S2 が読めない場合は、「はい、取り消す」を押す前に `BreakableOrders.LIST_BROKEN` か `FIND_BROKEN` を立て、S2 の答えを受け取ったら戻します。`cancelOrder` は一覧の問い合わせと `find` を使わないので、先に立てても取り消しは壊れません（RD69）
- 取り消しの故障は `CANCEL_BROKEN`、0 件のあとの読み直しの故障は `STATE_BROKEN` で起こします。どの切り替えも、壊す操作の前に立て、終わったら必ず戻します（U3 の `whilePhotoHoldingBreaks` と同じ形）
- 操作の場所の確かめは、開いたときの `document.activeElement` の `data-testid` を見ます（RD75）
- JavaScript を止めた試験は、Playwright の `javaScriptEnabled(false)` の文脈で行います
- axe は、内容の 3 つの状態、確認の窓、知らせ、故障の文、目印で動かし、違反が 0 件であることを確かめます。幅は 1,280 と 768 ピクセルです
- 0 時の区切りの試験（`OrderCancelMidnightTest`）は、U7 の `ClockedScreenTestApp` と `AdjustableClock` を使い、HTTP の送りで確かめます（RD73）
- jar の確かめ（`PackagedJarIT`）は、`bouquet.test.jar` の jar を読みます。jar は `verify` の途中で作られるので、2 つ目のコマンドで動きます
- U5 から U8 の画面の試験は、書き換えずに同じコマンドの外で動かします（`bouquet:verify`）

## 速さの測り方

確かめと取り消しの速さ、S7 から送り直したとき、同時の利用は、次のコマンドで測ります。時間がかかり、PC のほかの作業で結果が変わるので、ふだんの検査とは分けます。

```bash
npx gulp bouquet:perf
```

- データは試験用のフォルダーに作り、`apps/bouquet/var/` には触れません
- 確かめと取り消しの速さは `OrderCancelSpeedPerf`（`EntryTestApp`。[Q8](code-generation-decisions.md)）。受注 1,000 件（うち取り消した受注 100 件、電話 100 件）と、取り消す受け付けた受注で測ります
- 「はい、取り消す」は、Playwright の `request.timing()` で、303 の答えまでと S2 の答えまでを分けて記録します（PD39）
- S7 から送り直したときは `PhoneOrderSpeedPerf`、同時の利用は `ConcurrentUsePerf.servesEightPeople`、S2 と S3 は `OrderDeskSpeedPerf` と `ScreenSpeedPerf` です（取り消した受注を 1 割混ぜたデータ）
- 結果は `apps/bouquet/target/perf` に、PC の CPU、メモリー、ブラウザーの版と一緒に残ります
- 合格の基準は、[速さの設計](../nfr-design/performance-design.md)の PD37 から PD41 と、[規模の設計](../nfr-design/scalability-design.md)の SC21 のとおりです。確かめ、取り消し、S7 から送り直したときは 20 回のうち 19 回以上が 2 秒以内、同時の利用は 95% 以上が 2 秒以内で故障は 0 件です
- 基準に届かなければ、計画の止まる条件のとおり止まって伝えます

## 試験の数の目安

| 部品 | Ordering と記録 | S2 の取り消し | 画面 |
| :--- | ---: | ---: | ---: |
| `Cancellation`（境目、年またぎ、知らない状態） | 約 8 | | |
| `JdbcOrderRepository` の `cancel`、`findState`、`find`（`OrderRepositoryTest`） | 約 8 | | |
| `Ordering.cancelOrder` と `getOrder` の取り消せるか（`OrderingTest`） | 約 10 | | |
| 同時の取り消し、壊したとき、出庫予定と件数と消せるかの確かめ（`OrderCancelSavingTest`） | 約 6 | | |
| 記録の取り消しの行と受注番号（`CancelLogTest`） | 約 8 | | |
| 内容の 3 つの状態と目印（`OrderCancelDeskTest`） | | 約 7 | |
| 確かめの POST（`OrderCancelCheckTest`） | | 約 12 | |
| 取り消しの POST（`OrderCancelTest`） | | 約 15 | |
| 知らせの選び方（`CancelNoticeTest`）と移った先の S2（`OrderCancelNoticeTest`） | | 約 20 | |
| 取り消した電話の受注の知らせ（`PhoneOrderNoticeTest` に足す方法、`PhoneOrderCancelledNoticeTest`） | | 約 6 | |
| 0 時の区切り（`OrderCancelMidnightTest`） | | 約 3 | |
| 得意先の画面（`ComponentBoundaryTest` の 3 つ、`StorefrontCancelAbsenceTest`） | | 約 4 | |
| 取り消しの流れ（`OrderCancelScreenIT`。キーボード、窓、2 回押し、2 つのページ、アドレス、操作の場所、JavaScript なし） | | | 約 11 |
| S7 から送り直したとき（`PhoneOrderCancelledHistoryIT`） | | | 約 2 |
| 使いやすさ（`OrderDeskUsabilityIT` に足す方法）と通しの流れ（`OrderCancelFlowIT`） | | | 約 4 |
| 起動し直し、作り直し | 約 2 | | |

合わせて約 126 件です。ほかに、今の試験を 11 件書き直します（計画の「書き直す試験」）。速さの測りは、ここに数えません。

## カバレッジの目標

- 全体の行カバレッジは 80% 以上、各部品の `domain` は 90% 以上です。U9 は Ordering の `domain` に `Cancellation` と `OrderState` を足すので、どちらも 90% の対象になります（NFR12.18、RD74）
- `cancelOrder`、`JdbcOrderRepository` の 2 つの方法、`OrderCancelController`、`OrderDeskScreen`、`DetailReading`、`CancelNotice`、`PhoneOrderNotice` の足す分、記録の方法は、全体の 80% の対象です
- 下限はアプリ全体に対するもので、すべての試験を動かす `npx gulp bouquet:verify` と、最後の Build and Test で確かめます。U9 の印だけのコマンドでは判定しません
- 画面の JavaScript は対象に入りません。U9 は `app.js` を変えず、窓、送っている間の文、知らせの値を除くことは、画面の試験で確かめます
- 下限は変えません。届かないときは試験を足すか、止まって伝えます

## 本物を使うものと、置き換えるもの

| 対象 | 扱い |
| :--- | :--- |
| 取り消せるかの決め方 | 置き換えなし。状態、出荷日、今日を渡して答えを見る |
| 受注番号の形 | 置き換えなし。文字を渡して答えを見る |
| Ordering | `OrderingTest` は偽の保存先（`MemoryOrders`）。ほかは本物で、`EntryTestApp` の組み立てで呼ぶ |
| 保存先 | 本物の H2 のファイル。同時の取り消しの試験も、ファイルの H2 で 2 つのスレッドから送る |
| 時計 | Ordering の試験は決まった日時を渡す。入り口の試験は `EntryTestApp.at`。0 時の区切りは `AdjustableClock`。かかった時間は `SteppedMonotonicClock` |
| 故障 | `BreakableOrders` の `LIST_BROKEN`、`FIND_BROKEN`（今のまま）と、足す `CANCEL_BROKEN`、`STATE_BROKEN`。ほかの壊せる部品は作らない（RD69） |
| 同時の送り | 試験の中で、同じ受注の取り消しを別の処理から同時に送る（`CountDownLatch` でそろえる） |
| 記録 | 部品の試験は記録の取り込み（`ListAppender`）、入り口の試験は記録のファイルで、行の数と中身を見る |
| スタッフ | `EntryTestApp.registerStaff` で登録し、`EntryClient.login` でログインする |
| 得意先の画面から呼ばないこと | 違反の部品 `CancelCallProbe` と `CancelReferenceProbe`（`src/test`。動かさず、ArchUnit が読み込むだけ） |

## 試験のデータ

- 届け先、注文者、メッセージ、スタッフのログイン名と表示する名前は、架空のものだけを使います
- パスワードは、試験のたびに `TestPasswords.random` で作り、ファイルに書きません
- 機能の設計の例（今日が 12/20、出荷日 12/21 の受注、12/21 のバラ（赤）8 本のうち 5 本の受注を取り消すと 3 本）は、`EntryTestApp.at` で日時を決めて、そのまま使います
- 境目には、出荷日の前日、当日、翌日、日本時間の 23:59:59 と 0:00:00、12/31 と 1/1、受注番号の 3 桁、4 桁、9 桁、10 桁、余分な 0、`cancel` の値の大文字の違い、空、2 つの値を入れます
- 記録とアドレスに漏れないことの試験には、目印になる架空の名前、住所、電話番号、メールアドレス、メッセージ、花束の名前を使い、記録のファイル、移る先のアドレス、画面の履歴を探します
- 取り消した受注は、試験の中で `cancelOrder` を呼んで作ります。過去の範囲の取り消した受注が要る測りのデータだけは、試験のデータの `orders` の 2 つの列を SQL で変えます（表の形は変えない。[Q11](code-generation-decisions.md)）
- 試験ごとに新しい一時のフォルダーに H2 のファイルを作り、終わったら消します。`apps/bouquet/var/` には触れません
- 待ち受ける番号は、空いているものを使います

## 失敗の記録

Red の Step では、動かしたコマンドと、失敗した試験の名前と理由を残します。コンパイルできないだけの失敗は、失敗とみなしません。足りない型と方法を空で作り（`cancelOrder` は `NotFound` を返すだけ、`Cancellation.of` は決まった 1 つの値を返すだけなど）、試験の中身で失敗することを確かめます。見張りの試験（計画の Step 27 の 1 つ目、Step 37）と、`app.js` を変えないために書いた時点で通る画面の試験（Step 29 から 33）は、比べる値を一度変えて失敗することを確かめてから戻します。
