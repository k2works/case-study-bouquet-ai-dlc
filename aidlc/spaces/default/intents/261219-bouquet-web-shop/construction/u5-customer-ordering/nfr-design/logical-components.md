# U5 の論理的な部品

もと: 同じ場所の 5 つの設計の文書、`functional-design/functional-spec.md`、`contract-summary.md`（K1 から K11）、`components.md`、U1 から U4 の実コード（パッケージの構成、`ArchitectureTest`）。

## 1 全体

```mermaid
graph TD
    Browser["ブラウザ（この PC）"]
    subgraph App["仕組み（1 つ。U1 から U4 と同じ）"]
        Web["web（新しい共通の部分）<br/>入口のフィルター、要求の事実、場所の許可、守りのヘッダー"]
        CWeb["customerweb（新）<br/>C1 から C4、得意先の関門、Cookie"]
        SWeb["staffweb<br/>S6、S9、今日の作業の知らせ"]
        Ord["ordering（新）<br/>確定、下書き、履歴、検索、状態、連番"]
        OCalc["ordering/calculation（新）<br/>保存を知らない計算と確かめ"]
        Acc["accounts<br/>得意先、ログインの状態、試行、仮のパスワード"]
        ACalc["accounts/calculation（新）<br/>CustomerRules、LoginAttemptRules"]
        Stock["stockplanning<br/>K7 の判定と引当て"]
        SCalc["stockplanning/calculation<br/>ShipJudgement（新）"]
        Cat["catalog<br/>K4。lockProduct を足す"]
        Log["operationlog"]
    end
    DB[("PostgreSQL 18<br/>V5: customer、shop_order ほか、order_number_seq")]
    Browser --> Web
    Web --> CWeb
    Web --> SWeb
    CWeb --> Ord
    CWeb --> Acc
    CWeb --> Cat
    SWeb --> Ord
    SWeb --> Acc
    SWeb --> Cat
    Ord --> OCalc
    Ord --> Acc
    Ord --> Stock
    Ord --> Cat
    Stock --> SCalc
    Stock --> Cat
    Acc --> Log
    Acc --> ACalc
    App --> DB
```

<!-- Text fallback: accounts は、保存を知らない確かめと数え方の部分（accounts/calculation）も使う。ブラウザの要求は、まず共通の部分（web）を通り、得意先向けの画面（customerweb）か社内の画面（staffweb）に渡る。どちらも ordering、accounts、catalog を使う。ordering は、保存を知らない計算の部分、accounts（得意先の確かめと押さえ）、stockplanning（K7）、catalog（K4）を使う。stockplanning は保存を知らない判定の計算を使う。保存先は同じ PostgreSQL。 -->

## 2 部品の足しと受け持ち

| 部品 | 受け持ち | 使う守り |
|---|---|---|
| `web`（新） | 社内と得意先が同じ形で必要とする、**社内の部品に頼らない**部分だけを移す。中身と境目は、下の 2.2 で表にした。`web` は `shared` のほかに頼らない（実コードの頼りを、2.2 の移し方で切る） | 移した後も、既存の社内の画面と記録のテストが、そのまま通る |
| `customerweb`（新） | C1、C1-2、C2、C3、C4 の画面と経路。得意先の関門 `CustomerGateFilter`、Cookie（`CustomerCookies`）、`CustomerReturnPath`、得意先向けの失敗の画面（`CustomerFailure`）、枠 | 合言葉、得意先の関門、入力の確かめ（保存を知らない計算）。社内の部品を呼ばない |
| `staffweb`（足し） | S6、S9 の画面、K10 の「店の連絡先が未登録」の種類、K11 のメニューと操作の種類、社内の鎖（今の `staffSecurity`）。`web` を使う形に直す | 社内の関門 |
| `ordering`（新） | `Ordering`（K8 の入口と、確定、下書き、履歴、検索、状態の変更、連番）。`OrderConfirmation`（確定の取引）、`OrderGate`（6 席）、`CalendarService`（`CalendarGate`、`CalendarCache`）、`OrderDrafts`、`OrderHistory`、`OrderSearch`、`OrderStatus`（`changeStatus`）、`OrderNumbers`（連番）、`OrderStore`、`OrderDraftStore`（表の読み書き。パッケージの外から見えない）、`SweepThrottle` | 版、条件つき更新、押さえる順、確定の門、共通の門（`runChangingStock`）、送信ごとの番号 |
| `ordering/calculation`（新） | 届け日と出荷日の換算と範囲（`DeliveryDates`）、入力の確かめ（`OrderInputRules`、`OrderLimits`）、近い日の選び方（`NearestDates`）、状態の移り変わり（`OrderStates`）、注文番号の形（`OrderNumberForm`）、下書きの期限（`DraftExpiry`）、検索の語の整え | 保存、画面、時計を知らない（日付は引数で受ける） |
| `accounts`（足し） | 得意先の登録、ログイン、ログアウト、ログインの確かめ（K2 `identifyCustomer`、`requireActiveCustomer`）、仮のパスワード、新しいパスワード、停止と消去（K9）、検索（`findCustomersByName`、`getCustomerNames`）。`CustomerAccounts`（公開）、`CustomerStore`、`LoginAttempts`（表の読み書き。パッケージの外から見えない）。`Passwords` の確かめの枠を、担当者用（2。取引の中で確かめる）と得意先用（6。取引の外）の 2 つに分ける（`security-design.md` の 3）。`accounts/calculation`（新しいパッケージ）に、`CustomerRules`（登録の入力の確かめ、メールアドレスのそろえ方）と `LoginAttemptRules`（失敗の回数、締め出しの期限の決め）を置く | 試行の数え、確かめの枠、版 |
| `stockplanning`（足し） | K7: `judgeShipDate`、`judgeShipDates`、`reserveUses`。`plannedUseTotals`（ずれの確認）。`stockplanning/calculation` の `ShipJudgement`（純粋な判定） | U4 と同じ。呼んだ側の取引に加わる |
| `catalog`（足し） | K4 の `lockProduct(productCode, mode)` と、`getShopContact`（あれば）の使用。`markUsed` の呼び出し | 契約の変更の手順（`reliability-design.md` の 3） |
| `operationlog` | 操作の種類 `customer.temporary-password-issued` を足す（担当者の操作だけ） | 入れる項目の限り |
| `cli`（足し） | 確認用の命令に `CheckOrders`（`reliability-design.md` の 8） | — |

