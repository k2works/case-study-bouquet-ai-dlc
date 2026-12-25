# コードの計画：U5 受注の確認

## Summary

- Builds: S2 に「今日以降」と「過去」の切り替え、届け日と出荷日の絞り込み、50 件ずつの表示、受注 1 件の内容、目印の列、読めないときと見つからないときの表示を足す。CT5 の `listOrders` を OrderQuery と OrderPage の形に広げ、`getOrder` を足す。最初の状態に過去の架空の受注 3 件を足す。5 つの段階に分け、確かめは最後の承認でまとめて行う
- Touches: `apps/bouquet/` の次の場所。表の形と新しいライブラリはない
  - `ordering`：`domain` の受注を探す条件と受注番号の形、`application` の `listOrders` と `getOrder`、`infrastructure` の問い合わせ
  - `staffui` の `OrdersController`、ひな型 `staffui/orders.html`、`app.js`、`app.css`
  - `bootstrap` の `SampleData`、試験用の壊せる部品、`bouquet:perf` の測り、試験
  - ほかに `docs/operation/bouquet/` の手順書と `docs/log.md`
- Tests: 自動の試験を約 145 件足し、今の試験を約 10 件書き直す
  - 足す試験の内訳：受注を探す条件と受注番号の形が約 40、保存先と Ordering の操作と最初の状態が約 44、受け付けとアドレスが約 35、Chrome と Edge で動かす画面の試験が約 25
  - ほかに、速さ、8 人の同時利用、過去 5,000 件の測定を行う

## 進め方

- 試験を先に書き、失敗を確かめてから実装する。失敗したときのコマンドと理由は、あとで `code-summary.md` に残す
- **段階ごとに止まって確かめてもらうことはしない。** 依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、確かめは最後の承認でまとめて行う。段階の終わりには `npx gulp bouquet:verify` を通してから、次に進む
- ブランチは今の `bolt/u4-web-order` のまま進める。コミットは段階ごとに、PC の中だけで行う。統合先（`claude/windows-aidlc-run`）へのまとめと push はしない。どちらも最後に依頼者に聞く
- 構造だけの変更は、動きの変更と別のコミットにする
- 決めた基準は緩めない。届かないときは、止まって伝える
  - カバレッジは全体 80%、`domain` 90%
  - 警告 0、複雑度 10 以下
  - 速さは、20 回のうち 19 回が 2 秒以内。同時利用は 95% が 2 秒以内で、故障は 0 件
  - 表の形の番号は 6 のまま
- 試験のデータは、架空のものだけを使う。名前、住所、電話番号、メールアドレスも架空の値にする
- 決めたことは [code-generation-decisions.md](code-generation-decisions.md) にある

正本は次の文書です。

- 機能の設計：[手順](../functional-design/functional-spec.md)、[決まり](../functional-design/rules.md)、[データの形](../functional-design/entities.md)
- [受け渡し](../../../inception/contract-design/contract-summary.md)の CT5 と CT2
- 非機能の要件（[nfr-requirements](../nfr-requirements/)）
- 非機能の設計：[速さ](../nfr-design/performance-design.md)、[安全](../nfr-design/security-design.md)、[規模](../nfr-design/scalability-design.md)、[正確さ](../nfr-design/reliability-design.md)、[見通し](../nfr-design/observability-design.md)、[部品](../nfr-design/logical-components.md)
- [画面](../../../inception/refined-mockups/mockups.md)の S2、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)

インフラの設計は、U4 と同じ理由で飛ばしました。U5 は新しい待ち受け、保存先、外のサービスを足さず、動かす環境は変わりません（LC18 の「動かす環境の設計に引き継ぐこと」）。

## 止まる条件

次のどれかに当たったら、その Step で止まり、分かったことを添えて依頼者に報告します。自分で決めて先に進みません。

