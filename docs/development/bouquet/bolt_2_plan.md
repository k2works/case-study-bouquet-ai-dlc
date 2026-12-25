---
type: Plan
title: "Bolt 2 計画 - unit-stock・unit-procurement（確保の判定の検証）"
description: "Bolt 2 の計画。在庫の日ごとのシミュレーションと確保の判定（ADR-0003）を中核に、発注・入荷・在庫推移・廃棄の登録を作る。インサイドアウト。Plan Approval 済み（2026-12-25）。実装・レビュー・ふりかえりを記録済み（人のレビュー待ち）。"
tags: [plan, bolt]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-25T15:00:00Z }
---

# Bolt 2 計画 - unit-stock・unit-procurement（確保の判定の検証）

[リリース計画](./release_plan.md)の Bolt 2。[ガイド（AI-DLC 版）](../../reference/リリース・イテレーション計画ガイド_AI-DLC版.md)第 2 章の承認駆動に従う。**このステップ計画は、人が Plan Approval を行うまでコードを書かない方針だった（2026-12-25 に承認済み）。** ゲート密度は、Bolt 1 のふりかえりの承認（2026-12-25）に従い、**Plan Approval、受入シナリオ、確認必須の操作（スキーマ）、Bolt の終わりのレビュー**に絞る。ただし、確保の判定は HIGH リスクのため、ドメインの設計にもゲートを置く。

## 1. Bolt ゴール

**発注 → 入荷 → 在庫推移の表示**が、画面から DB まで通る。そして、**確保の判定が [ADR-0003](../../adr/bouquet/0003-stock-availability-rule.md) の例 1〜10 を満たす**ことを、ユニットテストとプロパティテストで確かめる。確保を呼ぶ側（unit-order）は Bolt 3 だが、判定そのものは Bolt 2 で、**先に作って検証する**（最大のリスクを早く潰す）。

**確かめたい仮説**（リリース計画 第 6 章）:

- 日ごとのシミュレーションは、実データの規模（NFR-P-03: 30 日、単品の数十ロット）で、速く正しく動くか。
- H2 と PostgreSQL の差（行ロック、日付の演算）は、問題にならないか。
- 同じ単品への同時の確保で、行ロックにより、二重の確保が起きないか（PostgreSQL の並行テスト）。

**スコープ**:

| 含める | 含めない |
| :--- | :--- |
| US-09（在庫推移。単品の指定あり・なし）、US-11（発注）、US-12（入荷。**差異を記録**。論点 3 (b)）、**廃棄の登録**（論点 7 (a)。新規ストーリー、下記 P3） | US-10（不足・廃棄予定の区別表示。Bolt 5）、受注からの確保の呼び出し（Bolt 3）、出荷の消し込み（Bolt 4）、棚卸による**増える方向**の調整（論点 7 の範囲外） |
| 確保・解放・移動の**判定と操作**（ドメインとアプリケーションサービス。画面なし） | 確保を呼ぶ画面・注文の画面 |

**Unit の評価**（リリース計画 第 3・4 章）: unit-stock は大きさ L、リスク HIGH（意図の曖昧さ MED、検証 HIGH）。unit-procurement は MED。スコープは全ステージ、深さ・テスト戦略は **Comprehensive**（変異テスト 80% 以上、並行確保は PostgreSQL）。局面は**中盤＝インサイドアウト**（[開発戦略](./development_strategy.md)）。

## 2. 前提と仮定（要確認）

