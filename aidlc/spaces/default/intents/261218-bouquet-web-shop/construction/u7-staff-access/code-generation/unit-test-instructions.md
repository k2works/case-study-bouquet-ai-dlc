# 試験の動かし方：U7 スタッフの入り口

## 道具

U1 で整えたものをそのまま使います。

- JUnit 6、AssertJ、Spring Boot の試験の部品
- 本物の H2 のファイル
- Playwright の Java 版（`page.clock()` を含む）と axe
- ArchUnit、JaCoCo

足すものはありません。失敗の数の入れ物、名前ごとの鍵、名前の鍵の値は、Java の標準（`ConcurrentHashMap`、`ReentrantLock`、`javax.crypto.Mac`）で作ります（TSD-13）。

要るものは、JDK 25、Maven、Chrome、Edge です。U7 で足すか書き直す試験には、JUnit の印 `u7` を付けます（[Q1](code-generation-decisions.md)）。U1 から U6 の試験を書き直したときは、元の印も残します。

Java の処理は、内部の通信に使う一時ファイルを `-Djdk.net.unixdomain.tmpdir` の場所に作ります。`apps/bouquet/pom.xml` の surefire と failsafe の `argLine` に、`apps/bouquet/target` を指す設定がすでにあるので、下のコマンドに足す必要はありません。

## 動かすコマンド

リポジトリの最上位で動かします。

業務の規則、StaffAccess の操作と保存先、コマンド、入り口と受け付けの試験：

```bash
mvn -B -ntp -f apps/bouquet/pom.xml test -Dgroups=u7
```

画面の試験まで（Chrome と Edge の両方で動かす）：

```bash
mvn -B -ntp -f apps/bouquet/pom.xml verify -Dgroups=u7 -Djacoco.skip=true "-Djacoco.argLine="
```

1 つの試験だけを動かすとき（Red と Green の確かめ。クラスの名前を替える）：

```bash
mvn -B -ntp -f apps/bouquet/pom.xml test -Dgroups=u7 -Dtest=LoginFailureTest
```

最初の Step で、絞って動かせることを確かめる試験：

```bash
mvn -B -ntp -f apps/bouquet/pom.xml test -Dgroups=u7 -Dtest=StaffAccessTest
```

2 つ目のコマンドでは、カバレッジを測りません。下限はアプリ全体に対するもので、U7 の試験だけでは正しく比べられないためです。下限は、すべての試験を動かす `npx gulp bouquet:verify` で、段階の終わりごとに確かめます。

## 画面の試験

- 本番と同じ jar を起動する画面の試験（`*IT`。`RunningApp`）は、時刻を進めません。今のまま Chrome と Edge を 1 つずつ動かし、どちらかが入っていなければ失敗にします（飛ばしません）
- 時刻を進める画面の試験（`SessionTimeoutScreenIT`）は、試験の中で起動したアプリ（`ClockedScreenTestApp`。`@SpringBootTest`）を使います。`JapanClock` のもとの時計を、試験のコードにだけある `AdjustableClock` に差し替えます。ブラウザーは `page.clock()` で、受け取る側の時計と同じ時刻から始め、同じだけ進めます（RD53、TSD-14、[Q7](code-generation-decisions.md)）
- 本番の jar には、時刻を進める設定、アドレス、引数を作りません。アドレスの一覧の検査で確かめます（計画の Step 33）
- タブどうしの試験は、同じブラウザーの中の 2 つのページで行います
- 延ばさない確かめの答えがない状態は、Playwright の `route` で `/staff/session/expiry` への GET を止めるか、500 を返して起こします
- JavaScript を止めた状態は、ブラウザーの設定でスクリプトを止めて作ります。保存場所が使えない状態は、ページを開く前に `localStorage` の読み書きが例外になるスクリプトを入れて作ります
- axe は、知らせの窓を開いた S2 から S6 と、S1 の 3 つの文の状態で動かし、違反が 0 件であることを確かめます。幅は 1,280 ピクセルです
- U5 と U6 の画面の試験は、書き換えずに同じコマンドで動かします

## 速さの測り方

速さ、かかる時間の差、同時利用は、次のコマンドで測ります。時間がかかり、PC のほかの作業で結果が変わるので、ふだんの検査とは分けます。

```bash
npx gulp bouquet:perf
```

- データは試験用のフォルダーに作り、`apps/bouquet/var/` には触れません
- ログインの結果（`ScreenSpeedPerf`、NFR1.21）とかかる時間の差（`ConcurrentUsePerf`、NFR5.7、U1 の NFR5.4）では、1 つの名前で 15 分の間に 4 回までしか誤らないように、合わない場合は回ごとに違う名前を使います。登録のある名前と利用を止めた人は、`StaffSeed.registerMany` と `disable` で先に 25 人ずつ入れます。止めている場合は、先に 5 回誤った名前で 20 回測ります（[Q10](code-generation-decisions.md) から [Q12](code-generation-decisions.md)）
- 知らせの窓と S1 に移るまでの時間（NFR1.23、NFR1.24）は、`SessionTimeoutScreenIT` の土台で測ります。表のタブで測ります（PD30）
- 区切りの中の時間（NFR1.22）は、保存先の試験の組み立てで測り、ふだんの検査に入れます
- 結果は `apps/bouquet/target/perf` に、PC の CPU、メモリー、ブラウザーの版と一緒に残ります
- 合格の基準は、[速さの設計](../nfr-design/performance-design.md)の PD28 から PD31、[安全の設計](../nfr-design/security-design.md)の SD41、[規模の設計](../nfr-design/scalability-design.md)の SC16 のとおりです。ログインの結果は 20 回のうち 19 回以上が 2 秒以内、かかる時間の差は短いほうの 20% 以内、同時利用は 95% 以上が 2 秒以内で故障は 0 件です
- 基準に届かなければ、計画の止まる条件のとおり止まって伝えます

## 試験の数の目安

| 部品 | 業務の規則 | 操作、保存先、コマンド、受け付け | 画面 |
| :--- | ---: | ---: | ---: |
| `LoginFailure`（止める判断、0 に戻す、時刻の取り方、日付をまたぐ） | 約 20 | | |
| `SessionTimeout`（30 分、残りの時間、24 時間、日付をまたぐ） | 約 15 | | |
| `LoginFailures`（区切り、鍵を捨てる順、片付け、上限、名前の鍵の値） | 約 5 | 約 10 | |
| 保存先（24 時間の片付け、人ごとの削除、再設定、停止） | | 約 8 | |
| `login`、`checkSession`、`checkExpiry`、記録 | | 約 22 | |
| 再設定、停止、同じ名前の登録、コマンド、ひとまとまり | | 約 15 | |
| 入り口、延ばさない確かめ、「続けて使う」、S1、ログアウト | | 約 35 | |
| 画面（知らせの窓、延びること、時間切れ、答えがないとき、タブどうし、JavaScript なし、保存場所なし、axe、通しの流れ） | | | 約 30 |

合わせて約 160 件です。ほかに、今の試験を 7 件書き直します（計画の「書き直す試験」）。速さの測りは、ここに数えません。

## カバレッジの目標

- 全体の行カバレッジは 80% 以上、`staffaccess` を含む各部品の `domain` は 90% 以上です。`LoginFailure` と `SessionTimeout` は 90% の対象に入ります（NFR12.16）
- 下限はアプリ全体に対するもので、すべての試験を動かす `npx gulp bouquet:verify` と、最後の Build and Test で確かめます。U7 の印だけのコマンドでは判定しません
- 画面の JavaScript は対象に入りません。時計、知らせの窓、タブどうしの動きは、画面の試験で確かめます
- 下限は変えません。届かないときは試験を足すか、止まって伝えます

## 本物を使うものと、置き換えるもの

| 対象 | 扱い |
| :--- | :--- |
| 業務の規則（`domain`） | 置き換えなし。時刻を渡して答えを見る |
| 時計 | 業務の規則と StaffAccess の試験は、決まった日時を渡す。入り口の試験は `countedClock`（`EntryTestApp`）。時刻を進める画面の試験は `AdjustableClock` と `page.clock()` |
| 保存先 | 本物の H2 のファイル |
| 保存のひとまとまり | 再設定と停止は、`CommandConfiguration` と同じ組み立てで確かめる。ログインは、アプリと同じ組み立てで確かめる（RD48、RD50） |
| 故障 | ログイン中の状態の保存と削除で失敗する試験用の保存先（今の `Breakable…` と同じ形）で起こす |
| 同時の試み | 試験の中で、同じ名前の試みを別の処理から同時に送る（`CountDownLatch` でそろえる） |
| 答えが届かない | 画面の試験で、ブラウザーの側の通信を止める |
| 端末 | コマンドの試験は `FakeTerminal` |
| 記録 | 試験の記録の取り込み（U1 の試験と同じ）で、行の数と中身を見る |

## 試験のデータ

- ログイン名、表示する名前は、架空のものだけを使います
- パスワードは、試験のたびに `TestPasswords.random` で作り、ファイルに書きません
- 機能の設計の例（BR33.1 の 5 回目より前の時刻を持つ試み、AC5.1.4、AC5.1.5、AC5.1.7 の時刻）は、表の値をそのまま使います
- 境目には、ちょうどと 1 秒前、日本時間の 0 時、月末、年末、2 月 28 日（うるう年でない年）を入れます
- 記録と保存場所に漏れないことの試験には、目印になる架空の名前、パスワード、印を使い、記録のファイル、保存場所、コマンドの出力を探します
- 理由の値と名前には、スクリプトの形の文字、SQL の形の文字、1,000 文字を使います
- 試験ごとに新しい一時のフォルダーに H2 のファイルを作り、終わったら消します。`apps/bouquet/var/` には触れません
- 待ち受ける番号は、空いているものを使います

## 失敗の記録

Red の Step では、動かしたコマンドと、失敗した試験の名前と理由を残します。コンパイルできないだけの失敗は、失敗とみなしません。足りないメソッドを空で作り、試験の中身で失敗することを確かめます。
