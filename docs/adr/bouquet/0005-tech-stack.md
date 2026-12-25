---
type: ADR
title: "ADR-0005: TypeScript・Fastify・PostgreSQL・React を採用する（提案）"
description: "アーキテクチャの大枠に基づき、TypeScript を共通言語に、Fastify、PostgreSQL、Kysely、React、Vite、Vitest を採用する提案。バージョンは導入時に確認する。"
tags: [adr, tech-stack]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-25T05:00:00Z }
---

# ADR-0005: TypeScript・Fastify・PostgreSQL・React を採用する（提案）

TypeScript を共通言語に、Fastify、PostgreSQL、Kysely、React、Vite、Vitest を採用する。

日付: 2026-12-25

## ステータス

提案中（人の承認待ち。新しいライブラリの導入は確認必須）

## コンテキスト

- [ADR-0004](./0004-modular-monolith-and-ports-adapters.md) で、モジュラーモノリス + ドメインモデル + ポートとアダプターを提案した。
- 既存の開発環境は Node.js 26 以上、Docker、Playwright を前提にしている。リファレンスに TypeScript 環境構築ガイドと関数型ガイド（TypeScript 編）がある。
- チームは 1〜2 名のフルスタック。Unit をまたぐ原子性と確保の排他を、DB のトランザクションで実現する。

## 決定（提案）

[技術スタック](../../design/bouquet/tech_stack.md) のとおり。要点は次のとおり。

1. 言語は TypeScript（バックエンド・フロントエンド共通）。
2. API は Fastify。フレームワークにドメインを依存させない。
3. DB は PostgreSQL の 1 つ。データアクセスは Kysely（型付き SQL ビルダー）で、ORM は採らない。
4. 画面は React + Vite。サーバー状態は取得ライブラリに任せ、グローバルな状態管理は入れない。
5. テストは Vitest（ユニット・契約・結合）、Testcontainers（並行確保の結合テスト）、Playwright（E2E）。

### 代替案

- Java（Spring Boot）・Kotlin: 実績は豊富だが、既存の環境とガイドが TypeScript に揃っている。却下
- ORM（Prisma など）: ドメインモデルと永続化モデルの分離、確保のロックの制御がしにくい。却下
- NestJS: ドメイン層へのフレームワークの浸透を避けたい。却下

## 影響

### ポジティブ

- 言語が 1 つで、1〜2 名のチームでも保守しやすい
- 確保の排他と原子性を、実 DB のトランザクションで検証できる

### ネガティブ

- Kysely は ORM ほどの自動化が無く、SQL を書く量が増える
- バージョンとサポート期限は、導入時に確認するまで未確定

## コンプライアンス

導入時に、各技術のバージョンとサポート期限を技術スタックの表に書き込む。ウォーキングスケルトンで一巡して確かめる。

## 備考

- 関連 ADR: ADR-0004