| # | 内容 | 状態 |
| :--- | :--- | :--- |
| P1 | **入荷の差異（論点 3 (b)）**: 入荷の数量は**実際の受取数量**で登録し、発注の数量との差異を記録する。発注は「入荷済」になる（数量が違っても）。受取が **0 の欠品は範囲外**（入荷の数量は 1 以上。欠品の運用は後の論点）。**発注より多い受取は登録できる**とする。US-12 の受入条件「数量が違う納品は登録されない」を、この決定に合わせて書き直す | **承認済み（2026-12-25）** |
| P2 | **差異で確保が成り立たなくなる場合**: 受取が予定より少なく、受け付け済みの確保が不足に転じても、**入荷の登録は拒否しない**（現実を記録する）。不足は在庫推移に出る。是正（確保の取り消し、届け日変更の依頼）は Bolt 4 以降の運用 | **承認済み（2026-12-25）** |
| P3 | **廃棄の登録（論点 7 (a)）**: 新しいユースケース UC-13「廃棄を登録する」と、ストーリー US-19 を追加する。**ロットを選んで**、数量と**理由**（期限切れ／傷み／棚卸の差異（減る方向）／その他）を登録する。ロットの残りの数量が減り、廃棄の記録が残る。廃棄率の測定の材料になる。GitHub の Issue は、承認後に同期する | **承認済み（2026-12-25）** |
| P4 | **在庫計画の行の作成**: データモデル 第 4 章は「単品が登録されたときに行を作る」だが、unit-catalog に手を入れず、unit-stock が**最初に必要になったときに作る**（なければ作ってからロックする）。unit-catalog への依存を増やさないため。データモデルの記述を直す | **承認済み（2026-12-25）** |
| P5 | **単品の属性の読み取り**: unit-stock・unit-procurement は、unit-catalog の**アプリケーションの契約**（読み取り専用のインターフェース。品質維持日数、購入単位、リードタイム、仕入先）を通して読む。他 Unit のドメインやテーブルを直接触らない | 設計の前提（ADR-0004） |
| P6 | **日付**: 「今日」は `Clock` を注入して決める（テストで固定する）。発注日 = 今日。在庫推移の既定の期間は、今日から 30 日（NFR-P-03） | 設計の前提 |
| P7 | **画面 A-06**: 単品を指定しないとき、すべての単品を表示する（US-09 の条件 3）。URL は `/admin/stock`（全単品）と `/admin/stock/{itemId}`（1 単品）。UI 設計で A-12（`/admin/stock`。フェーズ 2）としていた URL を、**A-06 が先に使う**。A-12 は、Bolt 5 で、不足の区別を足した一覧にする。**不足の強調（色・記号）は US-10 のため Bolt 5**。Bolt 2 は数値と廃棄予定の列まで | **承認済み（2026-12-25）** |
| P8 | 仕入先への連絡（未確定事項 8）は、**連絡内容（単品・数量・入荷予定日）を画面に示すところまで**（US-11 の AI の仮定のとおり）。メールなどの外部連携はしない | 変更なし |
| P9 | **自動発注しない（BR-08）**: 発注は画面の操作でのみ作る。`@Scheduled` やイベントで発注を作るコードが**無いこと**を、ArchUnit で検査する | 設計の前提 |
| P10 | **認証なし・開発環境のみ**（Bolt 1 の P2 を引き継ぐ）。Bolt 3 の前に認証方式（未確定事項 6）の決定が必要 | 継続 |
| P11 | **PostgreSQL の並行テストは Testcontainers**（導入済みの依存。Docker が必要。SchemaSpy で Docker は使用済み）。CI の PostgreSQL サービスでも動かす | 承認済みの依存 |
| P12 | 稼働時間、Biz の担当者（シナリオの検証者）は k2works とする | 変更があれば伝える |

## 3. 成果物とパッケージ

| 区分 | パッケージ・場所 | 備考 |
| :--- | :--- | :--- |
| 在庫のドメイン | `com.example.bouquet.stock.domain.model.itemstock`（単品の在庫計画。集約）、`.lot`、`.reservation`、`.expectedarrival`、`.disposal`、`.simulation`（`StockSimulation` のドメインサービス） | `.domain.model.` に一致させる。日本語名・`package-info.java` |
| 在庫の契約 | `stock.application`（`@Service`）: 入荷予定の登録、在庫の増加、確保・解放・移動、廃棄の登録、在庫推移の取得 | 他の Unit は、ここだけを呼ぶ |
| 発注のドメイン | `com.example.bouquet.procurement.domain.model.purchaseorder`（発注、入荷） | |
| 発注のアプリケーション | `procurement.application`（`@Service`）: 発注の登録、入荷の登録（在庫の契約を同一トランザクションで呼ぶ） | |
| カタログの契約（読み取り） | `catalog.application` に、読み取り専用の問い合わせ（単品の属性）を追加 | P5。Bolt 1 のサービスは変えず、追加のみ |
| アダプター | `stock.adapter.persistence`（MyBatis。`FOR UPDATE` で行ロック）、`stock.adapter.web`（A-06、廃棄の画面）、`procurement.adapter.persistence`、`procurement.adapter.web`（A-07・A-08） | |
| マイグレーション | `db/migration/V2__stock_procurement.sql` | **確認必須**。表と列に `COMMENT ON` |
| テンプレート | `templates/admin/stock/`、`templates/admin/procurement/` | 左サイドナビに「在庫」「発注」を追加 |
| テスト | `src/test/java/.../stock/`、`.../procurement/`、`features/stock/`、`features/procurement/` | ユニット・プロパティ（jqwik）・変異（PIT）・結合（H2、PostgreSQL）・Web 層・BDD |

## 4. 設計（対象スコープ: unit-stock・unit-procurement）

[ドメインモデル](../../design/bouquet/domain-model.md) 3.2・3.5、[データモデル](../../design/bouquet/data-model.md)、[UI 設計](../../design/bouquet/ui_design.md) の、この Bolt の範囲に絞った図。**破線・注記は、`docs/design/` への反映が要る追加**（ステップ 3・4・6 で反映する）。

### 4.1 ドメインモデル図