| 条件 | 止まる Step | 報告すること |
| :--- | :--- | :--- |
| 過去 5,000 件の 1 ページ目か最後のページが、20 回のうち 19 回以上 2 秒以内に収まらない（NFR2.18、SC15） | 39 | 測った値と、索引の案（出荷日と受注日時の組）。索引を足すと表の形の番号が変わり、移し替えが要るので、依頼者に聞いてから決める |
| ほかの速さと同時利用の基準に届かない（NFR1.17 から NFR1.20、NFR2.15） | 37、38 | 測った値と、遅いところ |
| 新しいライブラリか、有料のサービスが要ると分かった | どの Step でも | 何に要るのか。足さずに止まる |
| カバレッジ、警告、複雑度の基準に届かない | 段階の終わりの Step | 届かないところ。下限の設定は変えない |
| 表の形（列、索引、形の番号）を変えないと作れないと分かった | どの Step でも | 理由。表は変えない |
| 書き直すと決めた試験のほかに、変わる試験が見つかった | 見つかった Step | 試験の名前と、変わる理由。名前を挙げずに書き直さない |
| 元に戻せない操作が要る（依頼者のデータのファイル `apps/bouquet/var/` の作り直し、ほかの人の作業の消去、push、統合先へのまとめ） | どの Step でも | その操作を行わずに止まる |

## 今の動きから変わること

| 今の動き | U5 での動き | 理由 |
| :--- | :--- | :--- |
| 今日以降の受注だけを示す | 「今日以降」と「過去」を切り替えられる | BR29.1、BR29.2 |
| 絞り込みがない | 届け日と出荷日で絞り込める。選べる日は、受注がある日だけ | BR29.3、BR29.4 |
| すべての受注を 1 つの表に示す | 50 件ずつに分ける。保存先から読むのも 50 行まで | BR29.5、NFR2.16 |
| 0 件のときは件数の文を消す | 範囲の切り替え、選択欄、件数の文を示したままにする | BR29.5 |
| 受注 1 件の内容を見られない | 受注番号を押すと、一覧の下に内容を示す | BR31.1 から BR31.4 |
| 目印の列がない | 目印の列を置く（U5 では空） | BR31.5 |
| 一覧を読めないときは、共通の故障の画面（「表示できませんでした」） | 500 のまま、S2 の見出しと「受注を読み込めませんでした。もう一度お試しください」と番号を示す | BR32.1、OD12 |
| `Ordering.listOrders(OrderScope, now)` と `OrderRepository.findShippingFrom` | `listOrders(OrderQuery, now)` と `OrderPage`、`getOrder`。保存先の窓口は 5 つの読み取り | CT5、PD23、PD25、[Q2](code-generation-decisions.md)、[Q3](code-generation-decisions.md) |
| 最初の状態の受注は今日以降の 4 件 | 過去の 3 件（A-0005 から A-0007）を足して 7 件。最初の状態のあとの受注は A-0008 から | NFR13.10、RD46 |

### 書き直す試験

上の動きを確かめている次の試験だけを書き直します。ほかの試験は変えずに通します。表にない試験が変わると分かったら、止まって伝えます（「止まる条件」）。

| 試験 | 書き直す理由 | 直し方 | Step |
| :--- | :--- | :--- | :--- |
| `ResetCommandTest.rebuildsWhenConfirmed` | 作り直しの文が「受注 4 件」から「受注 7 件」になる | 文を直し、受注の数が `StaffSeed.SAMPLE_ORDERS` と同じであることを足す | 17 |
| `ResetCommandTest.insertsSampleOrders` | 届け日がすべて今日より後、を確かめている | 今日以降の 4 件と過去の 3 件の両方があり、過去の 1 件にメールアドレスもメッセージもないことを確かめる形にする | 17 |
| `OrderScreenIT`（新しい受注の番号の 7 か所） | 最初の状態のあとの受注の番号が `A-0005` から `A-0008` になる | 期待する番号を `"A-%04d".formatted(StaffSeed.SAMPLE_ORDERS + n)` で作る（[Q7](code-generation-decisions.md)） | 17 |
| `SavedDataSurvivesIT.keepsOrderAfterForcedStop` | `"A-%04d".formatted(4 + time)` で 5 から始まる番号を期待している | `4` を `StaffSeed.SAMPLE_ORDERS` にする。1 つずつ進む、重ならない、戻らないの確かめは今と同じ強さ | 17 |
| `OrderListScreenTest.doesNotPretendToBeEmpty` | 一覧を読めないときの文が「表示できませんでした」から BR32.1 の文になる | 500、BR32.1 の文、番号、「0 件」と「受注はありません」がないこと、記録の `op=listOrders kind=fault` を確かめる | 22 |
| `OrderingTest` の `listOrders(OrderScope.UPCOMING, …)` を使う日付の境目の試験 | 窓口が `listOrders(OrderQuery, now)` になる | 同じ期待のまま、新しい窓口で呼ぶ | 13 |
| `OrderingTest` と `OrderInputExamplesTest` の中の偽の保存先 | `OrderRepository` の `findShippingFrom` が 5 つの読み取りに替わる | 新しい窓口に合わせる。確かめの中身は変えない（構造の変更） | 10 |
| `OrderRepositoryTest` の `findShippingFrom` を使う 2 つの試験 | 同じ | 同じ期待（今日以降、並び）を `findPage` で確かめる | 10 |

