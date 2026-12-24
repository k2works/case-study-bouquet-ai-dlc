# U5 のコードの計画

## Summary

- Builds: 得意先の登録とログイン（C1、C1-2）、花束の一覧と詳細と届け日の暦（C2）、注文の入力と確かめと確定（C3）、注文の完了と履歴（C4）、社内の受注の検索と表示（S6）、得意先の検索と仮のパスワードの発行（S9）、受注の状態の移し口（`changeStatus`）、受けられるかの判定（K7）、下書きと期限切れの一括の削除、注文番号の連番、受注と使用予定のずれの確認（`./bouquet check-orders`）
- Touches: `src/` の `web`（`staffweb` から取り出す新しい共通の部分）、`customerweb`（新）、`ordering`（新。`ordering/calculation` の保存を知らない計算を含む）、`accounts`（得意先を足す。`accounts/calculation` を新しく作る）、`stockplanning`（K7 を足す。`ShipJudgement`）、`catalog`（K4 `lockProduct`）、`shared`（`Actor.customer`、`Refusal`）、`staffweb`（S6、S9。取り出しの後）、表の変更 1 つ（番号 5）、動いているかの確かめ（`HealthProbe`）、`cli`（`CheckOrders`）、`bouquet`（命令 `check-orders`）、`build.gradle.kts`（`calculationCoverage` の規則 2 つと `calculationTargetsExist`）、`docker/test/bouquet-test.sh`、`docs/operations.md`、U3 の `ScaleData`、`contract-summary.md` に追加
- Tests: 約 330 件を足す（小さなテスト約 90、本物の PostgreSQL とつないだテスト約 170、ブラウザを動かすテスト約 50、ほかに速さの測定 12 場面と入れ物の確かめ 11 手順）。失敗するテストを先に書く。件数は計画の見積もりで、部品ごとに 5 から 8 件（Standard）を下限にする
- Adds: なし。新しい表 6 つと連番 1 つ（`customer`、`customer_session`、`customer_login_attempt`、`shop_order`、`shop_order_material`、`order_draft`、`order_number_seq`）は、機能の設計（`entities.md`）と NFR の設計（`nfr-design/reliability-design.md` の 9）が求めたもので、手順 14 に名前と理由を挙げる。要件にない設計者の仮置きは `## Assumptions` に書く

もと: 同じ単位の `functional-design/`、`nfr-requirements/`、`nfr-design/`（見直し後の版）、`infrastructure-design/`（見直し後の版）、`contract-summary.md`（K1、K2、K4、K5、K6、K7、K8、K9、K10、K11）、`unit-of-work-story-map.md`。実装の順は `nfr-design/logical-components.md` の 8 に従う（契約の足し、`web` の取り出し、`SafeLocation`、V5、`accounts` と `customerweb`、K7、`ordering`、ずれの確認と規模のデータとつないだテスト）。これに、画面、動かす場所、測定、締めを足す。

この単位は大きい（XL）。1 つの手順が大きすぎて、赤、緑、整えるの間隔が長くならないよう、手順を 60 に分けた。

## 承認すると、この PC に入るもの

新しく取り込む部品はない。テスト用の入れ物とブラウザは、Unit ① で入れたものを使う。`docker/test/bouquet-test.sh` は、U4 のコミット `f76d31b` を `git archive` で取り出して、捨てる場所に U4 の版を作る（Git の履歴にある。ネットワークの新しい取り込みはない）。`./gradlew` の依存の鍵ファイル（`gradle.lockfile`）は変えない。Argon2id の実装は、今ある部品を使う（反復 7、19,456 KiB、並列 1 は変えない）。

## 前の段階の指摘を、ここで解決する

| 指摘 | 決めたこと | 手順 |
|---|---|---|
| 確定が共通の門（8 席）を埋めて、U3、U4 の書き込みを止めないこと（U4 で「門 8 席/5 秒」を見落とした前例） | 確定専用の `OrderGate`（6 席、待ち 5 秒）を通した後に `runChangingStock` を通す。残りの 2 席は U3、U4 が使える。呼び出しの形を ArchUnit とつないだテストで守る | 32、33、36、42 |
| 担当者の確かめ（`logIn`、`changePassword`）が、確かめの間も接続を持つ（接続の最悪が 21 本で 20 本を超えうる） | 枠を分ける。担当者 4 から 2、得意先 6（取引の外）。接続は 8 + 6 + 1 + 2 = 17 本で残り 3 本。混在のテストを足す | 5、24、56 |
| `BusyException` が 503 の失敗の画面に流れる | 得意先の入口が `lock-timeout`（原因 gate、`password-limit`、`connection`）に写し、得意先向けの枠で入力を残す。`FailureController.inputsOf` は使わない | 24、36、46 |
| `calculationCoverage` は `element = "PACKAGE"` と `includes` と `classDirectories` の `include` が要り、名前の間違いで何も見ずに通る（U4 の前例） | `ordering/calculation` と `accounts/calculation` の規則を別に足し、`calculationTargetsExist` を毎回動かす。対象を 1 つずつ割って失敗を確かめる | 52 |
| `CheckData` の `CHECK-` と、`ScaleData` の `LOAD-J-…` が、`O` と 6 桁の形に合わず、1 受注 3 行と材料の写し 2 から 5 行が食い違う。`stockplanning` から `ordering` を呼ぶと輪になる | `plannedUseTotals` は `CHECK-` を除く。`CheckData` は受注を作らない。`ScaleData` は `O` と 6 桁、1 受注 3 行、使用予定と 1 対 1 に直す。5 状態の受注は、テストだけの `OrderCase` が作る | 26、50、51 |
| V5 の上げ下げ（U4 から U5）と、控えから戻した後の連番 | V5 の最後の文（使用予定の `O` 番号の最大まで連番を進める。最大 0 は進めない）。入れ物の確かめ 11 手順。限り（番号の再利用）を手順書に明記し、事業責任者に確かめる | 13、14、53、54、55 |
| `web` の取り出しで、`EntryFilter`、`RequestLog`、`RequestFacts`、`Routes` が `staffweb` の部品に頼っている | `Refusal`、`Paths`、`ActorLabel`、`Area`、`FailureKind` で切り、`web` は `shared` のほかに頼らない。既存の社内の画面と記録のテストは、そのまま通す | 6 から 10 |
| `SafeLocation` の許可の一覧と、実コードの `@RequestParam` の名前との差 | 機械で洗い出すテストを足す。U4 の入力と受け取りの比べ、U3 の `date`、`days`、`columns` の再読み込みを名前を挙げて動かす | 11、12 |
| ログイン前の合言葉は署名しない 2 重の送信（4 つの条件つき）。公開前の見直しは作らない | 条件（一定時間の比較、直後に値を替える、`HttpOnly`、`SameSite=Lax`、`Path=/shop`、30 分）をテストで確かめる。公開前の対策は作らない | 22 |
| 測っていない見積もり（取引の中の時間、門 6 席、暦、ハッシュ、ヒープ、接続の内訳、掃除、`container` の時間） | 測定の手順は、目標を満たしたときだけ `[x]` にする。測った値を記録し、目標は変えない | 56、57、58、59 |
| 事業責任者への確認 1 点（控えから戻した後の注文番号の再利用） | 仮の決めのまま進め、手順書に限りを書き、確認の結果を `code-summary.md` に残す | 14、55、60 |

## 作り方の決まり

- Unit ① から ④ の決まり（パッケージ、`data-testid`、1 つの振る舞いごとに、失敗するテスト、通すコード、整える）を守る。
- Unit ① から ④ のテストは、通したままにする。業務の決まりが変わったために直すテストは、どれをなぜ直したかを `tdd-evidence.md`（この計画と同じ場所）に書く。期待を緩めるためには直さない。`web` の取り出しは、テストの置き場所の移動と import の直しだけにし、期待は変えない。
- 失敗を見た結果と、通った結果を、手順ごとに `tdd-evidence.md` に残す。
- 保存を知らない計算の部分（`ordering/calculation`、`accounts/calculation`、`stockplanning/calculation` の `ShipJudgement`）は、保存、画面、時計を知らない（ArchUnit が守る）。日付は引数で受ける。
- 確定は `OrderGate`（6 席）→ `runChangingStock`（8 席）の順に通し、`runInOneTransaction` と `runKeepingChanges` を直接呼ばない。押さえる順は、得意先、単品（コードの昇順）、商品（使われた印があれば共有、なければ更新）、受注。注文番号は押さえを持たない連番から、`reserveUses` の前に取る。
- 接続の設定（主の組 20 本、接続待ち 5 秒、`lock_timeout` 5 秒、`statement_timeout` 10 秒）と共通の門の値（8 席、5 秒）は、U1 のまま変えない。U5 の都合で変える必要が出たら、本人に相談する。確定の門（6 席）、暦の門（6 席、3 秒）、得意先の確かめの枠（6）、担当者の確かめの枠（2）は U5 の値で、測定で変えてよい。
- 得意先の画面は、得意先に単品の名前、本数、日付の理由を見せない（BR30.3）。得意先の注文は操作の記録に残さない（BR31.9）。氏名、メールアドレス、届け先、パスワード、ログインの値、合言葉、送信ごとの番号、メールアドレスの要約を、どの記録にも出さない。
- 公開前の見直し（HTTPS と `Secure`、接続元ごとの回数の制限、署名、`Sec-Fetch-Site` と `Origin` の確認、保存時の暗号化、自動登録の防止）は、**作らない**。
- 測っている最中の目標を、通すために変えない（性能、行の割合、時間）。測定の手順は、目標を満たしたときだけ `[x]` にする。満たせないときは `[ ]` のまま、直して測り直すか、本人に相談する。
- 手順の書き方: 各手順に、Red（失敗するテストを先に書き、失敗の出力を `tdd-evidence.md` に残す）、Green（通す最小のコード）、Refactor（整える。テストは緑のまま）、対象のファイル、完了条件、追跡する BR と NFR を書く。小さな手順や、テストの対象でない手順（設定、文書）は、該当しない項目を省く。

## 手順

### 土台

