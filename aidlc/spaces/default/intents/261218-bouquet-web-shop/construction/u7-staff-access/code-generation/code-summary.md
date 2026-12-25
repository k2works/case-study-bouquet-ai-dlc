# U7 スタッフの入り口（u7-staff-access）のコードのまとめ

承認された計画（`code-generation-plan.md`）の Step 1 から 50 を、6 つの段階に分けて作りました。コミットは PC のブランチ `bolt/u7-staff-access` だけにあり、push もマージもしていません。

| 段階 | コミット |
| :--- | :--- |
| 1 失敗の数と 30 分の判断 | 49017b1、3a1373c |
| 2 保存先とログイン | 7b78c8a、034c026、30cc883、804b9b8 |
| 3 再設定と停止のコマンド | 003eb2a、a8ec6e7 |
| 4 入り口と S1 の時間切れ | acd6b18 |
| 5 知らせの窓とタブどうし | bf5a9a3、e1dee32、318f9cb |
| 6 測定と仕上げ | f4bd791、133fe05 |
| レビューの所見の手直し | 9dc291a（閉じた画面の時計）、29619ba（`registerStaff` の説明） |

構造の変更（refactor、test の土台）と動作の変更（feat）は、別のコミットにしました。`aidlc/` はコミットしていません。

## 作ったもの、直したもの

ファイルの一覧は `source-manifest.json` にあります。

- 業務の規則（`staffaccess/domain`）：`LoginFailure`（5 回で 15 分止める、15 分で古くなる）と `SessionTimeout`（30 分、24 時間の片付け）。行カバレッジは 100% です
- 受け取る側（`staffaccess/application`）
  - 名前ごとの区切りと失敗の数の入れ物 `LoginFailures`（10,000 の名前まで、2 秒で取れなければ故障）
  - `login` に `Suspended` を、`checkSession` に `Expired` を、`Session` に `expiresAt` を足しました
  - 延ばさない確かめ `checkExpiry`（`active`、`ended`、`notLoggedIn`）、`resetPassword`、`disableStaff`、`registerStaff` の `AlreadyExists` を足しました
- 管理用のコマンド（`bootstrap`）：`reset-password`、`disable-staff` を足し、`register-staff` は同じ名前を断ります
- 入り口と画面（`gateway`、`staffui`）
  - 30 分たった要求は `/staff/login?reason=expired` に移し、クッキーと預かった写真を片付けます。利用を止めた人は理由なしの S1 に移ります
  - 答えに残りの時間（`Bouquet-Session-Remaining`）を付けます。「続けて使う」は `GET /staff/session`、延ばさない確かめは `GET /staff/session/expiry` です
  - S1 に、止める文と 30 分の文を足しました
- 画面の動き（`app.js`、`parts.html`）
  - S2 から S6 で、終わる 2 分前に知らせの窓を出します。「続けて使う」か Esc で延びます
  - 終わる時刻には延ばさない確かめをして S1 に移り、5 秒答えがなければ画面を閉じます
  - ログアウトは `fetch` で送り、決まった答えでなければフォームを送り直します
  - 保存場所には、終わる時刻と「終わった」だけを書きます。受けたタブは確かめてから移ります。保存場所が使えなければ、タブごとに数えます
- 運用：`bouquet:staff-password`、`bouquet:staff-disable` のタスクと、手順書の 3.2.1 から 3.2.3 を足しました
- 受け渡しなどの文書（追加だけ）：CT9 に `checkExpiry` と決まり 1 行、design-system-mapping の「窓」の行、accessibility-checklist の「設計で気を付けたこと」に 1 行

保存する表と列は変えていません。表の形の番号は 6 のままです。依頼者のデータのファイルの作り直しは要りません。

## 試験

最後の `npx gulp bouquet:verify`（レビューの所見の手直しのあと）は終了コード 0、24 分でした。書き方の検査の警告は 0 件です（checkstyle 0 件、分岐の複雑さは 10 以下）。

| 種類 | 件数 | 失敗、誤り、飛ばし |
| :--- | ---: | ---: |
| 単体の試験 | 1,165 | 0 |
| 画面などの試験（Chrome と Edge） | 193 | 0 |

画面などの試験は、手直しで足した `closedScreenIgnoresLaterExtension` の 2 件（Chrome と Edge）の分だけ、前の 191 件から増えました。カバレッジの下限はすべて満たしました。手直しの前の値で、行カバレッジは全体で 96.2% です。`domain` ごとでは、staffaccess、inventory、inventoryprojection が 100%、ordering が 98.8%、productcatalog が 96.5% でした（下限は全体で 80%、`domain` で 90%）。

