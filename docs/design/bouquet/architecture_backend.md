---
type: Design
title: "バックエンドアーキテクチャ - フレール・メモワール WEB ショップシステム"
description: "モジュラーモノリスと、各 Unit のドメインモデル + ポートとアダプターによるバックエンドアーキテクチャの大枠。Unit 間の契約・原子性・在庫推移の扱いを定める。Unit ごとの詳細は Construction で設計する。"
tags: [design, architecture]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-25T04:30:00Z }
---

# バックエンドアーキテクチャ - フレール・メモワール WEB ショップシステム

分析フェーズで決める大枠（境界・Unit 間の契約・パターン）をまとめます。Unit ごとの機能設計・NFR 設計・データモデルの詳細は、AI-DLC の Construction で Unit ごとに行います。判断は [ADR-0004](../../adr/bouquet/0004-modular-monolith-and-ports-adapters.md)（提案中）に記録しています。

## パターンの選択

[アーキテクチャ設計ガイド](../../reference/アーキテクチャ設計ガイド.md)の選択フローに従います。

| 判断 | 結果 | 根拠 |
| :--- | :--- | :--- |
| 業務領域のカテゴリー | 中核（在庫・受注・商品） | 「鮮度ファースト」「届け日厳守」を実現する領域で、競争優位に直結する |
| 金額・分析・監査記録 | いずれも要らない | 決済は扱わない（BR-09）。分析は在庫推移の表示にとどまる。監査記録の要求は無い |
| バックエンドのパターン | **ドメインモデル** | 確保の判定、状態遷移、品質維持期限など、業務ルールが複雑 |
| 永続化モデル | 1 つ | 書き込みと読み取りで別のモデルを持つ必要が無い |
| アーキテクチャスタイル | **ポートとアダプター** | ドメインを外部（DB・画面・仕入先への連絡）から切り離し、変更を楽に安全にできる |
| テストの形 | ピラミッド形 | ドメインのユニットテストを厚くする |
| CQRS・イベント履歴式 | 採用しない | 過剰。在庫推移は保存せず計算で求める |

## 全体構成

```plantuml
@startuml

title バックエンドの構成（モジュラーモノリス）

skinparam componentStyle rectangle

actor "得意先" as customer
actor "スタッフ" as staff

package "WEB ショップシステム（1 つのアプリケーション）" {
  component "顧客向け API" as api_c
  component "管理向け API" as api_a

  package "Unit モジュール" {
    component "unit-catalog" as catalog
    component "unit-stock" as stock
    component "unit-customer" as cust
    component "unit-order" as order
    component "unit-procurement" as proc
    component "unit-shipping" as ship
    component "unit-date-change" as dc
  }

  database "データベース（1 つ）" as db
}

customer --> api_c
staff --> api_a
api_c --> order
api_c --> cust
api_c --> stock : 在庫の有無（表示）
api_a --> catalog
api_a --> stock
api_a --> order
api_a --> proc
api_a --> ship
api_a --> dc
api_a --> cust

stock --> catalog
order --> catalog
order --> stock
order --> cust
proc --> catalog
proc --> stock
ship --> order
ship --> stock
dc --> order
dc --> stock

catalog --> db
stock --> db
cust --> db
order --> db
proc --> db
ship --> db
dc --> db

@enduml
```

Unit 間の矢印は、[Unit 定義](../../requirements/bouquet/unit_definition.md)の依存 DAG と一致させます。

## 各 Unit の構成

各 Unit のモジュールは、次の 3 つの層で構成します。

| 層 | 責務 | 依存してよい先 |
| :--- | :--- | :--- |
| ドメイン | エンティティ、値オブジェクト、集約、ドメインサービス、ポート（インターフェース） | なし（他の層に依存しない） |
| アプリケーション | ユースケースの手順、トランザクションの境界、Unit 間の契約の呼び出し | ドメイン、他の Unit の公開インターフェース |
| アダプター | DB（MyBatis のマッパー）、画面（Spring MVC のコントローラー）、外部連絡の実装 | アプリケーション、ドメイン |

## Unit 間の契約と原子性

契約の内容は [Unit 定義](../../requirements/bouquet/unit_definition.md)の「Unit 間の契約」に従います。実装の方針は次のとおりです。

- 契約は、Unit の公開インターフェース（関数・メソッド）として実装し、他の Unit のテーブルを直接読み書きしない。
- 注文・届け日変更・出荷のように、複数の Unit を更新する操作は、**同一の DB トランザクション**で行う。失敗したら全体をロールバックする。
- 確保には受注 ID を持たせ、同じ受注 ID の確保は 1 回分として扱う（二重送信を冪等にする）。
- 在庫に関わる情報（在庫・入荷予定・確保）は unit-stock だけが書き込む。
- 確保の判定は [ADR-0003](../../adr/bouquet/0003-stock-availability-rule.md)（承認済み）に従う。判定と確保を排他的に行う（同じ単品の確保を直列化する）。

## 在庫推移

- 保存しない。在庫（ロット）・入荷予定・確保と、品質維持期限から、表示のたびに計算する。
- unit-stock の内部を、書き込み側（台帳: 在庫・入荷予定・確保）と照会側（推移の計算）に分ける。照会の負荷や変更の頻度が分かれた場合は、分割の候補にする。

## API 方針

| 項目 | 方針 |
| :--- | :--- |
| 方式 | 画面は Thymeleaf のサーバー側描画（Spring MVC のコントローラー）。JSON の API は必要になったときに足す |
| 区分 | 顧客向けと管理向けのコントローラーを分ける。管理向けはスタッフの認証・権限を要する |
| 時刻 | 「現在日」はクロックを注入できるようにする（テストで固定するため。基準は論点 8 の決定に従う） |
| エラー | 業務ルール違反（足りない、購入単位の倍数でないなど）を、理由つきで返す |

## 品質属性の要点

詳細な数値は非機能要件の工程で決めます。

| 観点 | 要点 |
| :--- | :--- |
| 整合性 | 確保・在庫・受注の不変条件（受注済の受注 1 件に、同じ出荷日の確保が 1 件）を、トランザクションで守る |
| 並行性 | 記念日の前に、同じ単品・同じ出荷日の確保が集中する。ピーク時の同時確保数の目標を決める |
| 変更容易性 | 依存の向きを自動検査（アーキテクチャのテスト）で守る |
| 個人情報 | 届け先・得意先の情報の閲覧と更新を、役割で制限する |

## 未決・次の工程

- 技術は [技術スタック](./tech_stack.md) と ADR-0005 で決定済み（Java 25、Spring Boot 4、MyBatis、PostgreSQL、H2）。
- JIG が認識できるよう、パッケージは `com.example.bouquet.<unit>.domain.model.…`、サービスは `@Service`、出力は `@Repository`・`@Mapper` とする（[技術スタック](./tech_stack.md) のドキュメント生成の運用）。
- 確保の排他は PostgreSQL で検証する（H2 では検証しない）。
- 認証は、Spring Security によるパスワード認証と OTP の二段階認証とする（[ADR-0007](../../adr/bouquet/0007-authentication.md)）。実装と、認証を置く Unit の設計は Bolt 3 で行う（[Bolt 3 計画](../../development/bouquet/bolt_3_plan.md)）。
- 仕入先への連絡の手段は未確定事項 8 の決定後に、ポート（外部連絡）の実装を決める。
- データモデルとドメインモデルは、Unit ごとに Construction で詳細化する。