```plantuml
@startuml
title Bolt 2 のドメインモデル（unit-stock、unit-procurement）

package "stock: 単品の在庫計画（集約）" {
  class "単品の在庫計画\nItemStock" as stock <<集約ルート>> {
    単品ID
    版
    --
    確保する(受注ID, 出荷日, 数量, 品質維持日数)
    確保を解放する(受注ID)
    確保を移す(受注ID, 新しい出荷日)
    入荷予定を登録する(発注ID, 入荷予定日, 数量, 品質維持日数)
    入荷を受け入れる(発注ID, 入荷日, 数量, 品質維持日数)
    廃棄する(ロットID, 数量, 理由)
    在庫推移を求める(期間)
  }
  class "ロット\nLot" as lot <<エンティティ>> {
    ロットID
    入荷日
    品質維持期限
    残りの数量
  }
  class "入荷予定\nExpectedArrival" as ea <<エンティティ>> {
    発注ID
    入荷予定日
    数量
  }
  class "確保\nReservation" as res <<エンティティ>> {
    受注ID
    出荷日
    数量
  }
  class "廃棄\nDisposal" as disposal <<エンティティ>> {
    ロットID
    廃棄日
    数量
    理由
  }
}
class "在庫の日別シミュレーション\nStockSimulation" as sim <<ドメインサービス>> {
  日ごとに使えるロットを集め
  確保を期限の近い順に消費する
}
package "procurement: 発注（集約）" {
  class "発注\nPurchaseOrder" as po <<集約ルート>> {
    発注ID
    単品ID
    仕入先ID
    数量
    発注日
    入荷予定日
    状態
    --
    入荷を登録する(入荷日, 受取数量)
  }
  class "入荷\nArrival" as arrival <<エンティティ>> {
    入荷日
    受取数量
    差異（受取 - 発注）
  }
}
stock *-- "0..*" lot
stock *-- "0..*" ea
stock *-- "0..*" res
stock *-- "0..*" disposal
stock ..> sim
po *-- "0..1" arrival
po ..> stock : 入荷予定の登録\n在庫の増加\n（同一トランザクション）
@enduml
```

追加（設計ドキュメントへ反映）: `Disposal`、`ItemStock.廃棄する`、`Arrival` の受取数量と差異。

### 4.2 状態遷移図（発注）

```plantuml
@startuml
title 発注の状態遷移

[*] --> 発注済 : 発注を登録する\n（購入単位の倍数、リードタイム以上先）
発注済 --> 入荷済 : 入荷を登録する\n（受取数量 1 以上。差異を記録）
入荷済 --> [*]
note right of 入荷済
  入荷は 1 回だけ。
  入荷済の発注は、再び入荷できない。
end note
@enduml
```

### 4.3 ER 図

```plantuml
@startuml
title Bolt 2 の ER 図（V2__stock_procurement.sql）

entity stk_item_stock {
  * item_id : BIGINT <<PK>>
  --
  version : INTEGER
}
entity stk_lot {
  * lot_id : BIGINT <<PK>>
  --
  item_id : BIGINT <<FK>>
  arrival_date : DATE
  expiry_date : DATE
  quantity : INTEGER
}
entity stk_expected_arrival {
  * expected_arrival_id : BIGINT <<PK>>
  --
  item_id : BIGINT <<FK>>
  purchase_order_id : BIGINT <<UK>>
  expected_date : DATE
  quantity : INTEGER
}
entity stk_reservation {
  * order_id : BIGINT <<PK>>
  * item_id : BIGINT <<PK, FK>>
  --
  ship_date : DATE
  quantity : INTEGER
}
entity stk_disposal {
  * disposal_id : BIGINT <<PK>>
  --
  item_id : BIGINT <<FK>>
  lot_id : BIGINT <<FK>>
  disposal_date : DATE
  quantity : INTEGER
  reason : VARCHAR(20)
  note : VARCHAR(300)
}
entity prc_purchase_order {
  * purchase_order_id : BIGINT <<PK>>
  --
  item_id : BIGINT
  supplier_id : BIGINT
  quantity : INTEGER
  ordered_date : DATE
  expected_date : DATE
  status : VARCHAR(20)
  version : INTEGER
}
entity prc_arrival {
  * arrival_id : BIGINT <<PK>>
  --
  purchase_order_id : BIGINT <<FK, UK>>
  arrival_date : DATE
  quantity : INTEGER
  note : VARCHAR(300)
}
stk_item_stock ||--o{ stk_lot
stk_item_stock ||--o{ stk_expected_arrival
stk_item_stock ||--o{ stk_reservation
stk_item_stock ||--o{ stk_disposal
stk_lot ||--o{ stk_disposal
prc_purchase_order ||--o| prc_arrival
note bottom of prc_purchase_order
  Unit をまたぐ列（item_id、supplier_id、purchase_order_id、order_id）に
  外部キーは張らない（ADR-0004）
end note
@enduml
```

追加（データモデルへ反映。**スキーマの承認はステップ 7**）: `stk_disposal`（新規）、`prc_arrival.note`（差異の理由。任意）。`prc_arrival.quantity` は**実際の受取数量**（発注の数量との差異は、表示のとき計算する）。

### 4.4 画面遷移図