`npx gulp bouquet:perf` は 20 件すべて成功しました（21 分）。U7 で足した測りの結果です。どれも 20 回中 20 回が基準のとおりでした。

| 測り | 結果 |
| :--- | :--- |
| ログインの 5 つの結果（NFR1.21） | 真ん中 92 から 261 ms、最大 278 ms |
| 知らせの窓が開くまで（NFR1.23。0.2 秒前から測る） | 真ん中 220 ms、最大 310 ms（基準 1 秒） |
| 「続けて使う」で窓が閉じる | 最大 74 ms |
| S1 に移るまで（入力を残す、窓を開く、ほかのタブ）（NFR1.24） | 最大 270 ms |
| 断るまでの時間の差（NFR5.4、NFR5.7） | どの組も真ん中の差は 2% 未満（基準 20%） |
| 8 人の同時利用（ログイン、ログアウト、「続けて使う」、延ばさない確かめを含む）（NFR2.19） | 23 の操作がどれも 2 秒以内、失敗 0 件 |

人が見て確かめる写真（NFR9.21）は、`apps/bouquet/target/u7-screens/` に 9 枚あります（S1 の 3 つの文、S2 から S6 の知らせの窓、答えがないときの画面）。

## 計画との違い

詳しくは `memory.md` の Deviations にあります。主なものは次のとおりです。

- 計画の表になかった試験 2 件（`StaffAccessTest.logsInWithNewSession`、`secretsAreNeverPrinted`）を、`expiresAt` を足すだけで書き直しました（Q13）
- 作る前から通った試験があります。Step 9、24 の一部、27、29 の一部、33、36 の「延びる」4 件、38 の偽りの「終わった」3 件、40、42 です。今の作りがすでに満たしていたか、作る順が前後したためです
- 時刻を進める土台の `newPage` を、画面ごとではなく、まとまりごとに時計を入れる形にし、`Browsers.newContext` を足しました（同じブラウザーのタブどうしの試験のため）
- 通しの試験では、動いているアプリがデータのファイルを開いているので、試験の側の `StaffCommandRunner` で本物のコマンドの組み立てを動かしました
- 測りの中で、ほかのタブから「終わった」を受けたタブが、S1 に移る途中で移り直す誤りが見つかり、直しました
- コードのレビューの所見で、画面を閉じたあとにほかのタブが終わる時刻を延ばすと、閉じた画面の時計が取り除いた知らせの窓を開こうとして例外になることが分かりました。再現する画面の試験（`closedScreenIgnoresLaterExtension`）を先に書いて失敗を確かめ、閉じたあとは時計が何もしないように直しました。あわせて、`registerStaff` の説明を `AlreadyExists` を返す今の動きに合わせました（文書だけのコミット）
- 決まりに反して、計画の印 7 つと import 1 行を `sed -i` で書き換えました。また、Step 1 の出力をファイルに書き出したこと、Step 11 で `git checkout --` を使ったことがあります。どれも依頼者の変更には触れていません

## 用語集に足す候補

用語集のファイルがないため（U5 と同じ）、ここに書きます。

| 業務の言葉 | コードの名前 |
| :--- | :--- |
| 止める（5 回の誤りで 15 分） | `LoginFailure`、`LoginResult.Suspended` |
| 時間切れ（30 分操作がない） | `SessionTimeout`、`SessionCheck.Expired` |
| 延ばさない確かめ | `StaffAccess.checkExpiry`、`ExpiryCheck` |
| 知らせの窓 | `session-warning`（`parts.html`） |
| 利用の停止 | `StaffAccess.disableStaff`、`disable-staff` |
| 再設定 | `StaffAccess.resetPassword`、`reset-password` |

## 依頼者に確かめてほしいこと

- 答えがないときに画面を閉じると、本文だけを入れ替えるため、上のメニューと「ログアウト」は残ります（`closed.png`）。メニューも消すかを決めてください
- 止めている名前への答えは、パスワードを確かめないため、ほかの断り（約 250 ms）より速く返ります（約 90 ms）。止めていることは画面で示すので隠す対象ではないと考え、止めている名前どうしの差だけを確かめました
- 統合先（`claude/windows-aidlc-run`）へのまとめと push は、まだしていません。時期と宛先を決めてください