- [x] Step 1: 実物の確かめと骨組み
  - Red: なし（読むだけ）。
  - Green: `contract-summary.md` の K1、K2、K4、K5、K6、K7、K8、K9、K10、K11 の形と、コードの実物を読み、`code-summary.md` に結果を書く。読むもの: `Transactions.runChangingStock`、`ConnectionPools`、`Passwords`、`Accounts.logIn`/`changePassword`、`HealthProbe`、`RequestFacts`、`EntryFilter`、`RequestLog`、`Routes`、`StaffGateFilter`、`ReturnPath`、`FailureController.inputsOf`、`CheckData`、`ScaleData`、U2 の仕入先と単品と商品の停止の押さえる順、`bouquet`、`bouquet-test.sh`、`build.gradle.kts`、`ArchitectureTest`、`afterMigrate.sql`。nfr-design と infrastructure-design が前提にした実物（枠 4、`ConcurrencyLimit(8, 5s)`、20 本、`planned_use` の `UNIQUE (order_number, item_code)`、`@RequestParam` の名前 38 種）が、今も同じことを確かめる。違いがあれば、`code-summary.md` に書き、本人に相談する。足りない名前（K2 `identifyCustomer`、K7、K8 の入口）は `contract-summary.md` に `added_by: U5` で書き足す（今ある名前と意味は変えない）。骨組みとして、`bouquet.web`、`bouquet.customerweb`、`bouquet.ordering`、`bouquet.ordering.calculation`、`bouquet.accounts.calculation` のパッケージと、仮の値の定数の置き場所（`OrderLimits`、`DraftLimits`、`SessionLimits`）を置く。
  - 対象: `contract-summary.md`、`code-summary.md`、各パッケージの `package-info.java`。
  - 完了条件: 読んだ結果が `code-summary.md` にあり、設計の前提との違いが 0、または書かれている。
  - 追跡: BR35.2、NFR7.14、NFR7.18、NFR6.5。
- [x] Step 2: `u5` の印と、基準線
  - Red: `@Tag("u5")` を付けたテストが、小さなテスト、つないだテスト、ブラウザのテスト、速さの測定のそれぞれで 1 件動くかを確かめる（動かなければ失敗）。
  - Green: `./gradlew test -Punit=u5` などの命令が、`u5` の分だけを動かすようにする。`unit-test-instructions.md` の命令を使えるようにする。
  - Refactor: 基準線として、着手前の `./gradlew verify` を 1 回通し、通ったテストの数と行の割合を `tdd-evidence.md` に書く（後の手順で、既存のテストが減っていないことを比べる）。
  - 対象: `build.gradle.kts`（印の選び方だけ）、`unit-test-instructions.md`、`tdd-evidence.md`。
  - 完了条件: 4 種類で `u5` の印の 1 件が動き、基準線が記録されている。
  - 追跡: NFR13.7。

### 契約の足し（実装の順 1）

- [x] Step 3: K1 `Actor.customer(customerId)`
  - Red: `shared.Actor` に、`Kind.CUSTOMER` の `Actor` を作る入口があり、`isStaff()` が偽、`staff`/`system` の既存の振る舞いが変わらないことのテストを書く。
  - Green: `Actor.customer(String)` を足す。
  - Refactor: 名前と注釈を `staff`、`system` とそろえる。`contract-summary.md` の K1 に `added_by: U5` で書く。
  - 対象: `shared/Actor.java`、`shared/ActorTest.java`、`contract-summary.md`。
  - 完了条件: U1 から U4 の `Actor` のテストが通り、新しいテストが通る。
  - 追跡: NFR7.18、BR31.2。
- [x] Step 4: K4 `lockProduct(productCode, mode)`
  - Red: U2 の既存のテストを先に動かして通すことを記録する。続けて、`Catalog.lockProduct(code, SHARED|UPDATE)` が、`FOR SHARE`/`FOR UPDATE` で押さえ、`getProducts` と同じ形に `isUsed` を足して返すこと、商品がなければ空、取引の外では使えない（`TransactionSynchronizationManager.isActualTransactionActive` の確かめ）こと、U2 の `changeProduct` が同じ入口の `UPDATE` を使って同じ結果になること、共有で押さえた商品の `markUsed`（`isUsed` が偽でも更新が要る場合）で行き詰まらないための「まだ印がなければ更新」の使い分けのテストを書く。
  - Green: `CatalogStore.lockProduct`（更新だけ）を、この入口の `UPDATE` に置き換え、`Catalog.lockProduct` を足す。
  - Refactor: U2 の `changeProduct` と整える。`contract-summary.md` の K4 に `added_by: U5` で書く。
  - 対象: `catalog/Catalog.java`、`catalog/CatalogStore.java`、`catalog/CatalogLockProductTest.java`（つないだテスト）。
  - 完了条件: U2 の既存のテストが通ったまま、新しいテストが通る。U2 の仕入先の停止が単品より先に仕入先の行を押さえる経路があれば、`code-summary.md` に書き、本人に相談する。
  - 追跡: BR31.2、BR35.2、NFR7.18、NFR5.10。
- [x] Step 5: パスワードの確かめの枠（担当者 2、得意先 6）
  - Red: `Passwords` に、担当者用の枠（2、待ち 5 秒）と得意先用の枠（6、待ち 5 秒）があり、担当者の 3 件目は待つこと、得意先の確かめが担当者の枠を使わないこと、枠の待ちきれが `BusyException` になること、担当者の `logIn` が取引の中で確かめる挙動が変わらないことのテストを書く。U2 の既存の枠 4 のテストは、どれをなぜ 2 に直したかを `tdd-evidence.md` に書く。
  - Green: `Passwords` の枠を 2 つにする（定数 `STAFF_VERIFY = 2`、`CUSTOMER_VERIFY = 6`）。
  - Refactor: `matchNobody` と `runWithinLimit` の使い方をそろえる。
  - 対象: `accounts/Passwords.java`、`accounts/PasswordsTest.java`。
  - 完了条件: U1、U2 のログインと新しいパスワードのテストが通る。
  - 追跡: NFR1.27、NFR4.10、NFR7.14、NFR7.19。

### `web` の取り出し（実装の順 2）

- [x] Step 6: `Refusal`、`Paths`、`ActorLabel`、`RequestFacts.ACTOR`
  - Red: ArchUnit の規則 11（`bouquet.web` は `shared` と標準だけに頼る）を書き、今は落ちることを記録する。`shared.Refusal`（`NOT_LOGGED_IN`、`ADMIN_ONLY` などの定数。`Accounts` の定数は同じ値の別名として残る）、`web.Paths`（`ASSETS`、`LIVE`、`READY`）、`web.ActorLabel(key, id)` のテストを書く。
  - Green: 3 つを足し、`StaffGateFilter`、`Accounts`、`RequestLog`、`EntryFilter` の参照を新しい名前に切り替える。`RequestFacts.IDENTITY` を `ACTOR`（`ActorLabel`）にし、社内の関門は `StaffRequest.IDENTITY`（`StaffIdentity`）を別に持つ。
  - Refactor: 参照の重複を消す。
  - 対象: `shared/Refusal.java`、`web/Paths.java`、`web/ActorLabel.java`、`web/RequestFacts.java`、`staffweb/StaffGateFilter.java`、`accounts/Accounts.java`。
  - 完了条件: 既存の社内の画面と記録のテストが、期待を変えずに通る。
  - 追跡: NFR3.20、NFR3.22、NFR4.11。
- [x] Step 7: `FailureKind`、`CommonFailure`、`Area`、`StaffArea`
  - Red: `Area` の 7 つの入口（`covers`、`actorKey`、`hasSessionCookie`、`loginPath`、`checkRequest`、`send`、`healthPaths`）の振る舞いを、`StaffArea` のテストで書く。`CommonFailure`（状態の番号と文言だけ）と社内の `Failure` が `FailureKind` を実装し、既存の失敗の画面の文言が変わらないことのテスト。
  - Green: `Failure` を `CommonFailure`（`web`）と社内だけの `Failure`（`staffweb`）に分け、`StaffArea`（`Uploads` と `StaffCookies` を使う）を作る。
  - Refactor: 名前と注釈を整える。
  - 対象: `web/Area.java`、`web/FailureKind.java`、`web/CommonFailure.java`、`staffweb/Failure.java`、`staffweb/StaffArea.java`。
  - 完了条件: 既存の失敗の画面のテストが変わらず通る。
  - 追跡: NFR3.22、NFR1.23。
- [x] Step 8: `EntryFilter`、`RequestLog`、`SecurityHeaders` を `web` へ
  - Red: 取り出しの前の `EntryFilter`、`RequestLog` のテスト（守りのヘッダー、宛先の名前の確かめ、問い合わせ番号、失敗の受け止め、要求の記録にクエリ文字列がない）を `web` の下に移し、移した先で落ちることを確かめる（クラスがない）。`SecurityHeaders` が、経路で `Referrer-Policy` を選ぶテストを書く。
  - Green: `EntryFilter`、`RequestLog` を `web` に移し、`Area` の一覧から入口ごとの違いを受ける。`SecurityHeaders` を足す。
  - Refactor: 依存の向きを整える。
  - 対象: `web/EntryFilter.java`、`web/RequestLog.java`、`web/SecurityHeaders.java` と各テスト。
  - 完了条件: 既存の守りのヘッダーと要求の記録のテストが、期待を変えずに通る。
  - 追跡: NFR3.5、NFR3.29、NFR4.11、NFR1.23。
- [x] Step 9: `Routes`、`@Screen`、`SafeReturn` を `web` へ
  - Red: `Routes` が `@Screen` と `@CustomerScreen` の両方を「進んでよい画面」として数えること、`SafeReturn` が登録済みの画面の経路だけを許すこと（社内の `ReturnPath` と同じ結果）のテストを書く。
  - Green: `Routes`、`@Screen` を `web` に移し、`@CustomerScreen` を足す。`ReturnPath` の判定を `SafeReturn` に取り出し、社内は `SafeReturn` を使う。
  - Refactor: 名前を整える。
  - 対象: `web/Routes.java`、`web/Screen.java`、`web/CustomerScreen.java`、`web/SafeReturn.java`、`staffweb/ReturnPath.java`。
  - 完了条件: 既存の戻り先（`next`）のテストが通る。
  - 追跡: NFR3.6、NFR3.20。
