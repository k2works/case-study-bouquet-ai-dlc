# U6 コード生成の計画（届け日の変更と取り消し）

## Summary

- Builds: 受付済みの受注の届け日の変更と取り消し（S6 の画面、`Ordering` の 5 つの入口、変更の履歴の表 `order_delivery_change`、`DeliveryChangeRules` の計算、変更履歴の整合の確認）。
- Touches: `ordering`（`Ordering`、`calculation`）、`operationlog`（操作の種類 2 つ）、`staffweb`（S6 の詳細と新しい `OrderChangeController`）、`web.SafeLocation`、`shared/database/HealthProbe`、`cli/CheckOrders`、`ScaleData`、`Fixtures`、`build.gradle.kts`（`calculationCoverage` と `calculationTargetsExist`）、`docker/test/bouquet-test.sh`、`docs/operations.md`、新しい移行 `V6__order_delivery_change.sql`。`customerweb` と `stockplanning` の仕組みは変えない（呼ぶだけ）。
- Tests: 小さなテスト（`DeliveryChangeRules`、`SafeLocation`、ArchUnit）、つないだテスト（`SixthMigrationTest`、変更と取り消しの取引、同時実行、門と接続、`HealthProbe`、`CheckOrders`）、ブラウザのテスト（S6 の変更と取り消し）、速さの測定（`-Punit=u6`）、入れ物での 9 手順。
- Adds: 設計書にない要素を `## Assumptions` に列挙している。

もと: `functional-design/`（BR36.1 から BR39.2、`functional-spec.md`）、`nfr-requirements/`、`nfr-design/`（`logical-components.md` 5 の実装順）、`infrastructure-design/`（`infrastructure-specification.md`、`monitoring-design.md`、`cicd-pipeline.md`）。この計画は、承認されるまでコードを書かない。

## 承認すると、この PC に入るもの

- 新しい依存はない。`gradle.lockfile` は変わらない。新しい入れ物、命令、口、秘密の値もない。`bouquet` の命令は変えない。
- データベースに表 `order_delivery_change` が 1 つ増える（`./bouquet upgrade` を本人が動かしたときだけ。この計画の作業中は、動いている仕組みとそのデータに触らない）。
- `docker/test/bouquet-test.sh` は、U5 のコミット `4630030` を `git archive` で取り出し、捨てる場所で動かす。この PC で動いている仕組みには触らない。

## 前の段階の指摘を、ここで解決する

| 指摘 | 決めたこと | 手順 |
|---|---|---|
| 契約の要約に K8 の 5 入口と `lock-timeout`、`invalid-input` がない | 最初の手順で契約の要約を直す。`checkDeliveryChange` と `suggestNearDates` にも `lock-timeout` を足す（NFR1.31 の設計) | 1 |
| `calculationTargetsExist` がクラス単位の規則を確かめない | 規則の `includes` から対象の一覧を作り、`$*` を扱う。名前を誤ると失敗する | 1、6 |
| `Fixtures.clearBusinessData` が履歴の表を知らない | `DELETE FROM order_delivery_change` を `DELETE FROM shop_order` より前に置く（`ScaleData` には DELETE がない） | 3 |
| 取引の中で単品の集合が変わりうる | 単品を `Catalog.lockItems` で先に押さえ、受注の行を押さえた後に、押さえた集合と使用予定の単品の集合を比べる。違えば内部の失敗として全部戻す（`lock-timeout` にしない） | 10、11 |
| 暦の門の最悪の待ち約 2.3 秒が NFR1.31 を超えうる | 見積もりのまま測り、超えたら未達として記録し、基準を変えずに本人に相談する | 28、32、33 |
| NFR7.30（共通の門の待ち）が未測定 | 確定の門を埋めた状態で担当者 10 人の変更と取り消しを 5 分測る | 33 |
| 履歴の読み取りが失敗しても詳細を見せたい | 履歴の欄だけ「履歴を読めませんでした。」と出す | 20 |
| `container` と `verify` の時間の閾値が仮 | 最初の U6 の push の後で実測に直す。push は本人の指示まで行わない | 34 |

## 作り方の決まり