### 2.1 `Ordering` の公開の入口（K8 と U5 の入口）

| 入口 | 向き | 備考 |
|---|---|---|
| `confirm(customer, 入力, 送信ごとの番号)` | `customerweb` から | 結果は、完了（注文番号）、断り（理由と、近い日の案内）のどちらか |
| `calendar(商品コード, 今日)`、`nearestDates(商品コード, 届け日, 今日)` | `customerweb` から | 暦と案内。読み取りだけ |
| `saveDraft`、`loadDraft`、`copyLastRecipient` | `customerweb` から | 得意先の番号は、ログインの状態から決まった値だけを受け取る |
| `listHistory(customer, ページ)`、`getOrderOf(customer, 注文番号)` | `customerweb` から | 自分の注文だけ。見つからなければ、同じ答え |
| `searchOrders`、`getOrder`（K8） | `staffweb`、U6、U7 から | 社内。得意先の `Actor` には、他人の情報を返さない |
| `changeStatus(注文番号, 版, 新しい状態, …)`（K8） | U6、U7 から | 呼んだ側の取引に加わる。使用予定を消すのは、呼んだ側が同じ取引で行う |
| `acceptedTotals(今日)` | `cli` から | ずれの確認 |
| `advanceOrderNumberTo()`、`deleteDraftOfCustomer(customerId)`、`purgeExpiredDrafts()` | U8 から | U8 の引き継ぎ（`reliability-design.md` の 5、7） |

### 2.2 `web` の取り出しの境目

実コードの `EntryFilter`、`RequestLog`、`RequestFacts`、`Routes` は、次の社内の部品に頼っている。`Accounts.NOT_LOGGED_IN` と `ADMIN_ONLY`（定数）、`StaffCookies`、`StaffGateFilter` の定数（`ASSETS`、`LIVE`、`READY`）と `requireLogin`、`Failure`（社内の画面用の列挙）、`Uploads`（`catalog.PhotoFile` を使う）、`StaffIdentity`、`@Screen`。これを、次のように切る。

