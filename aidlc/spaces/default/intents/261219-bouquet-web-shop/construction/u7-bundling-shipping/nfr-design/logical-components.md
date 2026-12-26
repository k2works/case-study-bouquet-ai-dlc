# U7 の論理的な部品

もと: 同じ場所の 5 つの設計の文書、`functional-design/functional-spec.md`、`rules.md`（BR40.1 から BR44.3）、U5 と U6 の `nfr-design/logical-components.md`、U1 から U6 の実コード（パッケージの構成、`ArchitectureTest`、`Ordering`、`DeliveryChanges`、`StockPlanning`、`CalendarGate`、`SafeLocation`、`TodayWork`、`CheckOrders`）。

表記について: U5 と U6 の NFR と BR を引くときは、「NFR 13.7」のように空白を入れる（U7 自身の ID と区別し、センサーが上流の引用を孤立 ID と判定しないため。U6 と同じ形式）。

## 1 全体

```mermaid
graph TD
    Browser["ブラウザ（この PC。社内の担当者）"]
    subgraph App["仕組み（1 つ。U1 から U6 と同じ）"]
        Web["web（U5 の共通の部分）<br/>入口のフィルター、SafeLocation（shipDate などを足す）"]
        SWeb["staffweb<br/>S7 の画面（BundlingController）、S2 の知らせ（ShipmentNotices）"]
        Ord["ordering<br/>K8 の入口を足す。Bundling、Shipping、CouldNotShipping、BundlingReader、StaffReadGate、BundlingLane"]
        OCalc["ordering/calculation<br/>BundlingRules、BundlingInstructionRules、MonthlyCounts（新）"]
        Stock["stockplanning<br/>K5 planLotAllocation、consumeLotsForBundling を足す。removePlannedUses（そのまま）"]
        SCalc["stockplanning/calculation<br/>LotAllocator（新）"]
        Cat["catalog<br/>lockItems（そのまま）"]
        Acc["accounts<br/>identifyStaff、getDisplayNames（そのまま）"]
        Log["operationlog<br/>order.bundled、order.shipped、order.could-not-ship を足す"]
        CLI["cli<br/>CheckOrders に結束の確認を足す"]
    end
    DB[("PostgreSQL 18<br/>V7: 索引 2 つ。表は足さない")]
    Browser --> Web
    Web --> SWeb
    SWeb --> Ord
    SWeb --> Acc
    Ord --> OCalc
    Ord --> Stock
    Stock --> SCalc
    Ord --> Cat
    Ord --> Acc
    Ord --> Log
    CLI --> Ord
    App --> DB
```

<!-- Text fallback: 社内の担当者のブラウザの要求は、共通の部分（web）を通り、社内の画面（staffweb）に渡る。staffweb は ordering と accounts を使う。ordering は、保存を知らない計算（ordering/calculation）、在庫予定（stockplanning）、商品と単品（catalog）、担当者の確かめ（accounts）、操作の記録（operationlog）を使う。stockplanning は、入荷分の割り当ての計算（stockplanning/calculation）を使う。確認用の命令（cli）は ordering の確認の入口を呼ぶ。保存先は同じ PostgreSQL（表は足さず、索引だけを足す）。得意先の画面（customerweb）に足すものはない。 -->

## 2 部品の足しと受け持ち

