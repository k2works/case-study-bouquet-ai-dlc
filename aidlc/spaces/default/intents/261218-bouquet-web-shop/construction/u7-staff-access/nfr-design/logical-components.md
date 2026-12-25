# 動くものの分け方：U7 スタッフの入り口

非機能の設計を、どのコードが受け持つかを決めます。

- 業務の部品と頼る向きは、[部品の一覧](../../../inception/domain-design/components.md)にあります。
- 受け渡しは、[契約](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT9 にあります。
- 技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）にあります。
- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。

[U1 の LC1 から LC5](../../u1-walking-skeleton/nfr-design/logical-components.md) から [U5 の LC18 から LC20](../../u5-order-desk/nfr-design/logical-components.md) までは、そのまま続きます。番号はその続きです。部品どうしの新しい矢印はありません。gateway は、今までどおり staffaccess と staffui に頼ります。

## LC21 U7 で足すものと変えるもの

| まとまり | 足すもの、変えるもの | 受け持つ設計 |
| :--- | :--- | :--- |
| `staffaccess` の `domain` | 失敗の数（仮に `LoginFailure`）、止める判断と 0 に戻す判断、30 分と延ばさない確かめの判断。`StaffAccountRepository` に再設定と停止、`StaffSessionRepository` に 24 時間の片付けと人ごとの削除を足す | SD34、RD55、RD56 |
| `staffaccess` の `application` | `StaffAccess` に、名前ごとの区切り、区切りの中の書き込みのひとまとまり（`TransactionTemplate`）、失敗の数の入れ物、名前の鍵の値、`checkExpiry`、`resetPassword`、`disableStaff` を足す。`checkSession` が `expiresAt` を返す。`SessionCheck` に `Expired`、`ExpiryCheck`（`Active`、`Ended`、`NotLoggedIn`）、`LoginResult` に `Suspended` | SC16、SC17、SD36、SD37、RD48、RD50、OD14 |
| `staffaccess` の `infrastructure` | `JdbcStaffAccountRepository` と `JdbcStaffSessionRepository` に、足した読み書きの SQL | SC18、RD48 |
| `gateway` | `StaffGateFilter` に、残りの時間のヘッダー、`expired` と `notLoggedIn` のときの片付けと移る先。`PublicAddresses` に延ばさない確かめを足す | SD37、SD38、SD39、RD47 |
| `staffui` | `SessionController`（仮。延ばさない確かめと「続けて使う」）、`EndedSessions`（仮。写真を捨てる公開の入り口）、`LoginController` の理由と断る文と、S1 を開いたときの片付け（クッキーと写真）、`StaffScreenAdvice` の残りの時間 | SD35、SD37、SD38、RD47 |
| 画面のひな型 | 共通の `head` の `meta`、共通の部品の知らせの窓、S1 の 3 つの文 | SD38、RD52、NFR9.22 |
| 全画面用の動きのファイル | 画面の時計、知らせの窓、延ばさない確かめ、`fetch` のログアウト、保存場所の分け合い、答えがないときの 5 秒の待ち | PD30、SD39、SD42、SD43、RD51、RD54 |
| `bootstrap` | `BouquetApplication` の分かれ道に `reset-password` と `disable-staff`。`CommandConfiguration` に `@EnableTransactionManagement` と `DataSourceTransactionManager` | SD40、RD48 |
| `shared` の `operationlog` | U7 の記録の方法 | OD14、OD15 |
| 試験 | `AdjustableClock`、`ClockedScreenTestApp`、`StaffSeed` のまとめての登録、`ScreenSpeedPerf` と `ConcurrentUsePerf` の直し | RD53、PD31、SD41 |

- 変えないもの：表の形と索引（形の番号 6）、`pom.xml` のカバレッジの下限、クッキーの属性、受け取る側の上限（8 KB）、`EntryTestApp`
- 部品の境目の検査（ArchUnit）は変えません。時計を読むのは、今までどおり画面の部品、gateway、bootstrap だけで、StaffAccess は時刻を引数で受けます

## LC22 失敗が広がる範囲

| 止まるもの | 影響 | 影響を受けないもの |
| :--- | :--- | :--- |
| 名前ごとの鍵が 2 秒で取れない | その名前のログインが「もう一度お試しください」になる | ほかの名前のログイン、ログイン中のスタッフ、得意先 |
| 失敗の数の入れ物が上限 | 止めていない古い名前の数が捨てられる。すべてが止めている名前なら、新しい名前は `suspended` | ログイン中のスタッフ、得意先 |
| ログイン中の状態の行を消せない | その要求が故障の画面になる。クッキーと写真は次の要求で片付ける | ほかのスタッフ、得意先 |
| 延ばさない確かめに答えがない | 5 秒後に画面の中身を消し、決まった文と S1 へのリンクを示す | 受け取る側の状態 |
| 画面の動きのファイルが動かない | 知らせの窓が出ない。30 分を過ぎた次の操作で S1 に理由が出る | ログイン、止めること、時間切れ |
| ブラウザーの保存場所が使えない | タブごとに数える。ほかのタブに伝わらない | 受け取る側の 30 分 |

## LC23 みんなで使うもの

| もの | 使う部品 | 守り方 |
| :--- | :--- | :--- |
| `staff_session` の表 | StaffAccess だけ | 書き込みはひとまとまりの中だけ |
| 失敗の数の入れ物と名前の鍵 | StaffAccess の `application` だけ | 書き込みは名前ごとの区切りの中で行う。区切りの外からの片付けと追い出しは、書き換えない値と `remove(key, 読んだ値)` で行い、鍵は持ったまま `locks.remove(key, lock)` で捨てる（SC16、SC17） |
| 預かった写真（`PendingPhotos`） | staffui の中だけ。gateway は `EndedSessions` を通す | 今のまま |
| ブラウザーの保存場所 | `app.js` だけ | 2 つの名前だけを使う |

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | LC21 の bootstrap、staffaccess の application、staffui の行と、LC23 の失敗の数の行を、見直しの直しに合わせた | 見直し（review-01）の指摘 2、3、4 |