- [x] Step 10: 層の規則と、既存のテスト全部
  - Red: `ArchitectureTest` の層の規則に `web`、`customerweb`、`ordering` を足し（`ordering` は必須の層）、`web` の頼りの規則 11 を有効にする。
  - Green: `./gradlew test integrationTest e2eTest` を全部通し、通った数が基準線（Step 2）より減っていないことを確かめる。
  - Refactor: 取り出しで出た import の重複、使われなくなった定数を消す。
  - 対象: `ArchitectureTest.java`。
  - 完了条件: 全部通り、規則 11 が通り、移した後の既存のテストの数が減っていない。
  - 追跡: NFR3.22、NFR13.7。

### `SafeLocation`（実装の順 3）

- [x] Step 11: `SafeLocation`
  - Red: 許可の一覧（`security-design.md` の 5.1）の名前と値の形が、元の順で残ること、一覧にない名前と形の外れた値が捨てられること、検索の語を受ける名前（S6 の注文番号、氏名、届け先の氏名、S9 の氏名）と `name`、`phoneNumber`、`key`、パスワード類が名前も値も残らないことのテストを書く。**実コードの `@RequestParam` の名前を機械で洗い出し、一覧にも「残さない」にもない名前が出たら落ちるテスト**を書く（今は 38 種）。
  - Green: `web.SafeLocation` を作る。
  - Refactor: 一覧の定義を 1 か所にまとめる。
  - 対象: `web/SafeLocation.java`、`web/SafeLocationTest.java`、`web/RequestParamNamesTest.java`。
  - 完了条件: 洗い出したテストが通る。名前の差があれば、残すか捨てるかを決めて書く。
  - 追跡: BR31.9、NFR3.27、NFR4.11。
- [x] Step 12: `RequestFacts.LOCATION` への接続
  - Red: 社内の既存の画面で、失敗の画面の再読み込みの先とログイン後の戻り先に、許可した項目だけが残ることのテスト。U4 の購入の入力の失敗後の再読み込みと、受け取りの比べの画面（`item`、`gaps`、`ordered`、`required`）が同じ内容で開き直せること、U3 の在庫予定の画面の `date`、`days`、`columns` の再読み込みのテストを、名前を挙げて動かす。
  - Green: `RequestFacts.begin` が `SafeLocation` を使うようにする。長さだけを数える U4 の `ReceiptController` 以外が `getQueryString` を呼ばないことを ArchUnit で守る（規則 5）。
  - Refactor: 場所を作る処理の重複を消す。
  - 対象: `web/RequestFacts.java`、`staffweb/ReceiptController.java`（呼び出しの確認だけ）、`ArchitectureTest.java`。
  - 完了条件: 既存の戻り先と再読み込みのテストが通り、規則 5 が通る。
  - 追跡: BR31.9、NFR3.27、NFR4.11。

### V5（実装の順 4）

- [x] Step 13: Red。`FifthMigrationTest`
  - Red: U1 から U4 の表に番号 5 の変更を当てられること、2 回続けても変わらないこと、U4 の版が番号 5 の履歴で起動すること（`*:future`）、表の制約（得意先の個人情報の組、受注の個人情報の組、状態と日付の組、`ship_date = delivery_date - 1`、注文番号の形 `^O[0-9]{6}$`、送信ごとの番号が空でない）、索引（メールアドレスの一意、`shop_order_submission_key_idx`、`shop_order_product_idx`、`shop_order_material_item_idx` など）、実行の計画が索引を使うこと、`bouquet_app` の権限（`customer`、`shop_order` は SELECT、INSERT、UPDATE。`shop_order_material` は SELECT、INSERT。`customer_session`、`customer_login_attempt`、`order_draft` は DELETE も。連番は USAGE、SELECT、UPDATE。受注、材料の写し、得意先に DELETE がない）、連番の最初の値（使用予定に `O000007` が残れば 7、`O000000` だけなら失敗せず 1 から、`O` 番号がなければ何もしない、`CHECK-1` と `LOAD-J-1-1` は数えない）のテストを書く。
  - 対象: `src/integrationTest/java/bouquet/shared/database/FifthMigrationTest.java`。
  - 完了条件: 失敗の出力を `tdd-evidence.md` に残す。
  - 追跡: NFR14.8、NFR3.24、NFR2.15、NFR7.20。
- [x] Step 14: Green と Refactor。`V5__customer_ordering.sql`
  - Green: `nfr-design/reliability-design.md` の 9.1 のとおり、表 6 つ、連番、索引、権限、最後の文（最大が 1 以上のときだけ `setval`）を書く。U1 から U4 の表と列は変えない。受注の `shipped_on` と `could_not_ship_on` の組、`delivery_date` と `ship_date` の組を、U6、U7 への引き継ぎとして `code-summary.md` に書く。
  - Refactor: 名前、制約の書き方、権限の書き方を V1 から V4 とそろえる。事業責任者への確認（控えから戻した後の番号の再利用）を `code-summary.md` の未決に書く。
  - 対象: `src/main/resources/db/migration/V5__customer_ordering.sql`。
  - 完了条件: `FifthMigrationTest` が通り、U1 から U4 の表のテストが通る。
  - 追跡: BR31.3、BR32.1、BR35.2、NFR14.8、NFR2.15、NFR9.11。
- [x] Step 15: `HealthProbe` の拡張
  - Red: 更新と、`purchase_order`、`purchase_number_counter`、`customer`（`LIMIT 1`）、`shop_order`（`LIMIT 1`）、`order_number_seq`（`last_value`）の読み取りが 1 つの文であること、文の時間切れ 1 秒が全体の上限であること、`customer`/`shop_order`/連番のそれぞれを壊したとき `/health/ready` が失敗し `probe` に対象が出ること、連番が進まないこと、`healthCheckUsesOwnConnection`（2,000 ミリ秒以下）が通ることのテストを書く。
  - Green: `isReady` の文と、失敗のときの `READS` の一覧に足す。
  - Refactor: 一覧の定義を整える。
  - 対象: `shared/database/HealthProbe.java`、`HealthProbeTest.java`。
  - 完了条件: U4 の確かめのテストが通ったまま、新しいテストが通る。
  - 追跡: NFR10.22、NFR6.1、NFR7.14。

### `accounts` の得意先（実装の順 5）

- [x] Step 16: `accounts/calculation`（保存を知らない確かめ）
  - Red: `CustomerRules`（氏名 1 から 50 文字、メールアドレスの形とそろえ方、パスワード 12 から 64 文字、境目を含む）と `LoginAttemptRules`（失敗 5 回で 15 分の締め出し、成功で 0 に戻す、15 分ちょうどと 1 秒前の状態遷移の表）のテストを書く。
  - Green: `bouquet.accounts.calculation` を作る。Java の標準だけに頼る。
  - Refactor: 定数を `SessionLimits` などにまとめる。
  - 対象: `accounts/calculation/CustomerRules.java`、`LoginAttemptRules.java` とテスト。
  - 完了条件: このパッケージの行の通過が 95% 以上。
  - 追跡: BR29.1、BR29.2、BR29.4、NFR13.7、NFR5.9、NFR15.6。
- [x] Step 17: `CustomerStore` と `LoginAttempts`
  - Red: 得意先の追加、メールアドレスの一意（同時の登録は 1 件）、メールアドレスで探す（そろえた形）、版つきの更新、ログインの状態（SHA-256 だけを保存、最後に使った日時）、試行の数え（メールアドレスの要約ごとの 1 文の upsert。登録のないものも数える）、期限切れの探し方が索引を使うこと、のつないだテストを書く。
  - Green: パッケージの外から見えない `CustomerStore`、`LoginAttempts` を作る。
  - Refactor: SQL を整える。
  - 対象: `accounts/CustomerStore.java`、`LoginAttempts.java`、`CustomerStoreTest.java`。
  - 完了条件: 同時 10 回の失敗で確かめが 5 回に収まる（数えが先）。
  - 追跡: BR29.2、BR29.4、NFR5.1、NFR5.9、NFR2.15。
- [x] Step 18: 登録、ログイン、ログアウト
  - Red: 登録（個人情報を使う目的の表示は画面の手順で。ここは保存と結果）、登録のあとそのままログイン状態になること、登録済みのメールアドレスの案内、ログインの 3 つの場合（登録なし、パスワード違い、使えない得意先）が同じ文言で、同じ時間の形になること（`matchNobody`）、5 回の失敗で 15 分の締め出し、成功で 0 に戻ること、ログインの状態が 60 分で切れ、確かめるたびに最後に使った日時が進むこと、ログアウトで状態が消えること、確かめが取引の外で行われ接続と共通の門の席を持たないこと（途中で止める枠で、接続の使用中の数と門の空きを見る）のテストを書く。時刻は固定する。
  - Green: `CustomerAccounts` の `register`、`logIn`、`logOut`、`identifyCustomer` を作る。ハッシュは得意先の枠（6）で、取引の外。
  - Refactor: 文言を 1 か所にまとめる。
  - 対象: `accounts/CustomerAccounts.java`、`CustomerAccountsTest.java`、`CustomerLoginConcurrencyTest.java`。
  - 完了条件: 3 つの場合の文言が同じで、時間が基準内（1 回 0.25 秒以下は Step 56 で測る）。
  - 追跡: BR29.1 から BR29.4、BR29.6、NFR3.21、NFR4.12、NFR5.1 から NFR5.3、NFR5.7。
- [x] Step 19: `requireActiveCustomer`、`mustChangePassword`、`changePassword`
  - Red: `requireActiveCustomer` が得意先の行を更新の押さえで押さえ（取引の中）、停止中と個人情報を消した得意先を断ること、仮のパスワードの直後は新しいパスワードとログアウトだけが許されること、`changePassword`（12 から 64 文字）が前のパスワードをすぐ使えなくし、版を進め、そのほかのログインの状態を終えること、のテストを書く。
  - Green: K2 `requireActiveCustomer`（更新の押さえつきの形を足す）、`mustChangePassword`、K9 `changePassword`（得意先）を作る。
  - Refactor: 版の進め方（仮のパスワード、停止、消去、パスワード変更だけが進める）を 1 か所にまとめる。
  - 対象: `accounts/CustomerAccounts.java`、`CustomerStore.java`、テスト。
  - 完了条件: ログインの成功と失敗では版が進まないことをテストで確かめる。
  - 追跡: BR29.7、BR31.2、BR35.1、BR35.2、NFR5.10、NFR8.7。
