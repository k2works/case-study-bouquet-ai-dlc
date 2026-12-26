---
type: Design
title: "技術スタック - フレール・メモワール WEB ショップシステム"
description: "Java 25 + Spring Boot 4 + MyBatis + Thymeleaf、本番 PostgreSQL、開発 H2 の技術スタック。JIG でコードから設計ドキュメントを、SchemaSpy で ER 図を生成する。バージョンは Maven Central などで確認した値。"
tags: [design, tech-stack]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-25T06:00:00Z }
---

# 技術スタック - フレール・メモワール WEB ショップシステム

言語・フレームワーク・DB・画面の技術は、k2works の指示（2026-12-25）で決まりました。判断は [ADR-0005](../../adr/bouquet/0005-tech-stack.md) に記録しています。アーキテクチャは [バックエンド](./architecture_backend.md)・[フロントエンド](./architecture_frontend.md)・[インフラ](./architecture_infrastructure.md) を参照してください。

## バージョンの確認

バージョンは 2026-12-25 に、Maven Central・Gradle プラグインポータル・Docker Hub・各導入ガイドで確かめた値です。サポート期限は、導入のたびに公式のリリース情報で確認して追記します（この表には、確かめていない値を書きません）。

## 技術スタック

### バックエンド

| カテゴリ | 技術 | バージョン | 用途 | 備考 |
| :--- | :--- | :--- | :--- | :--- |
| 言語 | Java | 25（LTS） | バックエンド | JIG の実行は Java 21 以降が必要（JIG 導入ガイド）。ローカルの JDK は 25.0.5 |
| フレームワーク | Spring Boot | 4.2.1 | Web アプリケーション | `spring-boot-starter-webmvc`、`-validation`、`-thymeleaf`、`-flyway` |
| データアクセス | MyBatis（mybatis-spring-boot-starter） | 4.1.0 | アダプター層の永続化 | ドメインモデルと永続化モデルを分け、確保のロックなど SQL を明示的に書く |
| マイグレーション | Flyway | 13.15.0（アプリ）。SchemaSpy 用のコンテナも同じ版 | スキーマの管理 | 開発（H2）と本番（PostgreSQL）で同じ SQL を使う |
| 開発の DB | H2 | 2.6.260 | ローカル開発・単体テスト | PostgreSQL 互換モードで使う（`MODE=PostgreSQL`） |
| 本番の DB | PostgreSQL | 18（JDBC ドライバ 42.7.15） | 本番・ステージング | 確保の排他と原子性を、行ロックとトランザクションで実現する |
| ビルド | Gradle | 9.9.4（ラッパー） | ビルド・テスト・ドキュメント生成 | JDK 25 と Spring Boot 4 には Gradle 9 系が必要。`apps/bouquet/gradlew` |

### フロントエンド

| カテゴリ | 技術 | バージョン | 用途 | 備考 |
| :--- | :--- | :--- | :--- | :--- |
| 認証・認可 | Spring Security（`spring-boot-starter-security`） | 4.2.1（Spring Boot の依存管理に従う） | パスワード認証と OTP の二段階認証、ロールによる認可、CSRF・セッション | k2works の指示（[ADR-0007](../../adr/bouquet/0007-authentication.md)。2026-12-25）。導入は Bolt 3。OTP のライブラリは別に承認を得る |
| テンプレートエンジン | Thymeleaf（`spring-boot-starter-thymeleaf`） | 4.2.1（Spring Boot に同梱） | 顧客向け・管理画面のサーバー側描画 | k2works の指示。SPA は採らない |

### テスト・品質

