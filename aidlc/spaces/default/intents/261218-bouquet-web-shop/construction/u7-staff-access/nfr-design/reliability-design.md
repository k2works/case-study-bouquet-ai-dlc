# 確かさの設計：U7 スタッフの入り口

[確かさの要件](../nfr-requirements/reliability-requirements.md)（NFR3.21 から NFR3.24、NFR9.21、NFR9.22、NFR10.10、NFR10.11、NFR12.16、NFR13.11、NFR14.11）をどう満たすかを決めます。

- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。
- [U1 の RD1](../../u1-walking-skeleton/nfr-design/reliability-design.md) から [U5 の RD40 から RD46](../../u5-order-desk/nfr-design/reliability-design.md) までは、そのまま続きます。番号はその続きです。

## RD47 時間切れのときの片付け（BR34.2、BR34.10）

| 片付けるもの | 受け持つ部品 | いつ |
| :--- | :--- | :--- |
| ログイン中の状態の行 | StaffAccess（`checkSession`、`checkExpiry`） | `expired` か `ended` を返す前に、同じ呼び出しの中で消す |
| 印のクッキー | 入り口（`StaffGateFilter`）と staffui の `SessionController` が `StaffCookies.end` を呼ぶ | 印が届いた要求にだけ（SD39） |
| S1 を開いたときの印のクッキーと預かった写真 | staffui の `LoginController.showLogin`。`checkSession` が `expired` か `notLoggedIn` を返し、印のクッキーが届いていれば、`StaffCookies.end` でクッキーを消し、`PendingPhotos.drop` で写真を捨てる（同じ staffui の中なので、公開の入り口を通さない） | `GET /staff/login` のとき（BR34.8、W44 の 3） |
| 預かった写真 | staffui の公開の入り口（仮に `EndedSessions.forget(sessionId)`）。中で `PendingPhotos.drop` を呼ぶ | 入り口と延ばさない確かめが、印が届いた要求で `expired`、`ended`、`notLoggedIn` を受けたとき（Q6） |

- 行を消すのに失敗したときは、例外のまま外へ出し、U1 の故障の画面（「もう一度お試しください」）にします。クッキーも写真も片付けません。次の要求で、もう一度片付けます
- 写真を捨てるのはメモリーの中のことなので、失敗しません

## RD48 再設定と停止のひとまとまり（NFR3.21）

- `StaffAccess.resetPassword` と `disableStaff` は `@Transactional` にし、スタッフの書き換えと、その人のログイン中の状態の削除を 1 つのひとまとまりで行います（Q11）
- 管理用のコマンドの組み立て（`CommandConfiguration`）には、今は保存のひとまとまりの仕組みがなく、`@Transactional` が効きません。`ResetConfiguration` と同じく、`@EnableTransactionManagement` と `DataSourceTransactionManager` の Bean を足します（Q14）。どちらも今使っている Spring の部品で、新しいライブラリは要りません
- 試験は、コマンドと同じ組み立てで行います。`CommandConfiguration` を取り込み、ログイン中の状態の保存先だけを、削除で失敗する試験用のもの（今の `Breakable…` と同じ形）に差し替えた組み立てを `StaffSeed.open(varDir, …)` で開き、スタッフのパスワードと利用の状態とログイン中の状態が、どれも元のままであることを確かめます。アプリ全体の組み立ての試験だけでは、この誤りを見つけられないためです

## RD49 起動し直したとき（NFR3.22、NFR13.11）

- 登録、再設定、停止は保存先に書くので、起動し直しても残ります
- 失敗の数（SC17）と名前の鍵の値の鍵（SD36）はメモリーにだけあるので、起動し直すと空から始まります。ログイン中の状態の行は、起動のときに全員分を消します（U1 の SD3 のまま）
- データの作り直し（`reset`）のあとも、`register-staff` で登録してログインできます。作り直しは表の形を変えないので、手順は U1 のままです

## RD50 ログインの区切りの中の故障（NFR3.23）

- 区切りの中で、ログイン中の状態の保存に失敗したら、例外のまま区切りを出て、`loggedIn` を返しません。失敗の数を捨てるのは、保存に成功したあとにします
- 24 時間の片付けと、ログイン中の状態の作成は、`TransactionTemplate`（Spring の標準。`StaffAccess` が受け取る `PlatformTransactionManager` から作る）で、区切りの中の書き込みだけを 1 つのひとまとまりにします。片付けだけが残ることはありません（Q15）
- `login` 全体には `@Transactional` を付けません。付けると、パスワードの計算の間も保存先とのつなぎを持ち、U1 の SD2（読む、計算する、書く、の順に分ける）に反するためです
- `PlatformTransactionManager` は、アプリの組み立てでは Spring Boot がもとから用意し、コマンドの組み立てでは Q14 で足すものを使います
- 鍵が 2 秒で取れないときも故障として扱います（Q1）。失敗の数は変えません