- [x] Step 20: K9 `issueTemporaryPassword`（得意先）、検索、操作の種類
  - Red: 仮のパスワードの発行が、S9 が渡した版と違えば `changed-by-other` で断ること、同じ送信が 2 回届いても先に返した仮のパスワードが使えること、発行でその得意先のログインの状態をすべて終え、ログインの試行の行を消すこと（同じ取引。NFR5.10）、停止中の得意先には出さないこと、24 時間で使えなくなること、`findCustomersByName`（氏名の一部、索引と打ち切り 1.5 秒）、`getCustomerNames`、操作の種類 `customer.temporary-password-issued`（内容は得意先の番号だけ。氏名とメールアドレスを入れない）のテストを書く。U2 の担当者の分（`reissueAdminPassword`）のテストが通ったままであること。
  - Green: K9 の `accountKind = customer` の分を実装し、`registerOperationKind` で操作の種類を登録する。契約の挙動の欄に書き足す（`added_by: U5`）。
  - Refactor: U2 の担当者の分と得意先の分の挙動の食い違いを読んで確かめ、`code-summary.md` に書く。
  - 対象: `accounts/CustomerAccounts.java`、`operationlog` の登録、`contract-summary.md`。
  - 完了条件: 契約の名前と入力は変わっていない。
  - 追跡: BR29.7、BR35.2、NFR5.10、NFR8.7、NFR4.11、AC2.4.1 から AC2.4.4。
- [x] Step 21: ログインの状態と試行の一括の削除（accounts 側）
  - Red: 期限切れのログインの状態（60 分）と試行（15 分）を 100 件ずつ消す入口（`purgeExpiredSessions`、`purgeExpiredAttempts`。`FOR UPDATE SKIP LOCKED`）、1,000 件が 100 件ずつで空になること、別の得意先の行を壊さないこと、実行の計画が索引を使うことのテストを書く。
  - Green: 入口を作る（呼ぶ側は Step 30 の `SweepThrottle`）。
  - Refactor: 削除の文を `ordering` の下書きの文と同じ形にそろえる。
  - 対象: `accounts/CustomerAccounts.java`、`LoginAttempts.java`、テスト。
  - 完了条件: 件数と出来事（`customer-session.purged`、`customer-login-attempt.purged`。`count`、`origin`）が出る。
  - 追跡: NFR2.17、NFR10.20、NFR1.29。

### `customerweb`（実装の順 5）

- [x] Step 22: 得意先の鎖と関門
  - Red: `customerSecurity`（`@Order(1)`、`/shop/**`）と `staffSecurity`（`@Order(2)`）の分け方、許す入口は `/shop/login` と `/shop/register` の 2 つだけ（それ以外は未ログインで `/shop/login` へ）、`bouquet_pure_customer`（`HttpOnly`、`SameSite=Lax`、`Path=/shop`）と合言葉の Cookie（`Path=/shop`）、社内の Cookie では `/shop/**` に入れず、得意先の Cookie では社内の画面に入れないこと（双方向）、毎回の停止と消去の確かめ、`/shop/**` の経路が `customerweb` だけで `staffweb` の経路が `/shop` の下にないこと（`RequestMappingHandlerMapping` を読むテスト）、ログイン前の合言葉の 4 つの条件（一定時間の比較、登録とログインとログアウトの直後に値を替える、`HttpOnly` と `SameSite=Lax` と `Path=/shop` と 30 分、公開前の補強は作らない）、守りのヘッダーと `Cache-Control: no-store` のテストを書く。
  - Green: `CustomerArea`、`CustomerGateFilter`、`CustomerCookies`、鎖の設定を作る。
  - Refactor: 社内の関門と共通の部分を `web` に寄せる。
  - 対象: `customerweb/` の設定とフィルター、`CustomerSecurityTest.java`。
  - 完了条件: 入口の一覧のテストが通り、社内の既存のログインのテストが通ったまま。
  - 追跡: BR29.5、NFR3.1、NFR3.3、NFR3.20、NFR3.22、NFR3.23、NFR3.29、NFR5.8。
- [x] Step 23: 登録とログインの画面（C1、C1-2）
  - Red: 登録の画面に個人情報を使う目的を必ず示し、カード番号の欄を置かないこと、パスワードの確かめの文言、直す点を項目のそばに示し入力（パスワード以外）を残すこと、登録済みのメールアドレスの案内、ログインの失敗の文言（どちらが違うか示さない）、締め出しと店の連絡先の案内、仮のパスワードの直後に新しいパスワードの画面へ進むこと、60 分切れのあとログインの画面へ、のブラウザのテストを Chromium と WebKit で書く。axe、幅 360、768、1,280、キーボードだけで終えられること、JavaScript なしを含める。
  - Green: Thymeleaf の画面、コントローラ（`CustomerLoginController`、`CustomerRegisterController`、`CustomerPasswordController` の想定）、得意先向けの枠（店の連絡先、ログアウト）の骨組みを作る。`data-testid` を付ける。
  - Refactor: 画面の共通の部品を整える。作った画面を自分で開いて見て直す。
  - 対象: `customerweb/` と `templates/shop/`、CSS、`src/e2eTest`。
  - 完了条件: C1、C1-2 のブラウザのテストが通る。
  - 追跡: BR29.1 から BR29.4、BR29.6、BR29.7、NFR11.10、NFR11.11、NFR12.6、AC2.1.1 から AC2.2.4。
- [x] Step 24: 得意先の失敗の画面と、`BusyException` の写し
  - Red: 得意先の入口で、`BusyException`（共通の門と確定の門）が `lock-timeout`（原因 gate）に、確かめの枠の待ちきれが `lock-timeout`（原因 `password-limit`）に、接続の待ちきれが `lock-timeout`（原因 `connection`）になり、社内の「ただいま休止しています」にならないこと、得意先向けの枠で入力（パスワードと届け先は再表示しない）が扱われること、`FailureController.inputsOf` を得意先が使わないこと、予期しない失敗が得意先向けの失敗の画面になることのテストを書く。
  - Green: `CustomerFailureController` と写しを作る。
  - Refactor: 社内の写し（U4）と文言をそろえる。
  - 対象: `customerweb/CustomerFailureController.java`、`Area` の `send`、テスト。
  - 完了条件: 画面の文言が、「混み合っています。もう一度お試しください。」で入力が残る。
  - 追跡: BR31.12、NFR7.14、NFR7.19、NFR10.16。

### K7（実装の順 6）

- [x] Step 25: `ShipJudgement`（保存を知らない判定）
  - Red: 変える前と後の不足を単品ごとに比べ、生じた不足と増えた不足のすべての日が「今日 + その単品のリードタイム」以降なら受ける、1 日でも前なら受けない、受けない原因の不足だけを `blockers` に入れ、最短で入荷できる日を持つこと、境目（リードタイムちょうどの日、1 日前）、不足が生じても受ける（BR31.7）、何も保存しないことのテストを書く。
  - Green: `stockplanning/calculation/ShipJudgement` を作る。
  - Refactor: 名前を整える。
  - 対象: `stockplanning/calculation/ShipJudgement.java` とテスト。
  - 完了条件: `stockplanning/calculation` の行の通過が 95% 以上のまま。
  - 追跡: BR30.2、BR31.7、NFR13.7、NFR1.24。
- [x] Step 26: K7 の `judgeShipDate`、`judgeShipDates`、`reserveUses`、`plannedUseTotals`
  - Red: `judgeShipDate`（`excludeOrderNumber` の使用予定を外して判定）、`judgeShipDates`（今日 + 2 日から 90 日を、単品ごとの在庫予定を 1 回読んだ 1 回の計算で判定し、日ごとに数え直さない）、`reserveUses`（注文番号つきで判定し、受けられれば K5 の `putPlannedUses` で使用予定を置く。判定と登録の間に何も入れない。呼んだ側の取引に加わる）、`plannedUseTotals(今日)`（受注番号ごとの行数と本数。`CHECK-` で始まる番号を除く）のつないだテストを書く。U3 と U4 の判定のテストが通ったままであること。
  - Green: `StockPlanning` に 4 つを足す。
  - Refactor: 判定の入力の組み立てを整える。`contract-summary.md` の K7 を書き足す。
  - 対象: `stockplanning/StockPlanning.java`、`StockPlanningK7Test.java`。
  - 完了条件: `CheckData` の `CHECK-` の使用予定が `plannedUseTotals` に出ない。
  - 追跡: BR30.2、BR31.2、BR31.10、NFR1.24、NFR7.21。

### `ordering`（実装の順 7）

- [x] Step 27: `ordering/calculation`（日付と番号と期限）
  - Red: `DeliveryDates`（届け日は今日 + 2 日から今日 + 90 日、出荷日は届け日の前日。日本時間の 23 時 59 分と 0 時 0 分で最初の届け日が分かれる）、`NearestDates`（選んだ日に近い順、同じ近さは早い日、3 つまで）、`OrderNumberForm`（`O` と 6 桁、999999 の次）、`DraftExpiry`（24 時間の 1 秒前と後）、境目を含むテストを書く。
  - Green: `bouquet.ordering.calculation` に作る。時計は引数で受ける。
  - Refactor: 定数を `OrderLimits`、`DraftLimits` にまとめる。
  - 対象: `ordering/calculation/` とテスト。
  - 完了条件: 保存、画面、時計を使わない（ArchUnit）。
  - 追跡: BR30.1、BR31.3、BR31.4、BR32.1、NFR15.6。
- [x] Step 28: `ordering/calculation`（入力と状態と検索の語）
  - Red: `OrderInputRules`（届け先の氏名、贈り主 50 文字、住所 100 文字、メッセージ 100 文字、電話番号は数字 10 桁か 11 桁、前後の空白を除き文字数で数え、ハイフンを許す。境目）、`OrderStates`（5 つの状態の移り変わりの表）、検索の語の整え、のテストを書く。
  - Green: 作る。
  - Refactor: 文言を 1 か所にまとめる。
  - 対象: `ordering/calculation/` とテスト。
  - 完了条件: `ordering/calculation` の行の通過が 95% 以上。
  - 追跡: BR31.1、BR33.4、BR34.1、NFR13.7。