```plantuml
@startuml
title Bolt 2 の画面遷移図

state "在庫推移・全単品 (A-06)\n/admin/stock" as all
state "在庫推移・単品 (A-06)\n/admin/stock/{itemId}" as one
state "廃棄の登録 (A-18)\n/admin/stock/{itemId}/disposals/new" as disposal
state "発注一覧・登録 (A-07)\n/admin/purchase-orders" as po
state "入荷登録 (A-08)\n/admin/purchase-orders/{id}/arrival" as arrival

[*] --> all
all --> one : 単品を選ぶ
one --> disposal : 廃棄を登録する
disposal --> one : 登録（PRG）
one --> po : 発注する
po --> po : 登録（PRG）
po --> arrival : 入荷を登録する
arrival --> po : 登録（PRG）
po --> one : 在庫推移を見る
@enduml
```

追加（UI 設計へ反映）: 画面 **A-18 廃棄の登録**、A-06 を全単品でも使うこと（P7）、A-08 の受取数量と差異の表示。左サイドナビに「在庫」「発注」を追加する。

## 5. ステップ計画

状態記号: `[ ]` 未着手、`[-]` 進行中、`[?]` 承認待ち、`[R]` 修正中、`[x]` 完了、`[S]` スキップ。**ゲート（人の検証）は、ステップに（ゲート）と書いたものだけ**。ほかのステップは、AI が自律的に進め、各ステップの終わりに、テストとビルドの成功を確かめてコミットする。

### 計画と設計

- [x] 1. **（ゲート）この計画の Plan Approval。** 前提 P1〜P4・P7 の判断（要確認の 5 件）を確認する（2026-12-25、k2works が 5 件とも案どおり承認。P5・P6・P8〜P12 は異論なし）
- [x] 2. 要件の更新を起案する: US-12 の受入条件を P1・P2 に合わせて書き直し、UC-13・US-19（廃棄の登録）を追加する（[ユーザーストーリー](../../requirements/bouquet/user_story.md)、[システムユースケース](../../requirements/bouquet/system_usecase.md)、[Unit 定義](../../requirements/bouquet/unit_definition.md) のトレーサビリティ）。GitHub の Issue は、同期を指示された後に更新する
- [x] 3. 設計ドキュメントを更新する: [ドメインモデル](../../design/bouquet/domain-model.md)（`Disposal`、受取数量と差異、P4 の行の作成）、[データモデル](../../design/bouquet/data-model.md)（`stk_disposal`、`prc_arrival.note`、P4）、[UI 設計](../../design/bouquet/ui_design.md)（A-18、A-06 の URL、サイドナビ）。更新後、`validating-design` を実行する
- [x] 4. **（ゲート）受入シナリオの承認。**（2026-12-25、k2works が承認。`@wip` 付きの 5 本、計 37 シナリオ。分納はシナリオに入れない＝範囲外のまま） 日本語 Gherkin を起案する: `features/stock/在庫推移.feature`（US-09 の 5 条件）、`features/procurement/発注.feature`（US-11 の 5 条件）、`入荷.feature`（US-12 の書き直した条件）、`features/stock/廃棄.feature`（US-19）、`features/stock/確保の判定.feature`（ADR-0003 の例 1〜10。確保を直接呼ぶ。画面なし）。`@wip` を付けて起案する

### unit-stock の内側（インサイドアウト。ドメインから）

- [x] 5. **（ゲート）確保の判定のドメインの設計。**（2026-12-25、k2works が D1〜D4 を案どおり承認。第 9 章） `StockSimulation` の入出力と、`ItemStock` の操作を、例 1〜10 と照らして確認する（HIGH リスクのため）。ADR-0003 の確認 1〜3 の解釈（期限の日まで使える、入荷予定を数える、期限の近い順）を、テストの名前に書く
- [x] 6. ドメインを TDD で実装する（stock のドメイン。ユニット 35 件 + プロパティ 4 件が成功。発注のドメインはステップ 12）（Red→Green→Refactor）。(a) `StockSimulation`（日別の在庫予定数・廃棄予定・不足の日）、(b) 例 1〜10 のユニットテスト（正本）、(c) `ItemStock` の確保・解放・移動・入荷予定・入荷・廃棄（不変条件: 計画が成り立つ、期限は入荷時に確定、残数は 0 以上）、(d) jqwik のプロパティ（受け付けた確保の計画は、どの日も満たせる／解放しても成り立つ／確保の順序によらず判定が同じ）
- [x] 7. **（ゲート・確認必須）スキーマ案 `V2__stock_procurement.sql` の承認。**（2026-12-25、k2works が承認。H2・PostgreSQL 18 で検査済み。配置済み） 案を提示する（スクラッチパッドに書き、H2 と PostgreSQL の両方で検査してから見せる）。承認後に配置する
- [x] 8. 永続化: MyBatis のリポジトリ（`ItemStock` の読み込み・保存、`SELECT ... FOR UPDATE`、複数単品の昇順ロック）。`@MybatisTest` で、保存→復元、一意・外部キー・CHECK 違反、行の作成（P4）を確かめる
- [x] 9. アプリケーションサービス（stock の契約）: 入荷予定の登録、在庫の増加、確保・解放・移動（複数単品は ID の昇順にロック。全部確保できなければ全部取り消す）、廃棄の登録、在庫推移の取得。カタログの契約（P5）から品質維持日数を読む。**同一トランザクション**で動くことを結合テストで確かめる
- [x] 10. **並行テスト（PostgreSQL、Testcontainers）**: 同じ単品に同時に確保して、合計が在庫を超えないこと。複数単品の確保でデッドロックしないこと。H2 でも、可能な範囲で同じテストを通し、差を記録する（結果: 同じ 4 シナリオが H2・PostgreSQL 18 の両方で成功。差は観測されなかった。16 スレッドで、同じ単品の確保・逆順の複数単品・不足時の全部取り消し・初めての単品の行作成を確かめた）
- [x] 11. 性能の確認（NFR-P-03）: 30 日・単品あたり数十ロット・数百の確保で、在庫推移と確保の判定の時間を測り、結果を記録する（結果: 40 ロット・400 の確保・30 日で、DB（H2）を含む実経路を 30 回測り、在庫推移 p95 = 5 ms（最大 21 ms）、確保の判定 p95 = 9 ms（最大 14 ms）。基準は p95 で 2 秒以内。`StockPerformanceTest`、`@Tag("performance")`）

### unit-procurement と画面

- [x] 12. 発注のドメインを TDD で実装する: 購入単位の倍数（BR-07）、入荷予定日 ≥ 発注日 + リードタイム、仕入先は単品の仕入先、状態遷移、入荷は 1 回、受取数量と差異。永続化（`V2`）とアプリケーションサービス（発注の登録 = 在庫の入荷予定の登録、入荷の登録 = 在庫の増加。同一トランザクション。失敗時は両方戻る）
- [x] 13. 画面（Web 層テストから）: A-07 発注一覧・登録（仕入先に伝える内容を示す。P8）、A-08 入荷登録（受取数量・差異の表示）、A-06 在庫推移（全単品・単品。P7）、A-18 廃棄の登録。左サイドナビに追加。誤りは同じ画面に、入力を保持して示す（Bolt 1 と同じ方針）
- [x] 14. BDD のステップ定義（薄く）。`@wip` を外し、すべてのシナリオを通す（画面から DB まで）。例 1〜10 のシナリオは、確保の契約を直接呼ぶ

### 検証と仕上げ

- [x] 15. ArchUnit を更新する: stock・procurement のドメインがアダプターに依存しない、Unit をまたぐ依存は application の契約だけ（DAG: catalog → stock → procurement。逆行しない）、自動発注のコードが無い（`@Scheduled` を使わない。P9）
- [x] 16. 変異テスト（PIT）を stock・procurement のドメインに実行し、変異スコア **80% 以上**にする。生き残った変異は、テストを足すか、理由を記録する（結果: 対象を各 Unit の domain に絞り、144 件を生成し 124 件を検出、変異スコア 86%、行カバレッジ 93%。生き残った 20 件の内訳は `build/reports/pitest/` の HTML にある。個別の対応は Bolt の終わりのレビューで要否を判断する）
- [x] 17. `./gradlew build jigReports schemaspy` を実行し、JIG の認識（日本語名・用語集・入出力）と ER 図（`stk_`・`prc_` の表の説明）を確かめる。CI に、PostgreSQL の並行テストと PIT を足す（既存のワークフローへの追加。**push の後に実行を確かめる**）（実施: ローカルで build・jigReports・schemaspy 成功。ER 図に `stk_`・`prc_` の 7 表と説明、JIG の用語集に在庫の日本語名。CI は PIT の手順を追加。並行テストは `build` に含まれる。**CI の実行は push 後に確かめる = 未確認**）
- [x] 18. 検証: ビルド、JaCoCo（ドメイン 90% 以上）、画面の手動確認（発注 → 入荷 → 在庫推移 → 廃棄）。**（ゲート）Bolt の終わりのレビュー**（`developing-review`。結果を `docs/review/bouquet/` に記録）
  - 検証の実施結果（2026-12-25）: ビルド成功。JaCoCo のドメイン行カバレッジは catalog 97.2%、stock 93.5%、procurement 100%（すべて 90% 以上）。実アプリ（開発環境）で、発注（購入単位の倍数・リードタイムの違反を拒否）→ 入荷（受取 18、差異 -2）→ 在庫推移（入荷予定日に 20、廃棄後に残り 15）→ 廃棄（理由「その他」で説明なしは拒否）を確認した。
  - Bolt の終わりのレビュー（2026-12-25、`docs/review/bouquet/bolt_2_review_20261225.md`）: 高 6 件。k2works が提案どおりの対応を承認した。
    - 対応済み（Bolt 2 内）: H1 廃棄理由を未選択から始める、H2 発注画面の単品の選択肢に購入単位・リードタイム・最短の入荷予定日を添える、H5 在庫の拒否を契約の例外 `StockService.StockViolation` で返し、発注側で自 Unit の違反に変換する、H6 解放・入荷が他の受注・入荷予定を巻き込まないテストを追加（変異スコア 86% → 90%）。
    - Bolt 3 の前提（ステップ 20 で扱う）: H3 在庫の契約をドメインの型のない DTO だけにする（`ItemProjection` の `Projection`、`stockOf` の `ItemStock`）、H4 受注 Unit 用の依存の規則を最初に用意する。
    - 未決（人の判断待ち）: スキーマ変更（`stk_item_stock.version` の扱い、`stk_disposal` の `(item_id)` 索引）、画面の改善（不足の一覧、入荷待ちの先頭表示など）、取り消し・入荷予定日の変更・分割納品のストーリー化。これらはレビューの中・低の指摘とあわせてふりかえりに記録する。

### ふりかえり

- [x] 19. 仮説の検証結果（性能、H2 と PostgreSQL の差、並行の確保）と、ゲート密度の実績を記録する
- [x] 20. リリース計画・Bolt 3 の前提を更新する（認証方式の決定、確保の契約の最終形、`validating-design` の軸 C）
- [x] 21. ドキュメント同期: `docs/development/bouquet/index.md`、`release_plan.md`、`log.md`、`okf:check`

## 6. 完了条件（DoD）

リリース計画の Bolt 2 の完了条件に加えて、次を満たす。

- [x] 確保の判定が ADR-0003 の例 1〜10 をすべて満たす（ユニットテストが正本）。プロパティテストが通る
- [x] 発注 → 入荷 → 在庫推移の表示が、画面から DB まで通る（BDD）。差異と廃棄が記録される
- [x] 確保の並行テストが PostgreSQL で通る。ロックの順序でデッドロックしない
- [x] 性能の測定結果が記録され、NFR-P-03 を満たす（満たさなければ、設計の見直しの論点にする）
- [x] ドメインの変異スコアが 80% 以上（実績 90%）、ArchUnit が通る（DAG の逆行・自動発注なし）
- [x] `./gradlew build jigReports schemaspy` が成功し、解析の失敗がない
- [x] 要件・設計ドキュメントが、決定（論点 3・7、P1〜P4・P7）と一致している
- [x] 画面は認証なしであり、公開環境に出していない（P10。デモ環境には Bolt 2 を反映していない）

実績は第 10 章。CI の実行（PostgreSQL の並行テスト・PIT）だけは、push の後に確かめる。

## 7. リスク

| リスク | 影響 | 対応 |
| :--- | :--- | :--- |
| シミュレーションの計算量が増える（全期間を流す） | 注文の応答が遅くなる | ステップ 11 で測る。遅ければ、評価の期間の打ち切り、ロットの集約などを設計の論点にする |
| H2 と PostgreSQL で、行ロックの挙動が違う | 並行のバグを見逃す | 並行テストは PostgreSQL（ステップ 10）。H2 は補助 |
| 入荷の差異で、受け付け済みの確保が不足に転じる（P2） | 届け日厳守に反する | 拒否しない・記録する・不足を見えるようにする。運用の是正は後の Bolt。実績でトレードオフを見直す（ADR-0003 の影響） |
| ステップ 6 が大きい（HIGH リスクの中核） | 1 ステップが長い | (a)〜(d) をサブステップとして、小さくコミットする。ゲート（ステップ 5）で設計を先に固める |
| 要件の更新（US-12・US-19）が、ほかのドキュメントとずれる | 後で矛盾する | ステップ 2・3 の後に `validating-design` を実行する |
| PIT の実行時間・CI の時間 | CI が遅くなる | PIT は、stock・procurement のドメインに絞る。CI では、変更があるときだけ実行する案も検討する |

## 8. 人の判断が必要な点（Plan Approval で）

1. **P1**（差異は受取数量で登録し、記録する。欠品の 0 は範囲外。多い受取は可）
2. **P2**（差異で確保が不足に転じても、入荷を拒否しない）
3. **P3**（廃棄の登録: UC-13・US-19 の追加。理由の選択肢とロットを選ぶ方式）
4. **P4**（在庫計画の行は、必要になったときに作る）
5. **P7**（A-06 を全単品でも使い、A-12 は Bolt 5 で不足の区別を足す）
6. そのほか、P5・P6・P8〜P12 に異論があれば。

## 9. ステップ 5: 確保の判定のドメイン設計案（承認済み 2026-12-25）

HIGH リスクのため、実装の前に、入出力と操作を、ADR-0003 の例 1〜10 と照らして確認する（ゲート）。

### 9.1 `StockSimulation`（ドメインサービス。ステートレス）

| 項目 | 内容 |
| :--- | :--- |
| 入力 | `List<LotSnapshot>`（入荷日、期限、残りの数量）、`List<ExpectedArrivalSnapshot>`（入荷予定日、数量、**期限**）、`List<ReservationSnapshot>`（出荷日、数量）、`LocalDate from`、`LocalDate to` |
| 出力 | `Projection`: 日ごとの `DayProjection(date, projectedQuantity, arrivalQuantity, reservedQuantity, expiringQuantity)` と、`shortageDates`（不足の日。空なら成り立つ） |
| 振る舞い | 日付 `from`〜`to` を 1 日ずつ進める。日 t に、入荷日 ≤ t ≤ 期限のロット（入荷予定は入荷予定日から 1 つのロットとして数える。確認 2）を集め、t が出荷日の確保の合計を、**期限の近い順**に消費する（確認 3）。使えるロットの合計が足りない日は不足（その日の消費は、あるだけ）。t の翌日に、期限が t のロットの残りを廃棄予定にする |
| 状態 | 日をまたいで、ロットの残りの数量を持ち回る（入力は変更しない。内部で複製する） |
| 計算量 | 日数 × 使えるロット数（NFR-P-03: 30 日・数十ロットで、桁違いに余裕がある） |
| 期限の数え方（確認 1） | 期限の日まで使える。`ExpiryDate = 入荷日 + 品質維持日数`。翌日から使えない（例 3・4） |