| 部品 | 受け持ち | 使う守り |
|---|---|---|
| `ordering`（足し） | `Ordering` に、K8 の U7 の入口（下の 2.1）。`Bundling`（結束の取引。パッケージの外から見えない）、`Shipping`（出荷の取引。外から見えない）、`CouldNotShipping`（出荷できずの取引。外から見えない）、`BundlingReader`（結束指示、出荷の区切り、月ごとの件数、S2 の 2 つの読み込み。外から見えない）、`StaffReadGate`（`ConcurrencyLimit(2, 3 秒)`。`CalendarGate` と同じ作り）、`BundlingLane`（`ConcurrencyLimit(1, 5 秒)`）。公開する型は、`BundlingInstruction`（結束指示の結果）、`BundlingTarget`（受注番号と版の組）、`CouldNotShipCount`（月、件数）、`UnrecordedShipment`（S2 の 1 件）、`BundlingGap`（確認用のずれ） | 押さえる順（単品、受注）、共通の門（`runChangingStock`。`OrderGate` は通さない）、結束の列、`StaffReadGate`、`CalendarGate`、受注の版 |
| `ordering/calculation`（足し） | `BundlingRules`（保存、画面、時計を知らない。今日の日付は引数で受ける）: 対象の件数と形と重なりの確かめ、月の範囲の確かめ、出荷できずの条件（状態と日付）の確かめ、拒みと結果の対応。`BundlingInstructionRules`: 商品ごとの作る数、単品ごとの合計、足りる受注と足りない受注の分け（割り当ての結果を受ける）。`MonthlyCounts`: 月ごとの件数の 0 件の月の補い。新しいパッケージを足さない（`calculationCoverage` の既存の規則 `bouquet.ordering.calculation*` に入る） | 保存、画面、時計を知らない。95% 以上（U1 から続く基準） |
| `stockplanning`（足し） | K5 の `planLotAllocation`（読み取り。受注ごとの材料と、業務の日付から、入荷分の割り当てを返す。使える入荷分を読み、`LotAllocator` を呼ぶ）、`consumeLotsForBundling`（呼んだ側の取引の中だけ。入荷分の残りの更新と在庫の増減の挿入。単独では呼べない作り）。`removePlannedUses`、`plannedUseTotals` は、そのまま使う | 押さえる順、共通の門の中（呼んだ側の取引に加わる） |
| `stockplanning/calculation`（足し） | `LotAllocator`（保存、画面、時計を知らない純粋な部品。入荷日の古い順の割り当て、足りない受注の飛ばし。reliability-design.md の 2.3）。新しいパッケージを足さない（`calculationCoverage` の既存の規則 `bouquet.stockplanning.calculation*` に入る） | 95% 以上 |
| `staffweb`（足し） | `BundlingController`（S7。`GET /bundling`、`GET /bundling/shipping`、`POST /bundling/bundle`、`POST /bundling/ship`、`GET`/`POST /bundling/could-not-ship/{orderNumber}`、`GET /bundling/could-not-ship-counts`、`GET /bundling/could-not-ship-counts/{month}`）。`ShipmentNotices`（S2 の知らせと件数の 2 つの登録。`OrderNotices` と同じ作りだが、2 つの読み込みが 1 回の読み取り `readShipmentSummary` を `SingleFlight`（直近 2 秒）で共有する）。画面（Thymeleaf）の部品。`FailureController` の拒みの対応に、U7 の拒みを足す（`materials-not-available` は 409） | 社内の関門、合言葉、画面の文字の無害化 |
| `web`（足し） | `SafeLocation` の許す名前に、`shipDate`、`fromMonth`、`toMonth`、`month`、`bundledCount`、`shippedCount`、`couldNotShipped` を足し、`target` を残さない名前に足す（security-design.md の 4）。ほかは変えない | 機械の洗い出しのテスト |
| `catalog`、`accounts` | そのまま使う。`Catalog.lockItems`、`Accounts.identifyStaff`、`getDisplayNames` | 契約の手順は不要（名前と意味を変えない） |
| `operationlog` | 操作の種類 `order.bundled`、`order.shipped`、`order.could-not-ship` を登録に足す（`StaffWebConfiguration` の `registerOperationKind`） | 入れる項目の限り（個人情報を入れない） |
| `cli`（足し） | `CheckOrders` に、`Ordering.bundlingGaps()` を呼ぶ確認を足す | — |
| `customerweb` | **何も足さない。U7 の入口を呼ばない** | ArchUnit の規則（下の 4） |

### 2.1 `Ordering` と `StockPlanning` の公開の入口（K8、K5 に足す名前。`added_by: U7`）

機能設計の入口の表（`bundleOrders`、`shipOrders`、`markCouldNotShip`、`getBundlingInstruction`、`countCouldNotShipByMonth`）に、**4 つを足す**（ずれの 6。traceability.json）。

