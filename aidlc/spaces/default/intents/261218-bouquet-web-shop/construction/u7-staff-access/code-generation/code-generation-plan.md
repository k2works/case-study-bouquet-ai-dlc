# コードの計画：U7 スタッフの入り口

## Summary

- Builds: 5 回の誤りで 15 分止めること、30 分で使えなくすること、2 分前の知らせの窓、延ばさない確かめ、タブどうしの分け合い、利用を止めた人の扱い、管理用のコマンド（`reset-password`、`disable-staff`、`register-staff` の `alreadyExists`）を作る。CT9 に `checkExpiry` を足し、`Session` に `expiresAt` を足す。6 つの段階に分け、確かめは最後の承認でまとめて行う
- Touches: `apps/bouquet/` の次の場所。表の形と新しいライブラリはない
  - `staffaccess`：`domain` の失敗の数と 30 分の判断、`application` の区切りと入れ物と操作、`infrastructure` の読み書き
  - `gateway` の `StaffGateFilter` と `PublicAddresses`
  - `staffui` の `LoginController`、`StaffScreenAdvice`、足す `SessionController` と `EndedSessions`、ひな型、`app.js`、`app.css`
  - `bootstrap` の `BouquetApplication`、`CommandConfiguration`、足す 2 つのコマンド
  - `shared.operationlog` の `OperationLog`、試験、`bouquet:perf` の測り
  - ほかに `ops/scripts/bouquet.js` の 2 つのタスク、`docs/operation/bouquet/` の手順書、`docs/log.md`、用語集
- Tests: 自動の試験を約 160 件足し、今の試験を 7 件書き直す
  - 足す試験の内訳：業務の規則が約 40、StaffAccess の操作と保存先が約 40、コマンドが約 15、入り口と受け付けが約 35、画面の試験（Chrome と Edge）が約 30
  - ほかに、ログインの速さ、かかる時間の差、8 人の同時利用の測りを足す

## 進め方

- 試験を先に書き、失敗を確かめてから実装する。失敗したときのコマンドと理由は、あとで `code-summary.md` に残す
- **段階ごとに止まって確かめてもらうことはしない。** 依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、確かめは最後の承認でまとめて行う。段階の終わりには `npx gulp bouquet:verify` を通してから、次に進む
- ブランチは今の `bolt/u7-staff-access` のまま進める。コミットは段階ごとに、PC の中だけで行う。統合先（`claude/windows-aidlc-run`）へのまとめと push はしない。どちらも最後に依頼者に聞く
- 構造だけの変更（型の形を変える、試験の偽の部品を新しい窓口に合わせる、試験の土台を足す）は、動きの変更と別のコミットにする
- 決めた基準は緩めない。届かないときは、止まって伝える
  - カバレッジは全体 80%、`domain` 90%
  - 警告 0、複雑度 10 以下
  - 速さは、20 回のうち 19 回が基準の時間以内。同時利用は 95% が 2 秒以内で、故障は 0 件。かかる時間の差は 20% 以内
  - 表の形の番号は 6 のまま
- 試験のデータは、架空のものだけを使う。ログイン名、表示する名前、パスワードも架空の値にし、パスワードは試験のたびに乱数で作る
- 決めたことは [code-generation-decisions.md](code-generation-decisions.md) にある

正本は次の文書です。

- 機能の設計：[手順](../functional-design/functional-spec.md)（W38 から W45）、[決まり](../functional-design/rules.md)（BR33.1 から BR37.1）、[データの形](../functional-design/entities.md)
- [受け渡し](../../../inception/contract-design/contract-summary.md)の CT9
- 非機能の要件（[nfr-requirements](../nfr-requirements/)）
- 非機能の設計：[速さ](../nfr-design/performance-design.md)（PD28 から PD31）、[安全](../nfr-design/security-design.md)（SD34 から SD43）、[規模](../nfr-design/scalability-design.md)（SC16 から SC18）、[正確さ](../nfr-design/reliability-design.md)（RD47 から RD56）、[見通し](../nfr-design/observability-design.md)（OD14 から OD16）、[部品](../nfr-design/logical-components.md)（LC21 から LC23）
- [画面](../../../inception/refined-mockups/mockups.md)の S1 から S6、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)

インフラの設計は飛ばしました。U7 は新しい待ち受け、保存先、外のサービスを足さず、動かす環境は変わりません。

## 止まる条件

次のどれかに当たったら、その Step で止まり、分かったことを添えて依頼者に報告します。自分で決めて先に進みません。

| 条件 | 止まる Step | 報告すること |
| :--- | :--- | :--- |
| 新しいライブラリか、有料のサービスが要ると分かった | どの Step でも | 何に要るのか。足さずに止まる |
| 表の形（列、索引、形の番号）を変えないと作れないと分かった | どの Step でも | 理由。表は変えない（24 時間の片付けに索引が要りそうでも、PD28 のとおり足さない） |
| 元に戻せない操作が要る（依頼者のデータのファイル `apps/bouquet/var/` の作り直しや書き換え、ほかの人の作業の消去、push、統合先へのまとめ） | どの Step でも | その操作を行わずに止まる |
| 決めた基準に届かない：カバレッジ、警告、複雑度 | 段階の終わりの Step | 届かないところ。下限の設定は変えない |
| 決めた基準に届かない：ログインの結果、知らせの窓、S1 に移るまでの時間（NFR1.21 から NFR1.24）、区切りの中の時間（NFR1.22） | 9、41、44 | 測った値と、遅いところ |
| 決めた基準に届かない：かかる時間の差（NFR5.7、U1 の NFR5.4）、8 人の同時利用（NFR2.19） | 45、46 | 測った値と、差の出どころ |
| 書き直すと決めた試験のほかに、変わる試験が見つかった | 見つかった Step | 試験の名前と、変わる理由。名前を挙げずに書き直さない |
| 本番の jar に、時刻を進める設定、アドレス、引数を入れないと試験できないと分かった（TSD-14） | 32、33 | 理由。本番の jar には入れない |