- [x] Step 29: `OrderNumbers` と受注、下書きの保存
  - Red: 連番を取ること（`nextval`、押さえなし）、取引が戻っても戻らないこと、50 人 × 20 回で重複 0、最大の直前から始めること、999999 を超えたら断る（`order-number-exhausted`）こと、899999 を超えたら警告、`advanceOrderNumberTo`（受注の最大と今の値の大きいほう。何度でも同じ）、連番を取ったあと取引を長く保っても別の得意先の確定が待たされないこと、`OrderStore`/`OrderDraftStore` の追加と読み取りと版つきの更新、実行の計画、のつないだテストを書く。
  - Green: `OrderNumbers`、`OrderStore`、`OrderDraftStore` を作る（`Store` はパッケージの外から見えない）。
  - Refactor: SQL を整える。
  - 対象: `ordering/OrderNumbers.java`、`OrderStore.java`、`OrderDraftStore.java`、テスト。
  - 完了条件: 重複 0、`advanceOrderNumberTo` のテストが通る。
  - 追跡: BR31.3、NFR7.20、NFR2.16、NFR10.19。
- [x] Step 30: `OrderDrafts` と `SweepThrottle`
  - Red: 下書きの保存（確かめに通らない値もそのまま。電話番号は長さの制約だけ）、読むとき 24 時間（`DraftLimits.LIFETIME`）より前なら無いものとして消すこと、前回の届け先を写す、別の得意先の下書きを読めないこと、`deleteDraftOfCustomer`、`purgeExpiredDrafts`（100 件ずつ、空になるまで。U8 の入口）、`SweepThrottle`（30 秒に 1 回、同時に 1 つ、単一スレッド、表ごとに 100 件の削除を最大 20 回、門を通らない、`draft.purged`/`customer-session.purged`/`customer-login-attempt.purged` に `count`、`origin`、行数の見積もりが閾値を超えたら `sweep.backlog`）、60 分切れ、確定の失敗、商品の停止、門の待ちきれのそれぞれのあとで入力が残ること、1,000 件が 100 件ずつで消えること、時刻を固定したテストを書く。
  - Green: 作る。
  - Refactor: 削除の文を accounts 側（Step 21）とそろえる。
  - 対象: `ordering/OrderDrafts.java`、`SweepThrottle.java`、テスト。
  - 完了条件: 要求の答えが一括の削除を待たない（時間を測るテスト）。
  - 追跡: BR32.1、NFR7.22、NFR7.23、NFR1.29、NFR2.17、NFR10.20。
- [x] Step 31: `CalendarService`（暦）
  - Red: 暦の計算（`judgeShipDates` を 1 回）、`CalendarCache`（10 秒、同じ商品の計算は 1 つにまとめる）、`CalendarGate`（6 席、待ち 3 秒。待ちきれなら暦を出さず、日付を選べる形にしない）、文の時間切れ 1.5 秒、選べない日の理由が一言で、単品の名前、日付、本数が応答にも隠れた値にも出ないこと、範囲の外の日の文言、`calendar.computed`（`millis`、`hit`）の出来事、のテストを書く。
  - Green: 作る。
  - Refactor: 取り置きの当たり外れの数え方を整える。
  - 対象: `ordering/CalendarService.java`、`CalendarGate.java`、`CalendarCache.java`、テスト。
  - 完了条件: 暦の応答に単品の名前が出ない。
  - 追跡: BR30.1 から BR30.3、NFR1.24、NFR1.30、NFR10.16。
- [x] Step 32: `OrderGate`（確定の門 6 席）
  - Red: 6 席を持った間に 7 件目が 5 秒待って `lock-timeout`（原因 gate）になり何も始まらないこと、席を返さずに終わらないこと（例外のときも返す）、確定の門が埋まっていても U3、U4 の書き込みが共通の門の残り 2 席で 5 秒以内に通ること、順番どおりの待ち、のテストを書く。
  - Green: 作る（`ConcurrencyLimit(6, 5 秒)` の使い方。新しい部品は作らない）。
  - Refactor: 名前と定数を整える。
  - 対象: `ordering/OrderGate.java`、テスト。
  - 完了条件: 席が必ず返る。
  - 追跡: BR31.12、NFR7.19。
- [x] Step 33: `OrderConfirmation`（確定の取引。正常の流れ）
  - Red: 取引の前の読み取り（送信ごとの番号の確かめ、商品が `listOrderableProducts` にあるか、構成から単品の一覧、届け日の範囲、入力の長さ）、取引の順（`requireActiveCustomer`、単品のコード順の押さえ、`lockProduct`（使われた印があれば共有、なければ更新）、注文番号、`reserveUses`、受注と材料の写し、`markUsed`、下書きの削除）、受注に商品の名前、価格、構成を写すこと（後で商品が変わっても受注が変わらない）、使用予定が材料の写しの本数から作られること、不足が生じても受けること、押さえの順の呼び出しの記録を比べるテスト、`OrderConfirmation` が `runChangingStock` で始まり `OrderGate` を通らずに呼ばない形、のテストを書く。
  - Green: 作る。`order.confirmed`（`millis`、`waitMillis`、`txMillis`）を出す。
  - Refactor: 段の名前の定数を整える。
  - 対象: `ordering/OrderConfirmation.java`、`Ordering.java`（K8 の入口）、テスト。
  - 完了条件: 確定の結果が、注文番号、内容、出荷日で返る。
  - 追跡: BR30.4、BR30.5、BR31.1、BR31.2、BR31.6、BR31.7、BR31.8、NFR1.25、NFR10.17、NFR7.18。
- [x] Step 34: 二重の送信と、最後の 1 個分
  - Red: 同じ得意先、同じ送信の番号の 50 通で受注 1 件、使用予定 1 組、全員に同じ注文番号（`duplicate-submission`）。重複の確かめが下書きの上書きより前にあること、重複のとき下書きを書かないこと、同時に届いた重複が作り直した下書きは、1 回目と同じ内容のときだけ取引の中で消えること、別の得意先の番号は断り、中身は返さないこと、同じ番号で中身が違う送信は断ること、別の得意先 50 人が最後の 1 個分に確定し順に行った件数と同じであること、同じ得意先が別の番号で 2 通送ると先が成功、後が材料不足になること、1 回目のあとに商品が停止されても再送には 1 回目の結果、のテストを書く。
  - Green: 作る。READ COMMITTED で先の確定が見えることを確かめる。
  - Refactor: 重複の確かめの 2 か所（取引の前と得意先の押さえの後）を整える。
  - 対象: `ordering/OrderConfirmation.java`、テスト。
  - 完了条件: 重複 0。
  - 追跡: BR31.5、BR31.11、NFR7.16、NFR7.17、NFR3.26。
- [x] Step 35: 確定の各段の失敗
  - Red: テストだけの差し込みの口で、⑥ から ⑨ の各段に例外を出させ、受注も使用予定も下書きの削除も記録の前のままで、連番だけが進むこと、入力が残ることのテストを書く。構成が取引の前と違えば全部戻して 1 回だけやり直し、2 回目も違えば「もう一度お試しください」になること、送信ごとの番号の一意の制約の違反で取引ごと戻し、取引の外で 1 回目の結果を読み直すこと。
  - Green: 差し込みの口と戻しの経路を作る（製品のコードには本物の経路だけを置く）。
  - Refactor: 失敗の分け方（`reliability-design.md` の 10）を整える。
  - 対象: `ordering/` とテスト。
  - 完了条件: 各段で全部戻る。
  - 追跡: BR31.2、BR31.8、NFR7.15、NFR7.23。
- [ ] Step 36: 待ち、門、ロック、押さえる順
  - Red: 通常の場合（50 人が別々の単品を使う商品を 20 回ずつ確定）で `lock-timeout` が 0 件、集中の場合（50 人が同じ単品）で受けられた件数が順に行った結果と同じ、`lock-timeout` が 5 件以内、出た件は何も変わらず入力が残り同じ番号でやり直せること、ロックを 6 秒保つ操作で 5 秒に `lock-timeout`（原因 lock）、確定の門を 6 件の長い操作で埋めて 7 件目が `lock-timeout`（原因 gate）、共通の門を 8 件で埋めて確定が `lock-timeout`（原因 gate）、確定の門が埋まっていても U3、U4 の書き込みが通ること、門が埋まっていても暦、履歴、ログイン、下書きの保存が影響を受けないこと、確定、受注の状態の変更、商品の変更、U3 と U4 の変更を 10 本の流れで合計 200 件送って行き詰まり 0 と途中までの変更 0、担当者のログイン 2 件、確定 6 件、暦 6 件を同時に動かしても読み取りが接続待ち 5 秒以内に通ること、`BusyException` の写し、のつないだテストを書く。
  - Green: 足りない処理があれば直す。待ちの時間の見積もりが外れたときは、取引の中の目標を、この手順の中で直し、基準は変えない（変える必要が出れば本人に相談する）。
  - Refactor: テストの共通の部品を整える。
  - 対象: `src/integrationTest` の `OrderConfirmationConcurrencyTest` など。
  - 完了条件: 上のすべてが通る。測った値は `tdd-evidence.md` に残す。**測って基準に届かないテストがあるうちは、この手順を `[x]` にしない。**
  - 追跡: BR31.11、BR31.12、BR35.2、NFR7.17 から NFR7.19、NFR7.18、NFR1.25。
- [x] Step 37: 確定のときに受けられなかった場合の近い日の案内
  - Red: 取引を戻し、門の席と押さえを手放したあとの読み取りの取引で `judgeShipDates` を計算し、選んだ日に近い順に 3 つまで示すこと、受けられる日が 1 つもなければ店の連絡先を添えること、単品と本数を示さないこと、入力が画面にも下書きにも残ること、計算が失敗しても断りの案内は出す（日付の案内だけが欠ける）こと、断りの答えが 95% 2 秒以内（NFR1.26）の測定の入口、のテストを書く。
  - Green: 作る。
  - Refactor: 暦への戻り操作の組み立てを整える。
  - 対象: `ordering/OrderConfirmation.java`（取引の外の部分）、テスト。
  - 完了条件: 取引の外で計算している（門の席を持たない）。
  - 追跡: BR31.4、BR30.3、NFR1.26、AC5.2.3。
