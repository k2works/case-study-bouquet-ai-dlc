# コードの計画：U8 電話注文

## Summary

- Builds: スタッフが S7 で電話の注文を入力し、確かめ、受け付ける画面と、S2 の「電話の注文を入力する」、受け付けの知らせ、「電話」の目印を作る。`SubmissionKeys` を shared に移し（構造の変更）、`OrderChannel.PHONE`、`OrderNumbers.isWellFormed`、記録の行の `channel`、`LogValues.materialId` を足す。6 つの段階、46 の Step に分け、確かめは最後の承認でまとめて行う
- Touches: `apps/bouquet/` の次の場所。表の形と新しいライブラリはない
  - `shared`：`SubmissionKeys`（`storefrontui` から移す）、`operationlog` の `OperationLog` と `LogValues`
  - `ordering.application`：`OrderChannel`、足す `OrderNumbers`
  - `storefrontui`：`SubmissionKeyCheck`、`OrderPlacementController`、`OrderEntryController`（印の参照先と、確定の記録の経路）
  - `staffui`：足す `PhoneOrderController`、`PhoneOrderScreen`、`PhoneOrderField`、`PhoneOrderForm`、`PhoneOrderKeyCheck`、`PhoneOrderNotice`。今の `OrdersController`、`StaffAddresses`、`DateTexts`
  - ひな型：足す `staffui/phone-order-entry.html`、`staffui/phone-order-confirmation.html`、`staffui/phone-order-parts.html`。今の `staffui/orders.html`。`assets/app.js`、`assets/app.css`
  - ほかに、試験、`bouquet:perf` の測り、`docs/operation/bouquet/` の手順書、`docs/log.md`
- Tests: 自動の試験を約 130 件足し、今の試験を 9 件書き直す
  - 足す試験の内訳：shared と Ordering の準備が約 25、記録が約 15、S7 の入力と確認が約 30、受け付けと S2 が約 30、画面の試験（Chrome と Edge）が約 25、起動し直しと作り直しと jar の確かめが約 5
  - ほかに、S7 の速さ、受け付けの速さ、画面での確かめの速さ、同時の利用の測りを足す

## 進め方

- 試験を先に書き、失敗を確かめてから実装する。失敗したときのコマンドと理由は、あとで `code-summary.md` に残す
- **段階ごとに止まって確かめてもらうことはしない。** 依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、確かめは最後の承認でまとめて行う。段階の終わりには `npx gulp bouquet:verify` を通してから、次に進む
- ブランチは今の `bolt/u8-phone-order` のまま進める。コミットは段階ごとに、PC の中だけで行う。統合先（`claude/windows-aidlc-run`）へのまとめと push はしない。どちらも最後に依頼者に聞く
- 構造だけの変更（型を別のまとまりに移す、参照先を変える）は、動きの変更と別のコミットにする。U8 では `SubmissionKeys` を shared に移すこと（Step 2）が、ただ 1 つの構造の変更のコミットである
- 決めた基準は緩めない。届かないときは、止まって伝える
  - カバレッジは全体 80%、`domain` 90%（`pom.xml` の下限は変えない）
  - 警告 0、複雑度 10 以下
  - 速さは、20 回のうち 19 回以上が基準の時間以内。同時利用は 95% 以上が 2 秒以内で、故障と待ちすぎの失敗は 0 件
  - 表の形の番号は 6 のまま
- 試験のデータは、架空のものだけを使う。届け先、注文者、メッセージ、スタッフのログイン名とパスワードも架空の値にし、パスワードは試験のたびに乱数で作る
- 決めたことは [code-generation-decisions.md](code-generation-decisions.md) にある

正本は次の文書です。

- 機能の設計：[手順](../functional-design/functional-spec.md)（W46 から W48）、[決まり](../functional-design/rules.md)（BR38.1 から BR42.3）、[データの形](../functional-design/entities.md)
- [受け渡し](../../../inception/contract-design/contract-summary.md)の CT4 と CT5
- 非機能の要件（[nfr-requirements](../nfr-requirements/)）の NFR1.25 から NFR14.12 と TSD-15
- 非機能の設計：[速さ](../nfr-design/performance-design.md)（PD32 から PD36）、[安全](../nfr-design/security-design.md)（SD44 から SD49）、[規模](../nfr-design/scalability-design.md)（SC19、SC20）、[正確さ](../nfr-design/reliability-design.md)（RD57 から RD64）、[見通し](../nfr-design/observability-design.md)（OD17 から OD19）、[部品](../nfr-design/logical-components.md)（LC24 から LC26）
- [画面](../../../inception/refined-mockups/mockups.md)の S2 と S7、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)。文が違うところは、rules.md の BR41.2 を正とする（機能の設計の「承認済みの文書に合わせて直したこと」）

インフラの設計は飛ばしました。U8 は新しい待ち受け、保存先、外のサービスを足さず、動かす場所、ポート、データのファイル、表の形 6 は変わりません。

## 止まる条件

次のどれかに当たったら、その Step で止まり、分かったことを添えて依頼者に報告します。自分で決めて先に進みません。

| 条件 | 止まる Step | 報告すること |
| :--- | :--- | :--- |
| 新しいライブラリか、有料のサービスが要ると分かった | どの Step でも | 何に要るのか。足さずに止まる |
| 表の形（列、索引、制約、形の番号）を変えないと作れないと分かった。たとえば `orders.channel` の制約が `phone` を受け付けなかった | どの Step でも | 理由。表は変えない |
| CT4 か CT5 の操作の形（引数、答え）を変えないと作れないと分かった | どの Step でも | 理由。足すのは `OrderChannel.PHONE` と `OrderNumbers` だけ |
| 元に戻せない操作が要る（依頼者のデータのファイル `apps/bouquet/var/` の作り直しや書き換え、ほかの人の作業の消去、push、統合先へのまとめ） | どの Step でも | その操作を行わずに止まる |
| 決めた基準に届かない：カバレッジ、警告、複雑度 | 段階の終わりの Step | 届かないところ。下限の設定は変えない |
| 決めた基準に届かない：S7 と受け付けの速さ（NFR1.25 から NFR1.29） | 42 | 測った値と、PD34 の 2 つの区間のどちらが遅いか |
| 決めた基準に届かない：同時の利用（NFR2.22）、S2 と S3 の速さ（NFR2.23） | 43 | 測った値と、遅い操作 |
| 書き直すと決めた試験のほかに、変わる試験が見つかった | 見つかった Step | 試験の名前と、変わる理由。名前を挙げずに書き直さない |
| 本番の jar に、壊せる部品、試験のアドレス、試験の設定を入れないと試験できないと分かった | 38 と、画面の試験の Step | 理由。本番の jar には入れない |
| StaffUI が StorefrontUI のコードかひな型に頼らないと作れないと分かった | どの Step でも | 理由。部品の境目の検査（ArchUnit）は変えない |