## 今の動きから変わること

| 今の動き | U7 での動き | 理由 |
| :--- | :--- | :--- |
| 何回誤ってもログインを試せる | 同じ名前で 5 回誤ると、15 分止める。止めている間は数えず、「続けて誤ったため、しばらくログインできません」 | BR33.1 から BR33.6 |
| ログイン中の状態に時間の限りがない | 最後の操作から 30 分で使えなくし、次の操作で S1 に「30 分」の文を出す | BR34.1、BR34.2 |
| `checkSession` は利用を止めた人も通す | 利用を止めた人の状態を使わせず、消す | BR35.1 |
| 入り口が断るとき、クッキーと預かった写真を残す | 印が届いた要求なら、クッキーを消し、写真を捨てる | BR34.2、BR34.10 |
| ログアウトは、ふつうのフォームの送りだけ | JavaScript が動くときは `fetch` で送り、ほかのタブに伝える | BR34.9、SD39 |
| 同じ名前の登録は故障（問い合わせの番号を示す） | `alreadyExists`。故障として示さない | BR36.1、NFR11.27、[Q6](code-generation-decisions.md) |
| パスワードの再設定と利用の停止の手段がない | `reset-password` と `disable-staff` | BR36.2、BR36.3 |
| 公開のアドレスは S1、故障の画面、`/assets/**` だけ | 延ばさない確かめ `GET /staff/session/expiry` を、ただ 1 つの例外として足す | SD37、NFR7.32 |
| `Session` は印、表示する名前、ログイン名 | `expiresAt` を足す | CT9、[Q2](code-generation-decisions.md) |
| `CommandConfiguration` に保存のひとまとまりの仕組みがない | `@EnableTransactionManagement` と `DataSourceTransactionManager` を足す | RD48 |

### 書き直す試験

上の動きを確かめている次の試験だけを書き直します。ほかの試験は変えずに通します。表にない試験が変わると分かったら、止まって伝えます（「止まる条件」）。

| 試験 | 書き直す理由 | 直し方 | Step |
| :--- | :--- | :--- | :--- |
| `StaffAccessTest` の偽の保存先と、`StaffAccess` を組み立てるところ | 保存先の窓口が増え、`StaffAccess` が `LoginFailures` と `PlatformTransactionManager` を受け取る | 新しい窓口と組み立てに合わせる。確かめの中身は変えない（構造の変更） | 10 |
| `StaffAccessTest.checkAdvancesLastOperatedAt` | `Session` に `expiresAt` が入る | 期待する `Session` に、最後の操作 + 30 分の `expiresAt` を入れる。延びることの確かめは同じ強さ | 12 |
| `StaffAccessTest.duplicateLoginNameIsFault` | 同じ名前の登録が、例外から `AlreadyExists` になる | `AlreadyExists` を返し、前のスタッフが変わらないことを確かめる。名前を `duplicateLoginNameIsAlreadyExists` に替える | 22 |
| `RegisterStaffCommandTest.keepsExistingStaff` | コマンドの文が、故障の文から `alreadyExists` の文になる | Q6 の文で、問い合わせの番号がなく、前のパスワードでログインでき、新しいパスワードではできないことを確かめる | 22 |
| `EntryTest.refusesEveryUnlistedAddress` | 延ばさない確かめのアドレスが、公開のアドレスの例外になる | 除くアドレスの一覧に `/staff/session/expiry` を足し、`/staff/session` が一覧に残ること（ログインが要ること）を足す | 27 |
| `ConcurrentUsePerf.hidesWhetherLoginNameExists` | 同じ名前で 25 回誤ると、5 回目から止まり、U1 の NFR5.4 を測れない | 回ごとに違う名前を使う形にする（[Q11](code-generation-decisions.md)）。基準は変えない | 45 |
| `StaffRepositoriesTest` の組み立て | 保存先の窓口が増える | 足す窓口の試験を足すだけで、今の 5 つの試験は変えない。組み立てが変わるときだけ、構造の変更として合わせる | 15 |

### 書き換えずに通す試験

