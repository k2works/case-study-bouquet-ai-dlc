# 試験の動かし方：U8 電話注文

## 道具

U1 で整えたものをそのまま使います。

- JUnit 6、AssertJ、Spring Boot の試験の部品
- 本物の H2 のファイル
- Playwright の Java 版（1.66.1）と axe（4.14.1）
- ArchUnit、JaCoCo

足すものはありません（TSD-15）。submissionKey の作り方と確かめ、受注番号の形の確かめ、記録の値の確かめは、Java の標準（`SecureRandom`、`HexFormat`、`Pattern`）と今の部品で作ります。

要るものは、JDK 25、Maven、Chrome、Edge です。U8 で足すか書き直す試験には、JUnit の印 `u8` を付けます（[Q1](code-generation-decisions.md)）。U1 から U7 の試験を書き直したときは、元の印（`u4` など）も残します。

Java の処理は、内部の通信に使う一時ファイルを `-Djdk.net.unixdomain.tmpdir` の場所に作ります。`apps/bouquet/pom.xml` の surefire と failsafe の `argLine` に、`apps/bouquet/target` を指す設定がすでにあるので、下のコマンドに足す必要はありません。

## 動かすコマンド

リポジトリの最上位で動かします。

shared、Ordering、記録、S7 の入り口と受け付け、S2 の知らせの試験（`*Test`）：

```bash
mvn -B -ntp -f apps/bouquet/pom.xml test -Dgroups=u8 -Djacoco.skip=true "-Djacoco.argLine="
```

画面の試験と jar の確かめまで（`*IT`。Chrome と Edge の両方で動かす）：

```bash
mvn -B -ntp -f apps/bouquet/pom.xml verify -Dgroups=u8 -Djacoco.skip=true "-Djacoco.argLine="
```

1 つの試験だけを動かすとき（Red と Green の確かめ。クラスの名前を替える）：

```bash
mvn -B -ntp -f apps/bouquet/pom.xml test -Dgroups=u8 -Dtest=OrderNumbersTest -Djacoco.skip=true "-Djacoco.argLine="
```

計画の Step 3 で、絞って動かせることを確かめる試験：

```bash
mvn -B -ntp -f apps/bouquet/pom.xml test -Dgroups=u8 -Dtest=SubmissionKeysTest -Djacoco.skip=true "-Djacoco.argLine="
```

どのコマンドも、カバレッジを測りません。下限はアプリ全体に対するもので、U8 の試験だけでは正しく比べられないためです。下限は、すべての試験を動かす `npx gulp bouquet:verify` で、段階の終わりごとに確かめます。

## 構造の変更の確かめ

計画の Step 2（`SubmissionKeys` を shared に移す）では、U8 の試験はまだないので、今の StorefrontUI の試験と部品の境目の試験を、名前を挙げて動かします。試験は 1 行も変えません。

```bash
mvn -B -ntp -f apps/bouquet/pom.xml test "-Dtest=OrderScreensTest,EntryRulesTest,OrderEditTest,OrderRoundTripTest,PlacementRecordsTest,ComponentBoundaryTest" -Djacoco.skip=true "-Djacoco.argLine="
```

## 画面の試験

- S7 と S2 の画面の試験（`PhoneOrderHistoryIT`、`PhoneOrderScreenIT`、`PhoneOrderUsabilityIT`、`PhoneOrderFlowIT`）は、試験の中で起動したアプリ（`EntryTestApp`。`@SpringBootTest`）を使います。壊せる部品（`BreakableOrders`、`BreakableCatalog`）が試験の起動の土台にしかないためです（RD61）
- Chrome と Edge を 1 つずつ動かし、どちらかが入っていなければ失敗にします（飛ばしません）。`PhoneOrderFlowIT` は Chrome だけです
- 受け付けたあとに S2 が読めない場合は、「この内容で受け付ける」を押す前に `BreakableOrders.LIST_BROKEN` か `FIND_BROKEN` を入れ、S2 の答えを受け取ったら戻します（RD61、Q14）
- 結果が分からない場合は、`BreakableOrders.DELAY` を 11 秒にして押し、知らせが出たら 0 に戻します
- JavaScript を止めた試験は、Playwright の `javaScriptEnabled(false)` の文脈で行います
- axe は、S7 の 5 つの状態と S2 の 4 つの知らせと目印で動かし、違反が 0 件であることを確かめます。幅は 1,280 と 768 ピクセルです
- 0 時の区切りの試験（`PhoneOrderMidnightTest`）は、U7 の `ClockedScreenTestApp` と `AdjustableClock` を使い、HTTP の送りで確かめます（RD63）
- jar の確かめ（`PackagedJarIT`）は、`bouquet.test.jar` の jar を読みます。jar は `verify` の途中で作られるので、2 つ目のコマンドで動きます
- U5 から U7 の画面の試験は、書き換えずに同じコマンドの外で動かします（`bouquet:verify`）

