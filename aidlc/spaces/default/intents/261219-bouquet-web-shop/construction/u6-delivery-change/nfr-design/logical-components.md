# U6 の論理的な部品

もと: 同じ場所の 5 つの設計の文書、`functional-design/functional-spec.md`、`rules.md`（BR36.1 から BR39.2）、U5 の `nfr-design/logical-components.md`、U1 から U5 の実コード（パッケージの構成、`ArchitectureTest`、`Ordering`、`StockPlanning`、`CalendarService`、`SafeLocation`）。

## 1 全体

```mermaid
graph TD
    Browser["ブラウザ（この PC。社内の担当者）"]
    subgraph App["仕組み（1 つ。U1 から U5 と同じ）"]
        Web["web（U5 の共通の部分）<br/>入口のフィルター、SafeLocation（newDate などを足す）"]
        SWeb["staffweb<br/>S6 の受注の画面に足す、変更と取り消しの送信"]
        Ord["ordering<br/>K8 の入口 5 つを足す。DeliveryChanges、DeliveryChangeReader、履歴の保存"]
        OCalc["ordering/calculation<br/>DeliveryChangeRules（新）、NearestDates（そのまま）"]
        Stock["stockplanning<br/>K7 判定、reserveUses、K5 removePlannedUses（そのまま）"]
        Cat["catalog<br/>lockItems（そのまま）"]
        Acc["accounts<br/>identifyStaff、getDisplayNames、getCustomerNames（そのまま）"]
        Log["operationlog<br/>order.delivery-date-changed、order.cancelled を足す"]
        CLI["cli<br/>CheckOrders に履歴の確認を足す"]
    end
    DB[("PostgreSQL 18<br/>V6: order_delivery_change")]
    Browser --> Web
    Web --> SWeb
    SWeb --> Ord
    SWeb --> Acc
    Ord --> OCalc
    Ord --> Stock
    Ord --> Cat
    Ord --> Acc
    Ord --> Log
    CLI --> Ord
    App --> DB
```

<!-- Text fallback: 社内の担当者のブラウザの要求は、共通の部分（web）を通り、社内の画面（staffweb）に渡る。staffweb は ordering と accounts を使う。ordering は、保存を知らない計算（ordering/calculation）、在庫予定（stockplanning）、商品と単品（catalog）、担当者の確かめ（accounts）、操作の記録（operationlog）を使う。確認用の命令（cli）は ordering の確認の入口を呼ぶ。保存先は同じ PostgreSQL。得意先の画面（customerweb）に足すものはない。 -->

## 2 部品の足しと受け持ち

| 部品 | 受け持ち | 使う守り |
|---|---|---|
| `ordering`（足し） | `Ordering` に、K8 の U6 の入口 5 つ（下の 2.1）と確認用の入口 1 つ。`DeliveryChanges`（変更と取り消しの取引。パッケージの外から見えない）、`DeliveryChangeReader`（可否の調べと近い日の案内。`CalendarGate` を使う。外から見えない）、`DeliveryChangeStore`（履歴の表の読み書き。外から見えない）。公開する型は、`OrderDeliveryChange`（履歴の 1 行。`Order` に含めない）、`DeliveryChangeCheck`（可否の調べの結果）、`NearDate` | 押さえる順（単品、受注）、共通の門（`runChangingStock`。`OrderGate` は通さない）、受注の版、`CalendarGate`（読み取り） |
| `ordering/calculation`（足し） | `DeliveryChangeRules`（保存、画面、時計を知らない。今日の日付は引数で受ける）: 変更できる状態か、範囲、同じ日、入力の形の確かめ、可否の結果の種類（`DeliveryChangeOutcome`）の決め方、近い日の選び方（`NearestDates` に、今の届け日を除いた候補を渡す）、拒みと結果の対応、履歴の通し番号の決め方（`max + 1` の純粋な部分）。新しいパッケージを足さない（`calculationCoverage` の既存の規則 `bouquet.ordering.calculation*` に入る） | 保存、画面、時計を知らない。95% 以上（U1 から続く基準） |
| `staffweb`（足し） | `OrderSearchController` の受注の画面（`GET /orders/{orderNumber}`）に、省略できる `newDate` と、結果、履歴の表示を足す。新しい `OrderChangeController`（`POST /orders/{orderNumber}/delivery-date`、`GET` と `POST` の `/orders/{orderNumber}/cancel`）。画面（Thymeleaf）の部品。`FailureController` の拒みの対応に、U6 の拒みを足す | 社内の関門、合言葉、画面の文字の無害化 |
| `web`（足し） | `SafeLocation` の許す名前に、`newDate`（実在する日付）、`changed`、`cancelled`（`FLAG`）を足す（security-design.md の 3）。ほかは変えない | 機械の洗い出しのテスト |
| `stockplanning`、`catalog`、`accounts` | そのまま使う。`reserveUses`、`removePlannedUses`、`judgeShipDate`、`judgeShipDates`、`Catalog.lockItems`、`Accounts.identifyStaff`、`getDisplayNames`、`getCustomerNames`。契約の変更はない | 契約の手順は不要（名前と意味を変えない） |
| `operationlog` | 操作の種類 `order.delivery-date-changed`、`order.cancelled` を登録に足す | 入れる項目の限り（個人情報を入れない） |
| `cli`（足し） | `CheckOrders` に、`Ordering.deliveryChangeGaps()` を呼ぶ確認を足す | — |
| `customerweb` | **何も足さない。U6 の入口を呼ばない** | ArchUnit の規則（下の 4） |