- [x] Step 38: 履歴と完了の表示
  - Red: 自分の注文だけが見えること、他人の注文の番号と存在しない番号が同じ答えで同じ時間になること、20 件ずつ、新しい順、完了の画面を再読み込みしても新しい注文を作らないこと、状態の表示（5 つ）、履歴の実行の計画が索引を使うこと、のテストを書く。
  - Green: `OrderHistory` を作る。
  - Refactor: 読み取りの打ち切り（1.5 秒）の付け方を整える。
  - 対象: `ordering/OrderHistory.java`、テスト。
  - 完了条件: 他人の番号と存在しない番号の答えが同じ。
  - 追跡: BR33.1 から BR33.4、BR35.1、NFR3.21、NFR1.27、NFR2.15。
- [x] Step 39: `changeStatus` と `acceptedTotals`
  - Red: 5 つの状態の移りの表に沿って移ること、版が違えば何も変えず `changed-by-other`、2 人が同じ受注の状態を変えると片方だけが効くこと、`shipped` と `could-not-ship` が状態と日付を同じ 1 回の更新で書き、表の制約を満たすこと、`changeStatus` は状態だけを変え使用予定と在庫は触らないこと、`acceptedTotals(今日)`（受付済みで出荷日が今日以降の受注ごとの行数と本数）のテストを書く。
  - Green: `OrderStatus` と `Ordering.acceptedTotals` を作る。
  - Refactor: 状態の移りの検査を `OrderStates` に寄せる。
  - 対象: `ordering/OrderStatus.java`、`Ordering.java`、テスト。
  - 完了条件: 押さえる順が得意先、単品、商品、受注の向きで U2 から U4 と逆転しない。
  - 追跡: BR35.2、BR31.10、NFR8.7、NFR7.18。
- [x] Step 40: 受注の検索（S6 の裏）
  - Red: 注文番号、得意先の氏名、届け先の氏名のキーワード、状態、届け日、出荷日で絞ること、50 件ずつ、実行の計画が索引を使うこと、打ち切り 1.5 秒、検索の語が 4 つの場所（要求の記録、動作と操作の記録、要求の場所、失敗の原因の文）に出ないこと、のテストを書く。
  - Green: `OrderSearch` を作る。
  - Refactor: 絞り込みの組み立てを整える。
  - 対象: `ordering/OrderSearch.java`、テスト。
  - 完了条件: 印を付けた語が記録に出ない。
  - 追跡: BR34.1、BR34.2、BR31.9、NFR1.28、NFR2.15、NFR4.11。
- [x] Step 41: K10、K11 の登録
  - Red: 今日の作業の「店の連絡先が未登録」の知らせ（K10 `registerNoticeSource`。順は U3 の表の 5 番目以降）、読み込みの失敗が `todo.source-failed`（種類 `shop-contact`）に残りほかの知らせは出ること、K11 のメニュー「受注」「得意先」の登録、のテストを書く。
  - Green: 登録する。
  - Refactor: U3、U4 の登録と書き方をそろえる。
  - 対象: `ordering/`、`staffweb/` の登録。
  - 完了条件: U3 の今日の作業のテストが通ったまま。
  - 追跡: AC1.6.3、BR34.3、NFR10.23。
- [x] Step 42: ArchUnit の U5 の規則
  - Red: 規則 1 から 10 を書き、落ちるものを確かめる（`ordering/calculation` と `accounts/calculation` は Java の標準だけ、`ordering` と `customerweb` は外へ送る部品に頼らない、`OrderConfirmation` は `runInOneTransaction`/`runKeepingChanges` を直接呼ばず `OrderGate` を通る、`OrderDrafts`/`OrderHistory`/`OrderSearch` は `stockplanning` に頼らない、`getQueryString` の呼び出し、`Store` は外から見えない、輪がない、時刻は渡された時計だけ、画面は JavaScript を直接書かない、`CheckData` は `ordering` を呼ばない、`operationlog` は `ordering` と `customerweb` から使われない）。
  - Green: 落ちたものを直す。
  - Refactor: 規則の名前を整える。
  - 対象: `ArchitectureTest.java` と該当の部品。
  - 完了条件: 全部通る。
  - 追跡: NFR3.22、NFR6.5、NFR7.14、NFR13.7。

### 画面

- [x] Step 43: C2 花束の一覧と詳細と暦
  - Red: 一覧は注文できる商品だけ（停止した商品と、停止した単品を使う商品を出さず、停止を解除すると戻る）、詳細は写真、説明、税込価格（写真がなければ代わりの文字）、数量の欄がないこと、暦は日ごとのラジオボタン（`fieldset` と `legend`、日付と理由を `label`）、選べない日を文字と記号で示し理由は一言、範囲の外の文言、出荷日を届け日と並べて示すこと、単品の名前と本数が出ないこと、幅 360 で週ごとの折り返し、キーボード（矢印と Enter）、axe、JavaScript なし、Chromium と WebKit、のブラウザのテストを書く。
  - Green: 画面、`CustomerProductController` を作る。
  - Refactor: 見て直す。
  - 対象: `customerweb/`、`templates/shop/products`、`src/e2eTest`。
  - 完了条件: 暦の表示が基準（Step 57 で測る）。
  - 追跡: BR30.1 から BR30.5、NFR11.10 から NFR11.11、NFR12.6、AC5.1.1 から AC5.1.5、AC1.3.1、AC1.4.1。
- [x] Step 44: C3 注文の入力と確かめと確定
  - Red: 下書きの保存、確かめの画面（別の画面。小窓にしない）、確定の画面が開くたびに新しい送信ごとの番号を持つこと、前回の届け先を写す操作、入力の誤りを項目のそばに示し入力を残すこと、材料不足のときの近い日の案内と暦へ戻る操作、`lock-timeout` の画面で入力と同じ番号が残ること、60 分切れのあと入り直して入力が残ること、キーボードだけで登録から確定まで終えること、axe、幅 360、768、1,280、のブラウザのテストを書く。
  - Green: 画面と `CustomerOrderController` を作る。
  - Refactor: 見て直す。
  - 対象: `customerweb/`、`templates/shop/order`。
  - 完了条件: 流れ全体がキーボードだけで終わる。
  - 追跡: BR31.1、BR31.4、BR31.5、BR32.1、NFR11.11、NFR7.23、AC5.2.1 から AC5.2.5。
- [x] Step 45: C4 完了と履歴
  - Red: 完了の画面に注文番号、商品、届け日、出荷日、届け先、贈り主、メッセージ、価格、状態を示すこと、履歴の 20 件ずつ、自分の注文だけ、他人の番号と存在しない番号が同じ「見つかりません」になること、axe、幅 360、のブラウザのテストを書く。
  - Green: 作る。
  - Refactor: 見て直す。
  - 対象: `customerweb/`、`templates/shop/orders`。
  - 完了条件: 他人の注文の内容が出ない。
  - 追跡: BR31.8、BR33.1 から BR33.4、BR35.1、NFR3.21、AC5.3.1 から AC5.4.3。
- [x] Step 46: 得意先の画面の横断の確かめ
  - Red: C1 から C4 の全画面で axe の違反 0、状態（5 つ）と断りと入力の誤りが色だけでなく文字と記号で示されること、幅 360、768、1,280 で横に動かさず使えること、外への読み込みがないこと、CSP と守りのヘッダー、`Referrer-Policy`、画面の応答に `Cache-Control: no-store`、Chrome、Safari、Edge の最新版とその 1 つ前の対象は Chromium と WebKit で代表すること、のテストを書く。
  - Green: 直す。
  - Refactor: CSS を自分の場所（`/assets/`）だけにそろえる。
  - 対象: `src/e2eTest`、CSS。
  - 完了条件: 全部通る。
  - 追跡: NFR11.10、NFR11.11、NFR12.6、NFR3.29、NFR3.5。
- [x] Step 47: S6 受注の検索と表示
  - Red: 受注の検索、絞り込み、50 件ずつの移動、受注の表示（詳しい理由を社内の受注担当が見られる）、キーボードだけの流れ、検索の語が記録に出ないこと、`Referrer-Policy: no-referrer`、ログインなしと得意先では使えないこと、社内のどの担当者でも使えること、のテストを書く。
  - Green: `OrderSearchController` と画面を作る。メニュー「受注」。
  - Refactor: 見て直す。
  - 対象: `staffweb/`、`templates/orders`。
  - 完了条件: 検索の語が 4 つの場所に出ない。
  - 追跡: BR34.1、BR34.2、BR31.9、NFR11.12、NFR3.28、AC6.1.1。
- [x] Step 48: S9 得意先の検索と仮のパスワード
  - Red: 氏名の一部で探すこと、仮のパスワードの値を発行の応答の 1 回だけ読める文字で示すこと、版が違えば断ること、停止中には出さないこと、社内の担当者なら誰でも出せること、操作の記録に値が残らないこと、検索の語が記録に出ないこと、キーボードだけの流れ、`Referrer-Policy: no-referrer`、のテストを書く。
  - Green: `CustomerSearchController` と画面を作る。メニュー「得意先」。
  - Refactor: 見て直す。
  - 対象: `staffweb/`、`templates/customers`。
  - 完了条件: 仮のパスワードの値が、どの記録にも出ない。
  - 追跡: BR29.7、BR31.9、NFR5.10、NFR11.12、AC2.4.1 から AC2.4.4、AC9.1.3。
- [x] Step 49: 記録に出さないものの通しテストと出来事
  - Red: 印を付けた値（氏名、メールアドレス、届け先、贈り主、メッセージ、パスワード、仮のパスワード、検索の語）で、登録、ログイン、確定、履歴、検索、仮のパスワードの全部の動きと失敗を通し、動作の記録、操作の記録、失敗の原因の文、要求の記録のどこにも値がないことを確かめる。出来事（`order.confirmed`、`order.rejected`、`order.duplicate-submission`、`customer.registered`、`customer.login-failed`、`customer.account-locked`、`order.number-nearly-exhausted`、`order.number-exhausted`、`order.reconciliation-gap`、`passwords.verified`）の欄が許す一覧だけであること。
  - Green: 足りない出来事を足す。
  - Refactor: 欄の許す一覧を `OperationalLogFormat` と同じ形にまとめる。
  - 対象: `src/integrationTest` の `PrivacyLogTest`、各部品。
  - 完了条件: 値が出ない。
  - 追跡: BR31.9、NFR4.11、NFR10.16 から NFR10.21。

