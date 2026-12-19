# RAID ログ（リスク・仮定・課題・依存）- フレール・メモワール WEB ショップ

## Risks（リスク）

| ID | リスク | 影響度 | 対策 | Source |
| :--- | :--- | :--- | :--- | :--- |
| R-1 | マスタデータ（品質維持日数・購入単位・リードタイム）が不正確で、在庫推移が発注判断に使えない | 高 | 最初のバージョンの前に、プロダクトオーナーと仕入スタッフがマスタデータを整える | デッキ 7 章 リスク 1、constraint-register C-T03 |
| R-2 | 得意先が WEB 注文に慣れず、定着しない | 中 | 画面をシンプルにし、電話注文も並行して受け付ける | デッキ 7 章 リスク 2 |
| R-3 | 切り替え時に業務が混乱する | 中 | 段階的にリリースし、既存業務と並行運用する期間を設ける | デッキ 7 章 リスク 4、feasibility-questions Q5 |
| R-4 | 開発者が 1〜2 名のため、1 人が抜けると開発が止まる | 中 | TDD とドキュメントで、引き継げる状態を保つ | constraint-register C-O01 |
| R-5 | 指標の現状値を測らないまま使い始め、効果を判定できない | 中 | 最初のバージョンを使い始める前に、プロダクトオーナーが現状値を測る | intent-statement（仮定） |
| R-6 | 個人情報が漏れる | 高 | アクセスを制限し、安全に保管する。具体策は非機能要件で決める | constraint-register C-R01 |

## Assumptions（仮定）

| ID | 仮定 | Source |
| :--- | :--- | :--- |
| A-1 | 各指標を測れる時期は、指標 2 がフェーズ 1、指標 1 がフェーズ 2 以降、指標 3〜5 がフェーズ 3 以降 | intent-statement（仮定、承認済み） |
| A-2 | フェーズ 2・3 は、この Intent の後続の Bolt として作る | intent-statement（仮定、承認済み） |
| A-3 | 指標の現状値は、最初のバージョンを使い始める前にプロダクトオーナーが測る | intent-statement（仮定、承認済み） |
| A-4 | マスタデータは、プロダクトオーナーと仕入スタッフが最初のバージョンの利用開始までに用意できる | feasibility-assessment（仮定） |
| A-5 | 個人情報の扱いは、法令の一般的な義務を満たせば足りる | constraint-register（仮定） |

## Issues（課題・未決事項）

| ID | 課題 | 決める時期 | Source |
| :--- | :--- | :--- | :--- |
| I-1 | 得意先の会員登録とログインの方式。クレジットカードの事前登録との関係 | 要件分析 | 要件定義 未確定事項 6 |
| I-2 | 電話での注文を、スタッフが代わりに登録できるようにするか | 要件分析 | 要件定義 未確定事項 7、デッキ 7 章 リスク 2 |
| I-3 | 品質維持期限のアラートを出すか、在庫推移表示で足りるか | 要件分析 | デッキ 4 章（未決定） |
| I-4 | 配送担当の関わり方（意見を出す人に含めるか、懸念） | ステークホルダーとの確認時 | stakeholder-map（仮定） |

## Dependencies（依存）

| ID | 依存先 | 内容 | Source |
| :--- | :--- | :--- | :--- |
| D-1 | プロダクトオーナー | スコープと優先順位の判断、区切りごとのフィードバック | intent-capture Q6・Q7 |
| D-2 | 仕入スタッフ | 花材のマスタデータ（品質維持日数・購入単位・リードタイム）の提供 | R-1 |
| D-3 | 技術スタック選定・インフラ設計 | 言語・フレームワーク・動かす環境の決定 | constraint-register C-T05 |

## Sources

- `ideation/intent-capture/intent-statement.md`
- `ideation/intent-capture/stakeholder-map.md`
- `ideation/feasibility/feasibility-questions.md`（Q1〜Q6）
- `docs/strategy/inception_deck.md`（4・7・8 章）
- `docs/requirements/bouquet/requirements_definition.md`（未確定事項）

## Assumptions & Open Questions

- [assumption] A-4・A-5 は、このステージで置いた仮定です。A-1〜A-3 は、意図のまとめで承認された仮定を引き継いでいます。