| 試験 | 書き換えずに通る理由 |
| :--- | :--- |
| `EntryTest` の残り（`refusesUnknownSessionCookie`、`opensStaffScreensAfterLogin`、`rejectsWithSameScreen`、`logoutEndsSession`、`setsOnlyTwoHardenedCookies`、`renewsCsrfAtLoginAndLogout`、`refusesMissingOrWrongCsrf`、`logNeverContainsValues` ほか） | 移る先は理由のないとき `/staff/login` のまま。クッキーの属性（`HttpOnly`、`SameSite=Strict`、`Path=/`）は変えない。断る文と記録 `op=login kind=rejectedLogin` も変えない |
| `StaffAccessTest` の残り（`logsInWithNewSession`、`rejectsEveryMismatchAlike`、`computesEvenForUnknownName`、`loggedOutSessionIsNotActive`、`endsAllSessions`、`secretsAreNeverPrinted` ほか） | どの試験も 1 つの名前で 5 回より少なく誤る。`decoyHash` の照らし合わせは変えない |
| `RegisterStaffCommandTest` の残り（`registersStaff`、`refusesTerminalThatShowsInput`、`showsEveryError`） | 登録の入力と文は変えない |
| `LoginScreenIT` | S1 の今の名前、印、文、幅ごとの確かめを変えない（[Q8](code-generation-decisions.md)） |
| `ScreenSpeedPerf` の今の測り（`logIn` を使うもの） | `logIn` は毎回「合う」で 0 に戻るので、止まらない |
| `ConcurrentUsePerf.servesEightPeople` と `servesEightPeopleWithMonthProjection` の今の操作 | 足すのはスタッフの操作だけで、今の操作と基準は変えない |
| U5 と U6 の画面の試験（`OrderDeskScreenIT`、`OrderDeskUsabilityIT`、`ProjectionScreenIT` ほか） | `app.js` は、答えのあとに残りの時間を読む呼び出しを足すだけ（[Q9](code-generation-decisions.md)）。知らせの窓は閉じたまま。試験は 30 分より短い |
| `ComponentBoundaryTest`（ArchUnit） | 部品どうしの新しい矢印はない。gateway は今までどおり staffaccess と staffui に頼り、時計を読むのは画面の部品、gateway、bootstrap だけ（LC21） |
| `PendingPhotosTest`、`PhotoAddressesTest` | `PendingPhotos` の動きは変えず、`EndedSessions` から呼ぶだけ |
| `ResetCommandTest`、`DatabaseSchemaTest`、`DatabaseMigrationTest` | 表の形は変えない。作り直しのあとも `register-staff` で登録できる（NFR13.11 は足す試験で確かめる） |

## 段階 1：失敗の数と 30 分の判断（StaffAccess の domain）

### 土台

- [x] **Step 1**: 変える前に、`npx gulp bouquet:verify` が通ることを確かめる。U7 の試験の印 `u7`（[Q1](code-generation-decisions.md)）で絞って動かせることを、1 つの試験で確かめ、[試験の動かし方](unit-test-instructions.md)のコマンドを記録する

### 業務の規則

- [x] **Step 2**（Red）: `LoginFailure` の試験を書き、失敗を確かめる（BR33.2、BR33.3、BR33.5、NFR7.30、NFR14.11、[Q3](code-generation-decisions.md)）
  - 1 回目から 4 回目は止めない。数が 5 で、now が最後の失敗 + 15 分より前なら止める。下の境目は置かない
  - 5 回目が 10:00:00 のとき、10:14:59 は止め、10:15:00 は止めない（終わりを含まない）
  - 最後の失敗から 15 分たつと 0 に戻る（`expired`）
  - `next(now)` は、最後の失敗の時刻を、今の値と now の遅いほうにする。5 回目より前の時刻を持つ試みでも、時刻が戻らない（BR33.1 の例）
  - 23:50 の 5 回目と 0:05 の試みを、12 月 31 日と 2 月 28 日（うるう年でない年）でも確かめる
- [x] **Step 3**（Green、Refactor）: `staffaccess.domain` に `LoginFailure` を作る。値は書き換えない `record` にする（SC17）。15 分と 5 回は、ここにだけ書く
- [x] **Step 4**（Red）: `SessionTimeout` の試験を書き、失敗を確かめる（BR34.1、BR34.3、BR34.7、NFR7.30、NFR14.11）
  - 最後の操作が 10:00:00 のとき、10:29:59 は使える、10:30:00 は使えない
  - 終わる時刻は最後の操作 + 30 分。残りの時間はミリ秒で、使えないときは 0
  - 24 時間操作がない状態は片付けの対象。24 時間ちょうどは対象、1 秒前は対象でない
  - 23:45 の最後の操作と 0:15 の確かめを、12 月 31 日と 2 月 28 日でも確かめる
- [x] **Step 5**（Green、Refactor）: `SessionTimeout` を作る。30 分と 24 時間は、ここにだけ書く。どの関数も複雑度 10 以下にする（RD55）
- [x] **Step 6**: `bouquet:verify` を通し、段階 1 をコミットする（PC の中だけ）

## 段階 2：StaffAccess の操作と保存先（application と infrastructure）

### 名前ごとの区切りと入れ物

- [x] **Step 7**（Red）: `LoginFailures` の試験を書き、失敗を確かめる（SC16、SC17、SD36、NFR2.20、NFR5.8、NFR7.29、[Q4](code-generation-decisions.md)）
  - 同じ名前の鍵は 1 つで、違う名前は待たない（2 つの名前を別の処理から同時に入れ、片方が区切りの中で待っていても、もう片方が先に終わる）
  - 鍵が 2 秒で取れないと、故障の例外になる。失敗の数は変わらない
  - 鍵を捨てる順：`tryLock()` で取れたときだけ、持ったまま `locks.remove(key, lock)` してから放す。捨てた直後の試みが、新しい鍵を 1 つだけ使う
  - 片付け：15 分を過ぎた数を `remove(key, 読んだ値)` で消す。その間に区切りの中で数が増えた名前は消さない
  - 上限 10,000：止めていない名前のうち最後の失敗がいちばん古いものを捨てる。止めている名前は捨てない。すべてが止めている名前なら、新しい名前は `suspended`（パスワードを確かめない）。どちらも `failuresFull` を返す
  - 名前の鍵の値は、整えた名前（`StaffRegistration.normalize`）の HMAC-SHA256 で 32 バイト。前後の空白が違う名前は同じ鍵になる。入れ物と鍵の型を文字にしても、名前の文字が出ない