## 今の動きから変わること

| 今の動き | U8 での動き | 理由 |
| :--- | :--- | :--- |
| 受注は WEB からしかできない | スタッフが S7 で電話の注文を入力し、受け付けられる（channel は `phone`） | BR38.1 から BR40.1、SD47 |
| S2 に S7 への入口がない | S2 の見出しのそばに「電話の注文を入力する」を置く。一覧を読めないときも置く | BR41.1、BR41.2 |
| S2 の目印の欄はいつも空 | channel が phone の受注に「電話」の札を示す。WEB は空のまま | BR40.3 |
| S2 に受け付けの知らせがない | `order`、`phoneOrder`、`differs` の値が決まった形のときだけ、受け付けの知らせを示す | BR39.4、SD46 |
| `SubmissionKeys` は `storefrontui` の中だけにある | `shared.SubmissionKeys` に移し、StorefrontUI と StaffUI が使う。中身は変えない | SD44、TSD-15 |
| `OrderChannel` は `WEB` だけ。`code()` はまとまりの中だけ | `PHONE("phone")` を足し、`code()` を公開する（記録に経路の文字を渡すため） | SD47、OD17、[Q2](code-generation-decisions.md) |
| 確定の記録の行に経路がない | `op=placeOrder` の行（done、refused の 3 つ、slow、malformed、fault）の最後に ` channel=web` か ` channel=phone` を付ける。WEB の行にも付く | BR42.1、OD17 |
| 記録の花材の番号は届いた文字のまま | 決まった形（UUID の正規の形）のときだけそのまま、ほかは `unreadable` | BR42.2、OD18 |
| `data-adds-history` の画面は、アドレスを変えずに履歴を足す | たどった先（`response.url`）があれば、そのアドレスで履歴を足す | RD60 |
| `data-drop-address-values` の手順がない | 印の名前の値をアドレスから除く（開いたとき、`screenshown`、一部の入れ替えのとき） | BR39.4、RD60 |
| 画面の選び方を覚えるのは、開いたときと `pageshow` だけ | `screenshown` のときも覚え直す | RD60 |

### 書き直す試験

上の動きを確かめている次の試験だけを書き直します。ほかの試験は変えずに通します。表にない試験が変わると分かったら、止まって伝えます（「止まる条件」）。書き直す試験には `u8` の印を足し、元の印も残します（[Q1](code-generation-decisions.md)）。

| 試験 | 書き直す理由 | 直し方 | Step |
| :--- | :--- | :--- | :--- |
| `PlacementLogTest.writesRefusals` | `refusedForBouquet` が経路を受け取り、行の最後に ` channel=` が付く | 3 つの断りを `web` と `phone` で書き、行をそのまま比べる | 9 |
| `PlacementLogTest.hidesUnreadableBouquetId` | `refusedForBouquet` の引数が増える | 経路を渡し、期待する行に ` channel=web` を足す。`unreadable` の確かめは同じ強さ | 9 |
| `PlacementLogTest.writesSlowPlacement` | `slowForOrder` と `slow` が経路を受け取る | 期待する 3 行に ` channel=` を足す | 9 |
| `PlacementLogTest.marksResentOrders` | `doneForOrder` が経路を受け取る | 印の付き方の 3 行に ` channel=` を足す。印は付くときだけ書くことは変えない | 9 |
| `PlacementLogTest.cannotReceiveFieldValues` | 4 つの方法の引数の型が変わり、`malformed` と `fault` に経路付きの形が増える | 一覧を新しい形にする。経路は文字で受け取り、記録の側で形を確かめる（[Q2](code-generation-decisions.md)）。欄の値を受け取る引数がないことの確かめは変えない | 9 |
| `PlacementRecordsTest.recordsEachRefusalOnce` | 行の終わり（`$`）で比べていて、` channel=web` が付くと合わない | 期待する形の終わりに ` channel=web` を足す。1 行ずつであることは変えない | 10 |
| `PlacementRecordsTest.recordsResentPlacement` | 受注番号のすぐあとの改行（`\R`）で比べている | `order=A-\d{4} channel=web\R` と `order=A-\d{4} resent=true channel=web\R` にする | 10 |
| `OrderDeskSpeedPerf.showsOrderDeskWithinTwoSeconds` | 1,000 件のうち 100 件を電話の受注にする（NFR2.23、SC20） | 受注を入れる部分（`insertData`）だけを直し、内訳ごとに 1 割を `OrderChannel.PHONE` で確定する（[Q11](code-generation-decisions.md)）。18 の項目と基準は変えない | 41 |
| `ConcurrentUsePerf.servesEightPeople` | スタッフ 3 人の操作に、S7 を開く、確認、受け付けを足す（NFR2.22、SC19） | `serveEightPeople` に電話の受け付けを入れるかどうかの引数を足し、この試験だけで入れる。終わったあとに、受注番号が重ならず、数と経路が送ったとおりであることを足す。基準は変えない（[Q10](code-generation-decisions.md)） | 43 |

試験の土台の `PerfSeed` も、1,000 件のうち 100 件を電話の受注にします（Step 41）。土台は試験そのものではないので、上の数に入れていません。

### 書き換えずに通す試験