- U1 から U5 のテストは、通ったまま保つ。直したテストは、理由とともに `tdd-evidence.md` に残す。
- 手順ごとに、失敗するテストを先に書き、失敗した出力を `tdd-evidence.md` に保存する（赤）。次に通すだけのコードを書き、結果を保存する（緑）。最後に整える（整え）。
- 計算の部分（`bouquet.ordering.calculation`）は、保存、画面、時計を知らない。時計は渡す。
- 層の規則（ArchUnit）は、U5 のものを保ち、U6 の規則を足す（手順 23）。
- 接続の設定、共通の門の値（8 席、待ち 5 秒）、暦の門（6 席、3 秒）、確定の門（6 席）、接続（20 本、待ち 5 秒）、`lock_timeout` 5 秒、`statement_timeout` 10 秒は変えない。U6 は確定の門を使わない。
- 公開前の見直し（HTTPS、回数の制限、`Sec-Fetch-Site` の確かめ、署名、保存時の暗号化）は作らない。
- 測っている最中の目標を、通すために変えない。速さの測定の手順（28 から 33）は、目標を満たしたときだけ `[x]` にする。満たせないときは `[ ]` のまま、未達の値を `tdd-evidence.md` と `code-summary.md` に記録し、直して測り直すか、本人に相談する。測っていない見積もりが外れたときは、外れた値と直した内容を残す。
- 手順の書き方: 赤（先に書くテスト）、緑（通すコード）、整え、対象（ファイル）、完了条件、追跡（BR と NFR の番号）。
- コミットと push はしない（本人の指示まで）。`audit/` と `aidlc-state.md` は触らない。

## 手順

### 土台

- [x] Step 1: 契約の修正（K8 と `calculationTargetsExist`）
  - 赤: `calculationTargetsExist` が `DeliveryChangeRules` クラスの不在と、名前の誤りで失敗することを確かめるテスト（`build.gradle.kts` の確かめを小さな Gradle のテストで固定する）。操作の種類の一覧に `order.delivery-date-changed` と `order.cancelled` がないことで落ちるテスト（`operationlog` の登録の一覧）。
  - 緑: 契約の要約（`contract-summary` に当たる既存の文書。実際の場所は既存に合わせる）に K8 の 5 入口を足す。`changeDeliveryDate` の断り（`transition-not-allowed`、`out-of-range`、`invalid-input`、`materials-not-available`、`changed-by-other`、`lock-timeout`）、`checkDeliveryChange` と `suggestNearDates` に `lock-timeout` を足す、`deliveryChangeGaps` を足す。K3 の操作の種類 `order.delivery-date-changed`（内容: 注文番号、前の日、新しい日）、`order.cancelled`（内容: 注文番号だけ）を足す。`calculationTargetsExist` を、規則の `includes` から対象の一覧を作る形にし、`$*` を扱う。`Fixtures` の削除順は、契約として書く（実装は表のできる手順 3）。
  - 整え: 契約の要約の用語を、既存の書き方にそろえる。
  - 対象: 契約の要約、`build.gradle.kts`、`operationlog` の種類の登録、関連のテスト。
  - 完了条件: 追加したテストが通り、U1 から U5 のテストが通ったまま。
  - 追跡: BR39.1、BR39.2、NFR1.31、NFR10.28、NFR13.8。
- [x] Step 2: 基準線と `u6` の印
  - 赤: `-Punit=u6` で何も動かないこと（印の付いたテストがない）を確かめ、全テストの数を基準線として記録する。
  - 緑: U6 のテストに `@Tag("u6")` を付ける約束と、`perfTest` の `-Punit=u6` の動きを確かめる（`build.gradle.kts` は U5 までに整っている。足りなければ最小に直す）。
  - 整え: 命令を `unit-test-instructions.md` と一致させる。
  - 対象: `build.gradle.kts`（必要なときだけ）、`tdd-evidence.md`。
  - 完了条件: 基準線の数が記録され、`./gradlew test -Punit=u6` が動く。
  - 追跡: NFR13.7。

### データ

- [x] Step 3: 移行 V6 と `Fixtures`
  - 赤: `SixthMigrationTest`。表 `order_delivery_change`（`order_number text COLLATE "C" NOT NULL REFERENCES shop_order`、`change_no integer NOT NULL CHECK (>= 1)`、`previous_delivery_date date NOT NULL`、`new_delivery_date date NOT NULL`、`staff_id text COLLATE "C" NOT NULL CHECK (staff_id ~ '^[a-z0-9-]{1,20}$')`（外部キーなし）、`changed_at timestamptz NOT NULL`、主キー `(order_number, change_no)`、`CHECK (new_delivery_date <> previous_delivery_date)`）の存在、制約の拒否（番号 0、同じ日、不正な担当者の形）、`bouquet_app` に SELECT と INSERT だけで UPDATE と DELETE がないこと、U5 の版から上げても既存の行が変わらないこと。
  - 緑: `V6__order_delivery_change.sql` を書く。`Fixtures.clearBusinessData` に `DELETE FROM order_delivery_change` を `DELETE FROM shop_order_material` と `DELETE FROM shop_order` より前に置く。
  - 整え: 他の移行の書き方（権限の書き方）にそろえる。
  - 対象: `src/main/resources/db/migration/V6__order_delivery_change.sql`、`src/integrationTest/.../SixthMigrationTest.java`、`Fixtures`。
  - 完了条件: `SixthMigrationTest` と U1 から U5 の移行のテストが通る。
  - 追跡: BR38.1、BR38.2、NFR3.31、NFR3.32、NFR14.9。
