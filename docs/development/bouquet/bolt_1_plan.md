---
type: Plan
title: "Bolt 1 計画 - unit-catalog（ウォーキングスケルトン）"
description: "Bolt 1 の計画。unit-catalog（US-01・US-03）を、画面・MyBatis・Flyway・BDD・CI まで 1 本通すウォーキングスケルトンとして構築するステップ計画。Plan Approval の前の初稿。"
tags: [plan, bolt]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-25T11:00:00Z }
---

# Bolt 1 計画 - unit-catalog（ウォーキングスケルトン）

[リリース計画](./release_plan.md)の Bolt 1。[ガイド（AI-DLC 版）](../../reference/リリース・イテレーション計画ガイド_AI-DLC版.md)第 2 章の承認駆動に従う。**このステップ計画は、人が Plan Approval を行うまで、コードを書かない。**

## 1. Bolt ゴール

unit-catalog の US-01（単品の登録）と US-03（商品と構成の登録）を、**画面（Thymeleaf）から DB（MyBatis・Flyway）まで通して動かす**。あわせて、BDD・ユニット・結合テスト、JIG、SchemaSpy、最小の CI を、実際のコードで一巡させる。

**確かめたい仮説**:

- 現在のゲート密度（各ステップでゲート）で、AI の出力の質は足りるか。残りの Bolt を自律実行にしてよいか。
- 技術スタック（Java 25、Spring Boot 4、MyBatis、H2 と PostgreSQL の同じマイグレーション、Cucumber）の組み合わせは、問題なく通るか。
- JIG が、設計した日本語名・パッケージ・サービス・入出力を正しく認識するか。

**Unit の評価**（リリース計画 第 3・4 章）: 大きさ S。意図の曖昧さ・構造・検証・リスクは LOW、未解決の仮定は MED（論点 5）。スコープは全ステージ、深さ・テスト戦略は Standard。ゲート密度は「密」。

## 2. 前提と仮定（要確認）

| # | 内容 | 状態 |
| :--- | :--- | :--- |
| P1 | **仕入先の登録（論点 5）**: AI は、UC-01 に仕入先の登録を含める案（レビューの推奨）を仮定してステップを書いた。仕入先は「仕入先名・連絡先」を持つ | **承認済み（2026-12-25）**。別の案なら、ステップ 4・8・9 を直す |
| P2 | スタッフの認証は未決（未確定事項 6）。Bolt 1 の管理画面は認証なしで、**開発環境でのみ動かす**。公開環境に出さない | 認証方式の決定後、Bolt 3 の前に追加する |
| P3 | ユーザーマニュアルは、Bolt 4（MVP の完成）でまとめて作る。Bolt 1 では作らない | 画面の変更が続くため |
| P4 | 単品名の一意性は「同じ名前の単品がある」で判定する（US-01）。大文字小文字・空白の扱いは、前後の空白を除いて完全一致とする | 承認済み（2026-12-25） |
| P5 | 品質維持日数・購入単位・リードタイムの上限は定めない（1 以上の整数のみ）。商品の価格は 0 以上の整数（円）とする（税の扱いは範囲外） | 承認済み（2026-12-25） |
| P6 | 最小の CI（GitHub Actions）の利用は、外部連携のため承認が要る。承認済みのため、CI のステップ（ステップ 15）を実行する | **承認済み（2026-12-25）** |
| P7 | 稼働時間、Biz の担当者（シナリオの検証者）は k2works とする | 変更があれば伝える |

## 3. 成果物とパッケージ

JIG の認識条件（JIG 導入ガイド 3.2〜3.6）に合わせる。

| 区分 | パッケージ・場所 | 備考 |
| :--- | :--- | :--- |
| ドメイン | `com.example.bouquet.catalog.domain.model.item`（単品）、`.supplier`（仕入先）、`.product`（商品・商品構成） | `.domain.model.` に一致させる。Javadoc の 1 行目は日本語名のみ。`package-info.java` に日本語名 |
| ポート（出力） | `com.example.bouquet.catalog.domain.model.*` のリポジトリのインターフェース | ドメインが定義する |
| アプリケーション | `com.example.bouquet.catalog.application`（`@Service`） | 登録のユースケース |
| アダプター | `...catalog.adapter.persistence`（`@Repository`、`@Mapper`）、`...catalog.adapter.web`（`@Controller`） | MyBatis の型ハンドラーは使わない。主キーは数値（JIG 導入ガイド 3.6） |
| マイグレーション | `src/main/resources/db/migration/V1__catalog.sql` | 表と列に `COMMENT ON` |
| テンプレート | `src/main/resources/templates/admin/catalog/` | 管理画面のレイアウト（左サイドナビ）は `templates/fragments/` の共通フラグメント（[UI 設計](../../design/bouquet/ui_design.md) 第 6 章） |
| テスト | `src/test/java/.../catalog/`、`src/test/resources/features/catalog/` | BDD、ユニット、結合、Web 層 |