| 試験 | 書き換えずに通る理由 |
| :--- | :--- |
| `OrderScreensTest`（`op=placeOrder kind=done order=`、`kind=fault`、`kind=malformed fields=submissionKey` を `contains` で見る） | 行の最後に ` channel=web` が付いても、含まれることは変わらない |
| `OrderRoundTripTest`、`SlowPlacementScreenIT` | 行の終わりで区切らない形で比べている |
| `PlacementRecordsTest` の残り（`hidesUnreadableBouquetId`、`recordsSlowPlacement`、`recordsSlowFaultAndRefusal`、`keepsMarksOutOfRecords`） | `contains` か、終わりで区切らない形で比べている |
| `ArrivalScreenTest`、`ReceiptScreenTest`、`StockScreenTest`、`CatalogScreensTest`、`CatalogEditScreensTest`、`CatalogFaultsTest`（花材の行） | アプリが作る花材の番号は UUID の正規の形なので、`materialId` を通しても同じ文字になる |
| `CatalogLogTest`、`StaffAccessLogTest` | 使う方法（花束の行、`busy`、U7 の行）は変えない。`busy` は経路を受け取らない（OD17） |
| `OrderDeskScreenTest.showsEmptyMarkColumn` ほか U5 の S2 の試験 | WEB の受注の目印は空のまま。知らせの値がないアドレスでは、S2 の画面は今と同じ。知らせは `data-part-status` を増やさない（[Q7](code-generation-decisions.md)） |
| `OrderDeskScreenIT`、`OrderDeskUsabilityIT`、`OrderToProjectionScreenIT` | 足すのは S2 のボタン 1 つと、知らせの値があるときだけの文。`[data-part-status]` の数（1 つ）は変えない |
| `EntryTest.refusesEveryUnlistedAddress`、`EntryTest.exposesNoClockAddress` | S7 のアドレスは `/staff` の下で、公開のアドレスの例外に足さない。一覧の検査が、足したアドレスも自動で見る |
| `ComponentBoundaryTest`（ArchUnit） | 部品どうしの新しい矢印はない。shared はどこからでも使え、shared は業務の部品に頼らない（経路は文字で受け取る） |
| `ScreenScriptsTest` の今の 6 つの試験 | `app.js` に足す手順は、S4、S3、S7 の名前、アドレス、文を持たない |
| `OrderingTest`、`OrderInputExamplesTest`、`OrderPlacementTest`、`UnitOfSavingTest` ほか、`OrderChannel.WEB` を使う試験 | `WEB` の値と `placeOrder` の動きは変えない |
| `DatabaseSchemaTest`、`DatabaseMigrationTest`、`ResetCommandTest` の今の試験 | 表の形は変えない。`orders.channel` は U1 から `phone` を受け付ける |
| `ScreenSpeedPerf`、`DataFileSizePerf` ほか `PerfSeed` を使う測り | 試験のコードと基準は変えない。データの 1 割が電話の受注になるだけ |
| `OrderSpeedPerf`（C2 と C3 の速さ、画面での確かめの速さ） | S7 の測りは、新しい測りのクラスに置く（[Q9](code-generation-decisions.md)） |
| `ConcurrentUsePerf` の残り（`servesEightPeopleWithMonthProjection`、`hidesWhetherLoginNameExists`、`hidesWhyLoginIsRejected`、`hidesWhetherSuspendedNameExists`） | 電話の受け付けを入れる引数を、`servesEightPeople` だけで使う |
| `SavedDataSurvivesIT`、`ResetCommandTest` の今の試験の方法 | 電話の受注の確かめは、新しい試験の方法として足す（Step 39、40） |

## 段階 1：構造の変更と Ordering の準備

### 土台と構造の変更

- [x] **Step 1**: 変える前に、`npx gulp bouquet:verify` が通ることを確かめる。`SubmissionKeys`、`SubmissionKeyCheck`、`OrderChannel`、`OperationLog` を使うコードと試験の場所を読み直し、上の「書き直す試験」の表に足りないものがないことを確かめる
- [x] **Step 2**（構造の変更）: `storefrontui.SubmissionKeys` を `shared.SubmissionKeys` に移す（SD44、TSD-15）
  - 中身（`SecureRandom` の 16 バイトを `HexFormat` で 16 進の小文字 32 桁、`[0-9a-f]{32}` の形の確かめ、`@Component`）は変えず、型と 2 つの方法を公開にするだけにする
  - `OrderEntryController` と `SubmissionKeyCheck` の参照先を変える
  - 動きを変えないことを、今の StorefrontUI の試験（`OrderScreensTest`、`EntryRulesTest`、`OrderEditTest`、`OrderRoundTripTest`、`PlacementRecordsTest`）と `ComponentBoundaryTest` で確かめる。試験は 1 行も変えない
  - `bouquet:verify` を通し、このことだけを 1 つのコミットにする（PC の中だけ）
- [x] **Step 3**（今の動きの試験）: `shared.SubmissionKeysTest` を書く（NFR7.36、BR39.2）。今のコードの動きを書き留める試験なので、書いた時点で通る。比べる値を 1 つ変えて失敗することを一度確かめてから戻す。U8 の印 `u8` で絞って動かせることを、この試験で確かめ、[試験の動かし方](unit-test-instructions.md)のコマンドを記録する
  - 作った印は 16 進の小文字 32 桁で、1,000 回作って重ならない
  - `isWellFormed` は、空、31 桁、33 桁、大文字の 16 進、16 進でない文字、前後の空白付き、改行付きを断り、作った印を受け付ける

### 経路と受注番号の形

- [x] **Step 4**（Red）: 電話の経路の試験を書き、失敗を確かめる（BR39.3、BR40.1、BR40.2、RD57、RD58、SD47、NFR3.25、NFR3.26）。値を足すだけの変更はコンパイルの失敗になるので、試験では `OrderChannel.valueOf("PHONE")` で値を得て、実行の失敗を確かめる（コンパイルの失敗は失敗とみなさない。[Q13](code-generation-decisions.md)）
  - `OrderingTest` に足す：`PHONE` で確定した受注が `listOrders` と `getOrder` で `PHONE` になる。同じ submissionKey で先に `WEB`、次に `PHONE` で送ると、2 回目は `resent` で、先の受注の `WEB` のまま。`OrderChannel.of("phone")` が `PHONE` を返す
  - 足す `gateway.PhoneOrderSavingTest`（`EntryTestApp`）：`BreakableOrders` で必要な花材の保存の途中を壊すと、`PHONE` でも受注と受注番号と必要な花材が増えない（今の `UnitOfSavingTest` と同じ起こし方）。同じ submissionKey の `PHONE` の確定を 2 つのスレッドから同時に送ると（`CountDownLatch` でそろえる）、受注は 1 件で、2 つの答えの受注番号が同じ
- [x] **Step 5**（Green、Refactor）: `OrderChannel` に `PHONE("phone")` を足し、`code()` を公開する（記録に渡すため。[Q2](code-generation-decisions.md)）。`of` はまとまりの中のままにする。通ったら、試験の `valueOf("PHONE")` を `OrderChannel.PHONE` に直す
- [x] **Step 6**（Red）: `ordering.application.OrderNumbersTest` を書き、失敗を確かめる（SD46、NFR7.37、機能の設計の Q13）
  - 受け付ける：`A-0001`、`A-0014`、`A-9999`、`A-10000`、`A-999999999`
  - 断る：`A-001`（3 桁）、`A-1000000000`（10 桁）、`A-00014`（余分な 0）、`A-0000000014`、`a-0014`、`B-1`、全角の数字、前後の空白付き、改行付き、空、null