### 書き換えずに通す試験

| 試験 | 書き換えずに通る理由 |
| :--- | :--- |
| U6 の S3 の試験（`ProjectionScreenIT`、`ProjectionScreenTest`、`ProjectionSnapshotTest`、`ProjectionReadingTest`、`InventoryProjectionTest`） | `app.js` は選択欄の処理を足すだけで、ラジオボタンとチェックボックスの処理を変えない（NFR12.15）。過去の 3 件は、一番古い在庫の数え日より前なので在庫推移に入らない |
| `ResetCommandTest.showsEveryMarkWhateverDay`、`rebuiltDataWorksThroughProjection`、`insertsSampleDataOfUnit3` | 同じ（NFR13.10） |
| `OrderToProjectionScreenIT` | `notice-info`、`order-row`、`order-count` の名前と文を変えない（[Q4](code-generation-decisions.md)）。足すのは過去の受注なので、今日以降は 4 件のまま |
| `OrderListScreenTest` の残りの 4 つ（`showsPlacedOrder`、`ordersByShippingDate`、`showsMarkupAsText`、`requiresLogin`） | 行の文字は空の目印の欄があっても同じになる。今日以降の並び、文字のままの表示、ログインの入り口は変えない |
| `ScreenSpeedPerf`、`ConcurrentUsePerf.servesEightPeopleWithMonthProjection`、`ResetSpeedPerf`、`DataFileSizePerf` | S2 の `order-row` は変えない。過去の 3 件は小さい |
| `ComponentBoundaryTest`（ArchUnit） | StaffUI は `ordering.application` だけを使い、部品の向きを足さない（LC18、[Q8](code-generation-decisions.md)） |
| `OrderRepositoryTest`、`PlacementLogTest` の受注番号を使う試験 | 番号は試験の中で作った受注のもので、最初の状態に頼らない |

## 段階 1：受注を探す条件と受注番号の形（Ordering の domain）

### 土台

- [x] **Step 1**: 変える前に、`npx gulp bouquet:verify` が通ることを確かめる。U5 の試験の印 `u5`（[Q1](code-generation-decisions.md)）で絞って動かせることを、1 つの試験で確かめ、[試験の動かし方](unit-test-instructions.md)のコマンドを記録する

### 業務の規則

- [x] **Step 2**（Red）: 受注を探す条件 `OrderSearch` の範囲と絞り込みの試験を書き、失敗を確かめる（BR29.1、BR29.3、NFR14.10、PD24）
  - upcoming は出荷日が今日以降、past は昨日まで。今日は渡された `now` の日本時間の日
  - 届け日 D は、出荷日 D − 1 の等しさに直す。両方を選び、届け日が出荷日の次の日でなければ「受注はない」条件になる
  - 範囲に入らない日（届け日は前日の出荷日で判定）は「すべて」。applied の日は返さない。W35 の表の 6 行（12/19 の届け日を含む）を値のまま使う
  - 12/19 23:59:59 と 12/20 0:00:00、12/31 と 1/1 で、出荷日 12/19 と届け日 12/20 の扱いが変わる
