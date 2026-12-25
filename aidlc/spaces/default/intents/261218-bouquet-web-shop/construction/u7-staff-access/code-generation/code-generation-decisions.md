# コードの計画で決めたこと：U7 スタッフの入り口

依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、どの質問もおすすめ（A）を選びました。最後の承認で、まとめて見直せます。

このファイルは、計画を作るために決めたことの記録です。エンジンが計画の承認に使うファイル（`code-generation-questions.md`）とは別のものです。

新しいライブラリ、有料のサービス、表の形の変更、元に戻せない操作、データの作り直しが要る案は、A に置いていません。

## Q1 試験の印

U7 で足すか書き直す試験を、どう絞って動かせるようにしますか？

A. JUnit の印 `u7` を付ける。U1 から U6 の試験を書き直したときは、元の印（`u1`、`u3` など）も残す（おすすめ。U3 から U5 と同じ形で、[試験の動かし方](unit-test-instructions.md)のコマンドが 1 つの印で絞れる）
B. クラスの名前の決まりで絞る
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q2 CT9 の答えの形

機能の設計の「後のステージに引き継ぐこと」は、CT9 の `Session` に `expiresAt` を、StaffAccess に `checkExpiry` を足すとしています。

A. 次のとおりにする（おすすめ。機能の設計のとおりで、`LoginController` の `switch` は足した答えを漏らすとコンパイルで分かる）
   - `Session` に `expiresAt`（`OffsetDateTime`。最後に操作した日時 + 30 分）を足す。ログインの答えと `checkSession` の `Active` の両方で入る
   - `SessionCheck` に `Expired` を足す（`Active`、`Expired`、`NotLoggedIn`）
   - 延ばさない確かめの答えは、新しい型 `ExpiryCheck`（`Active(remaining)`、`Ended`、`NotLoggedIn`）
   - `LoginResult` に `Suspended` を足す（`LoggedIn`、`Rejected`、`Suspended`）
   - `RegistrationResult` に `AlreadyExists` を足す。再設定と停止の答えは、新しい型 `StaffChangeResult`（`Done`、`NotFound`、`InvalidInput`）
B. `SessionCheck.Active` にだけ `expiresAt` を足し、`Session` は変えない。ログインの答えから終わる時刻が読めない
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q3 業務の規則の型の名前（`staffaccess.domain`）

A. 次の 2 つにする（おすすめ。止める判断と 30 分の判断が別の型になり、どちらも時刻を引数で受けるので、時計なしで 90% の対象として確かめられる）
   - `LoginFailure`（`record`。数と最後の失敗の時刻）：`suspends(now)`、`expired(now)`（15 分を過ぎたか）、`next(now)`（数を 1 増やし、最後の失敗の時刻を今の値と now の遅いほうにする）、`first(now)`
   - `SessionTimeout`：`expiresAt(lastOperatedAt)`、`isExpired(lastOperatedAt, now)`、`remaining(lastOperatedAt, now)`、`isStale(lastOperatedAt, now)`（24 時間）。30 分と 24 時間と 15 分の長さは、ここと `LoginFailure` の定数にだけ書く
B. 1 つの型 `LoginPolicy` にまとめる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q4 名前ごとの区切りと入れ物の置き場所

A. `staffaccess.application` に `LoginFailures`（パッケージの中だけ）を作り、名前の鍵の値（SD36）、名前ごとの鍵（SC16）、失敗の数の入れ物（SC17）、片付けと上限の追い出しを持たせる。`StaffAccess.login` は、`LoginFailures` の「区切りの中で行う」窓口に、区切りの中の処理を渡す（おすすめ。`login` の分岐を 10 以下に保てる。NFR12.16）
B. すべてを `StaffAccess` に置く。`login` の複雑度が 10 を超えるおそれがある
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q5 管理用のコマンドの動かし方

A. 引数は `reset-password` と `disable-staff` にし、ログイン名は `register-staff` と同じく端末から受け取る（引数で受けない）。運用の手順として、`ops/scripts/bouquet.js` に `bouquet:staff-password` と `bouquet:staff-disable` の 2 つのタスクを、今の `bouquet:staff` と同じ形（`buildAndRun`）で足し、手順書とタスクの一覧に書く（おすすめ。手順書にない独自の動かし方を作らない。CLAUDE.md の「環境操作は運用手順書に従う」）
B. タスクを足さず、手順書に `java -jar` の動かし方だけを書く
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q6 同じ名前の登録の扱い（BR36.1、NFR11.27、NFR7.34）

今は、同じ名前の登録が故障の例外になり、コマンドは「登録できませんでした。…問い合わせの番号」を示します。BR36.1 と NFR11.27 は、`alreadyExists` にし、故障として示さないとしています。

A. `registerStaff` は、先に名前を探して `AlreadyExists` を返す。同時に流れたときは、保存先の主キーの重なりの誤り（Spring の `DuplicateKeyException`）を受け止めて `AlreadyExists` にする。コマンドは「同じログイン名のスタッフがすでにいます。何も変わっていません。別の名前にしてください。」を示し、記録は `op=registerStaff kind=alreadyExists`。今の試験 `StaffAccessTest.duplicateLoginNameIsFault` と `RegisterStaffCommandTest.keepsExistingStaff` を書き直す（おすすめ。要件のとおりで、書き直す試験の名前を計画に挙げる）
B. 今の動き（故障）を残す。NFR11.27 と合わない
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q7 時刻を進める画面の試験の名前と置き場所（RD53、TSD-14）

