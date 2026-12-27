---
type: Review
title: "レビュー結果 - Bolt 7（unit-date-change の届け日の変更の申込と判断）の開発成果物（2026-12-27）"
description: "Bolt 7 の届け日の変更（US-17・US-18）を、XP エージェント 5 名で並列レビューした統合結果と、対応方針。"
tags: [review, datechange, bolt-7]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-27T00:47:28Z }
---

# レビュー結果 - Bolt 7

## レビュー対象

`e8a9d2b`〜HEAD の `apps/bouquet`（V7、`datechange`、`order` の届け日の変更、`stock` の試算、画面、受入シナリオ 17 件）と関連文書。

## 総合評価

確定の経路（申込の行ロック → 在庫 → 受注の条件つき更新）、ロック順序、申込中を 1 件に絞る UNIQUE は、5 名とも妥当と評価した。弱いのは、(1) 不可になった得意先が次に何をすればよいか分からないこと、(2) 期限を過ぎて残った申込の扱い、(3) 原子性・並行のテストが失敗点 1 か所・在庫に余裕のある状況に偏っていること、(4) 設計文書の一部が実装後の姿と合っていないこと。

## 高重要度の指摘と対応方針

| # | 指摘 | 指摘元 | 対応方針 |
| :--- | :--- | :--- | :--- |
| 1 | 日付入力が文字入力で、注文画面のカレンダーと違う | user-rep | **修正済み**（`type="date"`） |
| 2 | 申込の一覧が申込の古い順で、出荷日の近い申込が埋もれる | user-rep | **修正済み**（いまの届け日が近い順） |
| 3 | 不可のとき、理由と次の行動が書かれていない | user-rep | **修正済み**（在庫の都合・再申込・電話の案内） |
| 4 | US-17・18 に決定前の仮定が残る | writer | **修正済み**（ADR-0010 の決定を記載） |
| 5 | 確定の途中失敗の検証が 1 か所（`applyDeliveryDateChange` の false）だけ。`decide` の false・`StockViolation` の経路が未検証 | tester | **次 Bolt へ**（spy で追加する） |

## 中・低の指摘と対応

| # | 指摘 | 対応 |
| :--- | :--- | :--- |
| 6 | `DateChangeStatusAdvice` が全コントローラーに効く | **修正済み**（`order.adapter.web` に限定） |
| 7 | ArchUnit 規則 1 の説明と対象のずれ（`stock.domain` 全体を読める） | **修正済み**（simulation 以外を禁止する規則を追加。38 件） |
| 8 | 状態をラベル文字列で判定 | **修正済み**（`StatusView.confirmed/rejected`） |
| 9 | `adminMark` の名前が得意先の画面と合わない | **修正済み**（`openMark`） |
| 10 | ADR §5・§7 に `previewMove`・テンプレートの結合が無い | **修正済み** |
| 11 | demo-shop は受注がなく、申込中の確認は demo-customer-1 | **修正済み**（手順書） |
| 12 | 期限を過ぎても判断されない申込の扱い | 手順書に「不可にして閉じる」と記載。**自動で閉じる仕組みは次 Bolt** |
| 13 | メニューに申込の件数が出ない／連絡先が判断画面に無い／判断への直接リンク | **次 Bolt へ** |
| 14 | `DateChangeService` の catch・文言の重複、`obstacle` の仮の日付、完全修飾名 | **次 Bolt へ**（リファクタリング） |
| 15 | 期限切れ後の確定・複数単品の不可・実在庫の奪い合い・確定と出荷の並行のテスト、成功メッセージの描画テスト | **次 Bolt へ** |
| 16 | メール通知なし、監査はログのみ | **受け入れた範囲**。本番運用の前に判断（返済時期を次の計画に書く） |
| 17 | V7 に D-3（`last_used_at`）が同居、`AdminOrderController` の分岐は別件 | 記録のみ（分けない） |
| 18 | `@concurrency` タグが順次実行を指す | 次 Bolt でコメントかタグ名を直す |

## 検査の実績

全体テスト 1098 件（スキップ 0・失敗 0）を 3 回、受入 149 件、PIT 変異 91%（datechange.domain 95%）・行 92%、`dependencyCheckAnalyze` 調査 119 件・脆弱性 0、`okf:check` ERROR 0。

## 5 名の担当

xp-programmer、xp-tester、xp-architect、xp-technical-writer、xp-user-representative（読み取り専用）。