- [x] Step 4: `HealthProbe` に履歴の表を足す
  - 赤: 表を落とした状態で `/health/ready` が失敗することを確かめるテスト。
  - 緑: 1 つにまとめた確かめの文と `READS` に `order_delivery_change` を足す。
  - 整え: 一覧の並びをそろえる。
  - 対象: `shared/database/HealthProbe`、そのテスト。
  - 完了条件: 通る。確かめの文は 1 つのまま。
  - 追跡: NFR5.11、NFR10.26。

### 計算

- [x] Step 5: `DeliveryChangeRules` と `DeliveryChangeOutcome`
  - 赤: 境目のテスト。状態が受付済みでない（NOT_ACCEPTED）、同じ日（SAME_DATE）、今日 + 2 日の前日（OUT_OF_RANGE）、今日 + 2 日、今日 + 90 日、今日 + 91 日、日本時間の日付の変わり目、近い日の候補から現在の届け日を除くこと、候補は最大 3 つで同じ近さなら早い日、`NearestDates` を変えないこと。
  - 緑: `bouquet.ordering.calculation` に `DeliveryChangeRules`（静的な関数、時計は渡す）と、独立した列挙型 `DeliveryChangeOutcome`（CHANGEABLE、NOT_CHANGEABLE、OUT_OF_RANGE、SAME_DATE、NOT_ACCEPTED）を作る。check の結果と断りは別の型にする。
  - 整え: `DeliveryDates` の既存の範囲の定数を使い、重ねて持たない。
  - 対象: `src/main/java/bouquet/ordering/calculation/`、`src/test/.../DeliveryChangeRulesTest.java`。
  - 完了条件: 通る。`DeliveryChangeRules` の行の通過が 95% 以上（手順 6 で規則にする）。
  - 追跡: BR36.1 から BR36.4、BR37.1、BR37.2、AC6.1.1、AC6.1.2。
- [x] Step 6: `DeliveryChangeRules` の行の通過の規則
  - 赤: テストを一時的に外すと `calculationCoverage` が失敗すること、規則の名前を誤ると `calculationTargetsExist` が失敗することを確かめる。
  - 緑: `build.gradle.kts` の `calculationCoverage` に `element = "CLASS"`、`includes = listOf("bouquet.ordering.calculation.DeliveryChangeRules", "bouquet.ordering.calculation.DeliveryChangeRules$*")`、行 0.95 の規則を足す。
  - 整え: 外したテストと誤りを元に戻し、通ることを確かめる。
  - 対象: `build.gradle.kts`。
  - 完了条件: 外した状態で失敗し、元に戻すと通る。結果を `tdd-evidence.md` に残す。
  - 追跡: NFR13.8、NFR15.7。

### 保存と取引

- [x] Step 7: `DeliveryChangeStore`（履歴の保存と読み取り）
  - 赤: 変更の追加（`change_no = max + 1` を同じ文で）、読み取りの並び、12 万行に近い規模でも 1 つの受注の履歴が索引で引けること、UPDATE と DELETE の権限がないこと、同じ受注への同時の追加で番号が重ならないこと（受注の行の鍵の下で）。
  - 緑: 内部のクラス `DeliveryChangeStore` を作る（`Order` に履歴を持たせない）。
  - 整え: 他の `Store` の書き方にそろえる。
  - 対象: `src/main/java/bouquet/ordering/`、`src/integrationTest/...`。
  - 完了条件: 通る。
  - 追跡: BR38.1、BR38.2、NFR2.19。
- [x] Step 8: K3 の操作の種類の登録
  - 赤: 2 つの種類で記録でき、内容に注文番号と日付だけが入り、理由、氏名、住所が入らないこと。
  - 緑: `operationlog` の登録に 2 つを足す。
  - 整え: 一覧の並び。
  - 対象: `operationlog`、テスト。
  - 完了条件: 通る。
  - 追跡: BR39.1、NFR3.34。