| 今の頼り | 決め |
|---|---|
| `Accounts.NOT_LOGGED_IN`、`ADMIN_ONLY` など断りの理由の名前（文字列） | `shared.Refusal` に、同じ値の定数として移す。`Accounts` の同名の定数は、`Refusal` の値を指す別名として残す（既存の呼び出しは変えない）。`web` は `shared.Refusal` を使う |
| `StaffGateFilter.ASSETS`、`LIVE`、`READY` | `web.Paths` に移す（文字列の定数だけ）。`StaffGateFilter` は `web.Paths` を使う |
| `RequestFacts.IDENTITY`（`StaffIdentity`） | `web.RequestFacts.ACTOR` に変える。値は `web.ActorLabel(key, id)`（`key` は `staffId` か `customerId`、`id` は担当者の ID か得意先の番号）。型は `web` の中だけ。社内の関門は `StaffIdentity` を、`ActorLabel` に変えて入れる。社内の部品が `StaffIdentity` を読む所は、`staffweb` の中の別の属性（`StaffRequest.IDENTITY`）に持つ |
| `RequestLog` の `staffId` の項目、`ADMIN_ONLY` の警告 | `ActorLabel` の `key` と `id` をそのまま出す（社内は `staffId`、得意先は `customerId`）。警告は `Refusal.ADMIN_ONLY` で判定する |
| `EntryFilter` の `StaffCookies`、`StaffGateFilter.requireLogin`、`Failure`、`Uploads` | `web.Area`（インターフェース）の実装から受ける。下の表 |
| `Failure`（列挙） | 2 つに分ける。`web.CommonFailure`（`NOT_FOUND`、`WRONG_HOST`、`UNREADABLE`、`TOO_LARGE`、`REJECTED`、`LOAD_FAILED`、`SAVE_FAILED`。状態の番号と文言だけを持つ）は `web` に。社内の入口だけの `Failure`（`ITEM_NOT_FOUND` など、`ADMIN_ONLY`、`SUSPENDED`、`PHOTO_TOO_LARGE`）は `staffweb` に残す。両方が `web.FailureKind`（状態の番号、文言）を実装し、画面にして返すのは `Area.send(FailureKind, 要求, 応答)` |
| `Uploads`（`catalog.PhotoFile`） | `staffweb` に残す。`web` は呼ばない。社内の `Area` が、`checkRequest` の中で呼ぶ。得意先の `Area` は、ファイルを受けず、本体の大きさを 1 MB までに絞る |
| `Routes` の `@Screen`（社内の画面） | `@Screen` と、新しい `@CustomerScreen` を `web` に置く。`Routes` は、どちらも「進んでよい画面」の印として数える。どちらの画面かは、`Area` が経路の始まり（`/shop`）で決める |

`web.Area` の入口（実装は、`StaffArea`（`staffweb`）と `CustomerArea`（`customerweb`）。`web` は Spring が渡す `List<Area>` だけを知り、実装の型は知らない）:

| 入口 | 内容 |
|---|---|
| `covers(path)` | その入口の経路か。社内は、`/shop` の外のすべて。得意先は `/shop/**` |
| `actorKey()` | 記録に出す操作する人の項目名。`staffId` または `customerId` |
| `hasSessionCookie(要求)` | ログインの値の Cookie があるか。名前は実装が決める（`bouquet_pure_staff`、`bouquet_pure_customer`）。ログインしていない人の大きな本体を、読む前に断る確かめに使う |
| `loginPath()` | 未ログインの行き先（`/login`、`/shop/login`）。ファイルを送れない本体の断りで使う |
| `checkRequest(要求)` | 本体の大きさと種類の確かめ。断るなら `FailureKind` を返す |
| `send(FailureKind, 要求, 応答)` | 失敗の画面。社内は、社内の枠。得意先は、得意先の枠（入力を送り直すフォームに戻さない） |
| `healthPaths()` | 要求の記録に残さない確かめの経路（`web.Paths` の `LIVE`、`READY`。社内だけ） |

`web` に移すクラス: `EntryFilter`、`RequestFacts`、`RequestLog`、`Routes`、`Paths`、`ActorLabel`、`Area`、`FailureKind`、`CommonFailure`、`SafeLocation`、`SecurityHeaders`、`SafeReturn`（`ReturnPath` の「進んでよい場所の判定」。進んでよい経路の判定を、`Routes` と、画面の印の種類で受ける）、`@Screen`、`@CustomerScreen`。`staffweb` に残すクラス: `StaffGateFilter`、`StaffCookies`、`StaffIdentifier`、社内の `Failure`、`Uploads`、`StaffArea`、`FailureController`（社内の失敗の画面。得意先は、`customerweb` に別の `CustomerFailureController`）、`Frame`（社内の枠）。

これで、`web` の頼りは `shared`（`Refusal`、`logging.OperationNumber`、`Secret` など）だけになる。`web` から `accounts`、`catalog`、`staffweb`、`customerweb` へは、頼らない。

## 3 保存する場所（番号 5 の変更、V5）

`customer`、`customer_session`、`customer_login_attempt`、`shop_order`、`shop_order_material`、`order_draft`、`order_number_seq`（連番）。内容と制約と索引と権限は、`reliability-design.md` の 9 に書いた。U1 から U4 の表は変えない。