## 4. 設計（対象スコープ: unit-catalog）

[ドメインモデル](../../design/bouquet/domain-model.md)・[データモデル](../../design/bouquet/data-model.md)・[UI 設計](../../design/bouquet/ui_design.md)を、この Bolt の範囲に絞った図。後続の Bolt の要素は含めない。状態を持つ集約はないため、状態遷移図は省略する。

```plantuml
@startuml
title ドメインモデル（unit-catalog）
class 仕入先 <<集約>> {
  仕入先名
  連絡先
}
class 単品 <<集約>> {
  単品名（一意）
  品質維持日数
  購入単位
  リードタイム
}
class 商品 <<集約>> {
  商品名
  価格
}
class 商品構成 <<値オブジェクト>> {
  数量
}
単品 ..> 仕入先 : 仕入先ID（1 つ。BR-05）
商品 *-- "1..*" 商品構成
商品構成 ..> 単品 : 単品ID
@enduml
```

```plantuml
@startuml
title ER 図（unit-catalog）
entity cat_supplier {
  * supplier_id <<PK>>
  --
  name
  contact
}
entity cat_item {
  * item_id <<PK>>
  --
  name <<UQ>>
  shelf_life_days
  purchase_unit
  lead_time_days
  supplier_id <<FK>>
}
entity cat_product {
  * product_id <<PK>>
  --
  name
  price
}
entity cat_product_composition {
  * product_id <<PK,FK>>
  * item_id <<PK,FK>>
  --
  quantity
}
cat_supplier ||--o{ cat_item
cat_item ||--o{ cat_product_composition
cat_product ||--|{ cat_product_composition
@enduml
```

```plantuml
@startuml
title 画面遷移（A-01〜05。PRG）
state "単品一覧 A-01" as A1
state "単品登録 A-02" as A2
state "仕入先 A-03" as A3
state "商品一覧 A-04" as A4
state "商品登録 A-05" as A5
A1 --> A2 : 登録へ
A2 --> A1 : 成功（リダイレクト）
A2 --> A2 : 誤り（入力を保持）
A2 --> A3 : 仕入先を登録
A3 --> A2 : 戻る
A4 --> A5 : 登録へ
A5 --> A4 : 成功（リダイレクト）
A5 --> A5 : 誤り（入力を保持）
@enduml
```

ナビゲーション: 左サイドナビに A-01・A-03・A-04 を置く（認証は P2 のとおり未実装のため、ロールの条件は付けない。認証の決定後に追加する）。

## 5. ステップ計画（Unit: unit-catalog）

状態記号: `[ ]` 未着手、`[-]` 進行中、`[?]` 承認待ち、`[R]` 修正中、`[x]` 完了、`[S]` スキップ。**すべてのステップでゲート（人の検証）を通す**（ウォーキングスケルトンの結果で密度を見直す）。

### 設計とシナリオ

- [x] 1. **（ゲート）この計画の Plan Approval。** 前提 P1〜P7 を確認する（2026-12-25、k2works が承認。P1〜P7 は計画のとおり。P6 の CI も承認）
- [x] 2. 受入シナリオを起案する: `features/catalog/単品の登録.feature`（US-01 の 5 条件）、`商品の登録.feature`（US-03 の 5 条件）。日本語 Gherkin、`@US-01 @AC-n`、`@phase1 @catalog` のタグ。**人（Biz）がシナリオを検証・承認する（ゲート）**
- [x] 3. ドメインを詳細化する（機能設計）: [ドメインモデル](../../design/bouquet/domain-model.md) 3.1 の単品・仕入先・商品の不変条件と、[データモデル](../../design/bouquet/data-model.md) の cat_ 表を、Unit の範囲で確認・詳細化する。日本語名を用語に揃える。**（ゲート）**
- [x] 4. 画面を詳細化する: [UI 設計](../../design/bouquet/ui_design.md) の A-01〜05（単品・仕入先・商品）の項目・文言・エラー表示を確認・詳細化する。エラー時の入力保持と、欠けた項目の表示。**（ゲート）**

### 内側の実装（入口は受入シナリオ。開発戦略の序盤＝アウトサイドイン）