- [x] **Step 3**（Red）: ページの試験を書き、失敗を確かめる（BR29.5、SC15、NFR Design の Q11）
  - `PAGE_SIZE` は 50。page が 0 以下は 1、最後より大きいと最後、0 件は 1。51 件と 230 件の例（W36）
  - 読む行の上限と読み始める位置は、`PAGE_SIZE` と丸めたページから作る。ページがない（CT5 の全件）ときは上限なし
  - 9 桁の page と 230 件でも、位置の計算があふれない
- [x] **Step 4**（Red）: 並びの向きの試験を書き、失敗を確かめる（BR29.2）。upcoming は近い順、past は新しい順。同じ出荷日は、どちらも受注日時の早い順、受注番号の数の順
- [x] **Step 5**（Green、Refactor）: `ordering.domain` に `OrderSearch` を作る。範囲ごとの違いは、始まり、終わり、並びの向きの値にまとめ、分岐を重ねない。どの関数も複雑度 10 以下にする（RD45）
- [x] **Step 6**（Red）: `OrderNumber.parse` の試験を書き、失敗を確かめる（SD30、BR31.4）
  - `A-0012`、`A-10000`、`A-999999999` は受け付ける
  - `A-012`、`A-00012`、`a-0012`、`A-0012 `、空、1,000 文字、`A-1234567890`、SQL の形の文字は受け付けない
  - `text()` に戻すと同じ文字になる
- [x] **Step 7**（Green、Refactor）: `OrderNumber.parse` を作る。今の `OrderNumber.of` は変えない
- [x] **Step 8**: `bouquet:verify` を通し、段階 1 をコミットする（PC の中だけ）

## 段階 2：保存先と Ordering の操作（infrastructure と application）

### 保存先

- [x] **Step 9**: `OrderRepository` の窓口を、`findShippingFrom` から 5 つの読み取りに替える（[Q3](code-generation-decisions.md)）。`JdbcOrderRepository` は、今と同じ答えを返すように新しい窓口の形にだけ合わせる。動きを変えない構造の変更として、Step 10 と同じコミットに入れる
- [x] **Step 10**: 試験の中の偽の保存先（`OrderingTest`、`OrderInputExamplesTest`）と、`OrderRepositoryTest` の `findShippingFrom` を使う 2 つの試験を、新しい窓口に合わせる。確かめの中身は変えない。`bouquet:verify` を通し、構造の変更としてコミットする
- [x] **Step 11**（Red）: 保存先の問い合わせの試験を、場合の表で書き、失敗を確かめる（PD23、PD25、SC15、RD40、RD45、NFR2.16、NFR3.19、NFR12.14）
  - 場合の表：範囲 2 つ × 絞り込み 4 通り（なし、届け日、出荷日、両方）、ページの端 3 つ（1 ページ目、最後、最後より大きい）、0 件
  - 入れた受注から試験の側で期待の並びを作り、すべてのページの受注番号をつないだ並びと比べる。同じ出荷日、同じ受注日時、A-9999 と A-10000、今日と昨日の境目を入れる
  - 過去の受注 1,000 件で、`findPage` が 50 行、`count` が 1 つの数、`shippingDates` が日の数だけを返す
  - `shippingDates` は、もう一方の絞り込みに左右されず、範囲の向きに並ぶ
  - `find` と `requiredMaterials` は、受注 1 行と必要な花材の行を返す。ない番号は空
  - SQL とスクリプトの形の文字は、引数で渡り、問い合わせを変えない（SD29）
- [x] **Step 12**（Green、Refactor）: `JdbcOrderRepository` に PD23 の 3 つの問い合わせと PD25 の 2 つの読み取りを作る。範囲は出荷日の範囲に直してから渡し、並びは PD23 のとおり。上限と位置は `OrderSearch` から受け取って SQL の引数に渡し、50 を書かない（SC15）。表の形と索引は変えない

### Ordering の操作

- [x] **Step 13**（Red）: `listOrders` の試験を書き、失敗を確かめる（CT5、BR29.3 から BR29.5、NFR2.17、[Q2](code-generation-decisions.md)）
  - OrderPage に、50 件までの受注、全件数、示したページ、applied の日、選べる届け日と出荷日（範囲の向き）が入る
  - page を省くと全件（CT5 のまま）
  - 選べる届け日は、選べる出荷日の次の日。applied の日は、範囲に入るときだけ返る
  - `OrderingTest` の日付の境目の試験を、新しい窓口で呼ぶ形に書き直す
  - 一覧の 3 つの問い合わせは、読むだけのひとまとまり（`readOnly`）で行う（Q2、SD31）
