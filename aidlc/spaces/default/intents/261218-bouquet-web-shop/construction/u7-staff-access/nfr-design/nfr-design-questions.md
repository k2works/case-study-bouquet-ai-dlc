# 非機能の設計（U7 スタッフの入り口）：質問

[非機能の要件](../nfr-requirements/)（NFR1.21 から NFR14.11）を、どの作りで満たすかを決めます。要件と機能の設計（W38 から W45、BR33.1 から BR37.1）で決まっていることは質問しません。

今のコード（`bolt/u7-staff-access`）を読んで、次のことを確かめました。

- `StaffGateFilter` は、公開のアドレス（`PublicAddresses`。今は S1、故障の画面、`/assets/**`）でなければ `checkSession` を呼び、`active` でなければ 303 で `/staff/login` に移します。クッキーは消していません
- `staff_session` の表は、`session_hash`、`login_name`（`staff_account` を指す）、`last_operated_at`（秒まで）を持ちます。表の形は変えません
- `JapanClock.now()` は秒までに切り捨てます。`EntryTestApp` は、`JapanClock` を試験用のものに差し替えています
- 全画面用の動きのファイル（`app.js`）は、`fetch` の答えを 10 秒まで待ちます（`ANSWER_WAIT_MILLIS`）。写真の受け取りは、`X-XSRF-TOKEN` の見出しで操作の確かめの値を送ります
- 共通の部品（`common/parts.html`）に、スタッフ用の上の帯（`staffBar`）と確認の窓（`confirmDialog`）があります
- 動作の記録（`OperationLog`）は、操作の名前と種類を決まった形で書く方法を、場面ごとに持っています

依頼者は「最終承認まで全部1で進めて。push とマージはしない」（記録の番号 d7787c0d）と指示しています。そのため、どの質問も、おすすめの案を A に置き、A を選びました。新しいライブラリ、有料のサービス、表の形の変更、元に戻せない操作、データの作り直しが要る案は、A に置いていません。

## Q1. [アーキテクト] 名前ごとの区切りの作り方（NFR7.29、NFR1.22、NFR2.19）

A. 名前ごとの鍵（`ReentrantLock`）を、名前の鍵の値（Q3）から引く入れ物（`ConcurrentHashMap`）に置く
   - 鍵を取ったあとに、入れ物がまだ同じ鍵を指しているかを確かめ、違えば取り直す（片付けで鍵を捨てたときに、同じ名前に 2 つの鍵ができないようにする）
   - 鍵は 2 秒まで待つ。取れなければ故障として扱い、S1 に「もう一度お試しください」を示す（U1 の BR9.2）
   - ほかの名前は別の鍵なので待たない
   - 失敗の数がなく、だれも鍵を持っていない名前の鍵は、片付け（Q2）のときに捨てる
B. 入れ物を 64 に分けた鍵にする。違う名前が同じ鍵に当たると待つことがあり、機能の設計の「ほかの名前は待たない」と違う
C. アプリ全体で 1 つの鍵にする。3 人が同時にログインすると順に待つ
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q2. [アーキテクト] 失敗の数の入れ物と片付け（NFR2.20）

A. 失敗の数は `ConcurrentHashMap` に置き、名前の区切りの中でだけ読み書きする。片付けは、ログインの試みのたびに、区切りに入る前に、入れ物を 1 回なめて、最後の失敗から 15 分を過ぎたものを捨てる（10,000 件をなめても 1 ミリ秒ほど）。上限に届いたときの捨てる順は NFR2.20 のとおりで、止めていない名前のうちいちばん古いものを、なめて探す
B. 片付けを、決まった間隔で動く別の処理にする。動く処理が 1 つ増える
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q3. [セキュリティ] 名前の鍵の値の作り方（NFR5.8、NFR2.20）

要件は、名前から作った SHA-256 の値を鍵にするとしています。メモリーの写しを読まれたとき、よく使う名前は、SHA-256 の値から当てられます。どうしますか？

A. アプリの起動のときに安全な乱数で作る 32 バイトの値を鍵にした HMAC-SHA256（Java の標準の `Mac`）で作る。値は SHA-256 と同じ 32 バイトで、起動のたびに変わるので、メモリーの写しから名前を当てられない。鍵の値はどこにも書かない
B. SHA-256 だけにする
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q4. [アーキテクト] 延ばさない確かめと「続けて使う」のアドレスと答えの形（BR34.8、NFR7.32）

A. 次のとおりにする
   - 延ばさない確かめ：`GET /staff/session/expiry`。公開のアドレスの一覧（`PublicAddresses`）に足す、ただ 1 つの例外。答えは JSON で、`{"state":"active","remainingMillis":…}`、`{"state":"ended"}`、`{"state":"notLoggedIn"}` のどれか。状態は 200、`Cache-Control: no-store`
   - 「続けて使う」：`GET /staff/session`。入り口を通る（延びる）。答えは 204 で、残りの時間はヘッダー（Q5）で返す
   - どちらも、画面の内容、名前、印を返さない