- [x] **Step 7**（Green、Refactor）: `ordering.application.OrderNumbers.isWellFormed(String)` を作る。中身は `OrderNumber.parse(text).isPresent()` に任せ、形の決まりを 2 か所に書かない（LC24）
- [x] **Step 8**: `bouquet:verify` を通し、段階 1 の動きの変更をコミットする（PC の中だけ）

## 段階 2：記録の経路と花材の番号（shared の operationlog）

- [x] **Step 9**（Red）: 記録の部品の試験を書き直して足し、失敗を確かめる（BR42.1、OD17、NFR11.28、NFR11.29、NFR8.16）
  - 「書き直す試験」の `PlacementLogTest` の 5 つを、先に書き直す
  - 足す：`malformed` の経路付きの形は `op=placeOrder kind=malformed fields=submissionKey channel=phone`。`fault` の経路付きの形は、故障の跡（`FaultTrail`）のあとに ` channel=phone` を付け、重さは誤り
  - 足す：経路の文字は、小文字の英字 1 から 16 文字のときだけそのまま書き、ほかの値（空、`WEB`、`web phone`、改行付き、17 文字、記号）は `unreadable` にし、入れた文字は行に出ない（[Q2](code-generation-decisions.md)）
  - 足す：経路を受け取らない今の `malformed(String, List)` と `fault(String, Throwable)` の行は、今の形のまま（確認、戻る操作、ほかの操作の行）
- [x] **Step 10**（Red）: WEB の確定の記録の試験を書き直して足し、失敗を確かめる（BR42.1、NFR11.28、NFR11.29）
  - 「書き直す試験」の `PlacementRecordsTest` の 2 つを、先に書き直す
  - 足す `PlacementRecordsTest.marksEveryPlacementLineWithChannel`：C3 から、受け付け、送り直し（違う内容）、3 つの断り、時間がかかった受け付けと故障、保存できなかった故障、形の違う submissionKey を起こし、`op=placeOrder` の行がどれも 1 行ずつ増え、最後が ` channel=web`。C2 の確認（`checkOrder`）と戻る操作（`editOrder`）の形の違う submissionKey の行には ` channel=` が付かない
- [x] **Step 11**（Green、Refactor）: 記録の部品と StorefrontUI を直す（OD17、[Q2](code-generation-decisions.md)、[Q3](code-generation-decisions.md)）
  - `OperationLog` の `doneForOrder`、`refusedForBouquet`、`slowForOrder`、`slow` の最後に経路の文字の引数を足し、行の最後に ` channel={}` を書く。経路付きの `malformed(String, List, String)` と `fault(String, Throwable, String)` を足す
  - `LogValues` に `channel` を足す（小文字の英字 1 から 16 文字のときだけそのまま、ほかは `unreadable`）
  - `OrderPlacementController` は、経路の文字に `OrderChannel.WEB.code()` を渡す。`SubmissionKeyCheck` に、確定の操作のための `requireToPlace(OrderForm, String channel)` を足し、`OrderPlacementController` だけが使う。確認と戻る操作は今の `require` のまま
- [x] **Step 12**（Red）: 花材の番号の記録の試験 `shared.operationlog.MaterialLogTest` を書き、失敗を確かめる（BR42.2、OD18、NFR11.31、NFR8.16）
  - `done(operation, materialId)`、`received`、`conflict` に、UUID の正規の形の番号を渡すと、そのまま書く
  - `UnreadableIds.ALL` の値（空、改行付き、200 文字、大文字、ハイフンなし、前後の空白付き、記号）を渡すと、`material=unreadable` になり、入れた文字は行に出ない
  - `received` の `stock=added` と `stock=unchanged` は今のまま
- [x] **Step 13**（Green、Refactor）: `LogValues.materialId` を足し、`done`、`received`、`conflict` の中で通す。呼ぶ側（`MaterialsController`、`StockController`、`ReceiptController`）は変えない（LC24）。`UnreadableIds` の説明の文に、花材の番号でも使うことを足す
- [x] **Step 14**（見張りの試験）: 画面からの操作で、形の違う花材の番号が記録のファイルに出ないことを確かめる試験を、`gateway.MaterialRecordsTest`（`EntryTestApp`）に書く（NFR11.31、NFR8.16、要件の Q13）。S4 の在庫の保存、入荷予定の保存、「入荷した」、S5 の変更と削除に、目印の文字を含む形の違う番号を送り、記録のファイルにその文字がない。登録のない番号は `MaterialNotFound` で行を書かないので、書いた時点で通る。決まった形の番号がそのまま残ることは、今の画面の試験が確かめている
- [x] **Step 15**: `bouquet:verify` を通し、段階 2 をコミットする（PC の中だけ）

## 段階 3：S7 の入力と確認（StaffUI）

- [x] **Step 16**（Red）: S7 を開く試験 `gateway.PhoneOrderEntryTest`（`EntryTestApp`）を書き、失敗を確かめる（W46、BR38.2、BR38.4、BR39.2、BR39.6 から BR39.8、BR41.1 から BR41.3、PD32、SD48、NFR7.39、NFR8.15、AC6.1.1）
  - ログインしたスタッフが `GET /staff/phone-orders/new` を開くと 200 で、見出しは「電話の注文を入力する」、`Cache-Control: no-store`
  - 先頭に BR39.8 の文。その下に、花束、届け日、届け先の名前、住所、電話番号、お届けメッセージ、支払いの案内（「お支払い方法は、電話でご案内ください」）、注文者の名前、電話番号、メールアドレスの順に並ぶ。カードの欄はない
  - 花束の選択欄は、「出す」の花束だけを C1 と同じ並びで「名前（税込 価格）」の形で並べ、最初は「選んでください」
  - 届け日は、範囲の中の日だけを並べ、「届け日は、12/22 から 1/18 までの日を選んでください」の形の文を示す（今日の日付から作った値で比べる）
  - submissionKey の見えない欄は 16 進の小文字 32 桁で、2 回開くと違う値
  - 「出す」の花束が 0 件なら、欄を示さず、BR39.7 の 2 つの文と S6 へのリンク。花束の一覧を読めない（`BreakableCatalog.LIST_BROKEN`）なら、「花束を読み込めませんでした。もう一度お試しください」と問い合わせの番号で、記録の行と番号が同じ。0 件の文は出さない
  - ログインしていないと S1 に移る。`GET` で確認、戻る、受け付けのアドレスを開くと、S2 に移る（[Q6](code-generation-decisions.md)）
- [x] **Step 17**（Green、Refactor）: S7 の入力の画面を作る（LC24、PD32、[Q5](code-generation-decisions.md)、[Q6](code-generation-decisions.md)）
  - `StaffAddresses` に `PHONE_ORDERS_NEW`、`PHONE_ORDERS_CHECK`、`PHONE_ORDERS_EDIT`、`PHONE_ORDERS_PLACE` を足す。`PublicAddresses` には足さない（SD48）
  - `PhoneOrderField`（欄の名前と 3 つの誤りの文。U4 の rules.md の表と同じ文）、`PhoneOrderScreen`（作るときに `getInputRules` を 1 回読み、欄の属性を持つ。画面を開くたびに「出す」の花束と `getDeliveryRange` だけを読む）、`PhoneOrderController` の開く操作
  - `DateTexts` に、範囲の文の「M/d から M/d までの日」を作る方法を足す（StorefrontUI の `DeliveryDates.period` と同じ形）
  - ひな型 `staffui/phone-order-entry.html` と `staffui/phone-order-parts.html`。スタッフ用の共通の部品（`common/parts` の `head`、`staffBar('orders')`、`errorList`、`fieldError`、`notice`、`confirmDialog`）を使い、`storefrontui/*` のひな型は使わない
- [x] **Step 18**（Red）: S7 と C2 が同じ決まりであることの試験 `gateway.PhoneOrderRulesTest`（`EntryTestApp`）を書き、失敗を確かめる（BR38.1、BR38.5、SD45、NFR7.35、AC6.1.4）
  - 1 つの試験で S7 と C2 を開き、届け日と 7 つの入力の欄で、`data-rule-*`（required、max-length、max-code-points、format、multiline、digits）と `data-message-*`（required、too-long、bad-format）の値がすべて同じで、`getInputRules` の答えとも同じ（`EntryRulesTest.writesRulesOnFields` と同じ確かめ）
  - 花束の選択欄は `data-rule-required` と `data-message-required`（「花束を選んでください」）だけを持つ
  - U4 の入力の例の表（`order-input-examples.json`）の各行を、S7 の確認と C2 の確認の両方に送り、進めるかどうか、誤りの種類、誤りの文が同じ（`EntryRulesTest.matchesExampleTable` と同じ値）
  - `<script>` と `"` を含む名前とメッセージを入れて、S7 の確認の画面で文字のまま示される
- [x] **Step 19**（Green、Refactor）: 欄の属性の書き出しと誤りの文を、Step 18 が通るまで直す。StorefrontUI の `EntryField` と `ScreenRule` は動かさない
- [x] **Step 20**（Red）: S7 の印の確かめの試験 `gateway.PhoneOrderKeyTest`（`EntryTestApp`）を書き、失敗を確かめる（BR39.2、SD44、NFR7.36、NFR11.29）
  - 空、欄なし、31 桁、33 桁、大文字の 16 進、16 進でない文字、前後の空白付きの 7 つの値を、確認、戻る、受け付けの 3 つの操作に送り、どれも 400 で、受注が増えず、Ordering が呼ばれない（受注の数と記録で確かめる）
  - 記録は、確認と戻るが `op=checkOrder kind=malformed fields=submissionKey` と `op=editOrder kind=malformed fields=submissionKey`、受け付けが `op=placeOrder kind=malformed fields=submissionKey channel=phone`。送った値は記録に出ない（[Q4](code-generation-decisions.md)）
- [x] **Step 21**（Green、Refactor）: `PhoneOrderKeyCheck` を `SubmissionKeyCheck` と同じ形で作り（`require` と `requireToPlace`）、3 つの操作の最初に呼ぶ。形の確かめは `shared.SubmissionKeys.isWellFormed` を使う
- [x] **Step 22**（Red）: 確認と戻る操作の試験 `gateway.PhoneOrderCheckTest`（`EntryTestApp`）を書き、失敗を確かめる（W47 の 1 から 6、BR38.2 から BR38.4、BR39.1、BR39.6、PD33、AC6.1.3）
  - 花束を選ばない、または花束の番号が UUID の正規の形でない：invalidInput なら「花束を選んでください」が誤りの一覧の最初で、ほかの欄の誤りが続く。ほかの欄に誤りがなければ「花束を選んでください」だけで、「この花束は、いま注文できません」は出ない
  - 花束を選んで、届け先のお名前を空にすると、「届け先のお名前を入力してください」が一覧と欄の下に出て、入力が残る。「N か所を直してください」の数が合う
  - 届け日に注文日の 2 日後を送ると、「届け日は、12/22 から 1/18 までの日を選んでください」の形の文
  - 選んだ花束が「出さない」になっていると、花束が選ばれていない状態になり、ほかの入力が残り、「この花束は、いま注文できません。別の花束を選んでください」
  - ok なら、確認の画面の見出しは「電話の注文の内容を確かめる」で、C3 と同じ項目（空の任意の欄は「なし」）、支払いの案内、「この内容で受け付ける」「入力に戻って直す」の順のボタン、`main` に `data-answer-screen`（RD60）
  - 「入力に戻って直す」で、入力、submissionKey、選んだ花束が残った入力の画面に戻る。何も保存しない
  - 確認の故障（`BreakableCatalog.GET_BROKEN`）は「確認に進めませんでした。もう一度お試しください」と番号で、入力が残る。戻る操作の故障は「入力の画面を開けませんでした。もう一度お試しください」と番号で、確認の画面のまま
- [x] **Step 23**（Green、Refactor）: `PhoneOrderForm`（送られた本文から花束の番号、9 つの欄、submissionKey、見積もりを読む。`channel` の欄は作らない。SD47）と、`PhoneOrderController` の確認と戻る操作、ひな型 `staffui/phone-order-confirmation.html` を作る。確認の画面の入力は見えない欄で受け渡し、サーバーに保存しない（SD48）。花束が選ばれていないときも `checkOrder` は 1 回だけ呼ぶ（PD33）
- [x] **Step 24**: `bouquet:verify` を通し、段階 3 をコミットする（PC の中だけ）

## 段階 4：受け付けと S2 の知らせと目印