- [x] Step 9: `DeliveryChangeReader`（確かめと近い日。読み取りだけ）
  - 赤: 確かめの結果（CHANGEABLE と NOT_CHANGEABLE の別）、近い日（今日 + 2 日から + 90 日、出荷日は届け日の前日、`excludeOrderNumber` で自分の使用予定を除く）、暦の門（6 席、3 秒）を使うこと、取引を使わないこと、`BusyException` と接続の待ちが `lock-timeout` になること、`judgeShipDates` を 2 秒遅らせても全体の増えが 0.1 秒以下であること（手順 31 で測る）。
  - 緑: `DeliveryChangeReader` を作る。`CalendarGate` を使い、`readAtOnePoint` で読む。`StockPlanning.judgeShipDates` の既存の入口を使う（なければ最小の足しを `Adds` として `## Assumptions` に書く）。
  - 整え: 近い日の候補の計算は `DeliveryChangeRules.nearDates` に集める。
  - 対象: `src/main/java/bouquet/ordering/`。
  - 完了条件: 通る。
  - 追跡: BR36.2、BR36.3、BR37.1、AC6.1.2、AC6.1.3、NFR1.31。
- [x] Step 10: `DeliveryChanges`（届け日の変更の取引）
  - 赤: 正常（届け日、出荷日、版 +1、使用予定の出荷日の移動、履歴 1 行、K3 の記録）、各断り（`transition-not-allowed`、`out-of-range`、`invalid-input`（同じ日）、`materials-not-available`（何も変わらない）、`changed-by-other`（同じ版の 2 回目）、`lock-timeout`）、単品の集合が一致しないとき内部の失敗で全部戻ること、押さえる順（単品が先、受注の行が後）、記録の途中の失敗で全部戻ること。
  - 緑: 共通の門 `runChangingStock` の中で、① `Catalog.lockItems(codes)` を符号順に押さえる、② `store.lock(orderNumber)` で版と状態を確かめ、取引の中の今日で範囲を確かめ直し、押さえた単品の集合と `findItemsOfOrder` を比べる、③ `reserveUses(order, newShipDate, uses)`、④ 1 つの UPDATE で届け日、出荷日、版 +1（`WHERE version AND status = 'accepted'`）、⑤ 履歴の追加、⑥ K3 の `appendEntry`。
  - 整え: 取引の中の段の名前を、設計書の ①〜⑥ にそろえる。
  - 対象: `src/main/java/bouquet/ordering/DeliveryChanges.java`、テスト。
  - 完了条件: 通る。`DeliveryChanges` が `OrderGate` と `runInOneTransaction` を使わない。
  - 追跡: BR36.1、BR36.4、BR37.1、BR37.2、BR37.3、BR38.1、BR39.1、AC6.1.1 から AC6.1.4。
- [x] Step 11: 取り消しの取引
  - 赤: 正常（状態が取り消し済み、使用予定が消える、K3 の `order.cancelled`、注文番号だけが内容）、受付済みでない受注の断り、`changed-by-other`、`lock-timeout`、単品の集合の不一致、出荷日を過ぎた受付済みの取り消しが許されること（`OrderingCalculationTest` の確認と同じ）、二重の取り消しの 2 回目が `changed-by-other`。
  - 緑: 共通の門の中で、① `lockItems`、② `Ordering.changeStatus(actor, orderNumber, cancelled, version)`（受注の行を押さえて同じ取引に入る）、③ 単品の集合の確かめ、`removePlannedUses`、④ K3 の `order.cancelled`。
  - 整え: 変更と取り消しの共通の段を 1 か所に集める。
  - 対象: `DeliveryChanges.java`、テスト。
  - 完了条件: 通る。
  - 追跡: BR38.2、BR39.1、AC6.3.1 から AC6.3.3。
- [x] Step 12: `Ordering` の 5 つの入口と `deliveryChangeGaps`
  - 赤: 5 つ（`checkDeliveryChange`、`suggestNearDates`、`listDeliveryChanges`、`changeDeliveryDate`、`cancelOrder`）の最初が `Accounts.identifyStaff(actor)` で、取引の前であること。役割の確かめが 1 つの関数 `requireStaff(actor)` であること。得意先の ID では全部拒否されること。公開の記録 `OrderDeliveryChange`、`DeliveryChangeCheck`、`NearDate`。`deliveryChangeGaps()` が `history-mismatch`（最新の `new_delivery_date` と受注の届け日が違う）と `history-chain-broken`（`change_no` の欠け、前の日と前の新しい日の不一致）を返すこと。
  - 緑: `Ordering` に 5 つと `deliveryChangeGaps()` を足す。
  - 整え: 例外の種類を U5 にそろえる。
  - 対象: `Ordering`、公開の記録、テスト。
  - 完了条件: 通る。
  - 追跡: BR39.2、NFR3.33、NFR10.28、AC6.1.5。