## 4 失敗の範囲

| 失敗 | 広がる範囲 |
|---|---|
| 確定の取引 | その注文と、使う単品の使用予定だけ。ほかは変わらない |
| ロック、接続、門、確かめの枠の待ちきれ | その要求だけ。何も変えない |
| 暦、近い日の案内の失敗 | その表示だけ。確定には影響しない |
| 得意先の入口のログインの失敗 | その試行だけ。社内の入口は影響を受けない（鎖が別） |
| 一括の削除（実行役）の失敗 | 記録を残し、次の機会に続ける。要求には影響しない |
| データベース | 仕組み全体（U1 のまま） |

## 5 頼り方と ArchUnit の規則

向き: `customerweb`、`staffweb` → `web`、`ordering`、`accounts`、`catalog`。`ordering` → `accounts`、`stockplanning`、`catalog`、`ordering/calculation`。`stockplanning` → `catalog`（今のまま）。`accounts` → `operationlog`、`accounts/calculation`（新。`accounts/calculation` は、どこにも頼らない）。`web` → `shared`。逆向きと輪は作らない。U6 以降は `ordering`（K8）と `stockplanning`（K7）を呼ぶ。

`ArchitectureTest` の層の規則を、次のように直す（現在の規則は、層の名前の一覧と、`mayOnlyBeAccessedByLayers` で書かれている）。

| 層 | 変更 |
|---|---|
| 足す | `web`（`bouquet.web..`）、`customerweb`（`bouquet.customerweb..`）、`ordering`（`bouquet.ordering..`）。`ordering` は `optionalLayer` ではなく、U5 以降は必須 |
| `staffweb` | 今のとおり、どの層からも使われない |
| `customerweb` | どの層からも使われない |
| `web` | `staffweb`、`customerweb` から使われる。`shared` のほか、頼らない（`accounts`、`catalog`、`stockplanning`、`operationlog`、`ordering`、`staffweb`、`customerweb` のどれにも頼らない）。入口ごとの違いは、`Area` の実装（`staffweb`、`customerweb` の中）から、Spring が渡す一覧で受ける |
| `accounts` | `staffweb`、`cli`、`customerweb`、`ordering` から使われる（今は、`staffweb` と `cli`） |
| `catalog` | `staffweb`、`stockplanning`、`purchasing`、`ordering`、`customerweb` から使われる |
| `stockplanning` | `staffweb`、`cli`、`purchasing`、`ordering` から使われる |
| `ordering` | `staffweb`、`customerweb`、`cli` から使われる。`accounts`、`catalog`、`stockplanning`、`operationlog`、`purchasing` から使われない |
| `operationlog` | `accounts`、`catalog`、`cli`、`staffweb`、`stockplanning`、`purchasing` から使われる。`ordering`、`customerweb` は使わない（得意先の注文は操作の記録に残さない。FR16.2） |

追加の規則（それぞれ `@Tag("u5")`）:

1. `bouquet.ordering.calculation` と `bouquet.accounts.calculation`（新しいパッケージ。`CustomerRules`、ログインの試行の数え方の決めなど、純粋な部分。行の割合の規則を、パッケージ名で別に持つため。`infrastructure-design/cicd-pipeline.md`）は、Java の標準だけに頼る。
2. `ordering` と `customerweb` は、外へ送る部品（HTTP の呼び出し、メール、`java.net`、`org.springframework.web.client`、`org.apache.hc`、`jakarta.mail`）に頼らない。
3. `OrderConfirmation` は、取引を `Transactions.runInOneTransaction` と `runKeepingChanges` で直接始めず、`runChangingStock` で始める。また、`OrderGate` を通らずに `runChangingStock` を呼ばない（`OrderConfirmation` の呼び出しの形のテストで確かめる）。
4. `OrderDrafts`、`OrderHistory`、`OrderSearch` は、`stockplanning` に頼らない（下書き、履歴、検索は、在庫と予定を変えず、門を通らない）。
5. `web.SafeLocation` と、長さだけを数える U4 の `ReceiptController`（値を使わない 1 か所）以外が、`HttpServletRequest.getQueryString` を呼ばない（検索の語を、場所に写さない。`RequestLog` は今も呼ばない）。
6. `customerweb` の入口は、すべて `/shop` の下にあり、`staffweb` の入口は、`/shop` の下にない（`RequestMappingHandlerMapping` を読むテスト。ArchUnit ではなく、つないだテスト）。
7. `Store` で終わる型は、パッケージの外から見えない（今の規則。新しい `Store` も対象）。
8. パッケージの間に輪がない（今の規則）。
9. 時刻は、渡された時計だけから読む（今の規則）。
10. 画面は、文字を無害にする書き方だけを使い、JavaScript を直接書かない（今の規則。得意先と S6、S9 の画面も、`templates` の下にあるので対象）。
11. `bouquet.web` は、`bouquet.shared` と Java、Spring、Jakarta の標準だけに頼る（2.2 の境目を守る。層の規則に加えて、`onlyDependOnClassesThat` で書く）。
12. `Actor.customer(customerId)` を、`shared.Actor` に足す（K1 への足し。`Kind.CUSTOMER` はすでにある）。`reliability-design.md` の 3 の手順 (0) とする。

