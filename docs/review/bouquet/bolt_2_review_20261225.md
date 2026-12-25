---
type: Review
title: "レビュー結果 - Bolt 2（unit-stock・unit-procurement）の開発成果物（2026-12-25）"
description: "Bolt 2 で作った在庫（stock）・発注（procurement）のコード、スキーマ、テスト、画面を XP エージェント 5 名で並列レビューした統合レポート。高重要度 6 件と対応方針の提案を含む。"
tags: [review, development, bolt-2, stock, procurement]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-25T07:00:00Z }
---

# レビュー結果 - Bolt 2（unit-stock・unit-procurement）

## レビュー対象

- 在庫・発注のコード: `apps/bouquet/src/main/java/com/example/bouquet/{stock,procurement}/**` と、カタログの読み取りの契約（`ItemInfo`・`SupplierInfo`）
- スキーマ: `V2__stock_procurement.sql`（7 表）
- テスト: ユニット、jqwik、結合、並行（H2・PostgreSQL）、性能、Web 層、BDD（5 機能 39 シナリオ）、ArchUnit、PIT
- 画面: 在庫推移（A-06）、廃棄の登録（A-18）、発注の一覧・登録（A-07）、入荷の登録（A-08）
- 計画: [Bolt 2 計画](../../development/bouquet/bolt_2_plan.md)

レビューは xp-programmer、xp-tester、xp-architect、xp-technical-writer、xp-user-representative の 5 名が並列に実施しました。これは AI によるレビューであり、人のレビューではありません。いずれも読み取り専用で、コードは変更していません。利用者視点のレビューは、アプリを起動せずテンプレートとソースの読みで行いました。

## 総合評価

設計は ADR-0003・0004 に沿っています。確保の判定を集約に寄せて「拒否のときは状態を変えない」を形にしたこと、単品 ID の昇順ロック、拒否を例外にしない戻り値、自動発注をしないことの ArchUnit による守りは、5 名とも評価しました。テストの形も健全で、ADR-0003 の例 1〜10 と 1 対 1 に対応しています。

弱点は 3 つです。第 1 に、**画面が業務の誤りを防ぎきれていません**（廃棄理由の初期値、発注時に必要な情報が出ない）。第 2 に、**在庫の契約がドメインの型を外へ出しており、Bolt 3 の受注 Unit が使い始めると依存の規則と衝突します**。第 3 に、**fixture が要素 1 件のとき、コレクション操作の誤りをテストが検出しません**。

## 改善提案（重要度順）

対応方針は、AI の提案です。決定は人が行います（修正する / 許容する / 保留する）。

### 高