| 入口 | 向き | 備考 |
|---|---|---|
| `getBundlingInstruction(actor, shipDate)` | `staffweb` から | 読み取り。`StaffReadGate` →（今日のとき）`CalendarGate`。拒みは `invalid-input`、`lock-timeout`（機能設計の表に `lock-timeout` を足す） |
| `bundleOrders(actor, targets)` | `staffweb` から | `BundlingLane` → 共通の門の中の 1 つの取引。拒みは機能設計の表のとおり |
| `shipOrders(actor, targets)` | `staffweb` から | `StaffReadGate` の中の 1 つの取引（共通の門を通らない）。拒みは `lock-timeout`（原因 gate）を足す |
| `markCouldNotShip(actor, orderNumber, version)` | `staffweb` から | 共通の門の中の 1 つの取引（結束の列は通らない） |
| `countCouldNotShipByMonth(actor, fromMonth, toMonth)` | `staffweb` から | 読み取り。`StaffReadGate`。拒みは `invalid-input`、`lock-timeout` |
| **追加** `listBundledOrders(actor, shipDate, page)` | `staffweb` から | 「出荷する」の区切りの読み取り（結束済みの受注。届け先を含む）。`StaffReadGate`。機能設計は `searchOrders` を使うとしたが、`StaffReadGate` を通すため、専用の入口にする |
| **追加** `readShipmentSummary(today)` | `staffweb`（S2 の知らせと件数）から | 出荷の記録がない受注（出荷日が過ぎた受付済みと結束済み。10 件まで）と総数と、出荷日が今日の受付済みと結束済みの数を、**1 回の `StaffReadGate` の席、1 本の接続**で読む。担当者を持たない読み取り（S2 の表示が確かめ済み）。`ShipmentNotices` の 2 つの登録が、`SingleFlight`（直近 2 秒の結果を持つ）で共有する（performance-design.md の 7。`TodayWork` が 4 本のスレッドで並列に読むため） |
| **追加** `bundlingGaps()` | `cli` から | 確認用。読み取り専用。操作する人を持たない |
| `StockPlanning.planLotAllocation(orders, businessDate)`（K5） | `ordering` から | 読み取り。結束指示と結束の取引（取引の中で読み直すとき）が使う |
| `StockPlanning.consumeLotsForBundling(orderNumber, allocation, businessDate, actor)`（K5） | `ordering` から | 呼んだ側の取引の中だけ。単独で呼ぶと `IllegalStateException` |

操作する人を持つ入口は、最初に `Accounts.identifyStaff(actor)` を呼ぶ（BR44.1）。

### 2.2 U7 の拒みと結果の型

| 型 | 内容 |
|---|---|
| `Refusal`（`shared`） | `NOT_FOUND`、`CHANGED_BY_OTHER`、`LOCK_TIMEOUT`、`INVALID_INPUT` は既存。`transition-not-allowed`、`materials-not-available` は、`Ordering` と `StockPlanning` の既存の定数。**U7 で新しい拒みの名前を足さない** |
| `BundlingInstruction` | 商品ごとの作る数、単品ごとの合計、今日のとき入荷分の割り当て、足りる受注（件数）、足りない受注（不足の単品と本数）。結果であって、拒みではない |

## 3 失敗の範囲と共有する資源