- [x] Step 13: 失敗の写像（`lock-timeout`）
  - 赤: 門の待ち、鍵の待ち（55P03）、行き詰まり（40P01）、接続の待ちが、`lock-timeout`（原因 gate、lock、connection、deadlock）になる表の確かめ。U5 の `OrderConfirmation` の写像と同じ答えになること。
  - 緑: U5 に共有できる部品があれば使い、なければ小さく切り出す（実際のコードを見て決める）。
  - 整え: 重複を消す。
  - 対象: `ordering`、テスト。
  - 完了条件: U5 のテストが通ったまま。
  - 追跡: NFR1.31、NFR7.24 から NFR7.28。
- [x] Step 14: 同時に動かすテスト
  - 赤: 同じ受注への同じ版の 50 件の変更で成功 1、残りは `changed-by-other`。変更と取り消しの競合。別の受注の変更 10 件の並行。U3、U4、U5 の変更と同時で行き詰まり 0。通常の `lock-timeout` は 0 件。最後の 1 個分を 2 つの変更が争って成功 1。
  - 緑: 手順 10、11 の鍵の順を正す。
  - 整え: テストの名前を既存にそろえる。
  - 対象: `src/integrationTest/...`。
  - 完了条件: 繰り返しても通る。
  - 追跡: NFR7.24 から NFR7.28、BR37.2、BR37.3。
- [x] Step 15: 門と接続のテスト
  - 赤: 確定の門（6 席）を埋めても、変更と取り消しが共通の門の残りで 5 秒以内に通ること。暦の門が埋まった間の確かめの待ち。接続が 20 本で足りること。
  - 緑: 必要なら手順 9 から 11 を直す。
  - 整え: なし。
  - 対象: `src/integrationTest/...`。
  - 完了条件: 通る。
  - 追跡: NFR7.29、NFR2.20、NFR2.21。

### 画面

- [x] Step 16: `SafeLocation` に `newDate`、`changed`、`cancelled`
  - 赤: `newDate`（`LocalDate.parse` の厳密な形、実在しない日付の 2 月 30 日を拒否）、`changed` と `cancelled`（FLAG）。`@RequestParam` の機械の差分のテストに足す。
  - 緑: 追加する。範囲の判断は `SafeLocation` の外（`DeliveryChangeRules`）で行う。
  - 整え: 既存の並び。
  - 対象: `web.SafeLocation`、テスト。
  - 完了条件: 通る。
  - 追跡: NFR3.35、NFR3.36。
- [x] Step 17: 詳細の確かめ（`GET /orders/{orderNumber}?newDate=YYYY-MM-DD`）
  - 赤: 結果が変えられる、変えられない、範囲外、同じ日、受付済みでない、の表示。副作用は開発者の記録の `order.delivery-change-checked` だけであること。入力の形が不正なら、再表示で入力を残す。
  - 緑: `OrderSearchController` の詳細の取り扱いを広げる。不足のときは `suggestNearDates` を別に呼んで近い日を最大 3 つ出す（取引の外）。
  - 整え: 表示の部品を分ける。
  - 対象: `staffweb`、テンプレート、テスト。
  - 完了条件: 通る。
  - 追跡: AC6.1.1 から AC6.1.3、NFR3.35。
- [x] Step 18: 変更の確定（`POST /orders/{orderNumber}/delivery-date`）
  - 赤: 項目（`version`、`newDate`、`_csrf`）、成功は `/orders/{n}?changed=true` へ（PRG）、失敗は同じ画面に入力を残して再表示、二重の送信は版で止まること、`_csrf` なしは拒否。
  - 緑: 新しい `staffweb.OrderChangeController`。`customerweb` からは何も呼ばない。
  - 整え: 失敗の表示の文言を既存の書き方にそろえる。
  - 対象: `staffweb`、テスト。
  - 完了条件: 通る。
  - 追跡: AC6.1.1、AC6.1.4、BR37.3。
- [x] Step 19: 取り消しの確認と確定
  - 赤: `GET /orders/{orderNumber}/cancel`（注文番号と得意先の氏名を出す。氏名は `getCustomerNames`）、`POST .../cancel`（`version`、`_csrf`）、成功は `?cancelled=true`、受付済みでないときの断り、二重の送信。
  - 緑: `OrderChangeController` に足す。
  - 整え: 確認の文言。
  - 対象: `staffweb`、テンプレート、テスト。
  - 完了条件: 通る。
  - 追跡: AC6.3.1 から AC6.3.3。
- [x] Step 20: 履歴の欄
  - 赤: 変更の履歴（前の日、新しい日、担当者、時刻）が出ること、履歴を読めないとき欄だけ「履歴を読めませんでした。」と出て詳細は出ること、得意先の画面に履歴が出ないこと。
  - 緑: 詳細に欄を足す。
  - 整え: なし。
  - 対象: `staffweb`、テンプレート、テスト。
  - 完了条件: 通る。
  - 追跡: AC6.1.5、BR38.1、NFR3.37。