| # | 提案 | 箇所 | 指摘元 | 理由 | 対応方針（提案） |
| :-- | :-- | :-- | :-- | :-- | :-- |
| H1 | 廃棄理由の選択欄に「選択してください」を置き、未選択を初期値にする。ラベルに（必須）を付ける | `disposal-form.html:30-33` | 利用者、ドキュメント | 初期値「期限切れ」がそのまま送信され、傷みで捨てた分が期限切れとして登録される。受入条件 AC-4（理由を選ばなければ登録されない）を画面で満たせず、廃棄率の分析が狂う | 修正する（Bolt 2 内） |
| H2 | 発注画面で単品を選んだら、購入単位とリードタイム、最短の入荷予定日を示す（または入荷予定日の初期値を最短日にする） | `purchase-orders.html` | 利用者 | 担当者が覚えていないと「倍数でない」「日付が早すぎる」の拒否を繰り返す | 修正する（Bolt 2 内）。ただし画面の動的な出し分けは範囲が広がるので、まず最短日の初期値と、単品名の横の「購入単位 N・リードタイム M 日」の表示にとどめる |
| H3 | `StockService` の契約を record（DTO）だけにする。`ItemProjection` が持つ `Projection` と、`stockOf` が返す `ItemStock` を外へ出さない | `StockService.java:50, 142` | アーキテクト | procurement への規則は `stock.domain..` への依存を禁じている。Bolt 3 の受注 Unit が確保の契約を使うと違反になる | 修正する。Bolt 3 の前（ステップ 20 の「確保の契約の最終形」と合わせる） |
| H4 | 受注 Unit を依存 DAG に加え、「stock・procurement は ordering に依存しない」規則を先に用意する | `ArchitectureTest.java:105-124` | アーキテクト | 境界を先に守らせる | Bolt 3 の最初のステップで行う（保留） |
| H5 | 在庫側の `DomainViolation` が、procurement の画面で 500 になる経路をなくす。`ProcurementService` で自 Unit の例外に変換して契約の例外を明示する | `ProcurementService.java:193, 203`、`AdminPurchaseOrderController.java:88`、`AdminArrivalController.java:204` | プログラマー | 画面が捕まえるのは procurement の `DomainViolation` だけ。在庫側の違反は利用者に 500 を見せる | 修正する（Bolt 2 内）。共有カーネルは作らず、変換を選ぶ（ADR-0004 の Unit 独立と整合する） |
| H6 | `release` と `receive` が他の受注・入荷予定を巻き込まないことを検証するテストを足す | `ItemStock.java:80, 113`、`ItemStockTest:110-116, 141`、`ItemStockPropertyTest:77-90` | テスター | PIT で `removeIf` の述語を `true` にする変異が生き残る。「1 件を解放すると他の確保まで消える」バグをテストが見逃す | 修正する（Bolt 2 内）。確保 2 件・入荷予定 2 件のケースと、性質テストに「件数がちょうど 1 減る」を追加 |

### 中

| # | 提案 | 箇所 | 指摘元 | 理由 |
| :-- | :-- | :-- | :-- | :-- |
| M1 | `stk_item_stock.version` を、コメントを実態に合わせるか列ごと削除する。排他は `FOR UPDATE` が担い、version は比較されていない | `V2:2-5`、`MyBatisItemStockRepository.java:317`、`ItemStock` | アーキテクト、プログラマー | 「楽観ロック」のコメントと実装がずれ、procurement の本当の楽観ロックと誤解を招く。スキーマ変更なので人の承認が必要 |
| M2 | `stk_disposal` に `(item_id)` の索引を足す | `V2:132-136` | アーキテクト | `selectDisposals` は `item_id` で検索する。PostgreSQL は外部キーに索引を自動では作らない。スキーマ変更なので人の承認が必要 |
| M3 | ロック時に読む範囲を絞る（判定に使うのは `expiry_date >= today` のロット）。履歴の増加で処理時間が延びる | `MyBatisItemStockRepository.java:304-307`、`StockService.java:149` | アーキテクト | 現時点の性能は基準内。Bolt 3 以降のデータ量で再評価する |
| M4 | `note` の長さ（200 字）をドメインで検査し、画面にも `maxlength` を付ける | `V2:50, 79`、`Disposal.java`、`PurchaseOrder.java:99` | プログラマー | 超過すると DB の例外で 500 になる。不変条件はドメインで守る |
| M5 | `FormSupport`（3 Unit）と `DomainViolation` の重複を整理する | 各 Unit の `FormSupport`・`DomainViolation`、`AdminDisposalController:314-328` | プログラマー、ドキュメント | 知識の重複。ただし共有カーネルは ADR-0004 の Unit 独立と衝突するので、整理の方針を ADR で決める |
| M6 | `update` を、実態の「入荷を記録する」に合わせて名前を直す、または入荷の挿入を分ける | `MyBatisPurchaseOrderRepository.java:153-160` | プログラマー | 名前と動作がずれている |
| M7 | 在庫の画面に「不足がある単品と最初の不足日」の一覧を上に置く。不足の行から発注へのリンクを付ける | `stock.html` | 利用者 | 全単品の表が縦に並び、不足を探す手間がかかる。気づいてから発注するまでを一続きにしたい |
| M8 | 発注の一覧は入荷待ちを先に並べる（または入荷待ちだけを表示する） | `purchase-orders.html` | 利用者 | 入荷済の発注に入荷待ちが埋もれる |
| M9 | ロット 2 件で 2 件目を廃棄するケース、ロットの全量の廃棄、過去日への `move` の拒否、重複した入荷予定の登録の拒否を、テストで足す | `ItemStock.java:183-189, 85, 105`、`Lot.java:43` | テスター | PIT で生き残った変異（`indexOfLot`・`requireNotPast`・境界）と未実行の分岐 |
| M10 | 入荷の原子性を、JUnit の結合テストでも検証する（在庫側のドメイン例外でも発注が戻ること） | `ProcurementServiceTest` | テスター | 現状は BDD の 1 シナリオ（DB 制約による注入）だけ。`ProcurementServiceTest` は `@Transactional` が付いており、ロールバックを検証できない |
| M11 | 計画のフロントマター（`status: draft`、「Plan Approval の前の初稿」）を、承認済みの実態に合わせる | `bolt_2_plan.md:4,6` | ドキュメント | 陳腐化している |
| M12 | `StockSimulation.simulate` の Javadoc に要約の 1 文を足す | `StockSimulation.java:19-22` | ドキュメント | JIG の用語集にこのメソッドだけ英名で出る |
| M13 | BDD の「在庫推移は 1 秒以内」の書き方を、実態（サービスの呼び出し・単発の計測）に合わせるか、画面を通す。性能の基準（p95 2 秒、NFR-P-03）との食い違いも揃える | `在庫推移.feature:57`、`StockPerformanceTest` | テスター | ウォームアップ前の値を含み、CI で揺れる余地がある |