B. 延ばさない確かめを、入り口の中の特別な扱いにする。入り口が 2 通りの動きを持ち、読みにくくなる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q5. [アーキテクト] 残りの時間の渡し方（BR34.5、NFR3.24）

A. `StaffGateFilter` が `active` のときに、次の処理に渡す前に、答えのヘッダー `Bouquet-Session-Remaining`（ミリ秒の整数）を付ける。値は `expiresAt − now`（どちらも入り口が読んだ同じ時刻）。画面をまるごと返すときは、`StaffScreenAdvice` が同じ値をひな型に渡し、共通の `head` に `<meta name="bouquet-session-remaining">` として入れる。`app.js` は、`fetch` の答えはヘッダーを、画面を開いたときは `meta` を読む
B. 画面ごとのひな型に値を置く
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q6. [アーキテクト] 時間切れのときの片付けの受け持ち（BR34.2、BR34.10）

A. 次のとおりにする
   - 入り口が `expired` か `notLoggedIn` を受け、印のクッキーが届いていれば、`StaffCookies.end` でクッキーを消し、staffui の公開の部品（仮に `EndedSessions`）にその印を渡して、預かった写真を捨てさせる
   - 移る先は、`expired` なら `/staff/login?reason=expired`、`notLoggedIn` なら `/staff/login`
   - `EndedSessions` は、今の `PendingPhotos.drop` を呼ぶだけの公開の入り口にする。gateway は今も staffui に頼っているので、部品どうしの新しい矢印はない
B. 写真を捨てることを、次のログインのときだけにする
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q7. [アーキテクト] ブラウザーの保存場所の名前と値の形（BR34.5、BR34.9、NFR5.8）

A. 次の 2 つの名前だけを使う
   - `bouquet.session.endsAt`：終わる時刻（ブラウザーの時刻のミリ秒の整数）。いちばん遅い値だけを書く
   - `bouquet.session.ended`：`{"reason":"expired"|"none","at":<ミリ秒>,"nonce":<crypto.randomUUID()>}`
   - 読み書きは `try` で包み、使えなければ何もせずタブごとに数える（NFR10.11）
B. 1 つの名前に、まとめて JSON で書く。書き換えの知らせで、どちらが変わったかを見分ける処理が要る
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q8. [デザイン] 画面の時計の作り方と、裏に回ったタブ（NFR1.23、NFR1.24）

Chrome と Edge は、裏に回ったタブの時計（`setTimeout`）を、最大で 1 分ほど遅らせます。どうしますか？

A. 次のとおりにする
   - 時計は `setTimeout` を 1 つだけ持ち、次の区切り（2 分前か、終わる時刻）までの時間で仕掛け直す。終わる時刻が変わるたびに仕掛け直す
   - 時計が鳴ったときと、タブが表に出たとき（`visibilitychange`）に、今の時刻と終わる時刻を比べて、すべきこと（窓を開く、確かめる）をする
   - 裏に回ったタブだけが残っているときは、確かめが最大で 1 分ほど遅れる。NFR1.23 と NFR1.24 は、表のタブで測る。このことを性能の設計に書く
B. 1 秒ごとに比べる時計にする。裏に回ったタブでは同じに遅れ、表のタブでは無駄に動く
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q9. [デザイン] 知らせの窓の置き場所（BR34.4、NFR9.21）

A. 共通の部品（`common/parts.html`）に、知らせの窓（`dialog`、`role="alertdialog"`、`aria-labelledby` と `aria-describedby`）を足し、スタッフ用の上の帯（`staffBar`）と一緒に、S2 から S6 のすべての画面に入れる。ふだんは閉じておき、`app.js` が `showModal` で開く。JavaScript が動かないときは開かない
B. 窓を `app.js` が作って足す。ひな型の検査（axe、Thymeleaf の書き方の検査）で見えにくくなる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q10. [アーキテクト] ログアウトを `fetch` で送る方法（BR34.9、NFR7.33）

A. `app.js` が、ログアウトのフォームの送りを止め、同じアドレスに `fetch` の POST を送る。操作の確かめの値は、写真の受け取りと同じく `X-XSRF-TOKEN` の見出しで送る。答えが S1 への移動なら「終わった」を書き、離れる前の確認を出さずに S1 を開く。答えが届かないか、決まった答えでなければ、フォームをそのまま送り直す（JavaScript が動かないときと同じ）
B. ログアウトをふつうのフォームの送りのままにし、「終わった」を書かない。ほかのタブに伝わらない
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q11. [アーキテクト] 管理用のコマンドの作り方（BR36.1 から BR36.4、NFR3.21、NFR7.34）

A. 次のとおりにする
   - `BouquetApplication` の分かれ道に、`reset-password` と `disable-staff` を足す。どちらも、今の `RegisterStaffCommand` と同じく、`Terminal`（見せない入力）、起動中のアプリの確かめ（データのファイルの鍵）、`OperationLog` を使う
   - `resetPassword` と `disableStaff` は、スタッフの書き換えと、その人のログイン中の状態の削除を、1 つのひとまとまり（`@Transactional`）で行う
   - `registerStaff` は、同じ名前を先に探して `alreadyExists` にする。同時に登録されたときは、保存先の重なりの誤り（主キー）を受け止めて `alreadyExists` にする