| カテゴリ | 技術 | バージョン | 用途 | 備考 |
| :--- | :--- | :--- | :--- | :--- |
| ユニット・結合テスト | JUnit 5（`spring-boot-starter-test`） | 4.2.1 に同梱 | ドメインのユニットテスト、画面と MyBatis の結合テスト | |
| MyBatis のテスト | mybatis-spring-boot-starter-test | 4.1.0 | マッパーのテスト | |
| 受入テスト（BDD） | Cucumber-JVM（cucumber-java、cucumber-spring、cucumber-junit-platform-engine） | 8.1.0（導入済み。2026-12-25 に k2works が承認） | 日本語 Gherkin の受入シナリオ。[テスト戦略](./test_strategy.md) 第 3 章 | |
| プロパティベーステスト | jqwik | 1.10.2（導入済み。2026-12-25 に承認） | 確保の判定の性質の検証 | |
| 依存の検査 | ArchUnit | 1.5.1 | Unit 間の依存が依存 DAG に一致することの検査（ADR-0004）、層の依存、jMolecules の役割の宣言の検査 | |
| 設計の語彙（アノテーション） | jMolecules（`jmolecules-ddd`、`jmolecules-hexagonal-architecture`） | 2.1.0（導入済み。2026-12-25 に k2works が採用を決定。[ADR-0006](../../adr/bouquet/0006-jmolecules-annotations.md)） | `@AggregateRoot`・`@ValueObject`・`@Repository`（DDD）、`@PrimaryPort`・`@SecondaryPort`・`@PrimaryAdapter`・`@SecondaryAdapter`（ヘキサゴナル）で、設計上の役割をコードに持たせる（[アノテーション導入ガイド](../../reference/アノテーション導入ガイド.md)） | ランタイムの依存は、アノテーションの jar のみ（実行時の挙動は変えない）。**`jmolecules-archunit` 1.0.0 は、ArchUnit 1.4.1・1.5.1 のどちらでも `AbstractMethodError` で動かないため、導入しない**。規則は ArchUnit で自作する |
| 実 DB の結合テスト | Testcontainers（PostgreSQL） | 2.0.5（導入済み。2026-12-25 に承認） | 並行確保の検証 | **H2 では確保の排他を検証しない**（下の注意を参照） |
| カバレッジ | JaCoCo | 0.8.x（Gradle プラグイン既定。`./gradlew test` で `build/reports/jacoco` に出力） | 行・分岐のカバレッジ | 2026-12-25 に承認 |
| 変異テスト | PIT（Gradle プラグイン info.solidsoft.pitest） | 1.19.0（pitest-junit5-plugin 1.2.3） | 確保の判定の変異スコア | 導入済み。`./gradlew pitest`。対象のコードができるまでは「変異なし」で失敗する |
| E2E | Playwright | 既存の基盤（`Dockerfile`） | 主要な流れの E2E | |

### ドキュメント生成

| カテゴリ | 技術 | バージョン | 用途 | 出力 |
| :--- | :--- | :--- | :--- | :--- |
| 設計ドキュメント | JIG（Gradle プラグイン `org.dddjava.jig-gradle-plugin`） | 2026.11.1 | 用語集・ドメインモデル・ユースケース・入出力の一覧をコードから生成 | `apps/bouquet/build/jig/index.html`。`./gradlew jigReports` |
| ER 図 | SchemaSpy | 7.0.2（Docker） | 表定義と ER 図を、使い捨ての PostgreSQL 18 に Flyway を当てて生成 | `apps/bouquet/build/schemaspy/index.html`。`./gradlew schemaspy` |
| 導入ガイド | [JIG 導入ガイド](../../reference/JIG導入ガイド.md)、[SchemaSpy 導入ガイド](../../reference/SchemaSpy導入ガイド.md) | — | 手順と検査の根拠 | |

JIG は 2026.11.1 を使っています（2026-12-26 に 2026.9.1 から更新。2026.11.1 の変更は Javadoc の doc-files への対応で、認識条件は変わらない。`./gradlew jigReports` の成功と、用語集・ドメイン・ユースケースの出力を確かめた）。ガイド（`JIG導入ガイド.md`）が確認した版は 2026.9.1 のままで、上げるときは認識条件の変更を確かめてから行う。

### インフラ

| カテゴリ | 技術 | バージョン | 備考 |
| :--- | :--- | :--- | :--- |
| コンテナ | Docker | 29.10.1（ローカル） | 開発・本番の実行と、SchemaSpy の実行 |
| クラウド・CI/CD・監視 | **未決** | — | 非機能要件・運用要件の工程で決める |