### 低

| # | 提案 | 箇所 | 指摘元 |
| :-- | :-- | :-- | :-- |
| L1 | 差異があるとき、入荷の備考の入力を促す（必須にはしない） | `arrival-form.html` | 利用者 |
| L2 | 品質維持期限を過ぎたロットに「期限切れ」の印を付ける | `disposal-form.html` | 利用者 |
| L3 | 列見出し「発注」を「発注 No.」にする（仕入先との間で通じる番号か確認する） | `purchase-orders.html:13` | 利用者、ドキュメント |
| L4 | 日付の入力を、日付を選べる形にする | 各フォーム | 利用者 |
| L5 | 文言を統一する（「選択してください」と「選んでください」、「必須です」と「入力してください」） | `Disposal.java:24, 30`、`Lot.java:53` ほか | ドキュメント |
| L6 | feature の開発者向け注記を `#` のコメントに移す。単品「A」を業務名にする | `確保の判定.feature:4,7` | ドキュメント |
| L7 | `package-info` の「Bolt 2 では認証なし」は期限付きの事実なので、計画（P10）に置きコードからは外す | 各 `adapter/web/package-info.java` | ドキュメント |
| L8 | `simulate(..., to = null)` のフラグ引数を 2 つのメソッドに分ける。`reserve` と `move` の共通部を抽出する。重複した単品の扱いを揃える | `ItemStock.java`、`StockService.java:456-468` | プログラマー |
| L9 | `projectionOf` を単品名のためだけに呼ぶのをやめ、整理する | `AdminDisposalController.java:79, 303` | プログラマー、ドキュメント |
| L10 | `Lot`・`Disposal`・`Reservation` の `@Entity`（同一性は ID）と record（値の等価）の食い違いを解消する | 各 record | プログラマー |
| L11 | `CatalogService` の完全修飾名と import の順序を直す | `CatalogService.java:275-276` | プログラマー |
| L12 | 発注の二重の保護（`FOR UPDATE` と version）のどちらを正とするかを一文で残す | `ProcurementService.java:242-246` | アーキテクト |
| L13 | 並行テストの「初めての単品」で、在庫の行がちょうど 1 行だけ作られたことも検証する | `ConcurrentReservationScenarios:164` | テスター |