B. 再設定と停止を 1 つのコマンドにまとめ、どちらをするかを尋ねる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q12. [テスト] 時刻を進める画面の試験の土台（NFR1.23、NFR1.24、NFR3.24、NFR8.13、TSD-14）

A. 試験のコードに、進められる時計（仮に `AdjustableClock`。`java.time.Clock` を継ぐ）と、それを `JapanClock` に渡す試験用の設定を置き、`EntryTestApp` と同じ形で起動する土台（仮に `ClockedScreenTestApp`）を作る。Playwright は、その番号の画面を開く。ブラウザーの時刻は `page.clock()` で、受け取る側と同じだけ進める。本番の jar には何も足さない
B. `EntryTestApp` そのものの時計を進められるようにする。ほかの入り口の試験の時刻が、試験の順で変わるおそれがある
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q13. [テスト] 測りのデータに、先に登録するスタッフ（NFR5.7、NFR1.21。要件の Q12）

A. 試験用の `StaffSeed` に、架空のスタッフを番号付きでまとめて登録する方法と、利用を止めた状態で登録する方法を足す。登録は、アプリを起動する前に、データのファイルを開いた `StaffAccess` で行う（今の `StaffSeed.register` と同じ）。利用を止めるのも、同じく `StaffAccess` で行う。パスワードは `TestPasswords.random` で作り、ファイルに書かない
B. 起動したアプリに、コマンドで 1 人ずつ登録する。コマンドはアプリを止めて動かすので、試験の中で何度も起動し直すことになる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## 見直し（review-01）で足した質問

見直しで、管理用のコマンドの組み立てに保存のひとまとまりの仕組みがないこと、ログインの区切りの中の書き込みをまとめる作り方、失敗の数と鍵を捨てる順が決まっていないことが分かりました。どれも、今使っている Spring と Java の標準の部品で決められます。

## Q14. [アーキテクト] 管理用のコマンドで、保存のひとまとまりを効かせる方法（NFR3.21）

`CommandConfiguration` には `@EnableTransactionManagement` も `DataSourceTransactionManager` もないので、`@Transactional` を付けても効きません（`ResetConfiguration` には両方あります）。どうしますか？

A. `CommandConfiguration` に、`ResetConfiguration` と同じく `@EnableTransactionManagement` と `DataSourceTransactionManager` の Bean を足す。NFR3.21 の試験は、`CommandConfiguration` を取り込み、ログイン中の状態の保存先だけを失敗するものに差し替えた組み立てで行う
B. `resetPassword` と `disableStaff` を、1 つの SQL の文（スタッフの書き換えと削除を 1 回で）にする。H2 の書き方に頼り、保存先の部品の分け方が崩れる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q15. [アーキテクト] ログインの区切りの中の書き込みのまとめ方（NFR3.23、BR34.7）

A. `StaffAccess` が `PlatformTransactionManager` を受け取り、`TransactionTemplate`（Spring の標準）で、区切りの中の 24 時間の片付けとログイン中の状態の作成だけを 1 つのひとまとまりにする。パスワードの計算は区切りの外のままにし、`login` 全体には `@Transactional` を付けない（U1 の SD2）
B. `login` 全体に `@Transactional` を付ける。パスワードの計算の間も保存先とのつなぎを持ち、U1 の SD2 に反する
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q16. [アーキテクト] 区切りの外から失敗の数と鍵を捨てる方法（NFR2.20、NFR7.29）

A. 失敗の数は書き換えない値（`record`）にし、数を増やすときは区切りの中で新しい値に置き換える。区切りの外の片付けと追い出しは `failures.remove(key, 読んだ値)` で、読んだ値のままのときだけ消す。鍵は `tryLock()` で取れたときだけ、持ったまま `locks.remove(key, lock)` で消してから放す
B. 片付けと追い出しも、名前ごとに鍵を取ってから行う。10,000 件をなめるたびに鍵を取ることになり、NFR1.22 の時間を使う
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## あいまいさの確かめ

- Q1 の「2 秒まで待つ」は、NFR1.22 の「区切りの中は 100 ミリ秒以内」と矛盾しない。2 秒は、保存先が故障したときなどに区切りが長く止まったときの上限で、ふだんの待ちは前の区切りの中の時間（100 ミリ秒以内）だけである
- Q3 の HMAC-SHA256 は、要件の「名前から作った SHA-256 の値」を満たす（SHA-256 を使い、32 バイトで、名前そのものを持たない）。要件の文は変えず、作り方をここで決める
- Q4 の JSON の答えと、Q5 のヘッダーは、どちらも名前と印を含まない
- Q8 の「裏に回ったタブで最大 1 分ほど遅れる」は、NFR8.13 の「表のタブで 2 秒以内」を変えない。すべてのタブが裏に回ったときの遅れは、残る問題として書く

## 本人に聞くこと

ありません。どれも、最後の承認でまとめて確かめていただきます。

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | Q14 から Q16 を足した | 見直し（review-01）の指摘 2、3 |