- [x] **Step 14**（Green、Refactor）: `ordering.application` に `OrderQuery`、`OrderPage`（`PAGE_SIZE` は `OrderSearch.PAGE_SIZE` を指す。[Q8](code-generation-decisions.md)）、`OrderScope.PAST` を作り、`listOrders` を置き換える。`OrderSummary` に `channel` と `status`（U5 では `web` と `accepted`）を入れる
- [x] **Step 15**（Red）: `getOrder` の試験を書き、失敗を確かめる（CT5、BR31.1 から BR31.4、RD41、NFR3.20、AC3.3.2、AC3.3.3）
  - 価格、花束名、本数は注文時の値、花材の名前は今の名前。花束の構成と価格、花材の名前を直したあとに開く（「バラ（赤） 5 本」から「バラ（深紅） 5 本」）
  - 必要な花材は、今の名前の文字の順、同じなら花材の番号の順
  - メッセージとメールアドレスが空の受注は、空のまま返る
  - 形の合わない番号は、保存先を読まずに notFound。形が合っても、ない番号は notFound
  - 名前の見つからない花材があれば、実行時の例外になる（RD41）
  - 開く前とあとで、受注の数、最後に配った番号、花束と花材の版の番号が変わらない（SD31）
- [x] **Step 16**（Green、Refactor）: `getOrder` と `OrderDetail` を作る。読むだけのひとまとまりで、受注、必要な花材、`listMaterials` の 3 つを読む（PD25）

### 最初の状態

- [x] **Step 17**（Red、Green）: 最初の状態の試験を書いてから、`SampleData` に過去の架空の受注 3 件を足す（NFR13.10、RD46、[Q7](code-generation-decisions.md)）
  - 届け日が 4 日前の受注 2 件（受注日時は 10 日前と 9 日前）と、届け日が 5 日前の、メールアドレスもメッセージもない受注 1 件（受注日時は 10 日前）。どれも `checkOrder` と `placeOrder` を通す。受注番号は A-0005 から A-0007
  - 試験用の部品 `StaffSeed` に `SAMPLE_ORDERS = 7` を置く
  - 「書き直す試験」の表の `rebuildsWhenConfirmed`、`insertsSampleOrders`、`OrderScreenIT`、`SavedDataSurvivesIT` を、先に書き直して失敗を確かめる
  - 形の番号は 6 のままで、移し替えが起きないことも確かめる
  - 「書き換えずに通す試験」の作り直しと在庫推移の試験を、変えずに通す
- [x] **Step 18**: `bouquet:verify` を通し、段階 2 をコミットする（PC の中だけ）

## 段階 3：StaffUI の受け付けと、ひな型の中身

### 試験の部品

- [x] **Step 19**: 試験用の `BreakableOrders` に、一覧の 3 つの問い合わせと、受注と必要な花材の読み取りを壊す切り替えを足す。`BreakableCatalog` に、`listMaterials` を壊す切り替えを足す（RD43）。ふつうに起動したアプリには入らない。試験のコードだけの変更なので、構造の変更として別にコミットする

### アドレスと一覧

- [x] **Step 20**（Red）: アドレスの値の試験を、場合の表で書き、失敗を確かめる（SD29、NFR7.26、NFR12.14、NFR Design の Q9、Q10）
  - 値ごと（scope、deliveryDate、shippingDate、page、order）に、なし、空、文字、記号、SQL とスクリプトの形の文字、1,000 文字、20 桁の数、負の数、ない日（2 月 30 日）を送る
  - 範囲の外の日、端の年（`0000-01-01`、`1999-12-31`、`3000-01-01`、`9999-12-31`、`+10000-01-01`、`-999999999-01-01`）、桁の足りない日（`2026-2-1`）も送る
  - どれも 200 か 404 で、故障の行は増えない
  - 10,000 文字の値は 400 で、故障の行は増えない。画面の文は確かめない
  - POST は 405（SD31）