## 開発と本番の DB の違いに関する注意（H2 と PostgreSQL）

- **確保の排他は PostgreSQL で検証する。** 同じ単品・同じ出荷日の確保は、行ロックなどで直列化する設計（ADR-0003・0004）。H2 のロックと分離の挙動は PostgreSQL と異なるため、H2 のテストが通っても排他が正しいとは言えない。並行確保の結合テストは、実際の PostgreSQL（Testcontainers）で行う。
- **マイグレーションは両方で動く SQL にする。** 型や関数、`FOR UPDATE` の書き方など、PostgreSQL 固有の機能を使うと H2 で動かない。使う場合は、H2 側の代替を決めるか、その部分のテストを PostgreSQL で行う。
- **MyBatis の型ハンドラー**: UUID など標準の型ハンドラーが無い型を使うと、JIG の CRUD 解析が欠落する（JIG 導入ガイド 3.6）。主キーは当面、数値または文字列を基本にする。

## ドキュメント生成の運用

- 生成物はコミットしない（`build/` は `.gitignore`）。CI で毎回作る。CI の設計は運用フェーズ（`operating-cicd`）で行い、ドキュメントサイトへの公開はそのときに決める。
- JIG の認識条件に合わせて、パッケージを `com.example.bouquet.<unit>.domain.model.…` とし、サービスには `@Service`、入口には `@RestController`／`@Controller`、出力には `@Repository`・`@Mapper` を付ける（JIG 導入ガイド 3.2〜3.6）。
- Javadoc の 1 行目は日本語の名前だけにし、ユビキタス言語（要件定義の用語）と揃える。
- SchemaSpy のために、表と列に `COMMENT ON` で説明を書く。外部キーのない関連（Unit をまたぐ参照）は、図に出ない。図に示したい場合は SchemaSpy のメタデータに書く。外部キーは図のためだけに足さない。

## 導入の状況（`apps/bouquet`）

| 項目 | 状況 |
| :--- | :--- |
| Gradle プロジェクトの骨格（Spring Boot、MyBatis、Flyway、Thymeleaf、H2、PostgreSQL） | 作成済み。`./gradlew build` が成功し、コンテキストが H2 で起動することを確認 |
| JIG | プラグインを導入。`./gradlew jigReports` が成功し、`build/jig/` に出力されることを確認。コントローラー・サービスがまだ無いため、その項目は空（導入ガイドの想定どおり） |
| SchemaSpy | `docker-compose.schemaspy.yml` と `./gradlew schemaspy` を導入。マイグレーションが空のときは「業務の表がありません」で失敗し、DB が破棄されることを確認。使い捨ての SQL で ER 図が生成されることを確認 |
| テスト基盤 | Cucumber（日本語 Gherkin、`features/` と `acceptance/` の基盤）、jqwik、Testcontainers（PostgreSQL 18）、JaCoCo、PIT を導入。確認用の使い捨てテストで、日本語シナリオの実行、プロパティ、PostgreSQL コンテナの起動を確かめ、確認用のファイルは削除した。axe は画面ができてから導入する |
| 表と Unit のコード | unit-catalog を作成済み（Bolt 1）。ドメインに jMolecules のアノテーションを適用済み（集約ルート 3、値オブジェクト 11、リポジトリのポート 3。アダプター・サービスにヘキサゴナルの宣言）。ほかの Unit は Bolt ごとに作る |
| デモ環境 | Heroku `bouquet-demo`（Eco、H2）。`apps/bouquet/Dockerfile` の `demo` ステージ。手順は[デモ環境手順書](../../operation/bouquet/demo_environment.md) |

## 次の手順

1. 本書と ADR-0005 を人が確認する。
2. ウォーキングスケルトン（最初の Bolt）で、画面（Thymeleaf）・MyBatis・Flyway・テスト・CI を 1 本通す。
3. 開発コンテナ（`Dockerfile`）は Node.js 26 を前提にしている。Java 25 を使えるようにするかは、運用フェーズの環境構築で判断する。
4. サポート期限とアップグレード計画を、運用要件に入れる。