## 速さの測り方

S7 と受け付けの速さ、画面での確かめの速さ、同時の利用は、次のコマンドで測ります。時間がかかり、PC のほかの作業で結果が変わるので、ふだんの検査とは分けます。

```bash
npx gulp bouquet:perf
```

- データは試験用のフォルダーに作り、`apps/bouquet/var/` には触れません
- S7 と受け付けの速さは `PhoneOrderSpeedPerf`（[Q9](code-generation-decisions.md)）。花材 100 種類、「出す」の花束 50 種類、受注 1,000 件（うち電話 100 件）、上限いっぱいの入力、構成が 10 行の花束で測ります
- 受け付けの placed は、Playwright の `request.timing()` で、303 の答えまでと S2 の答えまでを分けて記録します（PD34）
- 同時の利用は `ConcurrentUsePerf.servesEightPeople`、S2 と S3 は `OrderDeskSpeedPerf` と `ScreenSpeedPerf` です（電話の受注を 1 割混ぜたデータ）
- 結果は `apps/bouquet/target/perf` に、PC の CPU、メモリー、ブラウザーの版と一緒に残ります
- 合格の基準は、[速さの設計](../nfr-design/performance-design.md)の PD32 から PD36 と、[規模の設計](../nfr-design/scalability-design.md)の SC19 のとおりです。S7 と受け付けは 20 回のうち 19 回以上が 2 秒以内、画面での確かめは 0.2 秒以内、同時利用は 95% 以上が 2 秒以内で故障は 0 件です
- 基準に届かなければ、計画の止まる条件のとおり止まって伝えます

## 試験の数の目安

| 部品 | shared と Ordering と記録 | S7 と S2 の受け付け | 画面 |
| :--- | ---: | ---: | ---: |
| `shared.SubmissionKeys`（作り方、形の確かめ） | 約 8 | | |
| `OrderChannel.PHONE`（保存、読み出し、送り直し、同時、壊したとき） | 約 6 | | |
| `OrderNumbers.isWellFormed`（境目の値） | 約 11 | | |
| 記録の経路（`PlacementLogTest` の足す試験、WEB の行） | 約 8 | | |
| 記録の花材の番号（部品の試験、画面からの見張り） | 約 7 | | |
| S7 を開く | | 約 8 | |
| S7 と C2 の決まりの比べ（属性、入力の例の表、記号） | | 約 5 | |
| 印の確かめ（7 つの値 × 3 つの操作） | | 約 4 | |
| 確認と戻る操作 | | 約 13 | |
| 受け付け（7 つの結果、経路、記録、個人情報、入り口） | | 約 15 | |
| S2 の知らせと目印（`PhoneOrderNoticeTest`、`PhoneOrderDeskTest`） | | 約 13 | |
| 0 時の区切り | | 約 2 | |
| 履歴とアドレスの値、全画面用の動きのファイルの見張り | | | 約 6 |
| S7 の流れ（キーボード、画面での確かめ、保存していない入力、送り直し、読めない S2、JavaScript なし） | | | 約 12 |
| 使いやすさ（axe、2 つの幅、200%）と通しの流れ | | | 約 7 |
| 起動し直し、作り直し、jar の確かめ | 約 5 | | |

合わせて約 130 件です。ほかに、今の試験を 9 件書き直します（計画の「書き直す試験」）。速さの測りは、ここに数えません。

## カバレッジの目標

- 全体の行カバレッジは 80% 以上、各部品の `domain` は 90% 以上です。U8 は Ordering の業務の規則を足さないので、90% の対象は変わりません（NFR12.17）
- S7 の受け付け、`PhoneOrderNotice`、`PhoneOrderKeyCheck`、`OrderNumbers`、`shared.SubmissionKeys`、`LogValues` の足す方法は、全体の 80% の対象です
- 下限はアプリ全体に対するもので、すべての試験を動かす `npx gulp bouquet:verify` と、最後の Build and Test で確かめます。U8 の印だけのコマンドでは判定しません
- 画面の JavaScript は対象に入りません。履歴、アドレスの値を除くこと、選び方の覚え直しは、画面の試験で確かめます
- 下限は変えません。届かないときは試験を足すか、止まって伝えます

## 本物を使うものと、置き換えるもの

| 対象 | 扱い |
| :--- | :--- |
| 受注番号の形、submissionKey の形 | 置き換えなし。文字を渡して答えを見る |
| Ordering | 本物。`EntryTestApp` の組み立てで呼ぶ |
| 時計 | Ordering の試験は決まった日時を渡す。入り口の試験は `countedClock` と `EntryTestApp.at`。0 時の区切りは `AdjustableClock`。かかった時間は `SteppedMonotonicClock` |
| 保存先 | 本物の H2 のファイル |
| 故障 | 今の壊せる部品（`BreakableOrders` の `BROKEN`、`DELAY`、`LIST_BROKEN`、`FIND_BROKEN`、`BreakableCatalog` の `LIST_BROKEN`、`GET_BROKEN`）。新しい壊せる部品は作らない（RD61） |
| 同時の送り | 試験の中で、同じ印の確定を別の処理から同時に送る（`CountDownLatch` でそろえる） |
| 記録 | 部品の試験は記録の取り込み（`ListAppender`）、入り口の試験は記録のファイルで、行の数と中身を見る |
| スタッフ | `EntryTestApp.registerStaff` で登録し、`EntryClient.login` でログインする |

## 試験のデータ

- 届け先、注文者、メッセージ、スタッフのログイン名と表示する名前は、架空のものだけを使います
- パスワードは、試験のたびに `TestPasswords.random` で作り、ファイルに書きません
- 機能の設計の例（今日が 12/19、バラ（赤）5 本の花束「赤いバラの花束」、届け日 12/22 と 12/21）は、`EntryTestApp.at` で日時を決めて、表の値をそのまま使います
- 入力の決まりの値は、U4 の入力の例の表（`src/test/resources/ordering/order-input-examples.json`）をそのまま使い、S7 のために足しません
- 境目には、受注番号の 3 桁、4 桁、9 桁、10 桁、余分な 0、submissionKey の 31 桁、32 桁、33 桁、日本時間の 23:59:59 と 0:00:00、年末を入れます
- 記録とアドレスに漏れないことの試験には、目印になる架空の名前、住所、電話番号、メールアドレス、メッセージを使い、記録のファイル、移る先のアドレス、画面の履歴を探します
- 名前とメッセージには、`<script>`、`"`、SQL の形の文字、上限いっぱいの長さを使います
- 試験ごとに新しい一時のフォルダーに H2 のファイルを作り、終わったら消します。`apps/bouquet/var/` には触れません
- 待ち受ける番号は、空いているものを使います

## 失敗の記録

Red の Step では、動かしたコマンドと、失敗した試験の名前と理由を残します。コンパイルできないだけの失敗は、失敗とみなしません。足りないメソッドを空で作るか、列挙の値は `valueOf` で読んで、試験の中身で失敗することを確かめます。今の動きを書き留める試験（計画の Step 3）と見張りの試験（Step 14、31 の一部、38）は書いた時点で通るので、比べる値を一度変えて失敗することを確かめてから戻します。