### 動かす場所

- [x] Step 50: `CheckOrders` と `./bouquet check-orders`
  - Red: 受付済みで出荷日が今日以降の受注と使用予定のずれ（行数、本数、受注のない使用予定）を数えること、`CHECK-` の使用予定は数えないこと、出荷日が過去の使用予定は数えないこと、終了番号 0 と 1、ずれのとき `order.reconciliation-gap` がエラーで残ること、読み取りだけであること、`check-orders` の実行中その JVM の接続が 3 本以内であること（`pg_stat_activity`）、5 つの状態の受注を作る `OrderCase`（テストだけが `ordering` を呼ぶ）で受付済み以外が使用予定を持たないこと、`CheckData` が `ordering` を呼ばないこと、のテストを書く。
  - Green: `cli/CheckOrders`、`CommandActions` への足し、`bouquet` の使い方に 1 行、`main` の `case` に `check-orders:0`（`as_app`）を足す。
  - Refactor: 出力の文言を `check-data` とそろえる。
  - 対象: `cli/CheckOrders.java`、`bouquet`、`src/integrationTest` の `OrderCase`、`CheckOrdersTest`。
  - 完了条件: `check-data` の既存のテストが通ったまま。
  - 追跡: BR31.10、NFR7.21、NFR10.21、AC3.2.2、AC3.2.3。
- [x] Step 51: `ScaleData` の直し
  - Red: `ScaleData` の使用予定の番号が `O` と 6 桁（日の順、日ごとの番号の順に 1 から 36,500）、受注が使用予定と 1 対 1（36,500 件、1 受注 3 行の材料の写し）、使用予定を持たない 4 状態の受注 5,000 件（`O036501` から）、得意先 1 万人、ログインの状態（期限切れを含む）、下書き 50 件であること、使用予定の件数 109,500 行が変わらないこと、データの作成後に `CheckOrders` がずれ 0 を返すこと、U3、U4 の速さの測定がそのまま動くことのテストを書く。
  - Green: `ScaleData`（U3 のコードの変更）を直し、受注、得意先、状態、下書きを足す。
  - Refactor: 作成の速さを整える（Git に置かない）。
  - 対象: `src/perfTest/java/.../ScaleData.java`。
  - 完了条件: U3、U4 の速さの測定が通る。
  - 追跡: NFR2.14、NFR1.30、NFR7.21。
- [x] Step 52: `calculationCoverage` と `calculationTargetsExist`
  - Red: `calculationTargetsExist`（`calculationCoverage` の規則の `includes` のそれぞれに、対応するクラスの出力先に `.class` が 1 つ以上あるか。0 件なら対象の名前を出して失敗）を足す前に、その検査が働くことを、綴りを一時的に誤らせて失敗させて確かめる。
  - Green: `build.gradle.kts` に、`ordering` と `accounts` の `rule` 2 つ（`element = "PACKAGE"`、`includes = listOf("bouquet.ordering.calculation*")` と `listOf("bouquet.accounts.calculation*")`、`LINE` 0.95）と、`classDirectories` の `include` 2 つ（`bouquet/ordering/calculation/**`、`bouquet/accounts/calculation/**`）を足す。`calculationTargetsExist` を `calculationCoverage` の前に動かす。`stockplanning` と `purchasing` の既存の規則は変えない。
  - Refactor: `description` と対象の一覧を 1 か所にまとめる。
  - 対象: `build.gradle.kts`。
  - 完了条件: **新しい 2 つの対象を 1 つずつ、一時的にテストから外して、`calculationCoverage` が失敗し割った側の名前が出ることを確かめ**、結果を `tdd-evidence.md` に残して元に戻す。この確かめが終わるまで、この手順を `[x]` にしない。
  - 追跡: NFR13.7。
- [x] Step 53: `bouquet-test.sh`（U4 の版から U5 に上げる。手順 1 から 6）
  - Red: `UNIT4=f76d31b` を足し、`infrastructure-design/cicd-pipeline.md` の手順 1（U4 の版を作る。使用予定に `O000007`（今日 + 5）、`CHECK-1`（今日 + 5）、`LOAD-J-1-1`（今日 − 3）、すべて `BA001`、本数 1、`planned_use_id` は `T1` から `T3`）、2（`unit5` に上げる。写しが 1 つ増える、6 つの表と連番、連番が 7、索引、権限、`/health/ready`）、3（`check-orders` が終了番号 1 で `O000007` だけ。消してから 0）、4（得意先の入口。別の Cookie 入れ。取り違えがない）、5（確定が `O000008`、同じ送信の番号の再送で増えない）、6（もう 1 件 `O000009`、手で `pg_dump`）を書く。得意先の道具（`shop_visit`、`shop_send`、`shop_hidden`。別の Cookie 入れ）を足す。画面の入口の名前は、Step 44 で決まったものに合わせる。
  - Green: 動かして通す。
  - Refactor: 既存の道具（`pass`、`fail`、`check`、`clean_up`）に合わせる。得意先のパスワード、合言葉、ログインの値を出力に出さない。
  - 対象: `docker/test/bouquet-test.sh`。
  - 完了条件: 手順 1 から 6 の確かめが通る（数分かかる。Docker が要る）。
  - 追跡: NFR14.8、NFR9.11、NFR7.20、NFR3.22。
- [x] Step 54: `bouquet-test.sh`（戻す、完全に戻す、上げ直す、`pg_restore`。手順 7 から 11）
  - Red: 手順 7（`rollback unit4base`。U4 の版が番号 5 のまま起動し、`/shop/login` が開かず、担当者の画面は動く）、8（完全に戻す 7 手順。使用予定を表より先に外し、表を外部キーの順に落とし、連番を落とし、履歴の行を消す。`CHECK-1` は残る）、9（`unit5again` で上げ直す。連番が 1 から始まり `O000001`、使用予定の `O` 番号が重ならない。失われた番号の再利用は限りとして許す）、10（アプリを止めて `pg_restore --clean --create`。得意先 1、受注 2、状態別の本数、材料の写し、`check-orders` が 0、連番が控えの時点の 9 に戻り受注の最大以上、次が `O000010`、操作の記録の件数）、11（待ち受けの口が `127.0.0.1` だけ、`/shop/login` が 200）を書く。版は 3 つで保管の 3 に収まること。
  - Green: 動かして通す。
  - Refactor: 手順の共通の部分を整える。
  - 対象: `docker/test/bouquet-test.sh`。
  - 完了条件: 11 手順がすべて通る。
  - 追跡: NFR14.8、NFR9.11、NFR7.20、NFR6.1、NFR6.5。
- [x] Step 55: `docs/operations.md`
  - Green: 得意先の画面（`/shop`）の場所と使う人の流れ、U4 の版（`f76d31b`）に戻したときの表、得意先と受注の表まで完全に戻す手順（7 手順。失われるものと番号の再利用の限り）、`check-orders` の使い方、足した出来事の数え方（`order.rejected`、`order.duplicate-submission`、`customer.login-failed`、`customer.account-locked`、`order.confirmed`）、注文番号の使用量と表の大きさの SQL、控えから戻した後の確かめ、`check-orders` と表の変更を同時に動かさないこと、仮のパスワードを出す S9 の使い方、`monitoring-design.md` の目安を書く。数え方の `grep` の欄名は実際の出力の形に合わせて確かめてから書く。
  - 対象: `docs/operations.md`。
  - 完了条件: 書いた手順が、`bouquet-test.sh` の手順と食い違わない。
  - 追跡: NFR14.8、NFR9.11、NFR10.16 から NFR10.21。

### 測定

- [ ] Step 56: パスワードの確かめの測定と、接続の混在（`perfTest`）
  - Red: 測るテストを先に書く。1 回の確かめの時間、同時 50 件の登録とログインの 95 パーセンタイル、ヒープ（`-Xmx614m` に固定）の使用量の最大、5MB の写真の保存と同時、担当者のログイン 2 件と確定 6 件と暦 6 件の混在で履歴などの読み取りが接続待ち 5 秒以内に通ること。
  - Green: 目標: 1 回 0.25 秒以下（`docs/operations.md` に基準の PC の測った値を書く）、同時 50 件の 95% が 2 秒以内、ヒープの最大が上限の 60% 以下、`OutOfMemoryError` なし、読み取りが 5 秒以内。枠 6 で 1 回 0.25 秒だと同時 50 件が約 2.1 秒で超えるので、超えたら、反復を 7 から 5、3 の順に下げるか、得意先の枠を 8 に上げて（合計 10 件で約 190 MiB、約 31%）測り直す。上げた値でも同じ測定を満たすこと。接続が足りなければ暦の席を 4 に下げる。
  - Refactor: 測定の結果を記録する。
  - 対象: `src/perfTest/java/.../PasswordMeasurementTest.java`、`ConnectionMixTest.java`、`docs/operations.md`、結果のファイル。
  - 完了条件: **上の目標をすべて満たしたときだけ `[x]` にする。** 満たせない間は `[ ]` のまま、直して測り直すか、本人に相談する（基準は変えない）。
  - 追跡: NFR1.27、NFR4.10、NFR7.19、NFR1.30。
- [ ] Step 57: 速さの測定（場面ごと）
  - Red: 場面ごとの測定を先に書く。規模は Step 51 のデータ（得意先 1 万人、受注 41,500 件、材料の写し約 11 万行、使用予定 109,500 行）。(1) 暦の表示 95% が 3 秒以内（NFR1.24）、(2) 確定 95% が 2 秒以内で取引の中の平均が 0.1 秒以下、測り方は要求を受けてから答えまで（NFR1.25）、(3) 断りの案内 95% が 3 秒以内（NFR1.26）、(4) 登録とログインと花束の一覧と詳細と下書きの保存と履歴と完了の画面 95% が 2 秒以内（NFR1.27）、(5) S6 と S9 の検索と移動と表示 95% が 2 秒以内（NFR1.28）、(6) 一括の削除 95% が 0.2 秒以内で、確定の答えを遅くしない（NFR1.29）、(7) 実行の計画（履歴、S6 の絞り込み、期限切れ、メールアドレス、外部キー）が全件の読み取りにならない（NFR2.15）。
  - Green: 超えたら、索引、読み取りの形、取り置き、枠を直す。直す順は `performance-design.md` の 7。目標は変えない。
  - Refactor: 結果をファイルに残す。
  - 対象: `src/perfTest/java/`、結果のファイル。
  - 完了条件: **すべての場面が目標内になったときだけ `[x]` にする。** 満たせない場面があれば `[ ]` のまま、本人に相談する。測っていない見積もりが外れたときは、外れた値と直した内容を `code-summary.md` に書く。
  - 追跡: NFR1.24 から NFR1.29、NFR2.15、NFR2.16、NFR2.17。
