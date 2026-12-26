# 制約の一覧（Constraint Register）- フレール・メモワール WEB ショップ

## 技術の制約

| ID | 制約 | 影響 | Source |
| :--- | :--- | :--- | :--- |
| C-T01 | つなぐ既存システムはない。電話注文や配送手配は手作業のまま並行して続く | システムの外の業務とデータが二重になる。切り替え期間の運用で吸収する | feasibility-questions Q1 |
| C-T02 | カード情報は保存も処理もしない。決済はクレジットカードの事前登録で済んでいる | 請求・決済の機能は作らない | feasibility-questions Q2、要件定義 BR-09 |
| C-T03 | 在庫推移は、品質維持日数・購入単位・リードタイムを考慮して日別に出す | マスタデータの正確さが表示の価値を左右する | デッキ 6・7 章 |
| C-T04 | 発注の判断は人が行う。システムは判断材料を出すだけ | 自動発注は作らない | intent-statement（ずっと作らないもの）、デッキ 4・7 章 |
| C-T05 | 言語・フレームワーク・動かす環境は、まだ決めない | 後の技術スタック選定とインフラ設計で決める | feasibility-questions Q3・Q6 |

## 組織の制約

| ID | 制約 | 影響 | Source |
| :--- | :--- | :--- | :--- |
| C-O01 | フルスタックの開発者 1〜2 名。テスターは開発者が兼任し、TDD で品質を守る | 並行して作れる量が少ない。1 人が抜けると止まる | feasibility-questions Q3、デッキ 8 章 |
| C-O02 | スコープと優先順位はプロダクトオーナー 1 名が決める | 判断待ちが進み具合を左右する | intent-capture Q6 |
| C-O03 | 最初のバージョンは分析完了から 5 週間が目安。時間と予算は調整できる | 遅れはスコープではなく時間で吸収する（品質は固定） | feasibility-questions Q4、デッキ 9・10 章 |
| C-O04 | 切り替え時は、電話注文を含む既存業務と並行して運用する | 並行期間は、スタッフが 2 つのやり方を使い分ける | feasibility-questions Q5、デッキ 7 章 リスク 2・4 |

## 規制の制約

| ID | 制約 | 影響 | Source |
| :--- | :--- | :--- | :--- |
| C-R01 | 個人情報保護法に沿って、得意先と届け先の個人情報（氏名・住所・電話番号）を扱う | 利用目的の明示、安全な保管、アクセスの制限が要る | feasibility-questions Q2、要件定義（届け先の情報） |
| C-R02 | カード情報を扱わないため、PCI DSS の対象外 | カード情報を扱う機能を後で足す場合は、この制約を見直す | feasibility-questions Q2 |

## Sources

- `ideation/intent-capture/intent-statement.md`
- `ideation/feasibility/feasibility-questions.md`（Q1〜Q6）
- `docs/strategy/inception_deck.md`
- `docs/requirements/bouquet/requirements_definition.md`

## Assumptions & Open Questions

- [assumption] 個人情報の扱いは、法令の一般的な義務（利用目的の明示・安全管理）を満たせば足りる。業界独自の規制はない。