## 6 テストの進め方の設計（NFR13.7）

- 失敗するテストを先に書き、通すコードを書き、整える（TDD。チームの進め方）。
- 全体の行の 80% 以上を `./gradlew verify` で確かめる。保存を知らない計算の部分（`ordering/calculation`、`stockplanning/calculation` の `ShipJudgement`、`accounts` の純粋な部分）は 95% 以上（U1 から U4 と同じ）。
- 計算の部分に置くもの: 届け日と出荷日の換算、受けられるかの判定（`ShipJudgement`）、入力の確かめ、状態の移り変わり、近い日の選び方、下書きの期限の判定、注文番号の形、ログインの試行の数え方の決め（状態の遷移の表）。この部分は、保存、画面、時計を知らず、小さなテストで先に確かめられる。
- つないだテスト（`src/integrationTest`、`docker/test/bouquet-test.sh`）に足すもの:
  - 確定の各段で失敗を差し込み、全部戻ること（`reliability-design.md` の 11）。
  - 同じ得意先、同じ番号の 50 通。別の得意先 50 人の最後の 1 個分。同じ得意先の別の番号の 2 通。
  - 確定、状態の変更、商品の変更、U3 と U4 の変更の同時（行き詰まり 0）。
  - 通常の場合と、集中の場合の `lock-timeout`。共通の門と確定の門を埋める。
  - 連番（重複 0、戻らない、最大、`advanceOrderNumberTo`）。
  - 下書きの期限と掃除、60 分切れの後の再ログイン。
  - ログイン: 試行の数（同時 10 回で確かめは 5 回）、3 つの場合の文言と時間、確かめの間の接続と門。
  - 鎖の分け方と、入口の一覧のテスト。得意先と社内の取り違え。
  - 検索の語と個人情報が記録に出ないこと。許可の一覧。
  - ほかの得意先の注文と、存在しない番号の、同じ答え。
  - V5 の上げと戻しと上げ直し（`FifthMigrationTest`）。表の制約のテスト。`pg_dump` と `pg_restore`。
  - 実行の計画（履歴、S6 の絞り込み、期限切れ、メールアドレス）。
  - 受注と使用予定のずれの確認。
  - 規模のデータの性能の測定（暦、確定、ログイン、検索。50 人 + 社内 10 人）。
  - 画面の自動の検査（axe）、キーボードだけの流れ、幅 360 の暦。

## 7 計測の入口

`order.confirmed` の `millis`、`waitMillis`、`txMillis`（`observability-design.md`）が、確定の時間、門の占有、取引の中の時間を測る入口である。暦は、`CalendarService` が、計算の時間と取り置きの当たり外れを、動作の記録（`calendar.computed`。`millis`、`hit`）に残す。パスワードの確かめは、1 回の時間と、確かめの枠の待ち（`passwords.verified`。`millis`、`waitMillis`。値は入れない）を残す。測る内容は、`performance-design.md` の 7。

## 8 Code Generation の最初の手順（順番の固定）

1. 契約の足し: K1 `Actor.customer`、K4 `lockProduct`、K9 の得意先の分の実装と挙動の書き足し（`reliability-design.md` の 3）。U2 のテストを先に動かす。
2. `web` の取り出し（`staffweb` から `web` へ。2.2 の境目のとおり）。既存のテストが、そのまま通ることを確かめる。`ArchitectureTest` の規則 11 を、この時点で足す。
3. `SafeLocation`、`SecurityHeaders`。場所の許可の一覧の確定（社内の画面が使う問い合わせの名前の洗い出し）。
4. V5 と `FifthMigrationTest`。
5. `accounts` の得意先、`customerweb` のログイン、登録。
6. `stockplanning` の K7（`ShipJudgement`、`judgeShipDates`、`reserveUses`）。
7. `ordering` の暦、下書き、確定、履歴、S6、S9。
8. ずれの確認、確認用のデータ、規模のデータ、つないだテスト。