- [x] **Step 8**（Green、Refactor）: `staffaccess.application` に `LoginFailures`（パッケージの中だけ）を作る。鍵は起動のときに `SecureRandom` で作る 32 バイトで、どこにも書かない。Java の標準（`ConcurrentHashMap`、`ReentrantLock`、`javax.crypto.Mac`）だけを使う（TSD-13）
- [x] **Step 9**（Red、Green）: 区切りの中の時間の試験を書く（NFR1.22）。保存先の試験の組み立てで、成功のとき（24 時間の片付けとログイン中の状態の作成）を 20 回測り、19 回以上が 100 ミリ秒以内。届かなければ止まる

### 保存先

- [x] **Step 10**: `StaffAccountRepository` に `updatePassword`、`deactivate` を、`StaffSessionRepository` に `deleteOlderThan`、`deleteByLoginName` を、窓口だけ足す。`StaffAccess` の組み立てに `LoginFailures` と `PlatformTransactionManager` を足す。`StaffAccessTest` の偽の保存先と組み立てを合わせる（「書き直す試験」の 1 行目）。動きを変えない構造の変更として、`bouquet:verify` を通してコミットする
- [x] **Step 11**（Red）: 保存先の試験を書き、失敗を確かめる（SC18、NFR2.21、NFR5.5、BR34.7、BR35.2）
  - `deleteOlderThan` は、24 時間以上前の行だけを消す。30 分から 24 時間前の行は残る
  - `deleteByLoginName` は、その人の行だけを消す
  - `updatePassword` は、変換した値を置き換え、前の値が残らない。`deactivate` は `active` を偽にする。ない名前は 0 件を返す
  - 値はすべて引数で渡し、SQL の形の名前でも問い合わせが変わらない
- [x] **Step 12**（Green、Refactor）: `JdbcStaffAccountRepository` と `JdbcStaffSessionRepository` に SQL を足す。表と索引は変えない

### StaffAccess の操作

- [x] **Step 13**（Red）: `login` の試験を書き、失敗を確かめる（BR33.1 から BR33.6、BR34.7、NFR3.23、NFR7.29、NFR7.31、AC5.1.1、AC5.1.3、AC5.1.4、AC5.1.7、AC5.1.8）
  - 4 回誤ったあとの 5 回目は `Rejected`、6 回目は正しいパスワードでも `Suspended`。15 分たつと結果が出る。成功すると 0 に戻る
  - 止めている名前は、パスワードを確かめずに `Suspended`（偽の変換の道具が呼ばれない）
  - 登録のない名前、利用を止めた人、パスワードの誤りは、どれも同じ `Rejected`。どれも数える
  - 4 回誤ったあと、誤りの試み 20 回を同じ名前で同時に送ると、`Rejected` が 1 回、`Suspended` が 19 回。続けて正しいパスワードの 20 回を同時に送ると、20 回とも `Suspended`（NFR7.29）
  - 成功のとき、24 時間操作がない行が消え、新しい行ができる。`Session` に `expiresAt` が入る
  - ログイン中の状態の保存で失敗を起こすと、例外になり、失敗の数がそのまま残り、24 時間の片付けも戻る（NFR3.23、RD50）
- [x] **Step 14**（Green、Refactor）: `LoginResult.Suspended` と `Session.expiresAt` を足し（[Q2](code-generation-decisions.md)）、`login` を、区切りの外の判断、パスワードの確かめ、区切りの中の処理（`TransactionTemplate` でまとめる書き込み）の順に直す。`login` 全体に `@Transactional` を付けない（RD50）
- [x] **Step 15**（Red）: `checkSession` と `checkExpiry` の試験を書き、失敗を確かめる（BR34.1 から BR34.3、BR34.8、BR35.1、NFR7.32、AC5.1.2、AC5.1.5、CT9）
  - 30 分を過ぎると `Expired` になり、行が消える。次の確かめは `NotLoggedIn`
  - 30 分より前は `Active` で、最後に操作した日時が進み、`expiresAt` が延びる
  - 利用を止めた人と、見つからないスタッフの行は、`NotLoggedIn` になり、行が消える
  - `checkExpiry` は、`Active` のとき残りの時間を返し、最後に操作した日時を変えない。30 分を過ぎた行と、利用を止めた人の行は、どちらも `Ended` で、行が消える。印がないか知らない印は `NotLoggedIn`
  - `StaffRepositoriesTest` の組み立てが変わるときは、構造の変更として合わせる
- [x] **Step 16**（Green、Refactor）: `SessionCheck.Expired`、`ExpiryCheck`、`checkExpiry` を足し、`checkSession` に 30 分と利用の停止の判断を足す
- [x] **Step 17**（Red）: 記録の試験を書き、失敗を確かめる（OD14、OD15、NFR11.25、NFR11.26、BR37.1）
  - `op=login kind=suspended`、`kind=suspendedStarted`、`kind=failuresFull` が注意、`op=checkSession kind=expired` と `op=checkExpiry kind=ended`（30 分のときだけ）が情報で、1 行ずつ増える
  - 利用を止めた人と、見つからないスタッフの行を消したときは、行が増えない
  - 目印になる架空の名前、パスワード、印、名前の鍵の値が、記録に出ない
- [x] **Step 18**（Green、Refactor）: `OperationLog` に U7 の方法を足す。引数に名前、印、鍵の値を受け取らない形にする
- [x] **Step 19**: `bouquet:verify` を通し、段階 2 をコミットする（PC の中だけ）

## 段階 3：管理用のコマンド（bootstrap）