- [x] **Step 25**（Red）: 受け付けの試験 `gateway.PhoneOrderPlacementTest`（`EntryTestApp`）を書き、失敗を確かめる（W47 の 7 から 10、BR39.2 から BR39.6、BR40.1、BR40.2、BR42.1、BR42.3、SD47 から SD49、NFR3.26、NFR7.38、NFR7.39、NFR8.15、NFR8.16、NFR11.28、NFR11.30、AC6.1.1、AC6.1.2）
  - placed は 303 で `/staff/orders?order=A-xxxx&phoneOrder=placed` に移り、保存された channel は `phone`。同じ印で送り直すと `phoneOrder=resent`、内容を変えて送り直すと `&differs=yes` も付き、受注は 1 件で最初の内容のまま
  - 本文に `channel=web` を足して S7 から送っても `phone`、`channel=phone` を足して C3 から送っても `web`
  - quoteChanged は「受け付けは完了していません。確認している間に、花束の内容が変わりました」と前と今の値。notOrderable は花束を選び直す入力の画面。deliveryDateOutOfRange は「受け付けは完了していません。届け日を選び直してください」と「届け日を選び直す」で、「この内容で受け付ける」がない。invalidInput は入力の画面に誤り。どの場合も submissionKey が同じ値
  - 保存できなかった（`BreakableOrders.BROKEN`）は 500 で、「受け付けは完了していません。受注を送れませんでした。入力した内容は残っています。もう一度お試しください」と番号、`main` に `data-answer-screen`、見えない欄と submissionKey が残る
  - 今日が 12/19 として、バラ（赤）5 本の花束を届け日 12/22 で受け付けると、在庫推移の 12/21 のバラ（赤）の出庫予定が 5 本増える（`EntryTestApp.at` で日時を決める）
  - 記録：done、送り直し（`resent=true differs=true`）、3 つの断り、時間がかかった（`SteppedMonotonicClock`）、保存できなかった、の行の最後がどれも ` channel=phone` で、1 行ずつ増える。入力の誤りは行を残さない
  - 目印になる架空の名前、住所、電話番号、メールアドレス、メッセージ、スタッフのログイン名と表示する名前、submissionKey の値が、記録のファイル、移る先のアドレスにない。S7 の答えはどれも `no-store`
  - ログインせずに 4 つのアドレスを開くか送ると S1 に移り、受注が増えない。確かめの値（CSRF）のない POST は 403 で、受注が増えない
- [x] **Step 26**（Green、Refactor）: `PhoneOrderController` の受け付けを作る（RD64、SD47）
  - その操作で時計を 1 回だけ読み、`OrderChannel.PHONE` を固定で渡す
  - 7 つの結果の読み分けは、`OrderPlacementController` と同じく、結果ごとの小さな方法に分け、どの関数も複雑度 10 以下にする
  - 記録には `OrderChannel.PHONE.code()` を渡す。時間がかかったときの注意の行も同じ（10 秒）
- [x] **Step 27**（Red）: S2 の知らせと目印の試験を書き、失敗を確かめる（W48、BR39.4、BR39.8、BR40.3、BR41.1、BR41.2、SD46、RD59、NFR3.27、NFR7.37）
  - 足す `staffui.PhoneOrderNoticeTest`：`order`、`phoneOrder`、`differs` から、知らせの種類（受け付けました、先に送った内容、一覧を読めない、内容を読めない、なし）を選ぶ。`phoneOrder=x`、`differs=no`、`order=B-1`、Step 6 の断る値、長い値、記号、同じ名前の値が 2 つのときは「なし」。`differs` は `resent` のときだけ読む
  - 足す `gateway.PhoneOrderDeskTest`（`EntryTestApp`）：電話の受注の行と内容の目印に「電話」の札、WEB の受注は空。S2 の見出しのそばに「電話の注文を入力する」があり、一覧を読めないときもある
  - placed のアドレスで開くと「電話の注文 A-xxxx を受け付けました」に `data-focus-on-load` と `data-drop-address-values="phoneOrder differs"` が付き、`main` に `data-answer-screen` と `data-adds-history`。resent と `differs=yes` では「先に送った内容で、受け付けています。直した内容は入っていません」が続く
  - WEB の受注番号と `phoneOrder=placed`、無い受注番号（`A-9999`）と `phoneOrder=placed` では知らせが出ず、U5 の動きのまま（「この受注は見つかりません」）
  - 受け付けを押す前に `BreakableOrders.LIST_BROKEN` を入れると、500 で、見出しのすぐ下、U5 の故障の文の前に「電話の注文 A-xxxx は受け付けています。受注を読み込めないため、内容を示せません。入力し直さないでください」と `data-focus-on-load`。`FIND_BROKEN` では、一覧の知らせの場所に同じ文が出て、内容の場所は U5 の故障の文。`data-focus-on-load` は画面に 1 つだけ。断る値の `order` では、どちらの場合も「受け付けています」が出ない。壊すのをやめて開き直すと、その受注が一覧に載る（RD61）
  - 範囲、絞り込み、ページの一部の入れ替えの答えには、知らせがない。`[data-part-status]` は 1 つのまま
- [x] **Step 28**（Green、Refactor）: `PhoneOrderNotice`（保存先を読まない。受注番号の形は `OrderNumbers.isWellFormed`）を作り、`OrdersController` で一覧と内容の読み方ごとに種類を選んでひな型に渡す。`orders.html` に、ボタン、知らせ（[Q7](code-generation-decisions.md) の場所）、目印の札を足す。`OrdersController.Row` と `Detail` の目印は、channel が `PHONE` なら「電話」にする。`app.css` に、目印の札の色（文字 `#1d4f7c`、背景 `#e8f1f9`）を足す
- [x] **Step 29**（Red、Green）: 0 時の区切りの試験 `gateway.PhoneOrderMidnightTest`（`ClockedScreenTestApp`）を書いて通す（RD63、NFR14.12、BR38.4、BR39.5、[Q12](code-generation-decisions.md)）。受け取る側の時計を 23:59:59 にして S7 を開いて確認し、0:00:00 に進めて受け付けると、deliveryDateOutOfRange の画面になる。12/31 から 1/1 でも同じ。届け日を選び直すと、新しい範囲の日だけが並ぶ
- [x] **Step 30**: `bouquet:verify` を通し、段階 4 をコミットする（PC の中だけ）

## 段階 5：全画面用の動きのファイルと画面の試験

- [x] **Step 31**（Red）: 履歴とアドレスの値の画面の試験 `gateway.PhoneOrderHistoryIT`（`EntryTestApp`。Chrome と Edge）を書き、失敗を確かめる（RD60、NFR3.28、BR39.4）。あわせて `ScreenScriptsTest` に、全画面用の動きのファイルに S7 の名前、アドレス、文（`phone-order`、`phoneOrder`、「電話」）がないことの見張りの試験を足す（BR38.5。書いた時点で通る）
  - 受け付けたあと、アドレスは `/staff/orders?order=A-xxxx` で、`phoneOrder` と `differs` がない。読み直すと、知らせがなく、その受注を選んだ S2 になる
  - 「戻る」で確認の画面が出て、「進む」で S2 が出て、アドレスに `phoneOrder` がない
  - 入れ替えて示した S2 で、範囲の一部の入れ替えを失敗させると（`BreakableOrders.LIST_BROKEN`）、選び方が元に戻る
  - 知らせに操作の場所が移る