### 9.2 `ItemStock`（集約ルート。単品ごと）の操作

| 操作 | 入力 | 出力・効果 |
| :--- | :--- | :--- |
| `reserve` | 受注 ID、出荷日、数量 | 既存の確保に加えて全期間を `StockSimulation` で流し、**不足の日がなければ**確保を追加して `Accepted`。あれば `Rejected(最初の不足の日)` で、状態は変えない（例 1〜6） |
| `release` | 受注 ID | 確保を取り除く（なければ何もしない） |
| `move` | 受注 ID、新しい出荷日 | 自分の確保を除いてから `reserve` と同じ判定。失敗なら元のまま（例 10） |
| `registerExpectedArrival` | 発注 ID、入荷予定日、数量、品質維持日数 | 入荷予定を追加（期限 = 入荷予定日 + 品質維持日数） |
| `receive` | 発注 ID、入荷日、受取数量、品質維持日数 | 入荷予定を取り除き、ロットを追加する。**不足に転じても拒否しない**（P2） |
| `dispose` | ロット ID、数量、理由、説明、日 | 数量 1 以上・残り以下・理由必須（「その他」は説明）。ロットの残りを減らし、廃棄を記録する。**不足に転じても拒否しない**（P2） |
| `project` | 期間 | `StockSimulation` の結果（保存しない） |

「今日」は `Clock` を注入する。シミュレーションの開始日は今日。**出荷日が今日より前の確保**は、今日の確保として数える（過ぎた出荷の救済は論点 10。Bolt 4）。

### 9.3 例 1〜10 との照合（設計の机上確認）

| 例 | 操作 | 判定の根拠（設計のどこで決まるか） |
| :--- | :--- | :--- |
| 1・2 | `reserve` 10 / 11 | 06-02 に使えるロット = 10。確保 10 は不足なし、11 は不足 |
| 3・4 | `reserve`（06-04 / 06-05） | 期限 = 06-04（入荷 06-01 + 3）。06-04 は使える、06-05 は使えない（ロットが範囲外） |
| 5 | 既存 6 + 要求 5 | 同じ日の確保の合計 11 > 10 |
| 6 | 既存 06-04 に 8、要求 06-02 に 3 | 06-02 に 3 を引くと 06-04 に残り 7 < 8。**判定は要求の日だけでなく、全期間を流す** |
| 7 | 入荷予定 06-03 に 10 | 入荷予定を、入荷予定日から 1 ロットとして数える（確認 2 の承認どおり）。可 |
| 8 | 06-01 に 10、06-02 に 5、06-05 に 5 | 06-05 に使えるのは 06-02 のロット（期限 06-05）だけ。5 を確保できる。期限の近い順 |
| 9 | 06-02 に確保 4。06-05 の廃棄予定 | 06-04 が期限で、残り 10 − 4 = 6。確保した 4 は含まない |
| 10 | 06-02 の確保 4 を 06-04 に移す | 自分の確保を除いてから判定する。二重に数えない。可 |

### 9.4 設計の判断が要る点（承認でお願いします）

| # | 内容 | 案 |
| :--- | :--- | :--- |
| D1 | **入荷予定の期限をどこで決めるか**。データモデルの `stk_expected_arrival` には期限の列がない。品質維持日数は、のちに単品で更新される | 入荷予定に**登録時の品質維持日数（`shelf_life_days`）の列を足す**（ロットの期限が入荷時に確定するのと同じ考え方）。V2 のスキーマ案（ステップ 7）に含める |
| D2 | `reserve` の結果の型 | `Accepted` / `Rejected(最初の不足の日)`（例外にしない。拒否は通常の結果） |
| D3 | 消費の順序が同じ期限のとき | ロット ID の昇順（決定的にする。テストを安定させる） |
| D4 | 確保の数量・日の検証 | 数量は 1 以上、出荷日は今日以降（`Clock`）。範囲外はドメインの検証違反 |

## 10. ふりかえり（ステップ 19。2026-12-25）

ふりかえりの内容は AI の起案です。ガードレール候補の反映と、中・低の指摘の扱いは、人の判断を待ちます。

### 仮説の検証結果