- [x] **Step 20**: `CommandConfiguration` に `@EnableTransactionManagement` と `DataSourceTransactionManager` の Bean を、`ResetConfiguration` と同じ形で足す（RD48）。動きを変えない構造の変更として、`bouquet:verify` を通してコミットする
- [x] **Step 21**（Red）: 再設定と停止のひとまとまりの試験を書き、失敗を確かめる（NFR3.21、RD48、BR35.2）。`CommandConfiguration` を取り込み、ログイン中の状態の保存先だけを、削除で失敗する試験用のもの（今の `Breakable…` と同じ形）に差し替えた組み立てを `StaffSeed.open(varDir, …)` で開く。再設定と停止のどちらも、スタッフのパスワードと利用の状態とログイン中の状態が元のまま。アプリ全体の組み立てだけで確かめない
- [x] **Step 22**（Red）: StaffAccess の再設定、停止、同じ名前の登録の試験を書き、失敗を確かめる（BR36.1 から BR36.3、NFR5.5、NFR7.34、AC5.2.1 から AC5.2.4、[Q6](code-generation-decisions.md)）
  - 「書き直す試験」の `duplicateLoginNameIsFault` と `keepsExistingStaff` を、先に書き直して失敗を確かめる
  - 同じ名前で 2 つの登録を同時に流すと、`Registered` が 1 件、`AlreadyExists` が 1 件
  - 再設定のあと、前のパスワードではログインできず、新しいパスワードではでき、保存された値は前と違い、元の文字を含まない。その人のログイン中の状態が消える
  - 停止のあと、正しいパスワードでも `Rejected`、その人のログイン中の状態が消える。再開の手段はない
  - ない名前は `NotFound`。短いパスワードは `InvalidInput` で、何も変わらない
- [x] **Step 23**（Green、Refactor）: `RegistrationResult.AlreadyExists`、`StaffChangeResult`、`resetPassword`、`disableStaff`（`@Transactional`）を作る。`registerStaff` は先に名前を探し、`DuplicateKeyException` も `AlreadyExists` にする
- [x] **Step 24**（Red）: コマンドの試験を書き、失敗を確かめる（BR36.4、NFR5.6、NFR11.27、NFR3.22、AC5.2.5）。`FakeTerminal` で動かす
  - `reset-password` と `disable-staff` は、名前とパスワードを端末から受け取る。打った文字を見せない入力が使えなければ、何も変えずに終わる
  - 2 回のパスワードが違えば、何も変えない。引数にパスワードの形の値があれば、受け取らずに終わる
  - 目印のパスワードが、記録、出力、保存先に出ない
  - `alreadyExists` と `notFound` は決まった文で、問い合わせの番号を示さない。保存先の失敗は、何が起きたか、次にすること、問い合わせの番号を示し、記録の行と結び付けられる
  - 起動中のアプリがデータのファイルを開いていると、「アプリを止めてから動かしてください」で終わる
  - コマンドのあとに組み立てを開き直しても、新しいパスワードでログインでき、停止した人はログインできない。起動の前に 4 回誤った名前は、開き直したあとに 1 回誤っても止まらない（NFR3.22）
- [x] **Step 25**（Green、Refactor）: `ResetPasswordCommand` と `DisableStaffCommand` を、`RegisterStaffCommand` と同じ形で作り、`BouquetApplication` の分かれ道に `reset-password` と `disable-staff` を足す
- [x] **Step 26**: `bouquet:verify` を通し、段階 3 をコミットする（PC の中だけ）

## 段階 4：入り口と StaffUI の受け付け（gateway と staffui）

- [x] **Step 27**（Red）: 入り口の試験を書き、失敗を確かめる（BR34.2、BR34.3、BR34.5、BR34.10、SD37、SD38、SD39、RD47、NFR7.5、NFR7.33、NFR3.24）
  - 「書き直す試験」の `refusesEveryUnlistedAddress` を、先に書き直して失敗を確かめる
  - ログイン中の答え（画面、一部の入れ替え、写真の受け取り、`GET /staff/session`）に `Bouquet-Session-Remaining` が付き、値は 30 分のミリ秒。画面をまるごと返すときは `head` に `meta` が入る
  - 時計を 30 分進めた要求は `/staff/login?reason=expired` に移り、印が届いていればクッキーを消す見出しが付き、預かった写真が消える。印のない要求には、消す見出しが付かない
  - 利用を止めた人の要求は、理由なしの `/staff/login` に移る
  - `GET /staff/session` は、ログイン中なら 204 で、最後に操作した日時が進む。ログインしていなければ S1 に移る
  - 確かめの値のないログアウトは断られ、ログイン中の状態が残る
- [x] **Step 28**（Green、Refactor）: `StaffGateFilter` に、残りの時間の見出し、`Expired` と `NotLoggedIn` のときの片付けと移る先を足す。staffui に `EndedSessions`（公開の入り口。中で `PendingPhotos.drop` を呼ぶ）を作る。`StaffScreenAdvice` と共通の `head` に、残りの時間を足す
- [x] **Step 29**（Red）: 延ばさない確かめと S1 の試験を書き、失敗を確かめる（BR34.8、BR33.6、BR34.2、W44、W45、SD35、SD37、RD47、NFR7.31、NFR7.32、NFR9.22、AC5.1.3、AC5.1.5、AC5.1.8）
  - `GET /staff/session/expiry` は、JSON で `active` と残りの時間、`ended`、`notLoggedIn` のどれかだけを返し、`Cache-Control: no-store`。`active` のあとに、最後に操作した日時が変わらない。印が届いた `ended` と `notLoggedIn` では、クッキーを消し、写真を捨てる
  - 確かめの値のない POST は 403、確かめの値を付けた POST は 405
  - 30 分の時間切れと、利用を止めた人の答えは、どちらも同じ `ended` の本文
  - S1 を開いたとき、`expired` か `notLoggedIn` で印が届いていれば、クッキーを消し、写真を捨てる。理由の値が `expired` のときだけ 30 分の文を出し、ほかの値（スクリプトの形の文字、1,000 文字）は理由なしの S1 になり、画面に写らない
  - 止めている名前、登録のない名前、利用を止めた人、パスワードの誤りの答えの HTML を比べ、入れたログイン名のほかに違いがない（断る文は 2 つだけ。残りの時間を示さない）