- [x] **Step 32**（Green、Refactor）: `app.js` を直す（RD60）。`data-adds-history` の画面で `history.pushState({ nextScreen: true }, '', screen.movedTo ?? '')` にする。`data-drop-address-values` の手順（開いたとき、`screenshown`、一部の入れ替えのときに、`history.replaceState(history.state, '', 除いたアドレス)`）を足す。`screenshown` で `rememberAllChoices` を呼ぶ。`ANSWER_WAIT_MILLIS` は変えない
- [x] **Step 33**（Red）: S7 の流れの画面の試験 `gateway.PhoneOrderScreenIT`（`EntryTestApp`。Chrome と Edge）を書き、失敗を確かめる（BR38.3、BR38.5、BR39.1、BR39.2、BR39.6、BR39.8、BR41.4、RD58、RD59、RD62、NFR3.26、NFR3.27、NFR9.24、NFR10.13）
  - キーボードだけで、S2 のボタンから、花束を選び、入力し、確かめ、受け付けられる。誤りの一覧、届け日を選び直すとき、S2 の知らせに、操作の場所が移る
  - 花束を選ばずに「内容を確認する」を押すと、送らずに「花束を選んでください」が一覧の最初と欄の下に出る
  - 入力があるときにメニュー、「受注一覧に戻る」、ログアウトを押すと、保存していない入力の確認の窓が出る。確認の画面ではいつも出る。「内容を確認する」「この内容で受け付ける」「入力に戻って直す」「届け日を選び直す」では出ない
  - 送っている間は 2 つのボタンが押せず、押したボタンの文が「送信しています…」か「入力の画面を開いています…」
  - `BreakableOrders.DELAY` を 11 秒にして押すと「結果を確かめられませんでした。もう一度「この内容で受け付ける」を押してください。受注が重なることはありません」が出て、0 に戻して押し直すと、同じ受注番号の知らせで、受注は 1 件
  - 受け付けたあと「戻る」で確認の画面に戻って押し直すと、同じ受注番号で resent の知らせ、受注は 1 件。「入力に戻って直す」で届け先の名前と届け日を直して受け付けると、受注は 1 件で最初の内容のまま、「先に送った内容で、受け付けています。直した内容は入っていません」、記録に `resent=true differs=true channel=phone`
  - 押す前に `LIST_BROKEN` か `FIND_BROKEN` を入れると、受注番号と「入力し直さないでください」が出て、受注は 1 件
  - JavaScript を止めた文脈（`javaScriptEnabled(false)`）で、誤り、確認、受け付け、読み直しを行い、同じ文が出て、読み直すと知らせがもう一度出て、受注は増えない
- [x] **Step 34**（Green、Refactor）: Step 33 が通るまで、ひな型と CSS を直す。保存していない入力の確認は、`main` の `data-confirms-leaving="unsaved-dialog"`、入力の枠の `data-input-pane`、確認の画面の `data-always-unsaved` で動かし、「入力に戻って直す」と「届け日を選び直す」のフォームは確認の画面の入力の枠の中に置く（RD60、RD62）。S7 のための手順を `app.js` に足さない
- [x] **Step 35**（Red、Green）: 使いやすさの画面の試験 `gateway.PhoneOrderUsabilityIT`（`EntryTestApp`。Chrome と Edge）を書いて通す（BR41.5、RD62、NFR9.23、NFR10.12）
  - axe で、S7 の入力の画面（誤りなし、9 か所の誤り）、確認の画面、断りの画面、花束がないとき、S2 の 4 つの知らせと「電話」の目印を検査し、違反が 0 件
  - 幅 1,280 と 768 ピクセルで、S7 を横に動かさずに使え、欄が縦 1 列に並ぶ。200% に拡大すると狭い幅の並びになる
  - 「電話」の札は文字で、色だけで見分けさせない
- [x] **Step 36**（Red、Green）: 通しの流れを 1 本の画面の試験 `gateway.PhoneOrderFlowIT`（`EntryTestApp`。Chrome）にする（AC6.1.1、AC6.1.2）。登録したスタッフがログインし、S2 の「電話の注文を入力する」から S7 で花束と届け日を選んで受け付け、S2 に知らせと「電話」の目印が出て、S3 を開き直すと出荷日の出庫予定が増え、読み直すと知らせが出ない
- [x] **Step 37**: `bouquet:verify` を通し、段階 5 をコミットする（PC の中だけ）

## 段階 6：測りと仕上げ

- [x] **Step 38**（見張りの試験）: jar の中身の試験 `gateway.PackagedJarIT` を書く（RD61、NFR7.39、[Q8](code-generation-decisions.md)）。`bouquet.test.jar` の jar の中の名前の一覧に、`Breakable` と `Probe` を含む名前と、試験のひな型（`templates/probe/`）がない。一覧が読めていることを、`OrderPlacementController` と `PhoneOrderController` があることで確かめる。failsafe の今の対象（`**/*IT.java`）に入るので、`pom.xml` は変えない
- [x] **Step 39**: `SavedDataSurvivesIT` に、電話の受注を受け付けて起動し直したあと、S2 に「電話」の目印付きで載り、S3 の出庫予定も残ることの試験の方法を足す（RD57、NFR3.25）。今の試験の方法は変えない
- [x] **Step 40**: `ResetCommandTest` に、データの作り直しのあと、S7 で 1 件受け付け、S2 に「電話」の目印付きで載ることの試験の方法を足す。架空のデータに電話の受注が入らないことも確かめる（RD64、NFR13.12）。今の試験の方法は変えない
- [x] **Step 41**: 測りのデータに電話の受注を混ぜる（SC20、NFR2.23、[Q11](code-generation-decisions.md)）
  - `PerfSeed` の受注 1,000 件のうち 100 件を `OrderChannel.PHONE` にする
  - 「書き直す試験」の `OrderDeskSpeedPerf` の受注を入れる部分を直す。内訳（今日から 7 日間に 400 件、過ぎた 30 日間に 200 件、7 日後から 22 日間に 400 件）ごとに 1 割を電話の受注にする