| 仮説 | 結果 | 根拠 |
| :--- | :--- | :--- |
| 日ごとのシミュレーションは、実データで速く正しく動くか | **正しく動く。速さは基準に十分な余裕がある。ただし、データは合成で、実データでは未検証** | 確保の判定は ADR-0003 の例 1〜10 を満たし、jqwik の性質テストも通った。性能は、40 ロット・400 確保・30 日で、在庫推移 p95 = 5 ms、確保の判定 p95 = 9 ms（基準 NFR-P-03 は 2 秒）。履歴（数量 0 のロット、過去の廃棄）が増えると、ロックのたびに全履歴を読むので処理時間が延びる（レビュー M3）。実データで測り直す |
| H2 と PostgreSQL の差は問題にならないか | **観測された差はなかった** | `V2__stock_procurement.sql` は両方で適用できた。並行テスト（16 スレッド。同じ単品の確保、逆順の複数単品、不足時の全部取り消し、初めての単品の行作成）は、H2・PostgreSQL 18 とも 4 件ずつ成功した。`INSERT ... ON CONFLICT DO NOTHING` と `SELECT ... FOR UPDATE` は H2（PostgreSQL 互換モード）でも動く。ただし、H2 は単一プロセスなので、並行の本番相当の検証は PostgreSQL で行う方針は変えない |
| 確保の並行は守れるか | **守れた** | 単品 ID の昇順にロックし、全部足りるときだけ保存する。デッドロックは起きず、全部成功か全部失敗になった。確保は、在庫を超えて受け付けなかった |
| 変更に強いテストか | **おおむね強い。要素 1 件の fixture に弱点があった** | 変異スコア 86%（レビュー後 90%）。生き残りの中心は、`release`・`receive` の `removeIf` の述語を `true` にする変異で、fixture が 1 件のため検出できなかった（H6 で対応） |

### ゲート密度の実績

| 項目 | 値 |
| :--- | :--- |
| 人のゲート | 5 回（Plan Approval、受入シナリオの承認、確保の判定のドメイン設計、スキーマ、Bolt の終わりのレビュー）。Bolt 1 で提案した絞り方を適用した |
| 判断 | 現在の密度で足りた。間のステップは、テストと `build` の成功を確かめて自律的に進められた |
| 人のゲートでしか見つからなかったもの | 画面の業務上の誤り 2 件（廃棄理由の初期値、発注に必要な情報が出ない）。機械の検査では見つからなかった |
| 所要 | 1 日（2026-12-25）。稼働時間は未計測 |
| テスト | 300 件、すべて成功（ユニット、jqwik、結合、Web 層、ArchUnit、並行、性能、BDD 39 シナリオ） |
| カバレッジ | ドメイン行 catalog 97.2%、stock 93.5%、procurement 100%（目標は 90% 以上） |
| 変更量 | `33d097b` から 23 コミット、アプリ 99 ファイル |
| 手戻り | 7 件: (1) テスト用の fixture の期限切れで確保が拒否された（性能テストの品質維持日数）、(2) 今日の固定値と入荷予定日の食い違い（発注画面のテスト）、(3) 契約に足したメソッドを、テストのメモリ実装が持っていなかった、(4) シナリオスコープの共有状態をプロキシ越しにフィールドで読んで失敗、(5) ArchUnit の「アプリケーションの層のトップレベルはサービス」に、新しい例外が反した、(6) 画面が `catalog.domain` の型を使い ArchUnit に反した、(7) 在庫の拒否が発注の画面で 500 になる（レビューで発見） |

### 学び（ガードレール候補）

人の了承後に、`CLAUDE.md`・`PROJECT.md`・スキルへ反映する。

- **他の Unit へ渡す型（DTO・例外）は、契約（`*Service`）の入れ子にする。** ArchUnit は、アプリケーションの層のトップレベルのクラスをサービスに限る。他の Unit が `domain` の型を直接受け取らないようにする。
- **画面の選択欄の初期値は「未選択」にする。** 業務上の誤りに気づけない初期値（例: 理由の既定値）を置かない。MockMvc の POST を直接送る受入シナリオでは、画面の初期値の誤りは見つからない。フォームの GET を確かめるテストを足す。
- **Cucumber のシナリオスコープの共有状態は、フィールドを直接読み書きせず、アクセサを通す**（Spring のプロキシ越しになる）。
- **テストの fixture は、コレクションの操作では 2 件以上にする。** 1 件では、「全部消す」変異を検出できない。
- **テストと実装を続けて書いたときは、実装を戻して Red を確かめる。**
- 手動確認で `curl` を使うときは、日本語を `--data-urlencode` で送る（Git Bash の既定の文字コードが原因で、400 になる）。

### 未決・次に回すもの（人の判断待ち）

| 項目 | 内容 |
| :--- | :--- |
| スキーマ変更 | `stk_item_stock.version`（楽観ロックの実態がない）の扱い、`stk_disposal` の `(item_id)` 索引（M1・M2） |
| 画面の改善 | 不足がある単品の一覧、入荷待ちを先に並べる表示、不足の行から発注へのリンクなど（M7・M8） |
| 次のリリースの候補 | 発注の取り消し、入荷予定日の変更、分割納品（利用者の指摘。入荷は 1 回という決定 9 の見直しを含む） |
| 公開 | 画面は認証なし・開発環境のみ（P10）。デモ環境（Heroku）には Bolt 2 を反映していない |