## 矛盾事項と、レビューが示した判断点

| # | 視点 A | 視点 B | 論点 | 推奨判断 |
| :-- | :-- | :-- | :-- | :-- |
| 1 | プログラマー: `FormSupport`・`DomainViolation` を共有に寄せる（DRY） | アーキテクト: Unit の独立（ADR-0004）。H5 では変換で Unit の例外を守る | 共有カーネルを作るか | 共有カーネルは作らない。重複は小さいので許容し、増えたら ADR で判断する（M5） |
| 2 | 利用者: 入荷は 1 回、取り消し・日付変更・分割納品は無い | 要件: 入荷は 1 回（決定済み 9）、取り消しは Bolt 3 以降 | 現場で頻繁に起きる分を後回しにしてよいか | 次のリリースのストーリー候補に挙げ、人が優先順位を決める |

## 実測の確認

| 指標 | 結果 | 基準 |
| :-- | :-- | :-- |
| 変異スコア（各 Unit の domain） | 86%（144 件中 124 件検出）。生き残り 20 件の中心は H6・M9 の要素 1 件の fixture。残りは等価変異と単純なアクセサ | 80% 以上 |
| JaCoCo ドメイン行カバレッジ | catalog 97.2%、stock 93.5%、procurement 100% | 90% 以上 |
| 性能（NFR-P-03） | 在庫推移 p95 5 ms、確保の判定 p95 9 ms | 2 秒以内 |
| 並行（16 スレッド） | H2・PostgreSQL 18 とも 4 件成功 | デッドロックなし、全部成功か全部失敗 |

## 対応の状況（2026-12-25）

人が、高 6 件を提案どおりに進めることを承認した。

| # | 状況 |
| :-- | :-- |
| H1 | 対応済み（`fix(stock)`）。廃棄理由を未選択から始める |
| H2 | 対応済み（`feat(procurement)`）。選択肢に購入単位・リードタイム・最短の入荷予定日を添える。入荷予定日の初期値は、単品を選ぶ前には決められないので入れていない |
| H3 | Bolt 3 の前に対応（ステップ 20） |
| H4 | Bolt 3 の最初に対応 |
| H5 | 対応済み（`fix(procurement)`）。契約の例外 `StockService.StockViolation` を置いて変換する |
| H6 | 対応済み（`test(stock)`）。変異スコアは 86% から 90%（144 件中 129 件）に上がり、`ItemStock` は 100% |

中・低の指摘は、スキーマ変更を伴うもの（M1・M2）を含め、人の判断を待つ。ふりかえりで扱う。

## 人の判断が必要な点

1. 高 6 件（H1〜H6）の対応方針。AI の提案は、H1・H2・H5・H6 を Bolt 2 内で修正、H3 を Bolt 3 の前に修正、H4 を Bolt 3 の最初に実施
2. スキーマ変更（M1 の `version`、M2 の索引）を行うか。`V2` は適用前なので、`V2` の修正で済ませるか、`V3` を足すか
3. 画面の改善（M7・M8・L1〜L4）をどこまで Bolt 2 に入れるか
4. 取り消し・入荷予定日の変更・分割納品を、次のリリースのストーリー候補に入れるか

## エージェント別の指摘の件数

| エージェント | 高 | 中 | 低 |
| :-- | :-- | :-- | :-- |
| xp-programmer | 1 | 3 | 4 |
| xp-tester | 1 | 5 | 1 |
| xp-architect | 2 | 3 | 2 |
| xp-technical-writer | 1 | 3 | 4 |
| xp-user-representative | 2 | 3 | 2 |

各エージェントのフィードバック全文は、このレポートの上の表に重複を除いて統合しています。