- [x] **Step 30**（Green、Refactor）: staffui に `SessionController`（延ばさない確かめと「続けて使う」）を作り、`StaffAddresses` に `SESSION` と `SESSION_EXPIRY` を、`PublicAddresses` に `SESSION_EXPIRY` を、例外である理由と一緒に足す。`LoginController` に、`Suspended` の文、理由の値の比べ方、S1 を開いたときの片付けを足す。S1 の文の場所に操作の場所を移す印を付ける（NFR9.22）
- [x] **Step 31**: `bouquet:verify` を通し、段階 4 をコミットする（PC の中だけ）

## 段階 5：画面の動き（知らせの窓、時計、タブどうし）

### 試験の土台

- [x] **Step 32**: 試験のコードに `AdjustableClock` と `ClockedScreenTestApp` を作る（RD53、[Q7](code-generation-decisions.md)）。`JapanClock` を進められる時計から作る試験用の設定を置き、`EntryTestApp` は変えない。土台が起動して S2 を開けることを、1 つの試験で確かめる。試験のコードだけの変更なので、構造の変更として別にコミットする
- [x] **Step 33**（Red、Green）: アプリが受け付けるアドレスの一覧の検査に、時刻に関わるアドレスがないことを足す（NFR7.5、TSD-14）。本番の jar の起動の引数にも、時刻を進めるものがないことを確かめる

### 知らせの窓と時計

- [x] **Step 34**（Red）: 知らせの窓の画面の試験 `SessionTimeoutScreenIT` を書き、失敗を確かめる（BR34.4、BR34.5、RD52、NFR1.23、NFR9.21、NFR10.10。Chrome と Edge）
  - 終わる時刻の 2 分前に、`alertdialog` の窓が開き、見出しは「まもなくログアウトします」、操作の場所は「続けて使う」
  - Tab と Shift+Tab は窓の中だけを回り、Esc は「続けて使う」と同じに働く。閉じたら元の要素に戻る
  - 消す確かめの窓を開いたままでも、知らせの窓が前に出て、同じに動く
  - 「続けて使う」を押すと、受け取る側の最後に操作した日時が押した時刻に進み、窓が閉じる
  - 「ログアウトする」で S1 に移り、離れる前の確認が出ない
  - 窓を開いた S2 から S6 で axe の違反が 0 件。幅 1,280 ピクセルで横に動かさずに見える
- [x] **Step 35**（Green、Refactor）: 共通の部品に知らせの窓を足し、S2 から S6 に入れる。`app.js` に、1 つの `setTimeout` の時計（次の区切りで仕掛け直す）、`visibilitychange` での比べ直し、窓の開け閉め、`noteRemaining`（[Q9](code-generation-decisions.md)）を足す
- [x] **Step 36**（Red）: 延びることと時間切れの画面の試験を書き、失敗を確かめる（BR34.5、BR34.8、NFR3.24、NFR1.24、NFR8.13、SD43）
  - 一部の入れ替え、画面の入れ替え、写真の受け取り、「続けて使う」のそれぞれで、最後の操作から 20 分たったときにその操作をし、そこから 15 分、両方の時計を進める。窓が出ず、次に S2 を開くと S1 に移らない
  - 終わる時刻に着くと、延ばさない確かめを送り、S1 の 30 分の文が出る。S4 に保存していない入力を残しても、消す確かめの窓を開いていても、離れる前の確認を出さずに移り、受注の内容が DOM に残らない
  - 延ばさない確かめの答えがないとき（通信を止める、待ちきれない、500）は、5 秒待ってから `main` の中身と開いている窓を消し、決まった文と S1 へのリンクを示す。終わる時刻から 7 秒以内に受注の内容が DOM に残らない。「終わった」を書かない
- [x] **Step 37**（Green、Refactor）: `app.js` に、延ばさない確かめ（`AbortController` で 5 秒）、`ended` と `notLoggedIn` での移動、答えがないときの消し方を足す。`ANSWER_WAIT_MILLIS` は変えない

### ログアウトとタブどうし

- [x] **Step 38**（Red）: ログアウトとタブどうしの画面の試験を書き、失敗を確かめる（BR34.5、BR34.9、SD39、SD42、NFR5.8、NFR8.14、NFR1.24、AC5.1.6。同じブラウザーの 2 つのページ）
  - 片方のタブでログアウトすると、もう片方が 2 秒以内に S1 に移る。`fetch` のログアウトの答えが決まった形でないときは、フォームをそのまま送り直す
  - 片方のタブで操作すると、もう片方の終わる時刻もいちばん遅い値に延び、窓が出ない
  - 別のタブで、印を送らない S1 を開く、古い S1 で誤ったパスワードを送る、保存場所に「終わった」を直接書く。ログイン中のタブは移らず、入力も残る
  - ログイン、操作、時間切れ、ログアウトのあとに保存場所のすべての値を読み、印、名前、目印の値がない