## RD51 延びることの確かめ（NFR3.24）

- 入り口を通ったすべての答え（一部の入れ替え、画面の入れ替え、写真の受け取り、「続けて使う」）に、残りの時間のヘッダーが付きます（SD38）。`app.js` は、`fetch` を送る共通の場所（今の `fetch` の呼び出しを包む関数）で、答えのヘッダーを読み、終わる時刻を数え直します
- 写真の受け取りは、今は別の `fetch` なので、同じ読み取りを通します
- 4 つの操作のそれぞれで延びることを、時刻を進める画面の試験（RD53）で確かめます

## RD52 知らせの窓と、ほかの窓（NFR9.21、BR34.4）

- 知らせの窓は、共通の部品に置いた `dialog`（`role="alertdialog"`）で、S2 から S6 に入れます（Q9）
- 開くときは `showModal` で、ほかの窓が開いていても前に出ます。今の Tab を回す仕組みは最後に開いた `dialog` を対象にするので、知らせの窓の中だけを回ります
- 開く前に、操作の場所にあった要素を覚えておき、閉じたらそこに戻します。覚えた要素がなくなっていれば、`main` に戻します
- Esc（`cancel` の出来事）は、既定の閉じ方を止め、「続けて使う」と同じ処理にします
- 「ログアウトする」は、SD39 の `fetch` のログアウトを使います

## RD53 時刻を進める画面の試験の土台（NFR1.23、NFR1.24、NFR3.24、NFR8.13、TSD-14）

| 項目 | 決めたこと |
| :--- | :--- |
| 進められる時計 | 試験のコードにだけ置く `AdjustableClock`（仮。`java.time.Clock` を継ぎ、`advance(Duration)` を持つ） |
| 起動の形 | `EntryTestApp` と同じ形の `ClockedScreenTestApp`（仮。`@SpringBootTest`、RANDOM_PORT）。試験用の設定で、`JapanClock` を `AdjustableClock` から作るものに差し替える（Q12） |
| ブラウザー | Playwright の `page.clock()` を、受け取る側の時計と同じ時刻から始め、同じだけ進める |
| 本番の jar | 何も足さない。アドレスの一覧の検査で、時刻に関わるアドレスがないことを確かめる |

`EntryTestApp` そのものは変えません。ほかの入り口の試験の時刻が、試験の順で変わらないようにするためです。

## RD54 JavaScript が動かないとき、保存場所が使えないとき（NFR10.10、NFR10.11、BR34.6）

- JavaScript が動かないときは、知らせの窓を開かず、ログアウトはふつうのフォームの送りのままです。30 分を過ぎた次の操作で、入り口が `/staff/login?reason=expired` に移します
- 保存場所の読み書きは、すべて `try` で包みます。使えなければ、何も示さず、タブごとに終わる時刻を数えます。使っていないタブの時計が鳴っても、延ばさない確かめで `active` を受ければ何もしないので、使っているタブの状態を終わらせません
- 知らせの窓は、スタッフの画面の幅 1,280 ピクセルで、横に動かさずに見える幅にします

## RD55 業務の規則の置き場所（NFR12.16）

- 失敗の数え方、止める判断、30 分と延ばさない確かめの判断は `staffaccess.domain` に置き、行カバレッジ 90% の対象にします
- 名前ごとの区切り、失敗の数の入れ物、名前の鍵の値は `staffaccess.application` に置きます
- どの関数も、分岐の複雑さを 10 以下にします。止める判断と 0 に戻す判断は、別の関数にします

## RD56 日付をまたぐとき（NFR14.11）

- 15 分と 30 分は、`OffsetDateTime`（日本時間）の `plus` で足し、日付の境目を特別に扱いません
- 業務の規則の試験で、23:50 の 5 回目と 0:05 の試み、23:45 の最後の操作と 0:15 の確かめを、12 月 31 日と 2 月 28 日（うるう年でない年）でも確かめます

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | RD47 に、S1 を開いたときの `LoginController` の片付けを足した | 見直し（review-01）の指摘 4 |
| 2026-12-24 | RD48 に、`CommandConfiguration` に保存のひとまとまりの仕組みを足すことと、コマンドと同じ組み立てで試験することを書いた | 見直し（review-01）の指摘 2 |
| 2026-12-24 | RD50 に、区切りの中の書き込みだけを `TransactionTemplate` でひとまとまりにすることを書いた | 見直し（review-01）の指摘 2 |