- [x] Step 21: ブラウザのテスト
  - 赤: S6 の変更と取り消しの通しを Chromium と WebKit で（`data-testid`、axe、幅 1,280、1,024、768、キーボードだけ）。
  - 緑: 画面を直す。
  - 整え: 色と表示の整理。
  - 対象: `src/e2eTest/...`。
  - 完了条件: 通る。
  - 追跡: AC6.1.1 から AC6.1.5、AC6.3.1、NFR11.13、NFR11.14。

### 記録と規則

- [x] Step 22: 開発者の記録の出来事
  - 赤: `order.delivery-change-checked`（`orderNumber`、`staffId`、`outcome`、`nearCount`、`millis`、`waitMillis`）、`order.delivery-changed` と `order.cancel-completed`（`millis`、`waitMillis`、`txMillis`）、`order.change-rejected`（`operation`、`reason`、`cause`、`waitedMillis`）が出ること。記録に氏名、住所、検索の語、単品の名前が出ないこと。
  - 緑: 出来事を足す。
  - 整え: 欄名をそろえる。
  - 対象: `ordering`、`staffweb`、テスト。
  - 完了条件: 通る。
  - 追跡: NFR10.24 から NFR10.28、NFR3.34。
- [x] Step 23: ArchUnit の規則と呼ぶ順のテスト
  - 赤: `customerweb` が U6 の 5 入口を呼ばない、`DeliveryChanges` が `OrderGate` に依存せず `runInOneTransaction` を呼ばない、`DeliveryChangeReader` が `CalendarGate` を使い取引を使わない、`Order` が `OrderDeliveryChange` に依存しない、呼ぶ順（`catalog.lockItem` の後に `order.lockForChange`）。
  - 緑: 規則を足す。
  - 整え: 規則の名前。
  - 対象: ArchUnit のテスト。
  - 完了条件: 通る。
  - 追跡: NFR7.25、NFR7.26、NFR4.13。

### 運用

- [x] Step 24: `check-orders` に履歴の確かめ
  - 赤: 食い違いを入れると `history-mismatch`、欠けを入れると `history-chain-broken` で終了コード 1、`order.reconciliation-gap` の種類が出ること。U5 の確かめが引き続き通ること。
  - 緑: `CheckOrders` が `Ordering.deliveryChangeGaps()` を呼ぶ。
  - 整え: 出力の形。
  - 対象: `cli/CheckOrders`、テスト。
  - 完了条件: 通る。
  - 追跡: NFR10.28、NFR6.6。
- [x] Step 25: `ScaleData` の履歴
  - 赤: 規模のデータで履歴が約 11,000 行（番号の余りが 0、1、2 の受注に 1 行ずつ約 10,950 行、10 件の受注に最大 20 件までで約 200 行）、担当者は `load-staff`、最新の `new_delivery_date` が受注の届け日と一致、`check-orders` が 0。
  - 緑: `ScaleData` と `COUNTS` を直す。
  - 整え: なし。
  - 対象: `ScaleData`。
  - 完了条件: 通る。
  - 追跡: NFR2.19、NFR1.37。
- [x] Step 26: `docker/test/bouquet-test.sh`（U5 の版から U6 へ。9 手順）
  - 赤: 9 手順を書く。(1) `UNIT5=4630030` の版 `unit5base` を作り、受注 3 件（O000001 受付済み、O000002 受付済み、O000003 取り消し済み）で `check-orders` 0。(2) `BOUQUET_VERSION=unit6 ./bouquet upgrade` で表、主キー、SELECT と INSERT があり UPDATE と DELETE がない、控えが 1 つ増える、`/health/ready` 200。(3) 担当者の確かめ（変わらない）、確定の変更（日付、版 +1、使用予定の出荷日の移動、履歴 1 行、K3 の記録）、同じ版の繰り返しは `changed-by-other` で履歴が 1 のまま、O000002 の取り消し、受付済みでない受注の断り、得意先の画面に履歴が出ない。そのあと `pg_dump --format=custom` を `backups/manual-trial.dump` に取る。(4) `check-orders` 0、食い違いを入れて 1（`history-mismatch`）、欠けを入れて 1（`history-chain-broken`）、取り消し済みの使用予定を戻すと U5 の確かめが 1。(5) `rollback unit5base`（U5 の版が V6 を `*:future` として起動し、変更と取り消しの受注を読む）。(6) 完全に戻す（表を落とす、`flyway_schema_history` の 6 を消す、U5 を起動、受注と使用予定は変わらない）。(7) `BOUQUET_VERSION=unit6again ./bouquet upgrade`、表が空、`check-orders` 0、新しい変更の `change_no` が 1。(8) 手順 3 の控えを `pg_restore --clean --create` で戻し、履歴 1 件、O000001 の日付の一致、O000002 の使用予定なし、`check-orders` 0、操作の記録の件数が控えの時点、手順 7 の変更が失われること。(9) 待ち受けが 127.0.0.1 だけ。版は `unit5base`、`unit6`、`unit6again`（3 つ以内）。
  - 緑: 動かして通す。
  - 整え: 共通の部分を整える。
  - 対象: `docker/test/bouquet-test.sh`。
  - 完了条件: 9 手順がすべて通る。この PC で動いている仕組みとデータに触らない。
  - 追跡: NFR14.9、NFR6.6、NFR7.20、NFR5.11。