### 2.1 `Ordering` の公開の入口（K8 に足す名前。`added_by: U6`）

| 入口 | 向き | 備考 |
|---|---|---|
| `checkDeliveryChange(actor, orderNumber, deliveryDate)` | `staffweb` から | 読み取り。暦の門。拒みは `not-found`、`lock-timeout`（機能設計の表に `lock-timeout` を足す） |
| `suggestNearDates(actor, orderNumber, deliveryDate)` | `staffweb` から | 読み取り。暦の門。拒みは `not-found`、`lock-timeout`（同上） |
| `listDeliveryChanges(actor, orderNumber)` | `staffweb` から | 読み取り。門なし。新しい順 |
| `changeDeliveryDate(actor, orderNumber, deliveryDate, version)` | `staffweb` から | 共通の門の中の 1 つの取引。拒みは機能設計の表のとおり |
| `cancelOrder(actor, orderNumber, version)` | `staffweb` から | 共通の門の中の 1 つの取引 |
| `deliveryChangeGaps()` | `cli` から | 確認用。機能設計の表にない 6 つ目（`deviations`） |

すべて、最初に `Accounts.identifyStaff(actor)` を呼ぶ（BR39.2。`deliveryChangeGaps` は `cli` 用で、操作する人を持たない）。

### 2.2 U6 の拒みと結果の型

| 型 | 内容 |
|---|---|
| `DeliveryChangeOutcome`（列挙） | `CHANGEABLE`、`NOT_CHANGEABLE`、`OUT_OF_RANGE`、`SAME_DATE`、`NOT_ACCEPTED`。可否の調べの**結果**。拒みではない |
| `Refusal`（`shared`） | `NOT_FOUND`、`CHANGED_BY_OTHER`、`LOCK_TIMEOUT`、`INVALID_INPUT` は既存。`transition-not-allowed`、`out-of-range`、`materials-not-available` は、`Ordering` と `StockPlanning` の既存の定数。U6 で新しい拒みの名前を足さない |

## 3 失敗の範囲と共有する資源

| 失敗 | 範囲（blast radius） |
|---|---|
| U6 の変更、取り消しの取引の失敗 | その受注と、同じ単品を押さえている取引まで。取引は戻る。ほかの単品、ほかの受注は影響を受けない |
| 暦の門が埋まる（得意先の暦の山） | 可否の調べと近い日の案内が待つ。変更、取り消しは影響を受けない（共通の門は別） |
| 共通の門の残り 2 席が埋まる（U3、U4、U6、U7 の書き込み） | U6 の変更、取り消しが 5 秒まで待つ。可否の調べ、履歴は影響を受けない |
| 履歴の表が読めない | `HealthProbe` が失敗の答えを返す。受注の画面は、**履歴の欄だけを失敗の表示にし、受注の内容、調べる、確定の操作は残す**（決め）。`listDeliveryChanges` の失敗を画面が受け、履歴の欄に「履歴を読めませんでした。」と示す。電話の最中の変更の操作を、履歴の読み取りの失敗で止めない。失敗は失敗の記録に残す。テスト: 履歴の表を壊して、受注の画面の本体が表示されること |

共有する資源:

| 資源 | 共有する相手 | 取り決め |
|---|---|---|
| 共通の門（8 席。待ち 5 秒） | U3、U4、U5（確定専用の門が最大 6 席）、U7 | reliability-design.md の 4。U6 は確定専用の門を通らない |
| 暦の門（6 席。待ち 3 秒） | U5 の得意先の暦、近い日の案内 | reliability-design.md の 3。追加の席を作らない |
| 接続（20 本） | すべて | 最悪 17 本のまま、3 本が残る。U6 の追加は 0 本 |
| 単品の行の押さえ | U3、U4、U5、U7 | コードの順。U6 は単品を先、受注を後 |
| 受注の行の押さえ | U5（`changeStatus`）、U7、U8 | 版の確かめ。U6 は単品の後 |