- [x] **Step 21**（Red）: 一覧の画面の試験を書き、失敗を確かめる（BR29.1 から BR29.6、BR30.2、BR31.5、NFR2.16、NFR2.17、AC3.1.3、AC3.2.1 から AC3.2.3）
  - 範囲のラジオボタン、届け日と出荷日の選択欄（先頭は「すべて」）、選んだ日がないときに applied の日を並びの決まった位置に足すこと
  - 件数の文 3 通り、51 件以上の「51 から 100 件 / 全 230 件」とページの移動、どのページも 50 行以下
  - 0 件の文 3 通りと「絞り込みを解く」。0 件でも範囲の切り替え、選択欄、件数の文がある
  - 目印の列の見出しと空の欄
  - リンクとフォームのアドレスには、scope、deliveryDate、shippingDate、page、order だけがある。ページの移動のリンクは今の範囲と絞り込みを持つ
  - 答えに `Cache-Control: no-store` が付く。ログインしていなければログインの画面に移す
- [x] **Step 22**（Red）: 読めないときの試験を書き、失敗を確かめる（BR32.1、BR32.2、OD12、OD13、NFR11.22、NFR11.23、NFR8.10 から NFR8.12）
  - `OrderListScreenTest.doesNotPretendToBeEmpty` を、BR32.1 の文に書き直す
  - 一覧を読めないとき：500、S2 の見出し、「受注を読み込めませんでした。もう一度お試しください」、番号。入れ替える部分、範囲の切り替え、選択欄はない。`getOrder` を呼ばない。記録は `op=listOrders kind=fault` の 1 行
  - 成り立ったとき、見つからないとき、読めない値では、記録の行が増えない
  - 目印になる架空の値（名前、住所、電話番号、メールアドレス、メッセージ）が、記録にもアドレスにも出ない。受注番号と絞り込みの値も、記録に出ない
- [x] **Step 23**（Green、Refactor）: `OrdersController` を直す（SD29、OD12、[Q5](code-generation-decisions.md)）
  - アドレスの値を型に直す
  - page を必ず渡す
  - 選んだ日を並びに足す
  - 故障を受け止めて 500 にする
  - 件数の文と範囲の文は `OrderPage.PAGE_SIZE` から作る
  - ひな型 `staffui/orders.html` に、選ぶ部品、知らせの場所、入れ替える部分、表、ページの移動、0 件の文、故障の形を作る。部分の名前と試験の印は [Q4](code-generation-decisions.md) のとおり

### 内容

- [x] **Step 24**（Red）: 内容の試験を書き、失敗を確かめる（BR31.1 から BR31.4、BR32.1、SD32、NFR7.27、AC3.3.1 から AC3.3.3）
  - 受注番号のリンクで、一覧の下に、W37 の表の項目を示す。選んだ行に `aria-current="true"`。選んだ受注が今のページになくても内容を示す
  - メッセージとメールアドレスが空なら「なし」。住所とメッセージの改行は残し、HTML とスクリプトの形の文字は文字として出る
  - 見つからないとき：404、一覧はそのまま、「この受注は見つかりません」
  - 内容を読めないとき（受注の読み取り、花材の名前の読み取り）：500、一覧はそのまま、「受注の内容を読み込めませんでした。もう一度お試しください」と番号。記録は `op=getOrder kind=fault` の 1 行
  - 範囲、絞り込み、ページを変えるリンクとフォームは、order を持たない（BR30.1）
- [x] **Step 25**（Green、Refactor）: `OrdersController` に内容の読み取りと 3 つの答えを、ひな型に内容の場所を足す。値は `th:text` だけで書き出す（SD32）
- [x] **Step 26**: `bouquet:verify` を通し、段階 3 をコミットする（PC の中だけ）

## 段階 4：画面の動き（一部の入れ替え、選択欄、使いやすさ）

