---
type: ADR
title: "ADR-0005: Java・Spring Boot・MyBatis・Thymeleaf を採用し、JIG と SchemaSpy を導入する"
description: "言語は Java（Spring Boot、MyBatis）、画面は Thymeleaf、本番 DB は PostgreSQL、開発 DB は H2。設計ドキュメントを JIG、ER 図を SchemaSpy で生成する決定。"
tags: [adr, tech-stack]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-25T06:00:00Z }
---

# ADR-0005: Java・Spring Boot・MyBatis・Thymeleaf を採用し、JIG と SchemaSpy を導入する

言語は Java（Spring Boot、MyBatis）、画面は Thymeleaf、本番 DB は PostgreSQL、開発 DB は H2 とする。設計ドキュメントは JIG、ER 図は SchemaSpy で生成する。

日付: 2026-12-25

## ステータス

承認済み（2026-12-25、k2works の指示による）。先に提案した TypeScript・Fastify・Kysely・React の案を置き換える

## コンテキスト

- [ADR-0004](./0004-modular-monolith-and-ports-adapters.md) で、モジュラーモノリス + ドメインモデル + ポートとアダプターを提案した。
- 先の提案（TypeScript、Fastify、PostgreSQL、Kysely、React）に対して、k2works が次のとおり指示した: 言語は Java（Spring Boot、MyBatis）、本番 DB は PostgreSQL、開発 DB は H2、フロントエンドは Thymeleaf、JIG と SchemaSpy を導入ガイドに従って導入する。
- リファレンスに Java の環境構築ガイド、JIG 導入ガイド、SchemaSpy 導入ガイドがある。

## 決定

| 項目 | 決定 |
| :--- | :--- |
| 言語 | Java 25 |
| フレームワーク | Spring Boot 4.2.1（Spring MVC） |
| データアクセス | MyBatis（ポートとアダプターのアダプター。ドメインモデルは永続化モデルと分ける） |
| 画面 | Thymeleaf によるサーバー側描画（顧客向け・管理画面とも）。SPA は採らない |
| 本番の DB | PostgreSQL 18 |
| 開発の DB | H2（PostgreSQL 互換モード） |
| マイグレーション | Flyway。開発と本番で同じ SQL を使う |
| ビルド | Gradle 9.9.4（JDK 25 と Spring Boot 4 に必要） |
| 設計ドキュメント | JIG（Gradle プラグイン）。`./gradlew jigReports` |
| ER 図 | SchemaSpy（使い捨ての PostgreSQL に Flyway を当てて生成）。`./gradlew schemaspy` |

バージョンの根拠は [技術スタック](../../design/bouquet/tech_stack.md) を参照。

### 変更箇所

- `apps/bouquet` に Gradle プロジェクトの骨格、JIG プラグイン、SchemaSpy の Compose と Gradle タスクを追加した。
- アーキテクチャ文書（バックエンド・フロントエンド・インフラ）を、サーバー側描画と Java の構成に合わせた。

### 代替案

- TypeScript（Fastify、Kysely、React）: 先の提案。k2works の指示により置き換え
- 開発も PostgreSQL にする: 排他の挙動を揃えられるが、開発の手軽さのために H2 を指示された。代わりに、並行確保の検証は PostgreSQL で行う（影響を参照）

## 影響

### ポジティブ

- JIG・SchemaSpy で、用語集・ドメインモデル・ユースケース・ER 図をコードとスキーマから生成でき、文書とコードのずれが起きにくい
- 型の強い言語で、ドメインモデルとポートとアダプターを表現しやすい
- サーバー側描画なので、画面の構成が単純で、1〜2 名のチームで保守しやすい

### ネガティブ

- **H2 と PostgreSQL の挙動の差**: 確保の排他や分離レベルは H2 では検証できない。並行確保の結合テストは PostgreSQL（Testcontainers）で行う。マイグレーションは両方で動く SQL にする
- JIG の CRUD 解析は、MyBatis の独自の型ハンドラーで欠落する場合がある（JIG 導入ガイド 3.6）
- 開発コンテナ（`Dockerfile`）は Node.js 26 前提で、Java 25 の導入は別途必要
- Thymeleaf のサーバー側描画は、画面の動的な表現（在庫推移の表やグラフ）に制約がある。必要なら部分的に JavaScript を足す

## コンプライアンス

- `./gradlew build jigReports` が成功し、ログに `Error parsing Mapper XML` が無い
- `./gradlew schemaspy` が成功する（表の数とスキーマの漏れの検査を通る）
- 並行確保のテストが PostgreSQL で動く
- 生成物（`build/`）をコミットしない

## 備考

- 関連 ADR: ADR-0004
- 関連ガイド: [JIG 導入ガイド](../../reference/JIG導入ガイド.md)、[SchemaSpy 導入ガイド](../../reference/SchemaSpy導入ガイド.md)
