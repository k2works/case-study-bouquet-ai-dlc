---
type: ADR
title: "ADR-0006: 設計の役割の宣言に jMolecules のアノテーションを採用する"
description: "集約ルート・値オブジェクト・ポート・アダプターなどの設計上の役割を、jMolecules の標準のアノテーションでコードに持たせる。独自のアノテーションは作らず、役割だけを宣言し、根拠は ADR に置く。jmolecules-archunit は互換が無く導入しない。"
tags: [adr, annotation, living-documentation]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-25T05:00:00Z }
---

# ADR-0006: 設計の役割の宣言に jMolecules のアノテーションを採用する

集約ルート・値オブジェクト・リポジトリのポート・アダプターなどの役割を、jMolecules の標準のアノテーションでコードに宣言する。独自のアノテーションは作らない。

日付: 2026-12-25

## ステータス

承認済み（2026-12-25、k2works の指示による）

## コンテキスト

- [ADR-0004](./0004-modular-monolith-and-ports-adapters.md) でポートとアダプターを、[開発戦略](../../development/bouquet/development_strategy.md) で Living Documentation（コードに知識を持たせ、文書は根拠に絞る）を決めた。
- 開発戦略は当初、アノテーションを「パッケージ構成と Javadoc の日本語名で足り、独自のアノテーションは必要が生じてから」とした。
- unit-catalog（Bolt 1）の実装後、役割の宣言をコードに持たせたいという指示が k2works からあった（アノテーション導入ガイドの手順に沿う）。Bolt 2 で unit-stock・unit-procurement が増える前に、語彙を固める必要がある。
- 役割（集約か値オブジェクトか、入口か出口か）は、要素を消せば消える本質的な知識で、アノテーション導入ガイドの付ける条件に当たる。

## 決定

| 項目 | 決定 |
| :--- | :--- |
| 語彙 | jMolecules の標準のアノテーションだけを使う。独自のアノテーションは作らない |
| DDD | `jmolecules-ddd` 2.1.0: `@AggregateRoot`、`@Entity`、`@ValueObject`、`@Repository` |
| ヘキサゴナル | `jmolecules-hexagonal-architecture` 2.1.0: `@Application`（Unit のルートの `package-info.java`）、`@PrimaryPort`、`@SecondaryPort`、`@PrimaryAdapter`、`@SecondaryAdapter` |
| 付ける範囲 | 役割だけ。判断の根拠は ADR、業務ルールとの対応は Javadoc の BR-xx に置き、アノテーションに複製しない |
| 検査 | ArchUnit の自作の規則: ドメインの宣言漏れ、宣言と配置の一致、入口のアダプターが出口のアダプターを使わない |
| `jmolecules-archunit` | 導入しない（下記） |

### 代替案

- **独自のアノテーション**（`@UnitContract`、`@BusinessRule` など）: 語彙の保守とチームの合意の手間が要る。役割は標準の語彙で表せる。却下
- **パッケージ構成と Javadoc だけ**（開発戦略の当初の方針）: JIG は読めるが、ArchUnit が「宣言と配置の一致」を検査できない。役割の宣言漏れを機械で検出できない。却下
- **`jmolecules-archunit` 1.0.0 の規則**（`JMoleculesRules.all()`）: ArchUnit 1.5.1 でも 1.4.1 でも `AbstractMethodError` で動かない（2026-12-25 に確認）。導入しない。規則は ArchUnit で自作する。上流の対応版が出たら再検討する
- **jMolecules のバイトコード連携**（Spring・JPA の自動設定）: 本プロジェクトは MyBatis で、効果が薄い。導入しない

## 影響

### ポジティブ

- 役割がコードに残り、IDE の検索・ArchUnit・（将来の）生成物で使える。リネームや移動に追従する
- 役割の宣言漏れ・置き場所の誤りがビルドで失敗する
- 標準の語彙なので、新メンバーや AI が既知の概念として読める

### ネガティブ・リスク

- 付けすぎるとノイズになる。**役割だけ**に限る方針で抑える（Bolt のふりかえりで見直す）
- 本番の jar に、アノテーションの jar（小さい）が入る。実行時の挙動は変わらない
- jMolecules の主な連携（`jmolecules-archunit` など）の一部を使えない。自作の規則の保守が要る

## コンプライアンス

- `ArchitectureTest` が、宣言漏れ・宣言と配置の一致を常に検査する（CI）
- 語彙を増やすときは、アノテーション導入ガイドの付ける条件（本質的な知識か）を満たすかを確かめ、この ADR を更新する

## 備考

- 関連: [ADR-0004](./0004-modular-monolith-and-ports-adapters.md)、[ADR-0005](./0005-tech-stack.md)、[技術スタック](../../design/bouquet/tech_stack.md)、[開発戦略](../../development/bouquet/development_strategy.md)、[アノテーション導入ガイド](../../reference/アノテーション導入ガイド.md)