- [x] **Step 39**（Green、Refactor）: `app.js` に、`fetch` のログアウト（`X-XSRF-TOKEN`）、保存場所の 2 つの名前の読み書き（`try` で包む）、`storage` の出来事を受けて確かめてから移る処理を足す
- [x] **Step 40**（Red、Green）: JavaScript が動かないときと、保存場所が使えないときの試験を書き、通す（BR34.6、RD54、NFR10.11）
  - JavaScript を止めた Chrome で、ログイン、5 回の誤り、時刻を進めたあとの操作を行う。止める文と 30 分の文が出て、知らせの窓は出ない
  - 保存場所を止めた設定で 2 つのページを開き、使っていないページの時計が、使っているページの状態を終わらせない
- [x] **Step 41**（Red、Green）: 知らせの窓と S1 に移るまでの時間を、`SessionTimeoutScreenIT` の土台で 20 回ずつ測る（NFR1.23、NFR1.24、PD31）。窓は 2 分前から 1 秒以内、「続けて使う」は 2 秒以内、S1 は終わる時刻から 2 秒以内（入力を残したとき、窓を開いたとき、ほかのタブも）。19 回以上が基準のとおりでなければ止まる
- [x] **Step 42**（Red、Green）: 通しの流れを 1 本の画面の試験にする。`register-staff` で登録したスタッフが 5 回誤って止まり、15 分後にログインし、S2 を操作し、2 分前の窓で「続けて使う」を押し、使わずに 30 分たって S1 に 30 分の文が出る。`reset-password` のあとに新しいパスワードでログインし、`disable-staff` のあとにログインできない
- [x] **Step 43**: `bouquet:verify` を通し、段階 5 をコミットする（PC の中だけ）

## 段階 6：測定と仕上げ

- [x] **Step 44**: `StaffSeed` に `registerMany` と `disable` を足す（[Q10](code-generation-decisions.md)）。`ScreenSpeedPerf` にログインの結果の項目を足し（[Q12](code-generation-decisions.md)）、動かす（NFR1.21）。成功、パスワードだけが違う、登録のない名前、利用を止めた人、止めている名前で、20 回のうち 19 回以上が 2 秒以内でなければ止まる
- [x] **Step 45**: `ConcurrentUsePerf.hidesWhetherLoginNameExists` を書き直し、`hidesWhyLoginIsRejected` と `hidesWhetherSuspendedNameExists` を足して動かす（NFR5.7、U1 の NFR5.4、SD41、[Q11](code-generation-decisions.md)）。どの組も、真ん中の値の差が短いほうの 20% 以内でなければ止まる
- [x] **Step 46**: `ConcurrentUsePerf.servesEightPeople` のスタッフ 3 人の操作に、ログイン、ログアウト、「続けて使う」、延ばさない確かめを足し、3 人は別の名前で同時にログインする。`-Xmx512m` で 1 分間流す（NFR2.19、SC16）。操作ごとに 95% 以上が 2 秒以内で、故障と待ちすぎの失敗が 0 件でなければ止まる
- [x] **Step 47**: S1 の 3 つの文と、知らせの窓を開いた S2 から S6、答えがないときの画面の写真を撮り、`apps/bouquet/target/u7-*/` に残す。幅は 1,280（NFR9.21 の読み上げの人の確認に使う）
- [x] **Step 48**: 運用の手順を足す（[Q5](code-generation-decisions.md)）
  - `ops/scripts/bouquet.js` に `bouquet:staff-password` と `bouquet:staff-disable` を、`bouquet:staff` と同じ形で足す（`operating-script` の決まりに従う）
  - `docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md` に、パスワードの再設定、利用の停止、5 回の誤りで止まったときの待ち方（15 分。起動し直すと 0 に戻る）、30 分で使えなくなること、記録の注意の行（`op=login kind=suspended`）の探し方を書く。`docs/operation/bouquet/index.md` のタスクの一覧に 2 つを足す
  - 文書の決まり（OKF）の検査を通す
- [x] **Step 49**: 文書を直す
  - 用語集に、機能の設計の言葉（止める、時間切れ、延ばさない確かめ、知らせの窓、利用の停止、再設定）を足す
  - 受け渡しの CT9 に `checkExpiry` と `Session.expiresAt` を、design-system-mapping の「窓」の行に知らせの窓を、accessibility-checklist に「知らせは JavaScript が動くときだけ出る」を、どれも追加だけで書く（functional-spec の表）
  - `docs/log.md` に 1 行足す
  - 機能の設計と非機能の設計：作る中で文を直したところがあれば、「変更の記録」に書く
- [x] **Step 50**: 全体を確かめて、最後の承認に渡す
  - `bouquet:verify` を最初から通す
  - 要件と決まりの対応表を、実際のファイルで確かめる
  - 結果を `code-summary.md` にまとめ、最後の承認で依頼者に見てもらう
  - 統合先へのまとめと push、依頼者のデータのファイルの扱い（作り直しは不要。表の形は変わらない）は、そのときに聞く

## ストーリーとの対応

| 受入条件 | U7 で作る範囲 | Step |
| :--- | :--- | :--- |
| AC5.1.1 ログインの判断の順 | 名前ごとの区切り、見直し、数える | 2、3、7、8、13、14 |
| AC5.1.2 利用を止めた人 | `checkSession` と `checkExpiry` の停止の判断、入り口の移る先 | 15、16、27、28 |
| AC5.1.3 断る文は 2 つ | `Rejected` と `Suspended`、S1 の文、HTML の比べ | 13、14、29、30 |
| AC5.1.4 5 回で 15 分止める | `LoginFailure`、`login` | 2、3、13、14 |
| AC5.1.5 30 分で使えなくする | `SessionTimeout`、入り口、延ばさない確かめ、S1、画面の時計 | 4、5、15、16、27 から 30、36、37 |
| AC5.1.6 ほかのタブに伝える | `fetch` のログアウト、保存場所 | 38、39 |
| AC5.1.7 0 に戻る | `LoginFailure`、`login`、起動し直したとき | 2、3、13、24 |
| AC5.1.8 止めている間の扱い | `Suspended`、数えない、延ばさない | 13、14、29 |
| AC5.2.1、AC5.2.2 登録と同じ名前 | `AlreadyExists`、コマンド | 22 から 25 |
| AC5.2.3 再設定 | `resetPassword`、`reset-password` | 21 から 25 |
| AC5.2.4 停止 | `disableStaff`、`disable-staff` | 21 から 25 |
| AC5.2.5 コマンドとパスワード | 見せない入力、引数と記録 | 24、25 |