- [ ] Step 58: 通しの負荷（得意先 50 人と社内 10 人）
  - Red: 得意先 50 人が登録、ログイン、暦、確定、履歴を同時に使い、社内 10 人が S4、S5、S6 を使う通しの負荷を、確認用のデータで先に書く（U4 の NFR1.22 の「U5 の通しの測定」を含む）。
  - Green: NFR1.24 から NFR1.29 の目標が、この負荷の中でも満たされること。超えたら直す。
  - Refactor: 結果を記録する。
  - 対象: `src/perfTest/java/`、結果のファイル。
  - 完了条件: **目標内になったときだけ `[x]` にする。** `lock-timeout` の件数、`order.confirmed` の `txMillis` と `waitMillis` の実測値を `code-summary.md` に書き、見積もり（0.1 秒、門 6 席）が外れていれば、そう書く。
  - 追跡: NFR1.30、NFR1.22、NFR7.19、NFR10.17。

### 締め

- [x] Step 59: 全部を通す
  - Green: `./gradlew verify`（整形、検査、頼り方、全部のテスト、行の割合。`calculationCoverage` の 4 つの規則と `calculationTargetsExist`）と `docker/test/bouquet-test.sh` を通す。通ったテストの数が基準線（Step 2）より増え、減っていないこと。最初の U5 の push で `container` と `verify` の時間を記録する（閾値 12 分と 15 分。push は本人の指示まで行わない。指示がなければ、時間は未測定と書く）。
  - 完了条件: どちらも通る。整形、検査、型の検査に未解決がない。
  - 追跡: NFR13.7、NFR14.8、NFR7.15。
- [ ] Step 60: 成果物
  - Green: `tdd-evidence.md`（手順ごとの赤と緑の結果、直した既存のテストとその理由、測定の結果）、`code-summary.md`（実物の確かめの結果、仮の値の確認の状況、事業責任者への確認の状況、未測定のまま残るもの、U6、U7、U8 への引き継ぎ: 届け日と出荷日を同じ更新で書く、状態と日付を同じ更新で書く、`advanceOrderNumberTo` と `purgeExpiredDrafts` と `deleteDraftOfCustomer` の入口）、`source-manifest.json`（`{stage, unit, version, writes: [{path}]}`。この単位が作った、変えた、消したアプリのソースの全部の道）、`traceability.json`（対応表）を作る。
  - 対象: この計画と同じ場所。
  - 完了条件: 全部の手順の `[x]` を確かめ、測定の手順（56、57、58）が目標内であること。
  - 追跡: NFR13.7。

## Assumptions

要件にない設計者の仮置きと、測っていない見積もりを、すべて列挙する。確かめるまで 1 か所の定数か設定で持つ。

- 値の仮置き（定数の置き場所は Step 1、27）:
  - 注文番号の形（`O` と 6 桁）、上限 999999、警告 899999（BR31.3、NFR10.19。Step 14、29）
  - 届け日の範囲（今日 + 2 日から今日 + 90 日）、出荷日は前日（BR30.1。要件の FR3.3 に沿う。Step 27）
  - 下書きの期限 24 時間（`DraftLimits.LIFETIME`。BR32.1。Step 30）
  - ログインの状態 60 分、締め出し 15 分と 5 回、仮のパスワード 24 時間、パスワード 12 から 64 文字（BR29.1、BR29.4、BR29.6、BR29.7。Step 16、18）
  - ログイン前の合言葉の有効期間 30 分（NFR3.23。Step 22）
  - 一括の削除の 100 件、30 秒に 1 回、表ごとに最大 20 回、警告の行数 100,000/100,000/10,000（NFR2.17。Step 30）
  - 検索の打ち切り 1.5 秒、履歴 20 件、S6 の 50 件（NFR1.27、NFR1.28。Step 38、40）
  - 暦の取り置き 10 秒、暦の門 6 席と待ち 3 秒（NFR1.24。Step 31）
  - 確定の門 6 席と待ち 5 秒（NFR7.19。Step 32）
  - 確かめの枠: 担当者 2、得意先 6（測定に合格したら 8）。反復 7、19,456 KiB、並列 1 は変えない（NFR4.10。Step 5、56）
- 測っていない見積もり（Step 36、56、57、58 で測り、合わなければ基準を変えずに本人に相談する）:
  - 確定の取引の中の時間（通常 0.1 秒、集中 0.08 秒）と、門 6 席の十分さ
  - 暦の計算 1 回 0.3 秒、50 人が 45 種類の商品を開いたときの 2.3 秒
  - パスワードの確かめ 1 回 0.2 秒から 0.25 秒、8 コアでの伸び、同時 50 件の 1.7 秒から 2.1 秒、ヒープの約 614 MiB と使用量
  - 接続の内訳（書き込み 8、暦 6、掃除 1、担当者の確かめ 2、残り 3）と、最悪の待ち（約 10 秒）、`check-orders` の別の JVM の接続数（2 本以内の見込み）
  - 掃除の追いつき（1 時間に最大 240,000 件）
  - `container` と `verify` の走りの時間（U1 の約 3.6 分の 1 件だけが記録にある。閾値 12 分と 15 分は仮）
  - SLO の目標値（99.5% など）
- 事業責任者に確かめる前の値: 控えから戻した後と、完全に戻した後の、注文番号の再利用の範囲（NFR7.20）。仮の決め（再利用を許し、手順書に限りを書く）で進め、結果を `code-summary.md` に残す。
- 画面の道（`/shop/...`、`/orders`、`/customers`）とクラスの名前（`CustomerAccounts`、`OrderConfirmation`、`CustomerLoginController` など）は、設計書と既存の命名に合わせたこの計画の想定で、要件にはない。既存の名前と衝突すれば、既存に合わせる。
- `calendar.busy` の出来事は作らない（`observability-design.md` にない）。暦の混み合いは要求の記録で数える。必要と分かったら、本人に相談する。
- 公開前の見直し（HTTPS と `Secure`、接続元ごとの回数の制限と確定の回数の制限、メールアドレスの探り当て対策、自動登録の防止、署名、`Sec-Fetch-Site` と `Origin`、保存時の暗号化）は、作らない。

## 物語との対応

| 物語 | 手順 |
|---|---|
| US1.3（花束の一覧と詳細を見る。AC1.3.1、AC1.3.3） | 33、43 |
| US1.4（注文できる商品。AC1.4.1、AC1.4.2、AC1.4.5） | 33、43 |
| US1.6（店の連絡先。AC1.6.1 から AC1.6.3） | 23、41、46 |
| US2.1（得意先の登録。AC2.1.1 から AC2.1.4） | 16、17、18、23 |
| US2.2（ログインと入口の分離。AC2.2.1 から AC2.2.4） | 5、17、18、22、23、24 |
| US2.4（仮のパスワード。AC2.4.1 から AC2.4.4） | 19、20、48 |
| US3.2（受付済みの受注と使用予定。AC3.2.2、AC3.2.3） | 26、39、50 |
| US3.4（不足の知らせ。AC3.4.3） | 26、33 |
| US5.1（届け日の暦。AC5.1.1 から AC5.1.5） | 25、26、27、31、43 |
| US5.2（注文の確定。AC5.2.1 から AC5.2.5） | 29、30、32 から 37、44 |
| US5.3（完了の表示。AC5.3.1 から AC5.3.4） | 38、45 |
| US5.4（履歴。AC5.4.1 から AC5.4.3） | 38、45 |
| US6.1（受注の検索。AC6.1.1） | 40、47 |
| US9.1（個人情報。AC9.1.3） | 14、20、48 |

## この計画でしないこと

- 受注の届け日の変更と取り消し（U6）、結束と出荷と出荷できず（U7）、個人情報を消す操作と控えと戻しの命令（U8）。U5 は 5 つの状態と `changeStatus` の入口、`advanceOrderNumberTo`、`purgeExpiredDrafts`、`deleteDraftOfCustomer` の入口を作るところまで。
- 公開前の見直し（上の `## Assumptions` の最後の項目）。メール、通知、外のサービスへの送信、カードと決済、送料と合計の計算。
- U1 の接続の設定と共通の門の値の変更。
- 今この PC で動いている仕組みと、そのデータを変えること。⑤を使い始めるときは、本人が `./bouquet upgrade` を動かす。
- コミットと push は、作ったものの見直しと確認が終わってから、`pure-aidlc` だけに行う（push は本人の指示まで行わない）。

## Testing Contract

```json
{
  "version": 1,
  "methodology": "tdd",
  "source": "team",
  "ordering": "振る舞いごとに、失敗するテストを先に書き、それを通すコードを書いて、最後に整える。",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "greenfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: tdd\n- **Ordering**: 振る舞いごとに、失敗するテストを先に書き、それを通すコードを書いて、最後に整える。\n- **Methodology evidence**: 進め方の聞き取りで、本人が TDD を選んだ。\n- コードの行の 80% 以上をテストで通す。\n- push の前に、手元で全部のテストを通す。push の後に、GitHub でも同じ確認（CI）を動かす。失敗したら、次の作業より先に直す。\n- 直接 push するため、`org.md` の既定である「取り込む前に CI を通す」は、上の進め方に置き換える。"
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
    "runner_step": "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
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
      "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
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
  "input_sha256": "sha256:f7adf48ce95a9dd8780bf8f73f058509a4d3ccc61c6f294adfad5bc35b29d295",
  "contract_sha256": "sha256:ca3a36b042f1f7e400b0ce467cb0af203a0cd34e28deb804d42849147247c0b0"
}
```