ステップ 2 のシナリオを入口（Red）とし、内側へ「ドメイン → 永続化 → 画面」の順に各層を TDD で実装する。単純なマスタのため、層の順序は計画のとおりとする（[開発戦略](./development_strategy.md)）。

- [x] 5. 単品のユニットテストを書く（Red）: 必須項目、1 以上の整数、仕入先は 1 つ（BR-05）。実装して通す（Green）。リファクタリング
- [x] 6. 仕入先、商品、商品構成のユニットテストを書き（Red）、実装する（Green）。構成が空、同じ単品の重複、1 以上の数量、価格。リファクタリング
- [x] 7. アプリケーションサービスのユニットテストを書き（Red、ポートはスタブ）、実装する（Green）。単品名の重複、登録されていない単品を指す構成

### 永続化

- [x] 8. **（確認必須: スキーマの作成）** `V1__catalog.sql` の案を提示し、承認を得る。表: 仕入先、単品、商品、商品構成。外部キー、一意制約（単品名）、`COMMENT ON`。H2（PostgreSQL 互換）と PostgreSQL の両方で通る SQL にする
- [x] 9. MyBatis のマッパーとリポジトリの結合テストを書き（Red、`@MybatisTest`、H2）、実装する（Green）。重複・外部キーの違反の扱い
- [x] 10. `./gradlew schemaspy` を実行し、ER 図と表の説明を確認する（PostgreSQL にも同じマイグレーションが通ること）

### 画面と受入

- [x] 11. 共通レイアウト（左サイドナビ。単品・仕入先・商品の項目を表示。実装済みの画面のみリンク）、エラー表示、入力保持のフラグメントを作り（ウォーキングスケルトン。ナビ表示を Web 層テストで検証）、コントローラーとテンプレートを、Web 層テストから書く（Red → Green。`@WebMvcTest`）。拒否時に入力を保持し、欠けた項目を示す。テンプレートの自動エスケープを維持する（NFR-S-06）
- [x] 12. BDD のステップ定義を書き（ステップ定義は薄く）、ステップ 2 のシナリオをすべて通す（Spring のコンテキスト、H2）
- [x] 13. ArchUnit で、ドメインがアダプターに依存しないこと、`@Service` の付け忘れがないことを検査するテストを足す（Red → Green）

### 生きたドキュメントと CI

- [x] 14. `./gradlew build jigReports` を実行し、日本語名・用語集・ドメインモデル・ユースケース・入出力が認識されることを確認する。`Error parsing Mapper XML` がないこと
- [x] 15. **（要承認: 外部連携）** 最小の CI（GitHub Actions）を設計する: ビルド、テスト、JIG、SchemaSpy、Cucumber レポートの保存。承認されたら実装する。承認されなければ `[S]`（スキップ）とし、手元のコマンドで代替する
- [x] 16. 検証: `./gradlew build`、カバレッジ（JaCoCo）の確認、画面の手動確認（開発環境）

### Bolt のふりかえり

- [x] 17. 仮説の検証結果（AI の出力の質、技術スタックの組み合わせ、JIG の認識）を記録する。ゲート密度（各ステップ／自律実行）を決める。完了実績（ゲートの回数、リードタイム、手戻り）を記録する
- [x] 18. リリース計画・Bolt 2 の前提を更新する。必要なら CLAUDE.md・PROJECT.md のガードレールに反映する
- [x] 19. ドキュメント同期: `docs/development/bouquet/index.md`、`release_plan.md`、`log.md`、`gulp okf:check`

## 6. 完了条件（DoD）

リリース計画の Bolt 1 の完了条件に加えて、次を満たす。

- [x] US-01・US-03 の受入条件がすべて BDD のシナリオになり、通っている（全 10 条件）
- [x] 画面から単品と商品を登録でき、拒否の理由が示され、入力が保持される
- [x] `./gradlew build jigReports schemaspy` が成功し、警告に解析の失敗がない
- [x] ArchUnit が通り、ドメインがアダプターに依存しない
- [ ] 最小の CI が動く（承認済み。ワークフローは作成し、actionlint で検査した。**実行は push の後**。push は指示を待つ）
- [ ] 仮説の検証結果とゲート密度の決定が記録されている
- [x] 画面は認証なしであり、公開環境に出していない（P2）

## 7. ふりかえり（ステップ 17。2026-12-25。k2works が承認。ゲート密度の提案を採用）

### 仮説の検証結果