## 4 ArchUnit の規則と順のテスト（`ArchitectureTest`、`OrderingTest` に足す）

1. `customerweb` のクラスは、`Ordering` の U6 の入口（`checkDeliveryChange`、`suggestNearDates`、`listDeliveryChanges`、`changeDeliveryDate`、`cancelOrder`、`deliveryChangeGaps`）を呼ばない（`noClasses().that().resideInAPackage("..customerweb..").should().callMethodWhere(…)`）。
2. 変更と取り消しの取引を書くクラス（`DeliveryChanges`）は、`OrderGate` に頼らず、取引を直接開かず（`runInOneTransaction` を呼ばない）、`runChangingStock` から始める（U5 の確定、U4 の発注と対の規則）。
3. 可否の調べを書くクラス（`DeliveryChangeReader`）は、`CalendarGate` を通り、取引（`runChangingStock`、`runInOneTransaction`）を呼ばない（読み取りだけ）。
4. `Order`（得意先も受け取る型）は、履歴の型 `OrderDeliveryChange` に頼らない。
5. `ordering/calculation` は、保存、画面、時計、`shared` の取引に頼らない（既存の規則に U6 の型が含まれる）。
6. 順のテスト: 変更と取り消しの取引の中の押さえの呼び出しを記録し（U5 の `catalog.lockItem` の注釈に、U6 の `order.lockForChange` を足す）、単品の注釈がすべて受注の注釈より前であること、変更の `reserveUses` と取り消しの `removePlannedUses` が単品の押さえの後であることを比べる。
7. `SafeLocation` の機械の洗い出しのテスト（security-design.md の 3）に、U6 の 3 つの名前を足す。

## 5 実装の順（U6 の Code Generation への引き継ぎ。テストを先に書く）

| 順 | 内容 |
|---|---|
| 0 | 契約の足し: `contract-summary.md` の K8 に、U6 の入口 5 つと確認用の 1 つを `added_by: U6` で書き足し、可否の調べと近い日の案内の拒みに `lock-timeout` を足す（機能設計の引き継ぎの表）。出荷日を過ぎた受付済みの受注の取り消しは、`OrderingCalculationTest` が `canMove` の受付済みから取り消しを true と確かめ済みなので、確定として扱う（確かめ直さない） |
| 1 | `V6__order_delivery_change.sql` と `SixthMigrationTest`（制約、権限、U5 の版が動く）。`docker/test/bouquet-test.sh` に足す。**V6 の外部キー（`order_delivery_change` から `shop_order`）のため、`Fixtures` の `DELETE FROM shop_order` の前に `DELETE FROM order_delivery_change` を足す**（テストの後始末の順。足さないと、履歴のある受注の削除が外部キーで失敗する）。`ScaleData` の作り直しの削除も同じ順にする |
| 2 | `DeliveryChangeRules` のテストと実装（状態、範囲、同じ日、入力の形、結果の種類、近い日の選び方、通し番号） |
| 3 | `DeliveryChangeStore`（履歴の追加と読み取り、通し番号） |
| 4 | `DeliveryChangeReader`（可否の調べ、近い日の案内。暦の門を共有）。`judgeShipDates` を遅らせたテスト |
| 5 | `DeliveryChanges`（変更の取引、取り消しの取引）。各段の失敗の差し込み、同時の変更、順のテスト |
| 6 | `Ordering` の入口（`identifyStaff`、`BusyException` の写し、拒みの対応）、K3 の種類の登録 |
| 7 | `staffweb` の画面と送信（`OrderSearchController` の足し、`OrderChangeController`）。合言葉、二重の送信、キーボードの流れ |
| 8 | `SafeLocation` の足しと洗い出しのテスト、ArchUnit の規則、`HealthProbe`、動作の記録の出来事 |
| 9 | `CheckOrders` の足し（`deliveryChangeGaps`）、`ScaleData` の足し（履歴約 11,000 行）、実行の計画のテスト |
| 10 | 通しの測定（NFR7.30、NFR7.29、NFR1.31 から NFR1.37）。結果が合わなければ、reliability-design.md の退き道の順に直す |

U7 への引き継ぎ: 結束と出荷できずは、単品を先、受注を後に押さえる（U6 と同じ順）。U8 への引き継ぎ: 受注の個人情報の消去は、受注の行を押さえた後に単品を押さえない。履歴の表を消さない。控えから戻した後の確かめに、履歴の確認（reliability-design.md の 7.3）を含める。