- [x] Step 27: `docs/operations.md`
  - 緑: S6 での変更と取り消しの使い方、U5 の版に戻したときの表、履歴の表まで完全に戻す 5 手順、`check-orders` の履歴の確かめ、出来事の数え方（`order.delivery-changed`、`order.cancel-completed`、`order.change-rejected`、`order.delivery-change-checked`。欄名は実際の出力の形を確かめてから書く）、`SELECT count(*), max(change_no) FROM order_delivery_change`、控えから戻した後の確かめ、門の待ちの読み方（`monitoring-design.md`）を書く。
  - 対象: `docs/operations.md`。
  - 完了条件: 書いた手順が `bouquet-test.sh` と食い違わない。
  - 追跡: NFR14.9、NFR10.24 から NFR10.28。

### 測定

- [x] Step 28: 確かめと近い日の速さ（`perfTest -Punit=u6`）
  - 赤: 規模は Step 25 のデータ。確かめ 95% 2 秒以内、近い日の案内 95% 3 秒以内。要求を受けてから答えまで。
  - 緑: 超えたら、読み取りの形と索引を直す。目標は変えない。
  - 整え: 結果をファイルに残す。
  - 対象: `src/perfTest/java/`、結果のファイル。
  - 完了条件: **目標を満たしたときだけ `[x]` にする。** 満たせないときは `[ ]` のまま、未達の値を記録して本人に相談する（基準は変えない）。
  - 追跡: NFR1.31、NFR1.32。
- [x] Step 29: 変更と取り消しの速さ
  - 赤: 変更 95% 2 秒以内（取引の中の平均 0.1 秒以下、95% 0.5 秒以内）、取り消し同じ。
  - 緑: 超えたら、取引の段を直す。目標は変えない。
  - 整え: 結果を記録する。
  - 対象: `src/perfTest/java/`。
  - 完了条件: **目標を満たしたときだけ `[x]` にする。** `txMillis` と `waitMillis` の実測値を `code-summary.md` に書き、見積もり（変更 0.05 から 0.09 秒、取り消し約 0.03 秒）が外れていればそう書く。
  - 追跡: NFR1.33、NFR1.34。
- [x] Step 30: 履歴の表示と AC6.1.5
  - 赤: 履歴の表示 95% 2 秒以内。AC6.1.5（4 つの操作、表示の合計 10 秒以内、5 回の試行）。
  - 緑: 超えたら直す。
  - 整え: 結果を記録する。
  - 対象: `src/perfTest/java/`。
  - 完了条件: **目標を満たしたときだけ `[x]` にする。**
  - 追跡: NFR1.35、AC6.1.5。
- [x] Step 31: 読み取りの遅れが取引を遅くしないこと
  - 赤: `judgeShipDates` を 2 秒遅らせたとき、変更の取引の増えが 0.1 秒以下。
  - 緑: 超えたら、読み取りと取引を分ける。
  - 整え: 結果を記録する。
  - 対象: `src/perfTest/java/`。
  - 完了条件: **目標を満たしたときだけ `[x]` にする。**
  - 追跡: NFR1.36。
- [ ] Step 32: 通しの負荷（得意先 50 人と担当者 10 人）
  - 赤: 得意先 50 人と担当者 10 人（確かめ 70%、変更 20%、取り消し 5%、履歴 5%。担当者は 10 から 20 秒に 1 操作、5 分）を、確認用のデータで書く。
  - 緑: Step 28 から 31 の目標が、この負荷の中でも満たされること。
  - 整え: 結果を記録する。
  - 対象: `src/perfTest/java/`。
  - 完了条件: **目標を満たしたときだけ `[x]` にする。** `lock-timeout` の件数、暦の門の待ちの最悪（見積もり約 2.3 秒が NFR1.31 を超えうること）を `code-summary.md` に書く。
  - 追跡: NFR1.37、NFR7.29。