| 失敗 | 範囲（blast radius） |
|---|---|
| 結束の取引の失敗 | 選んだ受注と、その日の受付済みの受注の単品を押さえている取引まで。取引は戻る。ほかの日、ほかの単品の取引は影響を受けない。結束の列で待つ結束が、列の待ちで `lock-timeout` になる |
| 結束の列が詰まる | 同じ日の結束が待つ。出荷、出荷できず、読み取り、U3、U4、U5、U6 の操作は影響を受けない（結束の列は共通の門の前にあり、待つ結束は席も接続も持たない） |
| 暦の門が埋まる（得意先の暦の山） | 結束指示（今日）と U6 の可否の調べが待つ。結束、出荷、出荷できずは影響を受けない |
| `StaffReadGate` が埋まる（社内の U7 の読み取りと出荷が 2 件ずつ重なる） | U7 の読み取りと出荷が 3 秒まで待つ。U3 から U6 の操作と、結束、出荷できずの確定は影響を受けない |
| 共通の門の残り 2 席が埋まる（U3、U4、U6、U7 の書き込み） | 結束と出荷できずが 5 秒まで待つ。読み取りと出荷は影響を受けない |
| S2 の U7 の知らせの読み込みの失敗 | その知らせだけ出ない。ほかの知らせは出る（K10）。`todo.source-failed` が残る |
| 結束の行の索引（V7）が欠ける | 結束の整合の確認が遅くなる（結果は変わらない）。`SeventhMigrationTest` が見つける |

共有する資源:

| 資源 | 共有する相手 | 取り決め |
|---|---|---|
| 結束の列（1 席。待ち 5 秒） | U7 の結束だけ | reliability-design.md の 2.2 |
| 共通の門（8 席。待ち 5 秒） | U3、U4、U5（確定専用の門が最大 6 席）、U6、U7 | reliability-design.md の 6。U7 は確定専用の門を通らない |
| 暦の門（6 席。待ち 3 秒） | U5 の得意先の暦、U6 の可否の調べと近い日の案内、U7 の結束指示（今日） | reliability-design.md の 5。追加の席を作らない |
| `StaffReadGate`（2 席。待ち 3 秒） | U7 の読み取りと出荷 | reliability-design.md の 5。U7 だけが使う |
| 接続（20 本） | すべて | 最悪 17 本のまま、3 本が残る。U7 の追加は 0 本（残りの 3 本のうち U7 は最大 2 本） |
| 単品の行の押さえ | U3、U4、U5、U6 | コードの順。U7 は単品を先、受注を後 |
| 受注の行の押さえ | U5（`changeStatus`）、U6、U8 | 注文番号の順。U7 は単品の後 |

## 4 ArchUnit の規則と順のテスト（`ArchitectureTest`、`OrderingTest` に足す）

1. `customerweb` のクラスは、`Ordering` の U7 の入口（`getBundlingInstruction`、`bundleOrders`、`shipOrders`、`markCouldNotShip`、`countCouldNotShipByMonth`、`listBundledOrders`、`readShipmentSummary`、`bundlingGaps`）と、`StockPlanning` の `planLotAllocation`、`consumeLotsForBundling` を呼ばない。
2. 結束の取引を書くクラス（`Bundling`）は、`OrderGate` に頼らず、取引を直接開かず（`runInOneTransaction` を呼ばない）、`runChangingStock` から始める。結束の列（`BundlingLane`）は、`runChangingStock` の**外側**で通る（共通の門の席を持ったまま列を待たない）。出荷できずの取引（`CouldNotShipping`）は、結束の列に頼らない。
3. 出荷の取引を書くクラス（`Shipping`）は、`runChangingStock` を呼ばず、単品の押さえ（`Catalog.lockItems`）を呼ばず、`StaffReadGate` を通る。
4. 結束指示を書くクラス（`BundlingReader`）は、`StaffReadGate`、（今日のとき）`CalendarGate` の順で通り（逆の順を作らない）、取引（`runChangingStock`、`runInOneTransaction`）を呼ばない（読み取りだけ）。
5. `consumeLotsForBundling` は、`Bundling` だけから呼べる（パッケージの外から見えない作りと、呼び出し元の ArchUnit の規則）。
6. `Order`（得意先も受け取る型）は、U7 の型（`BundlingInstruction`、`BundlingTarget`、`BundlingGap`）に頼らない。
7. `ordering/calculation` と `stockplanning/calculation` は、保存、画面、時計、`shared` の取引に頼らない（既存の規則に U7 の型が含まれる）。
8. 順のテスト: 結束の取引の中の押さえの呼び出しを記録し（U5 と U6 の `catalog.lockItem` の注釈に、U7 の `order.lockForBundling` を足す）、**待つ押さえ（初回の押さえ）だけを数える**（決め）。単品の初回の押さえがすべて受注の初回の押さえより前、単品がコードの順、受注が注文番号の順、`consumeLotsForBundling`、`removePlannedUses`、`changeStatus` が初回の押さえの後であることを比べる。**`StockPlanning.removePlannedUses` は、`lockForOrder` が、受注を押さえた後に、その受注の単品をもう一度押さえる**（実コード。すでに自分が押さえているので待たない）。この再押さえは、記録には現れるが、**数えない**（押さえ済みの単品の再押さえ。待たず、順に影響しない）。U6 の取り消しの順のテストも、同じ作り（`removePlannedUses` が受注の後に単品を再押さえする）で、初回の押さえだけを比べる。記録に、初回か再押さえかを分けて残す（`first = true` の印）。
9. `SafeLocation` の機械の洗い出しのテスト（security-design.md の 4）に、U7 の名前を足す。

