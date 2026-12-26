# バックログ（Intent Backlog）- フレール・メモワール WEB ショップ

優先順位は MoSCoW（必須・できれば・余裕があれば・今回は作らない）で付けています。最初のバージョンの範囲が決まっていて、数値の評価に使える実績データがまだないためです。ここでの項目は Unit の候補で、正式な Unit は後の Units Generation で決めます。

## 最初のバージョン

| 順 | ID | 項目 | 優先度 | 含むもの | 先に必要なもの | Source |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | B-01 | 商品マスタ | 必須（Must） | 単品の登録（UC-01）、花束の登録（UC-02） | なし | Q1・Q4 |
| 2 | B-02 | 受注 | 必須（Must） | 注文（UC-03）、受注の確認（UC-05） | B-01 | Q1・Q4 |
| 3 | B-03 | 在庫と入荷予定の手入力 | 必須（Must） | 現在の在庫と入荷予定の入力 | B-01 | Q2 |
| 4 | B-04 | 在庫推移 | 必須（Must） | 在庫推移の確認（UC-08） | B-01・B-02・B-03 | Q1・Q4 |
| 5 | B-05 | 電話注文の代行登録 | できれば（Should） | スタッフによる注文の代理登録 | B-02 | Q3 |
| 6 | B-06 | 品質維持期限のアラート | 余裕があれば（Could） | 廃棄が近い単品の通知 | B-04 | Q3 |

## 後のフェーズ（今回は作らない：Won't this time）

| ID | 項目 | フェーズ | 含むもの | 先に必要なもの |
| :--- | :--- | :--- | :--- | :--- |
| B-07 | 発注 | フェーズ 2 | 発注の登録（UC-09） | B-04 |
| B-08 | 入荷 | フェーズ 2 | 入荷の登録（UC-10） | B-07 |
| B-09 | 出荷 | フェーズ 2 | 出荷対象の確認（UC-11）、出荷の登録（UC-12） | B-02 |
| B-10 | 得意先管理と届け先コピー | フェーズ 3 | UC-04、UC-07 | B-02 |
| B-11 | 届け日の変更 | フェーズ 3 | UC-06 | B-02・B-04 |

## 順番の理由

- 商品マスタは、注文と在庫推移の両方の土台なので最初に作ります。
- 受注は、在庫推移の「出庫予定」の元になるため、在庫推移より先に作ります。
- 在庫推移は効果もリスクも大きい機能です（RAID ログ R-1）。最後に作るため、計算の正しさの確認が遅れる点に注意します。マスタデータの準備は、商品マスタができた時点で始めます。

## Sources

- `ideation/intent-capture/intent-statement.md`
- `ideation/feasibility/feasibility-assessment.md`
- `ideation/feasibility/constraint-register.md`
- `ideation/feasibility/raid-log.md`
- `ideation/scope-definition/scope-definition-questions.md`（Q1〜Q5）
- `docs/requirements/bouquet/requirements_definition.md`（ユースケース一覧）

## Assumptions & Open Questions

- [assumption] フェーズ 2・3 の項目は、この Intent の後続の Bolt として作る（intent-statement から引き継ぎ、承認済み）。
- 未確定：B-05 と B-06 を最初のバージョンに入れるか。要件分析で決める。
