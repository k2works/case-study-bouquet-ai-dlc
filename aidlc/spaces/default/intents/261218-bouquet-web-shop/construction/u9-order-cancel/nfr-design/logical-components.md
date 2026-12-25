# 動くものの分け方：U9 キャンセル

非機能の設計を、どのコードが受け持つかを決めます。

- 業務の部品と頼る向きは、[部品の一覧](../../../inception/domain-design/components.md)にあります。
- 受け渡しは、[契約](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT5 と CT6 にあります。
- 技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）にあります。
- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。

[U1 の LC1 から LC5](../../u1-walking-skeleton/nfr-design/logical-components.md) から [U8 の LC24 から LC26](../../u8-phone-order/nfr-design/logical-components.md) までは、そのまま続きます。番号はその続きです。部品どうしの新しい矢印はありません。StaffUI は今までどおり Ordering に頼り、StorefrontUI は Ordering の `cancelOrder` を呼びません（SD53）。

## LC27 U9 で足すものと変えるもの

| まとまり | 足すもの、変えるもの | 受け持つ設計 |
| :--- | :--- | :--- |
| `ordering` の `domain` | 取り消せるかを決める、時計を読まない部品（仮に `Cancellation`）。`OrderRepository` に、条件付きの更新（`cancel`）と、状態と出荷日だけを読む方法（`findState`） | RD65、RD73 |
| `ordering` の `application` | `Ordering.cancelOrder`（`READ_COMMITTED` のひとまとまり）と、その答え（仮に `CancelOutcome`。Cancelled、AlreadyCancelled、TooLate、NotFound。受注番号だけを持ち、内容を持たない）。`OrderDetail` に、取り消した日時と取り消せるか（機能の設計の entities.md） | RD65、Q12 |
| `ordering` の `infrastructure` | `JdbcOrderRepository` の `cancel`（1 つの更新の文）と `findState`。`find` で `cancelled_at` も読む | RD65、SD50 |
| `shared` の `operationlog` | 取り消しの行の 3 つの方法と結果の値、`LogValues.orderNumber` | OD20、OD22、SD54 |
| `staffui` | 取り消しの受け取る部品（仮に `OrderCancelController`。2 つの POST と 2 つの GET）。S2 の組み立て（仮に `OrderDeskScreen`。`OrdersController` から移す）と、内容の読み込みの結果（`DetailReading`）、操作の場所を移す先（`focusTarget`。RD75）。`CancelNotice`。`PhoneOrderNotice` が状態を見ること。`StaffAddresses` に 2 つのアドレス。目印の文字に「取り消し」 | SD50 から SD52、RD66 から RD68、OD20 から OD22 |
| 画面のひな型 | S2 の内容の 3 つの状態（ボタン、理由、取り消した日時）、確認の窓（U3 と同じ作り）、取り消しの知らせの要素、目印の札。`focusTarget` に合う要素にだけ `data-focus-on-load` を付けること（`order-not-found`、`order-detail-failed`、`orders-failed`、内容の取り消しの文、2 つの知らせ） | RD66、RD72、RD75 |
| 全画面用の動きのファイル | 変えない。窓（`data-opens-now`）、送っている間の文（`data-sending`）、知らせの値を除くこと（`data-drop-address-values`）は今の手順のまま | RD66、RD72 |
| 契約の文書 | CT5 の `cancelOrder.outcomes` の `cancelled: OrderDetail` と `alreadyCancelled: OrderDetail` を、どちらも「なし」にする（Code Generation の計画の最初の手順。Q12） | RD65 |
| 試験 | `BreakableOrders` の `CANCEL_BROKEN` と `STATE_BROKEN`、`ComponentBoundaryTest` の決まり（呼び出しとメソッド参照を見る条件）と違反の部品 `CancelCallProbe`、`CancelReferenceProbe`、`PerfSeed` の取り消した受注 100 件、取り消しの速さの測り、`ConcurrentUsePerf` と `PhoneOrderSpeedPerf` の直し、同時の取り消しの試験、0 時の試験、作り直しの試験と `SavedDataSurvivesIT` の直し | PD41、SC21、SD53、RD65、RD69、RD70、RD73、RD74 |

- 変えないもの：表の形と索引（形の番号 6）、`pom.xml` のカバレッジの下限、CT6 の `getDemand`、`placeOrder` の動き、一覧と件数と出庫予定の問い合わせ、全画面用の動きのファイル、`EntryTestApp` の `Probes` の部品の組み立て（`BreakableOrders` のまま）
- 構造の変更（S2 の組み立てを `OrderDeskScreen` に移すこと、`Reading` を `DetailReading` に替えること）は、動きを変えるコミットと分けます（RD74）
- 今の試験のうち、`OrdersController`、`PhoneOrderNotice.Reading`、`OrderDetail` の形、目印の文字を比べているものは、Code Generation の計画で名前を挙げて書き直します

## LC28 失敗が広がる範囲

| 止まるもの | 影響 | 影響を受けないもの |
| :--- | :--- | :--- |
| 取り消しの更新が確定しない | その受注を取り消せない。故障の文と番号を示し、一覧と内容は読み直して示す | 受注の状態（受け付けたまま）、ほかの受注、確定、在庫推移 |
| 取り消したあとに S2 の一覧か内容を読めない | 内容は示せないが、「取り消しは済んでいます」か「取り消していません」を示す | 取り消しの結果（確定済み） |
| 同じ受注の行の押さえを待ちすぎる | 後の取り消しが故障の答えになる（SC21） | 先の取り消し、ほかの受注、確定 |
| 全画面用の動きのファイルが動かない | 窓は開いたまま示され、知らせの値はアドレスに残る。取り消しは働く | 受注、知らせの文 |
| 記録のファイルに書けない | U1 と同じ扱い | 取り消し |

## LC29 みんなで使うもの

| もの | 使う部品 | 守り方 |
| :--- | :--- | :--- |
| `orders` の表 | Ordering だけ | 状態を変えるのは `cancelOrder` の条件付きの更新だけ。取り消しが押さえるのは 1 行だけで、確定が押さえる行と重ならない（SC21） |
| S2 の組み立て（`OrderDeskScreen`） | `OrdersController` と取り消しの受け取る部品 | 状態を持たない。保存先を読むのは Ordering を通してだけ |
| `OperationLog` | すべての部品 | 取り消しの行を書くのは取り消しの受け取る部品だけ（OD20） |
| 全画面用の動きのファイル | スタッフ用と得意先用のすべての画面 | 変えない |

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | 初めて書いた | U9 の非機能の設計 |
| 2026-12-24 | LC27 に、操作の場所を移す先、ひな型の印、2 つ目の違反の部品を足した | 見直し（review-01）の R-01（Major）、R-04。Q13、Q16 |