- [x] **Step 27**（Red）: 一部の入れ替えの画面の試験を書き、失敗を確かめる（BR30.1、PD26、RD42、NFR11.24、NFR9.18、NFR9.19。Chrome と Edge）
  - 範囲、届け日、出荷日を選ぶと、入れ替える部分だけが変わり、選択欄の要素は同じもののまま、並びと値が答えに合う。範囲を切り替えると、選択欄は「すべて」に戻る
  - 知らせの場所は 1 つで、答えの文になる
  - 操作の場所：選んだ部品に残る。ページの移動では一覧の表の枠、受注番号では内容の見出し（見つからないときと読めないときはその文）、「絞り込みを解く」では届け日の選択欄に移る
  - 通信を止めると、前の一覧と、範囲の切り替えと選択欄の並びと値が残り、「表示を変えられませんでした。もう一度お試しください」を示す（範囲、絞り込み、ページの移動、受注番号の 4 つ）
  - 一覧を読めない答えでは、main をまるごと入れ替え、古い一覧と選択欄が残らない
- [x] **Step 28**（Green、Refactor）: `app.js` に、選択欄を覚える、答えに合わせる（`option` を写し、要素は置き換えない）、戻す、を足す（RD42）。ラジオボタンとチェックボックスの処理は変えない。待つ時間は今の `ANSWER_WAIT_MILLIS` のまま
- [x] **Step 29**（Red、Green）: U6 の S3 の試験を、変えずに通す（NFR12.15）。通らなければ、`app.js` の選択欄の処理を、ラジオボタンとチェックボックスの処理から分け直す。S3 の試験は書き換えない
- [x] **Step 30**（Red）: 使いやすさの試験を書き、失敗を確かめる（RD44、NFR9.17 から NFR9.19、NFR10.8、NFR10.9）
  - axe を NFR9.17 の 13 の状態で動かし、違反が 0 件
  - キーボードだけで、範囲を左右の矢印で選ぶ、絞り込む、ページを移る、内容を開く、「絞り込みを解く」を終えられる
  - JavaScript を止めて、「表示する」、ページの移動、内容を開く、「絞り込みを解く」の流れを通し、示す内容が JavaScript があるときと同じ
  - 幅 1,280 ピクセルで、一覧、ページの移動、上限いっぱいの区切りのない文字と改行を含む住所とメッセージの内容を、横に動かさずに見られる
- [x] **Step 31**（Green、Refactor）: ひな型と `app.css` を直す（`fieldset` と `legend`、`label`、`nav`、`noscript` の「表示する」、`overflow-wrap: anywhere`）
- [x] **Step 32**（Red、Green）: 通しの流れを 1 本の画面の試験にする。得意先が C1 から注文して受注番号を受け取る。スタッフが S2 で出荷日を絞り込み、その受注を開く。花束の構成と花材の名前を直してから開き直すと、本数は注文時、名前は今の名前になる。「過去」に切り替えると、最初の状態の過去の 3 件が新しい順に並ぶ
- [x] **Step 33**: `bouquet:verify` を通し、段階 4 をコミットする（PC の中だけ）

## 段階 5：測定と仕上げ

- [x] **Step 34**: `bouquet:perf` に PD27 の項目 `OrderDeskSpeedPerf`（[Q6](code-generation-decisions.md)）を足す。データは `PerfSeed.insert`（今日以降は 800 件で 16 ページ）
- [x] **Step 35**: `ConcurrentUsePerf.servesEightPeople` のスタッフ 3 人の操作に、S2 を開く、範囲の切り替え、絞り込み、ページの移動、内容を開くを足す（SC14）。一部の入れ替えは、`app.js` が送るのと同じアドレスへの GET として送る。`servesEightPeopleWithMonthProjection` は変えない
- [x] **Step 36**: 過去 5,000 件の測り `PastOrdersSpeedPerf` を足す（SC15、[Q6](code-generation-decisions.md)）
  - 自分の試験用のフォルダーで、`PerfSeed.insert` のあとに、過去の短い受注 5,000 件を JdbcClient の一括の書き込みで入れる
  - 出荷日は、昨日から 365 日前までに散らす
  - 受注番号は `PerfSeed` の続きから配り、最後に配った番号の行も合わせる
  - 必要な花材は、1 件に 1 行
  - `PerfSeed` の量と内訳は変えない