| 仮説 | 結果 | 根拠 |
| :--- | :--- | :--- |
| 現在のゲート密度で、AI の出力の質は足りるか | **足りる。ただし、ゲートの多くは省けた** | 人のゲートは 3 回（Plan Approval、シナリオ、スキーマ）。ほかのステップは、テストと `build` で機械的に検証でき、人の検証で見つかる誤りは出なかった。手戻りは下の 4 件で、すべて機械の検査で見つかった |
| 技術スタックの組み合わせは通るか | **通る** | Java 25、Spring Boot 4.2.1、MyBatis、Flyway、H2（PostgreSQL 互換）。同じ `V1__catalog.sql` が PostgreSQL 18（SchemaSpy）でも通った。Boot 4 ではテストの依存・パッケージが分かれている（`spring-boot-starter-webmvc-test`、`org.springframework.boot.webmvc.test.autoconfigure`） |
| JIG が日本語名・パッケージ・サービス・入出力を認識するか | **認識する** | 用語集、ドメイン、入口（コントローラー）、出力（`cat_*` の 4 表）が出た。診断は空。ただし、永続化の行クラス（`SupplierRow` など）と、画面の一覧の行（`Row`）が用語集に出る。後で Javadoc や配置で整理する |

### 実績

| 項目 | 値 |
| :--- | :--- |
| 人のゲート | 3 回（Plan Approval、シナリオ、スキーマ）。ほかに、決定・承認の依頼 1 回（P1〜P7、論点） |
| 所要 | 1 日（2026-12-25）。稼働時間は未計測 |
| テスト | 93 件、すべて成功（ユニット、結合、Web 層、ArchUnit 9 件、Cucumber のシナリオ） |
| カバレッジ | ドメイン 93〜100%、アプリケーション 100%、永続化 100%、画面 94%（目標は、ドメイン 90% 以上） |
| 手戻り | 4 件: (1) ビルドが通らないコミットを 1 回出した（`@Disabled` をメソッドに付けても、`@SpringBootTest` が先にコンテキストを読み込む）、(2) 誤りの文言の余分な空白、(3) ステップ定義の式の曖昧さ（`{}`）、(4) テストデータの重複（共有の H2 に後始末が無かった） |

### 学び（ガードレール候補）

- 受入テストは、**画面（MockMvc）から DB まで**通す。ステップは薄く、入力を送り、画面と DB を確かめる。
- 誤りの文言は**ドメインが持つ**。画面は、ドメインの値オブジェクトで検査して、文言を再利用する。
- 共有の H2 を使うテストは、**終了時にも後始末**をする（ほかのテストに残さない）。
- コミットの前に、**必ず `./gradlew build` の成功を確かめる**（コマンドを `;` でつなぐと、失敗を見逃す）。
- Cucumber の式は、`{}` ではなく、`([^」]*)` を使う正規表現にする（日本語の文で曖昧になる）。

### ゲート密度の提案（人が決める）

Bolt 2 以降は、**次のゲートだけ人が通し、間のステップは AI が自律的に進める**（各ステップで、テストとビルドの成功を確かめてコミットする）。

1. Bolt の Plan Approval。
2. 受入シナリオの承認（契約）。
3. 確認必須の操作（スキーマ、外部連携、認証、本番）。
4. Bolt の終わりのレビュー。

ただし、unit-stock の確保の判定（ADR-0003）は、リスクが HIGH のため、ドメインの設計（ステップ）にもゲートを置く。

## 8. リスク

| リスク | 対応 |
| :--- | :--- |
| 仕入先の登録の仮定（P1）が外れる | ステップ 1 で確認する。外れたら、ステップ 4・8・9 を直す |
| JIG が MyBatis の CRUD を認識しない（型ハンドラー、XML の解析） | 主キーを数値にし、型ハンドラーを使わない。解析の警告をステップ 14 で確認する |
| H2 と PostgreSQL で SQL の挙動が異なる | ステップ 8・10 で、PostgreSQL（SchemaSpy のコンテナ）にも通す |
| Spring Boot 4・Java 25 の組み合わせで想定外の挙動 | ウォーキングスケルトンの目的そのもの。見つかった点を記録する |
| 認証なしの管理画面が公開される | 開発環境のみ。公開環境の構築は認証の決定後 |

## 9. 人の判断が必要な点（Plan Approval で）

| # | 判断 |
| :--- | :--- |
| 1 | この計画の承認（変更依頼があれば伝える。3 回以上の変更依頼が続くときは、現状で受け入れて進む選択肢もある） |
| 2 | P1（仕入先の登録）、P4（単品名の一意性）、P5（価格と上限）の確認 |
| 3 | P6（GitHub Actions の利用）を承認するか |
| 4 | ステップ 2（シナリオ）、ステップ 8（スキーマ）のゲートを、k2works が行うか |