- [x] **Step 42**: S7 と受け付けの速さの測り `gateway.PhoneOrderSpeedPerf`（`EntryTestApp`）を作り、`npx gulp bouquet:perf` で動かす（NFR1.25 から NFR1.29、PD34、PD36、[Q9](code-generation-decisions.md)）。データは花材 100 種類、「出す」の花束 50 種類、受注 1,000 件（うち電話 100 件）、上限いっぱいの入力
  - S7 を開く（ふつう、花束 0 件、花束を読めない）、確認の 5 つの結果、戻る操作と「届け日を選び直す」とその故障、受け付けの 7 つの結果、受け付けたあとに一覧か内容を読めない 2 つの場合を、20 回ずつ測る（数えない 1 回を足す）。基準は 2 秒
  - placed は、`request.timing()` で 303 の答えまでと S2 の答えまでを分けて結果に残す
  - 画面での確かめ（花束を選ばない、上限いっぱいの入力）を、Chrome と Edge で 20 回ずつ測る。基準は 0.2 秒
  - 受け付けたあとに読めない場合は、どの回も受注が 1 件ずつ増えることを数える
  - 結果は `apps/bouquet/target/perf/phone-order.md` に、PC の CPU、メモリー、ブラウザーの版と一緒に残す。19 回以上が基準のとおりでなければ止まる
- [x] **Step 43**: 「書き直す試験」の `ConcurrentUsePerf.servesEightPeople` を書き直し、`bouquet:perf` で、U1 から U7 の測りと一緒に動かす（NFR2.22、NFR2.23、SC19）
  - スタッフ 3 人の操作に、S7 を開く、確認、受け付けを足し、得意先 5 人の WEB の確定と同時に 1 分間流す
  - 操作ごとに 95% 以上が 2 秒以内で、故障と待ちすぎの失敗（`op=placeOrder kind=fault` の行）が 0 件。受注番号が重ならず、受注の数が受け付けた数と同じで、電話の受注の channel はすべて `phone`、WEB の受注はすべて `web`
  - 電話の受注を混ぜた `OrderDeskSpeedPerf`（S2）と `ScreenSpeedPerf`（S3）が、今の基準を満たす。どれかが届かなければ止まる
- [x] **Step 44**: S7 の入力の画面（誤りなし、9 か所の誤り）、確認の画面、断りの画面、花束がないとき、S2 の 4 つの知らせと目印の写真を撮り、`apps/bouquet/target/u8-*/` に残す。幅は 1,280 と 768（NFR9.24 の人の確認に使う）
- [x] **Step 45**: 文書を直す
  - `docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md` の、変更を入れるたびに確かめる最小の流れに、S2 から電話の注文を 1 件受け付けて「電話」の目印を見ることを足し、記録のファイルで `channel=phone` の行を数えると電話の受注の数が分かることを書く。運用のタスク（`ops/scripts/`）は足さない（新しい操作がないため）
  - `docs/log.md` に 1 行足す
  - 文書の決まり（OKF）の検査を通す
  - 機能の設計と非機能の設計：作る中で文を直したところがあれば、「変更の記録」に書く。画面の設計の見本（mockups.md の S2 と S7）の文を BR41.2 に合わせるかは、最後の承認で依頼者に決めてもらうので、ここでは直さない（[Q14](code-generation-decisions.md)）
- [x] **Step 46**: 全体を確かめて、最後の承認に渡す
  - `bouquet:verify` を最初から通す
  - 要件と決まりの対応表を、実際のファイルで確かめる
  - 結果と、用語集に足す候補（電話の注文、電話の注文の入力、電話の注文を受け付けた知らせ、電話の目印）を `code-summary.md` にまとめ、最後の承認で依頼者に見てもらう
  - 統合先へのまとめと push、mockups.md の見本の直し、依頼者のデータのファイルの扱い（作り直しは不要。表の形は変わらない）は、そのときに聞く

## ストーリーとの対応

| 受入条件 | U8 で作る範囲 | Step |
| :--- | :--- | :--- |
| AC6.1.1 電話の注文を受け付け、受注番号が示され、一覧に「電話」で載る | S7 の開く、確認、受け付け、S2 の知らせと目印 | 4、5、16 から 28、33、36 |
| AC6.1.2 出庫予定に入る | 受け付けのあとの在庫推移 | 4、25、36、39 |
| AC6.1.3 範囲の外の届け日と、空の必須の欄を受け付けない | 確認の誤り、届け日の範囲、0 時の区切り | 16、22、23、29 |
| AC6.1.4 C2 と同じ入力の決まり | 欄の属性の比べと、入力の例の表 | 18、19 |

| 決まりと手順 | Step |
| :--- | :--- |
| BR38.1、BR38.5 | 17 から 19、31、33 |
| BR38.2 から BR38.4、W46 | 16、17、22、23、29 |
| BR39.1、BR39.6、BR39.7 | 16、22、23、25、33 |
| BR39.2、BR39.8 | 2、3、16、20、21、25、33 |
| BR39.3、BR39.5、W47 | 4、5、25、26、29 |
| BR39.4 | 25 から 28、31、32 |
| BR40.1 から BR40.3、W48 | 4、5、25、27、28、36、39 |
| BR41.1 から BR41.5 | 16、17、27、28、33 から 35 |
| BR42.1 | 9 から 11、20、25 |
| BR42.2 | 12 から 14 |
| BR42.3 | 23、25、33 |

| 非機能の設計 | Step |
| :--- | :--- |
| PD32 から PD36 | 17、23、42、43 |
| SD44 から SD49 | 2、3、6、7、9 から 14、16 から 28 |
| SC19、SC20 | 4、41、43 |
| RD57 から RD64 | 4、25 から 29、31 から 36、38 から 40 |
| OD17 から OD19 | 9 から 14、16、22、25 |
| LC24 から LC26 | 全体。部品の境目の検査は、段階の終わりの `bouquet:verify` で通す |

保存する表と列は、足しも変えもしません。表の形の番号は 6 のままです。

- 足す型（`OrderChannel.PHONE`、`OrderNumbers`、`shared.SubmissionKeys`、`PhoneOrderController`、`PhoneOrderScreen`、`PhoneOrderField`、`PhoneOrderForm`、`PhoneOrderKeyCheck`、`PhoneOrderNotice`）は、SD44 から SD47 と LC24 が求めるもので、保存先の列ではありません
- 電話の受注は、今の `orders.channel` の列に `phone` を入れるだけです（機能の設計の Q7、entities.md の Order）
- 受け付けた知らせの値（`order`、`phoneOrder`、`differs`）は、アドレスにだけあり、保存しません（PhoneOrderOutcome）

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