| 決まりと手順 | Step |
| :--- | :--- |
| BR33.1 から BR33.6、W38 | 2、3、7、8、13、14、29、30 |
| BR34.1 から BR34.3、W39 | 4、5、15、16、27、28 |
| BR34.4 から BR34.6、W40 | 34 から 37、40 |
| BR34.7 | 4、11、13 |
| BR34.8、W45 | 15、16、29、30、36、37 |
| BR34.9、BR34.10 | 27 から 30、38、39 |
| BR35.1、BR35.2 | 15、16、21 から 23 |
| BR36.1 から BR36.4、W41 から W43 | 20 から 25 |
| BR37.1 | 17、18、24 |
| W44（S1 を開く） | 29、30 |

| 非機能の設計 | Step |
| :--- | :--- |
| PD28 から PD31 | 9、14、35、41、44、45 |
| SD34 から SD43 | 2、3、7、8、13 から 16、22 から 25、27 から 30、36 から 39 |
| SC16 から SC18 | 7、8、11、12、46 |
| RD47 から RD56 | 4、5、20 から 23、27 から 30、32 から 40 |
| OD14 から OD16 | 17、18、24 |
| LC21 から LC23 | 全体。部品の境目の検査は、段階の終わりの `bouquet:verify` で通す |

保存する表と列は、足しも変えもしません。表の形の番号は 6 のままです。

- 足す型（`LoginFailure`、`SessionTimeout`、`LoginFailures`、`ExpiryCheck`、`StaffChangeResult`、`SessionCheck.Expired`、`LoginResult.Suspended`、`RegistrationResult.AlreadyExists`、`Session.expiresAt`）は、CT9 と LC21 が求めるもので、保存先の列ではありません。`Session.expiresAt` は今の `staff_session.last_operated_at` から作る値です
- 失敗の数（`LoginFailure`）は、機能の設計の Q1 のとおり保存先に置かず、アプリの中に持ちます
- 再設定と停止は、今の `staff_account.password_hash` と `active` の列を書き換えるだけです

## Testing Contract

```json
{
  "version": 1,
  "methodology": "tdd",
  "source": "team",
  "ordering": "失敗するテストを先に書き、失敗を確かめてから、そのテストを通す最小限の実装を書き、テストが通る状態でリファクタリングする。",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "brownfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: tdd\n- **Ordering**: 失敗するテストを先に書き、失敗を確かめてから、そのテストを通す最小限の実装を書き、テストが通る状態でリファクタリングする。\n- **Methodology evidence**: テストを先に書くことは、このチームの以前からの規律で、`CLAUDE.md` の規約とも一致する\n- 失敗するテストを書くまで、プロダクションコードを書かない\n- 失敗するテストは、失敗するのに十分なだけ書く\n- 現在失敗しているテストを成功させる以上のプロダクションコードを書かない\n- テストが本当に失敗したことを確認してから実装に進む\n- テストのデータは、架空のものだけを使う\n- 行カバレッジは全体で 80% 以上、在庫推移の計算などの業務の規則を表すコードは 90% 以上にする\n- カバレッジの対象は `apps/bouquet/` のコードだけとし、今ある運用スクリプト（`ops/scripts/`）は含めない\n- 統合先に入れる前に、書き方の検査、テスト（カバレッジの下限を含む）、ビルドをまとめて実行する 1 つのコマンドを PC で通す。通らなければ入れない\n- PC でこのコマンドを通すことを、組織のルールが求める「マージ前の CI の実行」とみなす\n- push したあとに、GitHub でも同じ検査を動かす"
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "tdd",
    "runner_step": "Verify the existing test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Verify the existing test runner/configuration and record the exact unit-scoped command.",
      "Data model / database behavior - Red: write the failing tests and record the failing command output.",
      "Data model / database behavior - Green: implement only enough behavior to pass.",
      "Data model / database behavior - Refactor: improve the implementation while tests stay green.",
      "Repository / data access - Red: write the failing tests and record the failing command output.",
      "Repository / data access - Green: implement only enough behavior to pass.",
      "Repository / data access - Refactor: improve the implementation while tests stay green.",
      "Business logic - Red: write the failing tests and record the failing command output.",
      "Business logic - Green: implement only enough behavior to pass.",
      "Business logic - Refactor: improve the implementation while tests stay green.",
      "API / endpoint - Red: write the failing tests and record the failing command output.",
      "API / endpoint - Green: implement only enough behavior to pass.",
      "API / endpoint - Refactor: improve the implementation while tests stay green.",
      "Frontend behavior - Red: write the failing tests and record the failing command output.",
      "Frontend behavior - Green: implement only enough behavior to pass.",
      "Frontend behavior - Refactor: improve the implementation while tests stay green.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:cb52311e460dde7dada1c2d973e603800e31b0dbffeef2a8f4b1e887c54f95fc",
  "contract_sha256": "sha256:6263f4e83453b8c3c3bdcb9f84312d0f2e49f1c6de806959618010ec69345d24"
}
```