## 5 実装の順（U7 の Code Generation への引き継ぎ。テストを先に書く）

| 順 | 内容 |
|---|---|
| 0 | 契約の足し: `contract-summary.md` の K8 に、U7 の入口（機能設計の 5 つと、追加の 4 つ）を `added_by: U7` で書き足し、K5 に `planLotAllocation`、`consumeLotsForBundling` を書き足し、結束指示、出荷、月ごとの件数の拒みに `lock-timeout` を足す。K3 に操作の種類 3 つを書き足す |
| 1 | `V7__bundling_shipping_indexes.sql` と `SeventhMigrationTest`（U6 の版が動く、2 つの索引が使われる、索引を落とした後の `check-orders`）。`docker/test/bouquet-test.sh` に足す。`ScaleData` に、結束済みと出荷済みと出荷できずの受注と結束の在庫の増減を足す（`Fixtures` の削除の順は変えない。表を足さないので） |
| 2 | `LotAllocator`、`BundlingRules`、`BundlingInstructionRules`、`MonthlyCounts` のテストと実装（95% 以上） |
| 3 | `StockPlanning.planLotAllocation`、`consumeLotsForBundling`（読み取りと、取引の中の書き込み。単独で呼べないテスト） |
| 4 | `StaffReadGate`、`BundlingLane` と、`BundlingReader`（結束指示、出荷の区切り、月ごとの件数、S2 の 2 つの読み込み）。満席のときの `lock-timeout`、入れ子の順のテスト |
| 5 | `Bundling`（結束の取引）。各差し込み点（P1 から P12）の戻しのテスト、押さえる順、同時の結束、割り当ての一致、日付の境目 |
| 6 | `Shipping`（出荷の取引）、`CouldNotShipping`（出荷できずの取引）。各段の失敗の差し込み、同時の操作 |
| 7 | `Ordering` の入口（`identifyStaff`、`BusyException` の写し、拒みの対応）、K3 の種類の登録 |
| 8 | `staffweb` の画面と送信（`BundlingController`、`ShipmentNotices`）。合言葉、二重の送信、キーボードの流れ、画面の幅と axe |
| 9 | `SafeLocation` の足しと洗い出しのテスト、ArchUnit の規則、動作の記録の出来事、`todo.source-failed` の種類の足し |
| 10 | `CheckOrders` の足し（`bundlingGaps`）、`ScaleData` の足し、実行の計画のテスト |
| 11 | 通しの測定（NFR1.39 から NFR1.41、NFR1.46、NFR7.35 から NFR7.40）。結果が合わなければ、performance-design.md の 3 と reliability-design.md の 5.4、6 の退き道の順に直す。**結束の件数の上限の定数は、ここで決める**（NFR1.40） |

U8 への引き継ぎ: 受注の個人情報の消去は、受注の行を押さえた後に単品を押さえない。結束済みで止まった受注と出荷済みの受注を消去の対象に含める（機能設計のとおり。FR17.1）。控えから戻した後の確かめに、結束の整合の確認（reliability-design.md の 10）を含める。S7 の出荷の区切りは、消去済みの受注に「個人情報は消去済みです」と示す（U8 が表示を足す）。