- [x] **Step 37**: `OrderDeskSpeedPerf` を動かし、結果を `apps/bouquet/target/perf` に残す（NFR1.17 から NFR1.20）。項目は PD27 の表のとおりで、どれも 20 回ずつ
  - S2 を開く 4 通り
  - 一部の入れ替え 7 通り
  - JavaScript なし 3 通り
  - 故障と見つからないとき 4 通り

  20 回のうち 19 回以上が 2 秒以内でなければ、止まって伝える
- [x] **Step 38**: `ConcurrentUsePerf` を `-Xmx512m` で 1 分間流す（NFR2.15）。操作ごとに 95% 以上が 2 秒以内で、故障と待ちすぎの失敗が 0 件でなければ、止まって伝える
- [x] **Step 39**: `PastOrdersSpeedPerf` を動かし、過去の 1 ページ目と最後のページを 20 回ずつ測る（NFR2.18）。**20 回のうち 19 回以上が 2 秒以内でなければ、この Step で止まり、測った値と索引の案を添えて依頼者に報告する。** 索引を足すと表の形の番号が変わるので、勝手に足さない
- [x] **Step 40**: S2 の画面の写真を撮り、`apps/bouquet/target/u5-*/` に残す。幅は 1,280 で、撮る状態は次のとおり（NFR9.20 の人の確認に使う）
  - 今日以降、過去
  - 絞り込みで 0 件、受注がない
  - 51 件以上の 1 ページ目と最後のページ
  - 内容（上限いっぱいの入力）、見つからない
  - 一覧を読めない、内容を読めない、入れ替えの失敗
- [x] **Step 41**: 文書を直す
  - `docs/operation/bouquet/` の手順書：S2 の範囲、絞り込み、ページ、内容の使い方、作り直しの文が「受注 7 件」になること、読めないときの番号の探し方。文書の決まり（OKF）の検査も通す
  - 用語集に、機能の設計の「用語集に足す言葉」を足す
  - `docs/log.md` に 1 行足す
  - 機能の設計と非機能の設計：作る中で文を直したところがあれば、「変更の記録」に書く
- [x] **Step 42**: 全体を確かめて、最後の承認に渡す
  - `bouquet:verify` を最初から通す
  - 要件と決まりの対応表を、実際のファイルで確かめる
  - 結果を `code-summary.md` にまとめ、最後の承認で依頼者に見てもらう
  - 統合先へのまとめと push、依頼者のデータのファイルを作り直すかは、そのときに聞く

## ストーリーとの対応

| 受入条件 | U5 で作る範囲 | Step |
| :--- | :--- | :--- |
| AC3.1.1 から AC3.1.4 受注を一覧で見る | 「過去」への切り替え、50 件ずつ、目印の列、0 件でも件数の文、読めないとき | 2 から 5、11 から 14、17、21 から 23、27、32 |
| AC3.2.1 から AC3.2.3 届け日や出荷日で絞り込む | 届け日の読み替え、両方の絞り込み、選べる日、0 件と「絞り込みを解く」 | 2、5、11 から 14、21、23、27、28 |
| AC3.3.1 から AC3.3.3 1 件の内容を見る | 内容、注文時の値と今の名前、「なし」、見つからないとき、読めないとき | 6、7、15、16、24、25、32 |

| 非機能の設計 | Step |
| :--- | :--- |
| PD23 から PD27 | 3、5、11 から 16、28、34、37 |
| SD29 から SD33 | 6、7、11、13、15、20 から 25 |
| SC14、SC15 | 3、11、12、35、36、38、39 |
| RD40 から RD46 | 2 から 5、11、15、17、19、27 から 31 |
| OD12、OD13 | 22 から 24 |
| LC18 から LC20 | 全体。部品の境目の検査は、段階の終わりの `bouquet:verify` で通す |

保存する表と列は、足しも変えもしません。表の形の番号は 6 のままです。

- 足す型（`OrderSearch`、`OrderQuery`、`OrderPage`、`OrderDetail`、`OrderScope.PAST`）は、CT5 と LC18 が求めるもので、保存先の列ではありません
- `OrderSummary` の `channel` と `status`（CT5、BR31.5）も、今の列から作る値で、新しい列ではありません
- 最初の状態の過去の 3 件（NFR13.10）は、今の表に行を足すだけです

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