A. 試験のコードの `gateway` に `AdjustableClock` と `ClockedScreenTestApp`（`EntryTestApp` と同じ形の `@SpringBootTest`）を置く。時刻を進める画面の試験は `SessionTimeoutScreenIT` とし、ほかの画面の試験と同じく failsafe で、Chrome と Edge の両方で動かす（おすすめ。`EntryTestApp` を変えず、本番の jar に何も入らない）
B. `EntryTestApp` を進められる時計にする
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q8 画面の部品の名前と試験の印

A. 次のとおりにする。今の試験が使う S1 の名前と印は変えない（おすすめ。U1 の `LoginScreenIT` を書き換えずに通せる）
   - 知らせの窓：`id="session-warning"`、見出し `id="session-warning-heading"`、文 `id="session-warning-text"`。試験の印は `session-warning`、`session-continue`（続けて使う）、`session-logout`（ログアウトする）
   - 答えがないときの文：`data-testid="session-closed"`。S1 へのリンクは `session-closed-login`
   - S1 の文：止めているときは `login-suspended`、30 分のときは `login-expired`。今の「違います」の文の印はそのまま
   - 残りの時間：見出し `Bouquet-Session-Remaining`、`<meta name="bouquet-session-remaining">`（NFR Design の Q5）
   - 保存場所の名前：`bouquet.session.endsAt`、`bouquet.session.ended`（NFR Design の Q7）
B. 名前を後で決める
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q9 `app.js` で残りの時間を読む場所（RD51）

今の `app.js` は、一部の入れ替え、画面の入れ替え、写真の受け取りで、別々に `fetch` を呼んでいます。

A. 答えを受けたあとに呼ぶ関数 `noteRemaining(response)` を 1 つ作り、3 つの `fetch` の呼び出しのすべてから呼ぶ。画面を開いたときは、同じ時計に `meta` の値を渡す。`fetch` を呼ぶ場所そのものは 1 つにまとめない（おすすめ。今の待ち方と失敗の扱いを変えずに、足すだけで済む。U5 と U6 の画面の試験を書き換えずに通せる）
B. 3 つの `fetch` を 1 つの関数にまとめ直してから足す。構造の変更が大きく、U5 と U6 の動きに触れる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q10 測りと試験のためのスタッフの登録（NFR Design の Q13）

A. 試験用の `StaffSeed` に、`registerMany(varDir, prefix, count)`（番号付きの架空のスタッフをまとめて登録し、パスワードの一覧を返す）と `disable(varDir, loginName)` を足す。どちらも今の `register` と同じく、データのファイルを開いた `StaffAccess` で行う（おすすめ。アプリの起動の前に入れられ、パスワードはファイルに書かない）
B. 試験の中で、起動したアプリに 1 人ずつコマンドで登録する
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q11 かかる時間の差の測り（NFR5.7、U1 の NFR5.4）

A. `ConcurrentUsePerf` の中で、次のとおりにする（おすすめ。U1 の試験の基準を変えずに、名前の選び方だけを直す）
   - `hidesWhetherLoginNameExists`（U1 の NFR5.4）を書き直す。数えない回 5 回と数える回 20 回のどれも、登録のない名前は回ごとに違う名前、登録のある名前は先に登録した 25 人から 1 人 1 回ずつ使う。基準（真ん中の値の差が 20% 以内）は変えない
   - `hidesWhyLoginIsRejected` を足す。`rejected` の組（登録のない名前、パスワードだけが違う名前、利用を止めた人の正しいパスワード）を、同じ名前の選び方で 20 回ずつ測る
   - `hidesWhetherSuspendedNameExists` を足す。先に 5 回誤って止めた名前（登録のない名前 1 つ、登録のある名前 1 つ）で 20 回ずつ測る
B. 新しい測りのクラスに分ける
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q12 ログインの結果の速さの測り（NFR1.21、PD31）

A. `ScreenSpeedPerf` に、ログインの結果の項目を足す。場合は、成功、パスワードだけが違う、登録のない名前、利用を止めた人、止めている名前の 5 つで、どれも 20 回。名前の選び方は Q11 と同じ。今の `logIn`（U1 の NFR1.2。毎回「合う」で 0 に戻る）は変えない（おすすめ。本番と同じ jar で、ブラウザーから結果が見えるまでを測る）
B. HTTP の答えの時間だけを測る
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q13 「書き直す試験」の表になかった 2 件（Code Generation の Step 13 で見つかった）

`Session` に `expiresAt` を足すと（Q2）、表にない `StaffAccessTest.logsInWithNewSession`（期待する `Session` が 3 つの値）と `StaffAccessTest.secretsAreNeverPrinted`（3 つの値で `Session` を作る）も、そのままでは通らないか、コンパイルできません。

A. `checkAdvancesLastOperatedAt` と同じく、期待する値と作る値に `expiresAt`（最後の操作 + 30 分）を足して書き直す。確かめる強さは変えない（おすすめ）
B. `Session` に 3 つの値の組み立てを残す。`secretsAreNeverPrinted` は変えずに済むが、`logsInWithNewSession` は書き直しが要るうえ、`expiresAt` のない `Session` を作れてしまう
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました
