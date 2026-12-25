# コードの計画：U9 キャンセル

## Summary

- Builds: スタッフが S2 の受注 1 件の内容から、確認の窓を通して受注を取り消す流れと、取り消せるかの示し方、「取り消し」の目印、取り消したあとの知らせ、取り消した電話の受注が S7 から送り直されたときの知らせを作る。S2 の組み立てを `OrderDeskScreen` に移すこと、`PhoneOrderNotice.Reading` を `DetailReading` に替えることの 2 つを構造の変更として先に行う。6 つの段階、44 の Step に分け、確かめは最後の承認でまとめて行う
- Touches: `apps/bouquet/` の次の場所。表の形（6）と新しいライブラリはない
  - `ordering.domain`：足す `Cancellation`、`OrderState`。今の `OrderRepository`、`FoundOrder`
  - `ordering.application`：`Ordering`（`cancelOrder`）、足す `CancelOutcome`、`OrderCancellation`。今の `OrderDetail`
  - `ordering.infrastructure`：`JdbcOrderRepository`（`cancel`、`findState`、`find` で `cancelled_at` を読む）
  - `shared.operationlog`：`OperationLog`（取り消しの行の 3 つの方法と `CancelResult`）、`LogValues.orderNumber`
  - `staffui`：足す `OrderDeskScreen`、`DetailReading`、`OrderCancelController`、`CancelNotice`。今の `OrdersController`、`PhoneOrderNotice`、`StaffAddresses`
  - ひな型と見た目：`staffui/orders.html`、`assets/app.css`。全画面用の動きのファイル（`assets/app.js`）は変えない
  - 契約の文書：`inception/contract-design/contract-summary.md` の CT5 の 2 行（最初の Step）
  - ほかに、試験、`bouquet:perf` の測り、`docs/operation/bouquet/` の手順書、`docs/log.md`
- Tests: 自動の試験を約 126 件足し、今の試験を 11 件書き直す
  - 足す試験の内訳：Ordering の取り消しと保存先が約 32、記録が約 8、S2 の取り消し（内容、確かめ、取り消し、知らせ、電話の知らせ、0 時、得意先の画面）が約 67、画面の試験（Chrome と Edge）が約 17、起動し直しと作り直しが約 2
  - ほかに、取り消しの速さの測りを 1 つ足し、電話の注文の速さ、同時の利用、S2 の速さの測りを直す

## 進め方

- 試験を先に書き、失敗を確かめてから実装する。失敗したときのコマンドと理由は、あとで `code-summary.md` に残す
- **段階ごとに止まって確かめてもらうことはしない。** 依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、確かめは最後の承認でまとめて行う。段階の終わりには `npx gulp bouquet:verify` を通してから、次に進む
- ブランチは今の `bolt/u9-order-cancel` のまま進める。コミットは段階ごとに、PC の中だけで行う。統合先（`claude/windows-aidlc-run`）へのまとめと push はしない。どちらも最後に依頼者に聞く
- 構造だけの変更は、動きの変更と別のコミットにする。U9 の構造の変更のコミットは 2 つある（Step 2 と Step 3。RD74）
- 決めた基準は緩めない。届かないときは、止まって伝える
  - カバレッジは全体 80%、`domain` 90%（`pom.xml` の下限は変えない）。`Cancellation` は 90% の対象
  - 警告 0、複雑度 10 以下
  - 速さは、20 回のうち 19 回以上が基準の時間以内。同時の利用は 95% 以上が 2 秒以内で、故障と待ちすぎの失敗は 0 件
  - 表の形の番号は 6 のまま
- 試験のデータは、架空のものだけを使う。届け先、注文者、メッセージ、スタッフのログイン名とパスワードも架空の値にし、パスワードは試験のたびに乱数で作る
- 決めたことは [code-generation-decisions.md](code-generation-decisions.md) にある

正本は次の文書です。

- 機能の設計：[手順](../functional-design/functional-spec.md)（W49 から W53）、[決まり](../functional-design/rules.md)（BR43.1 から BR47.2）、[データの形](../functional-design/entities.md)
- [受け渡し](../../../inception/contract-design/contract-summary.md)の CT5 と CT6
- 非機能の要件（[nfr-requirements](../nfr-requirements/)）の NFR1.30 から NFR14.13 と TSD-16
- 非機能の設計：[速さ](../nfr-design/performance-design.md)（PD37 から PD41）、[安全](../nfr-design/security-design.md)（SD50 から SD54）、[規模](../nfr-design/scalability-design.md)（SC21、SC22）、[正確さ](../nfr-design/reliability-design.md)（RD65 から RD75）、[見通し](../nfr-design/observability-design.md)（OD20 から OD22）、[部品](../nfr-design/logical-components.md)（LC27 から LC29）
- [画面](../../../inception/refined-mockups/mockups.md)の S2、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)の「確認の窓」。文が違うところは、rules.md を正とする（機能の設計の「承認済みの文書に合わせて直したこと」）

インフラの設計は飛ばしました。U9 は新しい待ち受け、保存先、外のサービスを足さず、動かす場所、ポート、データのファイル、表の形 6 は変わりません。

## 止まる条件

次のどれかに当たったら、その Step で止まり、分かったことを添えて依頼者に報告します。自分で決めて先に進みません。

| 条件 | 止まる Step | 報告すること |
| :--- | :--- | :--- |
| 新しいライブラリか、有料のサービスが要ると分かった | どの Step でも | 何に要るのか。足さずに止まる |
| 表の形（列、索引、制約、形の番号）を変えないと作れないと分かった。たとえば取り消しの理由やスタッフの名前を残したくなった | どの Step でも | 理由。表は変えない |
| CT5 の操作の形を、Step 1 で直す 2 行のほかに変えないと作れないと分かった。CT6 の `getDemand` の形か意味を変えないと作れないと分かった | どの Step でも | 理由 |
| **同時の取り消しの 2 つのスレッドの試験（`OrderCancelSavingTest.cancelsOnceWhenTwoArriveTogether`）が通らない**（2 つとも cancelled になる、2 つとも alreadyCancelled になる、取り消した日時が変わる、待ちすぎの故障になる） | 11 | 2 つの答えと、表の `status` と `cancelled_at`。作りを勝手に変えず、NFR Design に戻って決め直す（RD70、NFR Design の Q10）。[Q12](code-generation-decisions.md) |
| 元に戻せない操作が要る（依頼者のデータのファイル `apps/bouquet/var/` の作り直しや書き換え、ほかの人の作業の消去、push、統合先へのまとめ） | どの Step でも | その操作を行わずに止まる |
| 決めた基準に届かない：カバレッジ、警告、複雑度 | 段階の終わりの Step | 届かないところ。下限の設定は変えない |
| 決めた基準に届かない：確かめと取り消しの速さ（NFR1.30 から NFR1.32） | 39 | 測った値と、PD39 の 2 つの区間のどちらが遅いか |
| 決めた基準に届かない：S7 から送り直したとき（NFR1.33） | 40 | 測った値 |
| 決めた基準に届かない：同時の利用（NFR2.24）、S2 と S3 の速さ（NFR2.25） | 41 | 測った値と、遅い操作 |
| 書き直すと決めた試験のほかに、変わる試験が見つかった。たとえば、目印が 1 つの受注の S2 の答えの文字が今と変わり、`PhoneOrderDeskTest.marksPhoneOrders` か `OrderDeskScreenTest` が落ちた | 見つかった Step | 試験の名前と、変わる理由。名前を挙げずに書き直さない |
| 全画面用の動きのファイル（`app.js`）を変えないと、窓、送っている間の文、知らせの値を除くこと、操作の場所を移すことが動かないと分かった | 29 から 33 | 理由。LC27 は `app.js` を変えないとしているので、勝手に足さない |
| 本番の jar に、壊せる部品、違反の部品、試験のアドレス、試験の設定を入れないと試験できないと分かった | 28、37 と、画面の試験の Step | 理由。本番の jar には入れない |
| StorefrontUI が `cancelOrder` を使わないと作れない、StaffUI が `ordering.domain` に頼らないと作れないと分かった | どの Step でも | 理由。部品の境目の検査（ArchUnit）は緩めない |

## 今の動きから変わること

| 今の動き | U9 での動き | 理由 |
| :--- | :--- | :--- |
| 受注を取り消す操作がない | S2 の受注 1 件の内容から、確認の窓を通して取り消せる。取り消すと `status` が cancelled、`cancelled_at` に取り消した日時が入る | BR43.1 から BR43.5、BR45.3、BR45.4、W50、W51 |
| CT5 の `cancelOrder` の cancelled と alreadyCancelled は OrderDetail を返す、と書いてある | どちらも内容を返さず、受注番号だけを返す（文書を Step 1 で直す） | BR43.5、Q12（NFR Design） |
| `OrderDetail` は取り消しのことを持たない | `cancelledAt`（取り消した日時。空でもよい）と `cancellation`（取り消せるか）を持つ | entities.md の OrderDetail、CT5 |
| `find` は `cancelled_at` を読まない | `find` は `cancelled_at` も読み、`FoundOrder` に入れる | LC27 |
| 内容に取り消しのことは出ない | 取り消せるならボタン、期限を過ぎたら理由、取り消したなら文と取り消した日時 | BR45.1、W49 |
| 目印の欄は「電話」か空 | 取り消した受注に「取り消し」、電話の受注を取り消すと「電話、取り消し」。目印が「電話」だけの受注と、目印のない受注の答えの文字は今と同じ | BR45.2 |
| S2 の組み立ては `OrdersController` の中にある | `OrderDeskScreen` に移し、`OrdersController` と `OrderCancelController` が使う（構造の変更） | LC27、RD74、Q2（NFR Design） |
| `PhoneOrderNotice` は `Reading`（5 つの値）で選ぶ | `DetailReading`（読めた、見つからない、一覧を読めない、内容を読めないの 4 つと、読めたときの内容）で選ぶ（構造の変更） | RD66、RD68 |
| 電話の知らせは状態を見ずに「受け付けました」 | 選んだ電話の受注が取り消されていれば「取り消されています」の文（誤りの色、role=alert） | BR45.8、W53、RD68 |
| 電話の知らせはいつも `data-focus-on-load` を持つ | S2 の組み立てが、操作の場所を移す先（`focusTarget`）を 1 つだけ決め、その要素にだけ付ける。電話の知らせだけがあるときの答えは今と同じ | RD75 |
| 記録に取り消しの行がない | `op=cancelOrder` の done、refused（3 つの理由と `order=unreadable`）、slow、fault の行 | BR47.1、OD20 から OD22 |
| StorefrontUI が `cancelOrder` を呼ばないことを確かめる検査がない | `ComponentBoundaryTest` に、呼び出しとメソッド参照の両方を見る決まりを足す | BR46.1、SD53 |

### 書き直す試験

上の動きを確かめている次の試験だけを書き直します。ほかの試験は変えずに通します。表にない試験が変わると分かったら、止まって伝えます（「止まる条件」）。書き直す試験には `u9` の印を足し、元の印も残します（[Q1](code-generation-decisions.md)）。

| 試験 | 書き直す理由 | 直し方 | Step |
| :--- | :--- | :--- | :--- |
| `PhoneOrderNoticeTest.choosesPlacedNotice` | `PhoneOrderNotice.of` が `Reading` の代わりに `DetailReading` を受け取る | `Reading.PHONE` を、電話の受け付けた受注を読めた `DetailReading` にする。期待する文は変えない | 3 |
| `PhoneOrderNoticeTest.choosesUnreadableNotice` | 同じ | `Reading.LIST_FAILED` と `DETAIL_FAILED` を、`DetailReading` の一覧を読めない、内容を読めないにする。`readable` の確かめは同じ | 3 |
| `PhoneOrderNoticeTest.staysSilentForOtherOrders` | `@EnumSource(Reading.class)` で、WEB と NOT_FOUND を渡している | WEB の受注を読めた `DetailReading` と、見つからない `DetailReading` を渡す形（`@MethodSource`）にする | 3 |
| `PhoneOrderNoticeTest.refusesOtherOutcomes` | `Reading.values()` を回している | `DetailReading` の 4 つの種類（読めたときは電話と WEB の 2 つ）を並べた一覧を回す | 3 |
| `PhoneOrderNoticeTest.refusesMalformedOrderNumbers` | 同じ | 同じ一覧を回す。断る値は変えない | 3 |
| `PhoneOrderNoticeTest.refusesOddQueries` | 同じ | 同じ一覧を回す。5 つの値の確かめは変えない | 3 |
| `PhoneOrderNoticeTest.readsDiffersOnlyAsYes` | `Reading.PHONE` を渡している | 電話の受け付けた受注を読めた `DetailReading` を渡す。期待する文は変えない | 3 |
| `OrderListQueriesTest.findsOneOrder` | `FoundOrder` に取り消した日時が増える（`new FoundOrder(added.get(120), "accepted")` と比べている） | 期待する値に、取り消した日時が空であることを足す。花材の確かめは変えない | 8 |
| `OrderDeskSpeedPerf.showsOrderDeskWithinTwoSeconds` | 1,000 件のうち 100 件を取り消した受注にする（NFR2.25、SC22） | 受注を入れる部分（`insertData`）だけを直し、内訳ごとに 1 割を取り消した受注にする（そのうち 1 割は電話の受注。[Q11](code-generation-decisions.md)）。18 の項目と基準は変えない | 38 |
| `PhoneOrderSpeedPerf.answersWithinLimits` | S7 から送り直して、取り消した受注が返ったときを測る（NFR1.33、PD41） | 画面の測り（`measureScreens`）の 1 回分に、2 つのページで受け付け、取り消し、「戻る」、押し直しを行う項目を足す。今の項目と基準は変えない（[Q8](code-generation-decisions.md)） | 40 |
| `ConcurrentUsePerf.servesEightPeople` | スタッフ 3 人の操作に、S2 を開く、「この受注を取り消す」、「はい、取り消す」を足す（NFR2.24、SC21） | `serveEightPeople` に取り消しを入れるかどうかの引数を足し、この試験だけで入れる。測りの前と後に `orders` を数え、cancelled の増えた数が `cancel=done` の数と同じことを足す。基準は変えない | 41 |

試験の土台の次のものも直しますが、試験そのものではないので、上の数に入れていません。

- `OrderingTest` と `OrderInputExamplesTest` の偽の保存先（`MemoryOrders`）：`OrderRepository` に足す `cancel` と `findState` を持たせ、`FoundOrder` を新しい形で作る（Step 9）
- `BreakableOrders`：`CANCEL_BROKEN` と `STATE_BROKEN` を足す（Step 9。RD69）
- `PerfSeed`：1,000 件のうち 100 件を取り消した受注にする（Step 38）

### 書き換えずに通す試験

| 試験 | 書き換えずに通る理由 |
| :--- | :--- |
| `OrderDeskScreenTest`、`OrderListScreenTest`、`OrderDeskAddressTest`（U5 の S2） | 構造の変更（Step 2）は答えを変えない。目印のない受注、受け付けた受注の内容、知らせの値のないアドレスの答えは、U9 のあとも今と同じ |
| `PhoneOrderDeskTest`、`PhoneOrderPlacementTest`、`PhoneOrderEntryTest`（U8） | 目印が「電話」だけの受注は、今と同じ `<span class="channel-mark">電話</span>` を書く（[Q6](code-generation-decisions.md)）。電話の知らせだけがあるときは、今と同じく知らせに `data-focus-on-load` が 1 つ付く。受け付けた電話の受注の知らせの文は変えない |
| `OrderDeskScreenIT`、`OrderDeskUsabilityIT` の今の試験の方法、`PhoneOrderHistoryIT`、`PhoneOrderScreenIT`、`PhoneOrderUsabilityIT`、`PhoneOrderFlowIT` | `.channel-mark` の「電話」は残る。`[data-part-status]` の数（1 つ）は変えない。`app.js` は変えない |
| `OrderingTest` の今の試験の方法（`getOrder` の内容を項目ごとに比べるもの、`toString` が受注番号だけのもの） | `OrderDetail` に項目が増えても、項目ごとの比べ方と `toString` は変わらない。`OrderSummary` の形は変えない |
| `OrderRepositoryTest`（`cancelled_at` が空、`status` を SQL で cancelled にした受注を出庫予定に入れない） | `add` と `sumDemand` は変えない |
| `OrderScreensTest`、`PlacementRecordsTest`、`PlacementLogTest`、`MaterialLogTest`、`CatalogLogTest`、`StaffAccessLogTest` | 記録の今の方法は変えない。取り消しの行は新しい方法で書く |
| `EntryTest.refusesEveryUnlistedAddress`、`EntryTest.exposesNoClockAddress` | 取り消しのアドレスは `/staff/orders` の下で、公開のアドレスの例外に足さない |
| `ComponentBoundaryTest` の今の 10 の試験 | 部品どうしの新しい矢印はない。StaffUI は `ordering.application` だけを見る（`OrderCancellation` は application に置く。[Q3](code-generation-decisions.md)） |
| `PackagedJarIT.leavesTestPartsOut` | 違反の部品の名前は `Probe` を含み、`BreakableOrders` は今も確かめの対象。書き換えずに、新しい部品が jar に入らないことを確かめる |
| `ScreenScriptsTest` の今の試験 | `app.js` は変えない |
| `DatabaseSchemaTest`、`DatabaseMigrationTest`、`ResetCommandTest` と `SavedDataSurvivesIT` の今の試験の方法 | 表の形は変えない。取り消しの確かめは、新しい試験の方法として足す（Step 35、36） |
| `ScreenSpeedPerf`、`PastOrdersSpeedPerf`、`DataFileSizePerf` ほか `PerfSeed` を使う測り | 試験のコードと基準は変えない。データの 1 割が取り消した受注になるだけ |
| `ConcurrentUsePerf` の残り（`servesEightPeopleWithMonthProjection`、`hidesWhetherLoginNameExists`、`hidesWhyLoginIsRejected`、`hidesWhetherSuspendedNameExists`） | 取り消しを入れる引数は、`servesEightPeople` だけで使う |

## 段階 1：契約の文書と構造の変更

- [x] **Step 1**: 契約の文書を直し、変える前の状態を確かめる（BR43.5、LC27、NFR Design の Q12）
  - `inception/contract-design/contract-summary.md` の CT5 の `cancelOrder.outcomes` の `cancelled: OrderDetail` と `alreadyCancelled: OrderDetail` を、どちらも `なし。受注番号だけを返す。内容は移った先の S2 が getOrder で読む（BR43.5）` にする。ほかの行は変えない。ファイルの末尾に「## 変更の記録」の表を足し、この直しの行（日付、変えたこと、理由）を書く（[Q2](code-generation-decisions.md)）
  - `npx gulp bouquet:verify` が通ることを確かめる
  - `OrdersController`、`PhoneOrderNotice`、`OrderDetail`、`FoundOrder`、`OrderRepository` を使うコードと試験の場所を読み直し、上の「書き直す試験」の表に足りないものがないことを確かめる
- [x] **Step 2**（構造の変更）: S2 の組み立てを、`OrdersController` から `staffui.OrderDeskScreen` に移す（LC27、LC29、RD74、Q2（NFR Design））
  - `OrderDeskScreen` は状態を持たない部品で、一覧を読む、内容を読む、選べる日を並べる、ページの移動を作る、電話の知らせを付ける、の今の手順を持つ。`Shown`、`Option`、`Pages`、`Row`、`Detail` も一緒に移す。保存先は Ordering を通してだけ読む
  - 操作の場所を移す先を、値（`focusTarget`）でひな型に渡す形にする。この Step では、電話の知らせを示すときだけ値を `phoneNotice` にし、ひな型はその値のときだけ電話の知らせに `data-focus-on-load` を付ける。答えの文字は今と同じ（RD75）
  - `OrdersController` は `GET /staff/orders` を受けて `OrderDeskScreen` を呼ぶだけにする
  - 動きを変えないことを、今の S2 の試験（`OrderDeskScreenTest`、`OrderListScreenTest`、`OrderDeskAddressTest`、`PhoneOrderDeskTest`、`PhoneOrderPlacementTest`）と `ComponentBoundaryTest` で確かめる（[試験の動かし方](unit-test-instructions.md)の「構造の変更の確かめ」）。試験は 1 行も変えない
  - `bouquet:verify` を通し、このことだけを 1 つのコミットにする（PC の中だけ）
- [x] **Step 3**（構造の変更）: `PhoneOrderNotice.Reading` を `staffui.DetailReading` に替える（RD66、RD68、RD74）
  - `DetailReading` は、種類（`READ`、`NOT_FOUND`、`LIST_FAILED`、`DETAIL_FAILED`）と、読めたときの内容（`OrderDetail`）を持つ値。`OrderDeskScreen` の内容の読み込みが返す
  - `PhoneOrderNotice.of(query, DetailReading)` は、読めた内容の経路が `PHONE` なら今の「受け付けました」、`LIST_FAILED` と `DETAIL_FAILED` なら今の「受け付けています」を選ぶ。状態はまだ見ない（動きは変えない）
  - 「書き直す試験」の `PhoneOrderNoticeTest` の 7 つを、`DetailReading` を渡す形に書き直す。期待する文と値は 1 つも変えない
  - 今の S2 の試験と `ComponentBoundaryTest` で、動きが変わらないことを確かめる。`bouquet:verify` を通し、このことだけを 1 つのコミットにする（PC の中だけ）

## 段階 2：Ordering の取り消し（domain、保存先、application）

- [x] **Step 4**: U9 の印で絞って動かせることを確かめる。U9 の試験がまだない状態で [試験の動かし方](unit-test-instructions.md)の最初のコマンド（`-Dgroups=u9`）を動かし、0 件で終わること（ビルドが通ること）を確かめ、コマンドと結果を記録する。次の Step の Red は、このコマンドで動かす
- [x] **Step 5**（Red）: 取り消せるかの決め方の試験 `ordering.domain.CancellationTest` を書き、失敗を確かめる（BR43.1、RD73、NFR14.13、AC7.1.1、AC7.1.3）。型だけを空で作り、中身で失敗することを確かめる（コンパイルの失敗は失敗とみなさない）
  - 受け付けた受注で、今日が出荷日の前日なら possible、当日と翌日と 30 日後なら tooLate、出荷日の 30 日前なら possible
  - 取り消した受注は、出荷日の前でも後でも alreadyCancelled
  - 出荷日 1/1 の受注は、12/31 なら possible、1/1 なら tooLate（年をまたぐ）
  - 知らない状態の文字（空、`ACCEPTED`、`x`）は故障として断る（黙って possible にしない）
- [x] **Step 6**（Green、Refactor）: `ordering.domain.Cancellation` を作る（BR43.1、RD73）。値は `POSSIBLE`、`TOO_LATE`、`ALREADY_CANCELLED` で、`of(status, shippingDate, today)` が決める。時計を読まない（`ComponentBoundaryTest.domainIsPure` と `onlyEntryPointsReadTheClock` のまま）
- [x] **Step 7**（Red）: 保存先の試験を書き、失敗を確かめる（BR43.2、BR43.4、RD65、SD50、PD38、NFR3.29）
  - `OrderRepositoryTest` に足す：`cancel(番号, 今日, 取り消した日時)` は、受け付けた受注で出荷日が今日より後なら 1 を返し、`status` が cancelled、`cancelled_at` が秒に切り捨てた日時（時差付き）になる。ほかの列（受注番号、出荷日、届け日、経路、submissionKey、必要な花材の行）は変わらない
  - 足す：すでに取り消した受注、出荷日が今日の受注、出荷日を過ぎた受注、ない受注番号では 0 を返し、どの行も変わらない。2 回目の `cancel` は 0 で、取り消した日時は 1 回目のまま
  - 足す：`findState` は、受注の `status` と出荷日だけを返し、ない受注番号では空
  - 足す：`find` は、取り消した受注の取り消した日時を返し、受け付けた受注では空
  - 「書き直す試験」の `OrderListQueriesTest.findsOneOrder` を、先に書き直す
- [x] **Step 8**（Green、Refactor）: 保存先を作る（LC27、SD50、PD38）
  - `ordering.domain.OrderRepository` に `int cancel(OrderNumber, LocalDate today, OffsetDateTime cancelledAt)` と `Optional<OrderState> findState(OrderNumber)` を足す。`OrderState` は `status` と `shippingDate` だけを持つ domain の値（[Q4](code-generation-decisions.md)）
  - `FoundOrder` に `cancelledAt`（`Optional<OffsetDateTime>`）を足す（entities.md の Order の cancelledAt、LC27。[Q5](code-generation-decisions.md)）
  - `JdbcOrderRepository.cancel` は、`UPDATE orders SET status = 'cancelled', cancelled_at = :cancelledAt WHERE order_number = :orderNumber AND status = 'accepted' AND shipping_date > :today` の 1 つの文にし、値は名前付きで渡す。`findState` は `status` と `shipping_date` だけを主キーで読む。`find` の列に `cancelled_at` を足す
- [x] **Step 9**: 試験の土台を直す（RD69）
  - `OrderingTest` と `OrderInputExamplesTest` の `MemoryOrders` に `cancel` と `findState` を足し、`FoundOrder` を新しい形で作る。`OrderingTest` の `MemoryOrders` は、本物と同じ条件で状態を変え、0 件のあとに状態の読み直しを返す。`cancel` が 0 を返し続ける切り替えを持たせる（RD65 の「起きないはずの状態」を起こすため）
  - `BreakableOrders` に `CANCEL_BROKEN`（`cancel` を壊す）と `STATE_BROKEN`（`findState` を壊す）を足す。`LIST_BROKEN` と `FIND_BROKEN` は `cancel` と `findState` を壊さず、足す 2 つは一覧と内容の読み込みを壊さない
  - 今の試験がすべて通ることを確かめる
- [x] **Step 10**（Red）: 取り消しの試験を書き、失敗を確かめる（BR43.1 から BR43.5、BR44.1 から BR44.3、RD65、RD70、RD71、SC21、NFR3.29 から NFR3.31、AC7.1.1 から AC7.1.4）。`cancelOrder` を、`NotFound` を返すだけの空の形で作り、中身で失敗することを確かめる
  - `OrderingTest` に足す：今日が 12/20 として、出荷日 12/21 の受注の `cancelOrder` は `Cancelled` で受注番号だけを持ち、内容を読まない（`find` が呼ばれない）。もう一度呼ぶと `AlreadyCancelled`、出荷日 12/20 の受注は `TooLate` で状態が変わらない、ない受注番号は `NotFound`
  - 足す：形の合わない受注番号（空、`A-001`、`a-0001`、`B-1`、`' OR '1'='1`）は、保存先を読まずに `NotFound`
  - 足す：取り消した日時は、渡した `now` の秒に切り捨てた値。今日は `now` の日本時間の日付
  - 足す：`cancel` が 0 なのに状態の読み直しが possible になったときは、故障として返す（黙って `Cancelled` にしない）
  - 足す：`getOrder` は、受け付けた受注で `cancellation` が possible か tooLate、取り消しの日時は空。取り消した受注で `cancellation` が alreadyCancelled、取り消した日時がある
  - 足す `gateway.OrderCancelSavingTest`（`EntryTestApp`。ファイルの H2）
    - `cancelsOnceWhenTwoArriveTogether`：同じ受注を 2 つのスレッドから `CountDownLatch` で合わせて `cancelOrder` すると、`Cancelled` が 1 つ、`AlreadyCancelled` が 1 つで、表の取り消した日時は `Cancelled` を返した側の時刻のまま（RD70。止まる条件）
    - `CANCEL_BROKEN` では故障になり、状態は accepted、取り消した日時は空のまま。すでに取り消した受注で `STATE_BROKEN` では故障になり、取り消した日時は前のまま
    - `FIND_BROKEN` と `LIST_BROKEN` を立てても、`cancelOrder` は `Cancelled` を返す
    - 12/21 にバラ（赤）の出庫予定が 8 本（受注の 5 本と、ほかの受注の 3 本）あり、12/20 に 5 本の受注を取り消すと、`getDemand` の 12/21 のバラ（赤）が 3 本になる。`listOrders` の件数は変わらず、取り消した受注も入る。`countOrdersUsing` は取り消した受注も数える（AC7.1.2、RD71）
- [x] **Step 11**（Green、Refactor）: `Ordering.cancelOrder` を作る（RD65、TSD-16）
  - `@Transactional(isolation = READ_COMMITTED)`。受注番号を `OrderNumber.parse` で読み、今日を `now.toLocalDate()` で求め、`cancel` が 1 なら `Cancelled`、0 なら `findState` と `Cancellation.of` で決める
  - 答え `ordering.application.CancelOutcome` は、`Cancelled`、`AlreadyCancelled`、`TooLate`、`NotFound` の 4 つで、受注番号だけを持つ（BR43.5、entities.md の CancelOutcome）
  - `OrderDetail` に `cancelledAt`（`Optional<OffsetDateTime>`）と `cancellation`（`ordering.application.OrderCancellation`。値は `POSSIBLE`、`TOO_LATE`、`ALREADY_CANCELLED`）を足す（entities.md の OrderDetail、CT5。[Q3](code-generation-decisions.md)）。`getOrder` は、渡した `now` で `Cancellation.of` を呼んで決める
  - **`OrderCancelSavingTest.cancelsOnceWhenTwoArriveTogether` が通らなければ、ここで止まって返す**（止まる条件）
- [x] **Step 12**: `bouquet:verify` を通し、段階 2 をコミットする（PC の中だけ）

## 段階 3：取り消しの記録（shared の operationlog）

- [x] **Step 13**（Red）: 記録の部品の試験 `shared.operationlog.CancelLogTest` を書き、失敗を確かめる（BR47.1、OD20、OD22、SD54、NFR11.32、NFR11.34、NFR8.17）
  - `doneForCancel("cancelOrder", "A-0012")` は `op=cancelOrder kind=done order=A-0012`
  - `refusedForOrder` は、alreadyCancelled、tooLate、notFound の 3 つで `op=cancelOrder kind=refused reason=… order=A-0012`。`unreadable` を渡すと `order=unreadable`
  - `slowForCancel` は `op=cancelOrder kind=slow elapsedMillis=10000 result=… order=A-0012` で、結果は cancelled、alreadyCancelled、tooLate、notFound、fault の 5 つ
  - 理由と結果は `OperationLog.CancelResult` の決まった値だけを受け取る（文字を受け取る引数がない。`PlacementLogTest.cannotReceiveFieldValues` と同じ確かめ）
  - 受注番号は、「A-」と 4 桁から 9 桁の数字のときだけそのまま書き、空、200 文字、記号、改行付き、前後の空白付き、`B-1`、`A-1000000000` は `order=unreadable` になり、入れた文字は行に出ない
  - 3 つの方法の引数に、名前、住所、電話番号、メールアドレス、メッセージ、花束の名前を受け取るものがない
- [x] **Step 14**（Green、Refactor）: `OperationLog` に `doneForCancel`、`refusedForOrder`、`slowForCancel` と `CancelResult` を足し、`LogValues` に `orderNumber` を足す（OD20、OD22、SD54）。今の方法は変えない
- [x] **Step 15**: `bouquet:verify` を通し、段階 3 をコミットする（PC の中だけ）

## 段階 4：S2 の取り消し（StaffUI）

- [x] **Step 16**（Red）: S2 の内容の 3 つの状態と目印の試験 `gateway.OrderCancelDeskTest`（`EntryTestApp`）を書き、失敗を確かめる（W49、BR44.4、BR45.1、BR45.2、BR45.7、AC7.1.3、AC7.1.4）
  - 取り消せる受注の内容に、見出しのそばの「この受注を取り消す」のボタン（`data-testid="order-cancel"`、危ない操作の形）があり、`POST /staff/orders/cancel-check` のフォームで、見えない欄に受注番号と今の一覧の選び方（scope、deliveryDate、shippingDate、page）を持つ。アドレスに受注番号を入れない
  - 出荷日の当日の受注と過去の範囲の受注は、ボタンの代わりに「出荷日の前日を過ぎたため、取り消せません」
  - 取り消した受注は、ボタンの代わりに「この受注は取り消しました」と、目印のあとに「取り消した日時」（例：12/20 15:30）。元に戻すボタンもない。受け付けた受注には取り消した日時を示さない
  - 一覧と内容の目印：取り消した WEB の受注は「取り消し」（`status-mark`）、取り消した電話の受注は「電話」（`channel-mark`）、読点、「取り消し」（`status-mark`）の順。受け付けた WEB の受注は空、受け付けた電話の受注は今と同じ `<span class="channel-mark">電話</span>` だけ
  - 件数の文は、取り消した受注も数えて変わらない（BR44.1）
- [x] **Step 17**（Green、Refactor）: `OrderDeskScreen` の `Detail` に、取り消せるか（`OrderCancellation`）と取り消した日時の文（`DateTexts.time`）を足し、`Row` と `Detail` の目印を、文字と種類を持つ目印の並び（`Mark`）にする（[Q6](code-generation-decisions.md)）。`orders.html` に、ボタンのフォーム、理由の文、取り消した日時の項目、目印の並びを足す。`app.css` に、控えめな目印の色（文字 `#3d4842`、背景 `#e4e8e5`）の `status-mark` を足す
- [x] **Step 18**（Red）: 確かめの POST の試験 `gateway.OrderCancelCheckTest`（`EntryTestApp`）を書き、失敗を確かめる（W50、BR45.3、BR45.4、BR45.9、BR47.1、BR47.2、SD50、SD52、RD72、RD75、PD37、NFR1.30、NFR7.40、NFR7.41、NFR8.17）
  - possible：200 で、同じ一覧と内容に、`<dialog open data-opens-now aria-labelledby aria-describedby data-returns-focus-to="order-cancel">` の窓。見出しは「受注を取り消しますか」、本文は「A-xxxx　花束の名前（出荷日 M/d（曜））」と「取り消すと、元に戻せません。在庫推移の出庫予定からも除かれます」。「取り消さずに戻る」に `autofocus` と `data-closes-dialog`、「はい、取り消す」に `formaction="/staff/orders/cancel"` と `data-sending="取り消しています…"`。`data-focus-on-load` は画面にない
  - tooLate と alreadyCancelled：200 で窓がなく、内容の取り消しの文に `data-focus-on-load`
  - 形は正しいが無い受注番号（`A-9999`）：404 で「この受注は見つかりません」（`order-not-found`）に `data-focus-on-load`
  - 受注番号がない、2 つある、`B-1`、長い値、記号、改行付き：404 で、送った選び方の一覧だけを示し、内容を開かず、取り消しの知らせの要素（`data-testid="cancel-notice"`、案内の色、role=status）に「この受注は見つかりません。一覧から受注を選び直してください」と `data-focus-on-load`。送った値は画面と記録に出ず、記録の行は増えない
  - `LIST_BROKEN`：500 で窓を開かず、U5 の一覧の故障の文（`orders-failed`）に `data-focus-on-load`、`op=listOrders kind=fault` が 1 行。`FIND_BROKEN`：500 で一覧を示したまま、内容の故障の文（`order-detail-failed`）に `data-focus-on-load`、`op=getOrder kind=fault` が 1 行。どちらも受注は変わらない
  - 読めたときは記録の行が増えない。2 つのアドレスの GET は、何も読まず、記録せず、303 で `/staff/orders` に移る
  - ログインしていないと S1 に移り、受注が変わらない。確かめの値（CSRF）のない POST と違う値の POST は 403。答えは `Cache-Control: no-store`
- [x] **Step 19**（Green、Refactor）: 確かめの POST を作る（SD50、SD52、RD75、[Q7](code-generation-decisions.md)）
  - `StaffAddresses` に `ORDERS_CANCEL_CHECK`（`/staff/orders/cancel-check`）と `ORDERS_CANCEL`（`/staff/orders/cancel`）を足す。`PublicAddresses` には足さない
  - `OrderCancelController` に、確かめの POST と 2 つの GET を作る。受注番号は、値がちょうど 1 つで `OrderNumbers.isWellFormed` に合うときだけ使う
  - `OrderDeskScreen` に、窓を開いた状態の組み立てと、RD75 の表の確かめの POST の行の `focusTarget` を足す。窓は U3 の「消す」と同じ部品（`common/parts` の確認の窓の作り）を使う
- [x] **Step 20**（Red）: 取り消しの POST の試験 `gateway.OrderCancelTest`（`EntryTestApp`）を書き、失敗を確かめる（W51、BR43.2、BR43.3、BR43.5、BR45.5、BR45.6、BR47.1、BR47.2、SD50 から SD52、SD54、RD67、OD20 から OD22、NFR1.31、NFR1.32、NFR3.29、NFR3.30、NFR7.40、NFR7.41、NFR8.17、NFR11.32 から NFR11.34、AC7.1.1 から AC7.1.3）
  - cancelled：303 で、送った一覧の選び方と受注番号に `cancel=done` を足した S2 のアドレスに移る。受注の状態が cancelled。記録に `op=cancelOrder kind=done order=A-xxxx` が 1 行
  - すでに取り消した受注は `cancel=already`、出荷日の当日の受注は `cancel=tooLate`（受注は変わらない）、`A-9999` は `cancel=notFound`。記録はそれぞれ `kind=refused reason=alreadyCancelled`、`tooLate`、`notFound` の行が 1 行
  - 受注番号がないか読めない：Ordering を呼ばずに、404 で一覧だけの S2 と「この受注は見つかりません。一覧から受注を選び直してください」。記録に `op=cancelOrder kind=refused reason=notFound order=unreadable` が 1 行
  - `CANCEL_BROKEN`：500 で移らず、送った選び方の一覧と内容を読み直して示し（今の状態のボタン。窓はない）、取り消しの知らせの要素に誤りの色、role=alert で「受注を取り消せませんでした。もう一度お試しください」と問い合わせの番号、そこに `data-focus-on-load`。受注は accepted のまま。記録に `op=cancelOrder kind=fault` が 1 行
  - `CANCEL_BROKEN` と `LIST_BROKEN` を一緒に立てると、知らせが見出しのすぐ下、U5 の一覧の故障の文の前に出る。`CANCEL_BROKEN` と `FIND_BROKEN` では、内容の場所に U5 の内容の故障の文。画面のどの番号も、記録の `cancelOrder`、`listOrders`、`getOrder` の故障の行の番号も同じ（OD21）
  - 時間がかかった：`SteppedMonotonicClock` で 10 秒ちょうどなら `kind=slow elapsedMillis=10000 result=cancelled` が 1 行増え、9.999 秒なら増えない。`CANCEL_BROKEN` と 10 秒ちょうどでは、故障の行と `kind=slow … result=fault` の行が 1 つずつ増える
  - 目印になる架空の名前、住所、電話番号、メールアドレス、メッセージ、花束の名前、スタッフのログイン名が、記録のファイルと移る先のアドレスにない
  - ログインしていないと S1 に移り、受注が変わらない。CSRF の値のない POST は 403 で、受注が変わらない。答えは `no-store`
- [x] **Step 21**（Green、Refactor）: `OrderCancelController` に取り消しの POST を作る（RD67、OD20、OD22）。時計を 1 回だけ読み、`MonotonicClock` で時間を測り、10 秒（今の確定の `SLOW` と同じ値）以上のときだけ `slowForCancel` を書く。4 つの結果と故障と受注番号を読めないときの読み分けは、結果ごとの小さな方法に分け、どの関数も複雑度 10 以下にする。移るアドレスは `OrderChoice.address` の作り方に `cancel` の値を足して作る
- [x] **Step 22**（Red）: 移った先の S2 の知らせの試験を書き、失敗を確かめる（BR45.5、RD66、RD75、SD51、NFR3.33、NFR7.40、AC7.1.2）
  - 足す `staffui.CancelNoticeTest`：`cancel` と `order` と `DetailReading` から、知らせの種類を RD66 の表のとおり選ぶ。読めて状態が合わないとき、見つからないとき、`cancel=x`、`Done`、空、2 つの値、長い値、受注番号の形が違うときは選ばない。`cancel=notFound` は文を作らず、見つからないときだけ操作の場所を移す
  - 足す `gateway.OrderCancelNoticeTest`（`EntryTestApp`）：取り消したあとの S2 に、done は成功の色、role=status の「受注 A-xxxx を取り消しました。在庫推移の出庫予定からも除きました」、already は案内の色、role=status の「受注 A-xxxx は、すでに取り消されています」、tooLate は誤りの色、role=alert の「出荷日の前日を過ぎたため、受注 A-xxxx を取り消せませんでした」。知らせの要素に `data-focus-on-load` と `data-drop-address-values="cancel"`。`data-focus-on-load` は画面に 1 つ、`[data-part-status]` も 1 つ
  - 受け付けた受注のアドレスに `cancel=done` を付けても、知らせが出ない
  - 「はい、取り消す」を押す前に `LIST_BROKEN` か `FIND_BROKEN` を立てると、done と already は「受注 A-xxxx の取り消しは済んでいます。受注を読み込めないため、内容を示せません。もう一度取り消す必要はありません」、tooLate は「受注 A-xxxx は取り消していません。出荷日の前日を過ぎていました。受注を読み込めないため、内容を示せません」（誤りの色、role=alert）。一覧を読めないときは見出しのすぐ下、U5 の故障の文の前。tooLate の受注は受け付けたまま。壊すのをやめて開き直すと、done と already の受注は取り消してある
  - `cancel=notFound` で内容が見つからないときは、「この受注は見つかりません」に `data-focus-on-load` と `data-drop-address-values="cancel"`。内容が見つかる受注に `cancel=notFound` を付けても、何も出ず、操作の場所も移らない
  - 電話の知らせと取り消しの知らせの値が両方あるときは、電話の知らせの下に取り消しの知らせを置き、操作の場所は取り消しの知らせに移る（RD75 の表の順）
  - 範囲、絞り込み、ページの一部の入れ替えの答えには、取り消しの知らせがない
- [x] **Step 23**（Green、Refactor）: `staffui.CancelNotice` を作り（保存先を読まない。受注番号の形は `OrderNumbers.isWellFormed`）、`OrderDeskScreen` で知らせの種類と `focusTarget` を選んでひな型に渡す。`orders.html` に取り消しの知らせの部品を足す。文はひな型が持ち、受注番号だけを `th:text` で入れる（SD51）
- [x] **Step 24**（Red）: 取り消した電話の受注の知らせの試験を書き、失敗を確かめる（BR45.8、W53、RD68、NFR3.32）
  - `PhoneOrderNoticeTest` に足す：読めた電話の受注の状態が cancelled なら、`placed` でも `resent` でも（`differs=yes` でも）、「受注 A-0014 は取り消されています。この内容は受け付けていません。新しく受け付けるときは、「電話の注文を入力する」から入力し直してください」だけを、誤りの色、role=alert で選ぶ。受け付けた電話の受注は今の文のまま。読めないときは今の「受け付けています」のまま
  - 足す `gateway.PhoneOrderCancelledNoticeTest`（`EntryTestApp`）：電話の受注を受け付けて取り消したあと、`phoneOrder=placed` と `phoneOrder=resent` のアドレスで S2 を開くと、上の文が `role="alert"` で出て、操作の場所が移る。同じ印で `placeOrder` を送り直しても受注は増えない
- [x] **Step 25**（Green、Refactor）: `PhoneOrderNotice` に知らせの種類（受け付けた、読めない、取り消されている）を持たせ、ひな型は種類から色と役割を決める。Ordering は変えない（RD68）
- [x] **Step 26**（Red、Green）: 0 時の区切りの試験 `gateway.OrderCancelMidnightTest`（`ClockedScreenTestApp`）を書いて通す（BR43.1、BR43.3、RD73、NFR14.13、AC7.1.3）。受け取る側の時計を 12/20 23:59:59 にすると、出荷日 12/21 の受注を取り消せる。12/21 0:00:00 では内容に理由の文が出て、取り消しの POST は `cancel=tooLate`。23:59:59 に確かめの POST で窓を開き、0:00:00 に進めてから「はい、取り消す」を送ると `cancel=tooLate` で受注は変わらない。12/31 と 1/1 でも同じ
- [x] **Step 27**（見張りの試験）: 得意先の画面から取り消さないことを確かめる（BR46.1、SD53、NFR7.42、AC7.1.5、[Q9](code-generation-decisions.md)）
  - `ComponentBoundaryTest` に、StorefrontUI のクラスが `Ordering.cancelOrder` を呼び出しでもメソッド参照でも使わないという決まり（名前の付いた `ArchCondition`）を足し、3 つの試験にする。本番のクラスに当てて違反 0、`CancelCallProbe` だけを読み込んで違反がちょうど 1 つ、`CancelReferenceProbe` だけを読み込んで違反がちょうど 1 つ
  - 違反の部品 `CancelCallProbe`（`Ordering.cancelOrder` を 1 回直接呼ぶ）と `CancelReferenceProbe`（`ordering::cancelOrder` をメソッド参照で持つ）を、`src/test` の `com.example.bouquet.storefrontui` に置く。動かさず、読み込むだけ
  - 足す `gateway.StorefrontCancelAbsenceTest`（`EntryTestApp`）：C1 から C4 の答えに、「取り消」の文字のボタンとリンクがない
  - 違反の部品があるので、決まりが本当に違反を見分けることは、2 つ目と 3 つ目の試験で分かる。1 つ目は書いた時点で通るので、比べる値を一度変えて失敗することを確かめてから戻す
- [x] **Step 28**: `bouquet:verify` を通し、段階 4 をコミットする（PC の中だけ）。`PackagedJarIT` が、違反の部品が jar に入らないことを書き換えずに確かめる

## 段階 5：画面の試験

`app.js` は変えないので、この段階の画面の試験は、書いた時点で通ることがあります。そのときは、比べる値を一度変えて失敗することを確かめてから戻します。`app.js` を変えないと通らないと分かったら止まります（止まる条件）。

- [x] **Step 29**（Red）: 取り消しの流れの画面の試験 `gateway.OrderCancelScreenIT`（`EntryTestApp`。Chrome と Edge）を書き、失敗を確かめる（BR45.3、BR45.5、BR45.6、BR45.7、RD66、RD70、RD72、RD75、NFR3.30、NFR9.25、NFR9.26、NFR10.14、NFR10.15、AC7.1.1、AC7.1.2）
  - キーボードだけで、受注を選び、「この受注を取り消す」を押し、窓で「はい、取り消す」を押せる。窓を開くと「取り消さずに戻る」に操作の場所があり、Tab は窓の中だけを回る。Esc か「取り消さずに戻る」で閉じると、何も変わらず、「この受注を取り消す」に操作の場所が戻る。窓の外を押しても閉じない
  - 「はい、取り消す」を続けて 2 回押すと、送っている間は押せず、文が「取り消しています…」になり、取り消しの POST は 1 回だけ届く。「取り消しました」の知らせが出る
  - 同じログインの同じブラウザーの文脈に 2 つのページを開き、同じ受注の窓を両方で開く。片方で「はい、取り消す」を押してから、もう片方で押すと「すでに取り消されています」が出て、取り消した日時は先の時刻のまま（RD70。Q14（NFR Design））
  - 知らせが出たあと、アドレスに `cancel` がなく、`order` は残る。読み直すと、その受注を選んだ S2 で、知らせは出ない
  - RD75 の表の行ごとに、開いたときの操作の場所（`document.activeElement` の `data-testid`）が決めた要素にある。ふつうの S2 の GET では、操作の場所が移らない
  - JavaScript を止めた文脈（`javaScriptEnabled(false)`）で、窓は開いたまま示され、「取り消さずに戻る」、取り消し、読み直しが行え、読み直すと同じ知らせが出て、受注は 1 回だけ変わる
- [x] **Step 30**（Green、Refactor）: Step 29 が通るまで、ひな型と CSS を直す。`app.js` は変えない
- [x] **Step 31**（Red、Green）: S7 から送り直して、取り消した受注が返ったときの画面の試験 `gateway.PhoneOrderCancelledHistoryIT`（`EntryTestApp`。Chrome と Edge）を書いて通す（BR45.8、RD68、NFR3.32、W53）。同じログインの同じブラウザーの文脈に 2 つのページを開く。元のページで S7 から受け付けて S2 を示したまま、別のページでその受注を取り消す。元のページで「戻る」を押すと確認の画面が出て、「この内容で受け付ける」を押し直すと、受注の数は変わらず、BR45.8 の文が出て、そこに操作の場所が移る
- [x] **Step 32**（Red、Green）: 使いやすさの画面の試験を `OrderDeskUsabilityIT` に足して通す（BR45.7、RD72、NFR9.25、NFR9.26、NFR10.14、NFR10.15）。足す試験の方法には `u9` の印を付け、今の試験の方法は変えない
  - axe で、内容の 3 つの状態、確認の窓、取り消しの 3 つの知らせ、取り消しの故障の文と読めないときの文、受注番号を読めないときの文、BR45.8 の電話の知らせ、「取り消し」と「電話、取り消し」の目印を検査し、違反が 0 件
  - 幅 1,280 と 768 ピクセルで、ボタンと窓が欄からはみ出さず、横に動かさずに使える。200% に拡大しても同じ
  - 目印と理由は文字で、色だけで見分けさせない
- [x] **Step 33**（Red、Green）: 通しの流れを 1 本の画面の試験 `gateway.OrderCancelFlowIT`（`EntryTestApp`。Chrome）にする（AC7.1.1 から AC7.1.4）。登録したスタッフがログインし、S3 で出荷日の出庫予定を見てから、S2 で受注を選んで取り消し、S2 に「取り消し」の目印と取り消した日時が出て、ボタンがなく、S3 を開き直すとその受注の花材の出庫予定が減っている
- [x] **Step 34**: `bouquet:verify` を通し、段階 5 をコミットする（PC の中だけ）

## 段階 6：測りと仕上げ

- [x] **Step 35**: `SavedDataSurvivesIT` に、受注を取り消して起動し直したあと、S2 に「取り消し」の目印と取り消した日時付きで載り、S3 の出庫予定からその花材が外れていることの試験の方法を足す（RD65、NFR3.29）。今の試験の方法は変えない
- [x] **Step 36**: `ResetCommandTest` に、データの作り直しのあと、受注を 1 件取り消し、S2 に「取り消し」の目印付きで残り、S3 の出庫予定から外れることの試験の方法を足す。架空のデータに取り消した受注が入らないことも確かめる（RD74、NFR13.13）。今の試験の方法は変えない
- [x] **Step 37**（見張りの試験）: `PackagedJarIT` を書き換えずに動かし、`CancelCallProbe`、`CancelReferenceProbe`、`BreakableOrders` が jar に入らないことを確かめる（RD69、SD53）
- [x] **Step 38**: 測りのデータに取り消した受注を混ぜる（SC22、NFR2.25、PD41、[Q11](code-generation-decisions.md)）
  - `PerfSeed` の受注 1,000 件のうち 100 件を取り消した受注（`status` が cancelled、`cancelled_at` あり）にする。そのうち 10 件は電話の受注。電話の受注 100 件（U8）はそのまま
  - 「書き直す試験」の `OrderDeskSpeedPerf` の受注を入れる部分を直す。内訳（今日から 7 日間に 400 件、過ぎた 30 日間に 200 件、7 日後から 22 日間に 400 件）ごとに 1 割を取り消した受注にする。試験のデータの `orders` の 2 つの列を SQL で変える（表の形は変えない）
- [x] **Step 39**: 取り消しの速さの測り `gateway.OrderCancelSpeedPerf`（`EntryTestApp`）を作り、`npx gulp bouquet:perf` で動かす（NFR1.30 から NFR1.32、PD37 から PD41、[Q8](code-generation-decisions.md)）
  - データは `PerfSeed` と同じ形の受注 1,000 件（うち取り消した受注 100 件、電話 100 件）と、取り消す受け付けた受注（出荷日が明日以降、回の数より多く。必要な花材が 10 行の受注を含む）
  - 確かめの POST の 4 つの結果（窓を開く、期限を過ぎた、取り消してある、見つからない）、取り消しの 4 つの結果と見つからないの 2 通り、故障の 5 つの場合（`CANCEL_BROKEN`、`STATE_BROKEN`、移った先の S2 の `LIST_BROKEN` と `FIND_BROKEN`、確かめの POST の故障）を、20 回ずつ測る（数えない 1 回を足す）。基準は 2 秒
  - 取り消した、の 20 回は回ごとに別の受注を使い、すでに取り消されていた、は 2 つのページで同じ受注の窓を開いて起こす。画面の測りは、RD75 の移す先に操作の場所が移るまでを測る
  - 「はい、取り消す」は、`request.timing()` で 303 の答えまでと S2 の答えまでを分けて結果に残す（PD39）
  - 結果は `apps/bouquet/target/perf/order-cancel.md` に、PC の CPU、メモリー、ブラウザーの版と一緒に残す。19 回以上が基準のとおりでなければ止まる
- [x] **Step 40**: 「書き直す試験」の `PhoneOrderSpeedPerf.answersWithinLimits` を書き直し、`bouquet:perf` で動かす（NFR1.33、PD39、PD41、RD68）。画面の測りの 1 回分に、元のページで受け付け、同じ文脈の別のページでその受注を取り消し、元のページで「戻る」を押して確認の画面に戻り、押し直す項目を足す。回ごとに受注の数が変わらないことも数える。今の項目と基準は変えない
- [x] **Step 41**: 「書き直す試験」の `ConcurrentUsePerf.servesEightPeople` を書き直し、`bouquet:perf` で、U1 から U8 の測りと一緒に動かす（NFR2.24、NFR2.25、SC21、SC22）
  - スタッフ 3 人の操作に、S2 を開く、「この受注を取り消す」、「はい、取り消す」を足す。スタッフごとに別の受け付けた受注を、回ごとに 1 件ずつ使う。得意先 5 人の WEB の確定と同時に 1 分間流す
  - 操作ごとに 95% 以上が 2 秒以内で、故障と待ちすぎの失敗（`kind=fault` の行）が 0 件。測りの前と後に `orders` を数え、cancelled の増えた数が `cancel=done` の数と同じ。行の増えた数が確定した数と同じで、受注番号が重ならない
  - 取り消した受注を混ぜた `OrderDeskSpeedPerf`（S2）と `ScreenSpeedPerf`（S3）が、今の基準を満たす。どれかが届かなければ止まる
- [x] **Step 42**: S2 の内容の 3 つの状態、確認の窓、取り消しの 3 つの知らせ、故障の文と読めないときの文、受注番号を読めないときの文、BR45.8 の電話の知らせ、2 つの目印の写真を撮り、`apps/bouquet/target/u9-*/` に残す。幅は 1,280 と 768（NFR9.25 の人の確認に使う）
- [x] **Step 43**: 文書を直す
  - `docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md` の、変更を入れるたびに確かめる最小の流れに、S2 で受注を 1 件取り消し、「取り消し」の目印と在庫推移の出庫予定が減ることを見ることを足し、記録のファイルで `op=cancelOrder kind=done` の行を数えると取り消した受注の数が分かることを書く
  - 運用のタスク（`ops/scripts/`）は足さない。新しい運用の操作がなく、`bouquet:verify` と `bouquet:perf` は今のまま使える。データの作り直しのタスクも変えない（表の形が変わらないため）
  - `docs/log.md` に 1 行足す。文書の決まり（OKF）の検査を通す
  - 非機能の設計の `performance-design.md` の PD41 に、測りの土台を `EntryTestApp` にしたこと（[Q8](code-generation-decisions.md)）を、追加の形で書き、変更の記録に行を足す。ほかに、作る中で文を直したところがあれば、機能の設計と非機能の設計の「変更の記録」に書く
  - 画面の設計の見本（mockups.md の S2、interaction-spec.md の「確認の窓」）の文を rules.md に合わせるかは、最後の承認で依頼者に決めてもらうので、ここでは直さない（[Q13](code-generation-decisions.md)）
- [x] **Step 44**: 全体を確かめて、最後の承認に渡す
  - `bouquet:verify` を最初から通す
  - 要件と決まりの対応表を、実際のファイルで確かめる
  - 結果と、用語集に足す候補（取り消し、取り消した日時、取り消せるか、取り消しの結果、取り消しの頼み、取り消しの知らせ、取り消しの目印）を `code-summary.md` にまとめ、最後の承認で依頼者に見てもらう
  - CT5 の減らす変更（Step 1）、統合先へのまとめと push、画面の設計の見本の直し、依頼者のデータのファイルの扱い（作り直しは不要。表の形は変わらない）は、そのときに聞く

## ストーリーとの対応

| 受入条件 | U9 で作る範囲 | Step |
| :--- | :--- | :--- |
| AC7.1.1 出荷日の前日までの受注を、確認の窓を通して取り消せる | 内容のボタン、確かめの POST と窓、取り消しの POST | 5、6、10、11、16 から 21、29、33 |
| AC7.1.2 取り消した受注は一覧に「取り消し」で残り、出庫予定から除かれる | 目印、件数、出庫予定、移った先の知らせ | 10、16、17、22、23、29、33、35、36 |
| AC7.1.3 出荷日の当日からは取り消せない | 理由の文、押したときの確かめ直し、0 時の区切り | 5、6、10、16、18、20、26 |
| AC7.1.4 取り消した受注は元に戻せない | 取り消した受注の文と取り消した日時、ボタンを置かないこと | 10、16、17、33 |
| AC7.1.5 得意先の画面には取り消しを置かない | 部品の境目の検査、C1 から C4 の確かめ | 27 |

| 決まりと手順 | Step |
| :--- | :--- |
| BR43.1、W49 | 5、6、10、11、16、26 |
| BR43.2、BR43.3、BR43.5、W51 | 1、7 から 11、20、21、26 |
| BR43.4 | 7、8 |
| BR44.1 から BR44.3 | 10、16 |
| BR44.4、BR45.1、BR45.2 | 16、17、33 |
| BR45.3、BR45.4、BR45.9、W50 | 18、19、29 |
| BR45.5 | 20 から 23、29 |
| BR45.6 | 29 |
| BR45.7 | 16、29、32 |
| BR45.8、W53 | 3、24、25、31、40 |
| BR46.1、W52 | 27 |
| BR47.1 | 13、14、18、20、21 |
| BR47.2 | 18、20 |

| 非機能の設計 | Step |
| :--- | :--- |
| PD37 から PD41 | 18、19、21、38 から 41 |
| SD50 から SD54 | 8、13、14、18 から 23、27 |
| SC21、SC22 | 10、38、41 |
| RD65 から RD75 | 2、3、5 から 11、16 から 26、29 から 33、35 から 37 |
| OD20 から OD22 | 13、14、18、20、21 |
| LC27 から LC29 | 全体。部品の境目の検査は、段階の終わりの `bouquet:verify` で通す |

保存する表と列は、足しも変えもしません。表の形の番号は 6 のままです。

- 取り消しは、今の `orders.status` を cancelled に、今の `orders.cancelled_at` に取り消した日時を入れるだけです（BR43.4、entities.md の Order）
- 足す型のうち、データの形にかかわるものと、それを求める上流の文書は次のとおりです。どれも保存先の列ではありません
  - `FoundOrder.cancelledAt`：entities.md の Order の cancelledAt と、LC27 の「`find` で `cancelled_at` も読む」
  - `OrderDetail.cancelledAt` と `OrderDetail.cancellation`：entities.md の OrderDetail、CT5 の OrderDetail
  - `Cancellation`（domain）と `OrderCancellation`（application）：entities.md の Cancellation、LC27、RD73（[Q3](code-generation-decisions.md)）
  - `OrderState`（`status`、`shippingDate`）：LC27 の `findState`、PD38（[Q4](code-generation-decisions.md)）
  - `CancelOutcome`：entities.md の CancelOutcome、BR43.5
  - `DetailReading`、`CancelNotice`、`Mark`、`OperationLog.CancelResult`：RD66、SD51、BR45.2、OD20
- 取り消しの知らせの値（`cancel`）は、アドレスにだけあり、保存しません（entities.md の CancelNotice）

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