- [x] Step 33: 追加の測定（暦の門と共通の門）
  - 赤: 得意先が暦の門を埋める（45 種類の商品、キャッシュなし）間の担当者の確かめの `millis` と `waitMillis` の 95%。NFR7.30: 確定の門を埋めた状態で、担当者 10 人が変更、取り消し、U3 と U4 の変更を 5 分行い、共通の門の待ち（5 秒以内）と `lock-timeout` の件数（0）を測る。
  - 緑: 超えたら直す。目標は変えない。
  - 整え: 結果を記録する。
  - 対象: `src/perfTest/java/`。
  - 完了条件: **目標を満たしたときだけ `[x]` にする。** 満たせないときは `[ ]` のまま、本人に相談する。
  - 追跡: NFR7.29、NFR7.30、NFR1.31。

### 締め

- [x] Step 34: 全部を通す
  - 緑: `./gradlew verify --rerun-tasks` と `docker/test/bouquet-test.sh` を通す。通ったテストの数が基準線（Step 2）より増え、減っていないこと。最初の U6 の push で `container`（12 分）と `verify`（15 分）の時間を記録する（閾値は仮。push は本人の指示まで行わない。指示がなければ未測定と書く）。
  - 完了条件: どちらも通る。整形、検査、型の検査に未解決がない。
  - 追跡: NFR13.7、NFR13.8、NFR14.9。
- [ ] Step 35: 成果物
  - 緑: `tdd-evidence.md`（手順ごとの赤と緑、直した既存のテストと理由、測定の結果）、`code-summary.md`（実物の確かめの結果、見積もりの当否、未測定のまま残るもの、事業責任者への確認の状況、U7 と U8 への引き継ぎ）、`source-manifest.json`（`{"stage":"code-generation","unit":"u6-delivery-change","version":1,"writes":[{"path":"…"}]}`。作った、変えた、消したアプリのソースの全部）、`traceability.json` を作る。
  - 対象: この計画と同じ場所。
  - 完了条件: 全部の手順の `[x]` を確かめ、測定の手順（28 から 33）が目標内であること。
  - 追跡: NFR13.7。

## Assumptions

要件にない設計者の仮置きと、測っていない見積もりを列挙する。

- Step 6: 履歴の計算の規則を、パッケージではなくクラス単位（`DeliveryChangeRules` と `$*`）で 95% にする（設計書の決め。要件にない）。
- Step 25: 規模のデータの担当者の ID を `load-staff` とし、履歴を約 11,000 行にする（設計書の仮置き）。
- Step 12: `deliveryChangeGaps` と、`history-mismatch`、`history-chain-broken` の種類は設計書で足した確かめで、要件にはない。
- Step 9: `StockPlanning.judgeShipDates` に足りない入口があれば、最小の足しをここに書き足す（現在の設計では既存の入口で足りる見込み）。
- Step 3: 担当者の ID に外部キーをつけない（担当者を停止した後も履歴を残すため。設計書の決め）。
- 測っていない見積もり（Step 28 から 33 で測る）: 確かめ 0.15 から 0.2 秒、近い日つきで 0.35 から 0.6 秒、変更の取引 0.05 から 0.09 秒、取り消し約 0.03 秒、共通の門の待ち約 7 倍、履歴の増加（1 年に約 11,000 行、0.7 MB）、接続の最悪 17/20、暦の門の最悪の待ち約 2.3 秒（NFR1.31 を超えうる）、`container` 12 分と `verify` 15 分の閾値。
- 事業責任者に確かめる前の値: 履歴の保存期間、取り消しの理由と通知、停止した担当者の名前の表示、役割による制限。仮の決め（制限しない、保存期間なし、理由なし）で進め、結果を `code-summary.md` に残す。
- 公開前の見直し（`Sec-Fetch-Site` の確かめ、HTTPS、回数の制限）は作らない。

## 物語との対応

| 物語 | 手順 |
|---|---|
| US6.1（届け日の変更。AC6.1.1 から AC6.1.5） | 5、9、10、12、17、18、20、21、28 から 33 |
| US6.2（資材の確かめと近い日の案内。AC6.2.x） | 9、10、17、28 |
| US6.3（取り消し。AC6.3.1 から AC6.3.3） | 11、19、21、29 |
| US1.4（AC1.4.1。受付済みだけが変えられる） | 5、10、11 |
| US3.2（AC3.2.2。使用予定の移動と削除） | 10、11 |

## この計画でしないこと

- 結束と出荷と出荷できず（U7）、個人情報を消す操作と控えと戻しの命令（U8）。取り消しの理由、通知、メール。
- 公開前の見直し。U1 の接続の設定と共通の門の値の変更。
- 今この PC で動いている仕組みとそのデータを変えること。U6 を使い始めるときは、本人が `./bouquet upgrade` を動かす。
- コミットと push（本人の指示まで。`pure-aidlc` だけ）。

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
