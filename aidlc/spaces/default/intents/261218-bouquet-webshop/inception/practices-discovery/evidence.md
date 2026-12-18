# Evidence - プラクティスの根拠

## 調べたもの

| 対象 | 分かったこと |
| :--- | :--- |
| `CLAUDE.md`、`AGENTS.md` | 開発の進め方、承認が必要な操作、TDD、コミット規約 |
| `docs/reference/` のガイド 5 件（開発、コーディングとテスト、計画、テスト戦略、リリース） | 推奨の進め方と品質基準。汎用の資料で、数値が互いに違う箇所がある |
| `git log`、`git branch -a`、`git reflog main`（読み取りのみ） | ブランチとコミットの実際 |
| `.github/workflows/`、`package.json`、`gulpfile.js`、`ops/scripts/release.js`、`ops/scripts/sonar_local.js`、`Dockerfile`、`docker-compose.yml` | CI、リリース、品質確認、開発環境の仕組み |
| `aidlc/spaces/default/codekb/case-study-bouquet-ai-dlc/` の `code-structure.md`、`technology-stack.md`、`dependencies.md`、`code-quality-assessment.md`、`architecture.md`、`business-overview.md` | アプリケーションのコード、テスト、lint の設定がないこと。ツール群の負債（TD-01〜TD-12） |
| `ideation/feasibility/` の 3 件 | オーナーが確認した体制、TDD、品質固定、環境の決定時期 |
| `aidlc/spaces/default/memory/org.md`、`team.md` | 既定のルール。調べた時点で `team.md` は空 |
| `practices-discovery-questions.md` | オーナーの回答（Q1〜Q10）と要約の確認 |

`.env` と `.env.vault` は開いていません。GitHub 上の設定（ブランチ保護、Pull Request の履歴）も見ていません。作業は主担当の 1 エージェントだけで行い、他のエージェントのレビューはありません。

## 確かめた事実

- **ブランチ**：`main` の 10 コミットは一直線で、マージコミットも Pull Request の番号もありません。`develop` とリリースブランチはなく、タグは 0 件です。
- **コミット**：12 コミットすべてが日本語の Conventional Commits です。`Co-Authored-By` 行は、AI-DLC を導入した直近の 2 件だけにあります。
- **ウォーキングスケルトン**：`CLAUDE.md:34` に明記され、スコープ `mvp` も `skeleton: on` です。
- **テスト**：TDD は `CLAUDE.md:36`、`AGENTS.md:72`、`feasibility-questions.md` Q3 で一致しています。テスト戦略は Standard です（`aidlc-state.md:21`）。
- **デプロイ**：今あるのは、`main` への push でドキュメントサイトを公開する `mkdocs.yml` だけです。
- **コードの規約**：リンターとフォーマッターはありません。アプリケーションの置き場所は `apps/bouquet/` です（`ドキュメント構成ガイド.md:112-124`）。

## インタビューの決定

オーナーはすべて A を選び、要約を「Looks correct」で確認しました。

| # | 決定 | 決めた理由の背景 |
| :--- | :--- | :--- |
| Q1 | `main` へは Pull Request で入れる。テストと lint の合格が条件。承認者の人数は必須にしない | `main` への push でサイトが公開される。オーナー 1 名では、自分の Pull Request を承認できない |
| Q2 | 個々のコミットを残し、マージコミットで入れる | スカッシュは `AGENTS.md:79` のルールと合わず、CHANGELOG の分類も失われる（`release.js:124-153`） |
| Q3 | `aidlc/` を正とし、確定した設計と ADR を `docs/` に反映する | `CLAUDE.md:37` と AI-DLC で置き場所が違っていた |
| Q4 | ウォーキングスケルトンを作る。商品を 1 件登録し、注文し、受注として確認するまで | 顧客側とスタッフ側の両方を通り、バックログの順番とも合う |
| Q5 | 全体 80% が必須。業務ルールの部分は 90% が目標 | 必須の値は `org.md:66-67` の行カバレッジ 80% と同じ |
| Q6 | E2E テストは、Bolt ごとに主要な流れを 1〜数本 | ガイドとリリースの品質ゲートで、E2E の扱いが違っていた |
| Q7 | 開発者のパソコンと CI で動くところまで。ステージングは環境ができてから | 動かす環境が未定で、運用フェーズも計画外 |
| Q8 | 標準ツールの推奨設定。警告 0 件と循環的複雑度 10 以下が必須 | 機械で判定できる |
| Q9 | `AGENTS.md` のコミットの 3 ルールを必須にする | `AGENTS.md` に未記入の雛形の欄があり、確認が必要だった |
| Q10 | 承認済みのステップ計画に載っているファイルは、承認済みとみなす | `CLAUDE.md:193` の字義どおりでは、1 ファイルごとの確認になる |

次の点は直接は聞いておらず、既存のルールや回答から補いました。承認のときに確認の対象になります。

- 長く残るブランチを作らないこと（`org.md:18-28` の既定）
- `aidlc/` と `docs/` が食い違うときは `aidlc/` に合わせること（Q3 から）
- 計画にない新規ファイルは、あらためて承認を得ること（Q10 から）
- 業務ルールの 90% に届かなくても、マージを止めないこと（Q5 の「目標」から）
- 本番の前にオーナーが承認すること（`org.md:91-93`、`CLAUDE.md:199`）
- リリースを `vX.Y.Z` タグで示すこと（`リリースガイド.md:178`、`release.js:224`）

## 食い違いの扱い

| 内容 | 場所 | 扱い |
| :--- | :--- | :--- |
| 既定のスカッシュと、構造と動作の変更を分けるルール | `org.md:20-21`、`AGENTS.md:79` | Q2 で解決。`org.md:9-12` は、チームの決定が既定を置き換えると定めている |
| 成果物の置き場所 | `CLAUDE.md:37`、`.claude/CLAUDE.md` の Conventions | Q3 で解決。`CLAUDE.md:37` の文面は元のまま |
| ステージングへの自動デプロイの既定 | `org.md:91` | Q7 で解決。環境ができてから適用する |
| E2E の扱い | `コーディングとテストガイド_AI-DLC版.md:740`、`release.js:368-381` | Q6 で解決 |
| 既定のテスト方針が test-after | `org.md:62-65` | 矛盾ではない。方針が未決定のときだけの値で、TDD が優先する |
| 依存関係の追加は確認不要、外部ライブラリの導入は確認必須 | `CLAUDE.md:187`、`CLAUDE.md:196` | 厳しい側を採用。`CLAUDE.md` の文面は元のまま |
| テストの比率が 3 通り | `コーディングとテストガイド_AI-DLC版.md:704-708`、同 740、`テスト戦略ガイド.md:59-75` | 比率は定めない |
| リリースガイドはリリースブランチを前提とする | `リリースガイド.md:301-311` | リリースブランチは作らない |

## ルールの出典

`discovered-rules.md` の並び順です。Q1〜Q10 は `practices-discovery-questions.md` の質問番号です。

| ルール | 出典 |
| :--- | :--- |
| ALWAYS 計画を書き、承認を得てから実行する | `CLAUDE.md:33` |
| ALWAYS 仮定で埋めずに質問する | `CLAUDE.md:33` |
| ALWAYS 新規ファイルの作成は承認を得る | `CLAUDE.md:193`、Q10 |
| ALWAYS そのほかの確認必須の操作は承認を得る | `CLAUDE.md:35`、`CLAUDE.md:194-199` |
| ALWAYS `main` へは Pull Request で入れる | Q1 |
| ALWAYS 最初の Bolt にウォーキングスケルトンを入れる | `CLAUDE.md:34`、Q4 |
| ALWAYS テストを先に書く | `CLAUDE.md:36`、`AGENTS.md:72`、`feasibility-questions.md:39` |
| ALWAYS 全体の行カバレッジ 80% 以上 | Q5、`org.md:66-67` |
| ALWAYS 警告 0 件、循環的複雑度 10 以下 | Q8 |
| ALWAYS Conventional Commits を日本語で書く | `AGENTS.md:78`、`AGENTS.md:80`、Q9 |
| ALWAYS 運用手順書と定義済みのタスクを使う | `CLAUDE.md:203`、`AGENTS.md:48` |
| ALWAYS 正式なタスクとして追加し、手順書に記載する | `CLAUDE.md:210`、`AGENTS.md:52` |
| NEVER 構造と動作の変更を同じコミットに含める | `AGENTS.md:79`、Q9 |
| NEVER テストが失敗している状態でコミットする | `AGENTS.md:73`、Q9 |
| NEVER 独自の一時スクリプトを書く | `CLAUDE.md:203`、`AGENTS.md:48` |
| NEVER 運用スクリプトの置き場に一時ファイルを置く | `CLAUDE.md:209`、`AGENTS.md:51` |

個人情報保護法への対応と、カード情報を扱わないこと（`constraint-register.md` C-R01、C-T02）は、製品の要件なのでルールに入れていません。要件分析で扱います。

## 残る不確かさ

| 内容 | 影響 | 対応する時期 |
| :--- | :--- | :--- |
| Pull Request で動くテスト用の CI がない（TD-06） | マージの条件を機械で確かめられない。計画では CI の整備（3.7）がコード生成（3.5）より後にある | 最初の Bolt を `main` に入れる前 |
| GitHub のブランチ保護の有無を確認していない | Pull Request とテストの合格を強制できているか分からない | CI を整えるとき |
| 言語とフレームワークが未定 | テスト、lint、複雑度のツールとコマンドを決められない | 技術スタック選定 |
| 動かす環境が未定 | ステージングの構成とデプロイの方法を決められない | インフラ設計 |
| `vX.Y.Z` タグで開発コンテナが公開され、`latest` も更新される（`docker-publish.yml:4-6,47`） | アプリケーションのリリースのたびに、関係のないイメージが公開される | 最初のタグを付ける前 |
| リリースタスクが動かない。`release.js` は読み込まれず、`lint` などのコマンドもない（`gulpfile.js:9-24`、`release.js:355-370`、TD-01） | リリースの品質ゲートを使えない | 最初のリリースの前 |
| SonarQube は不合格でも正常終了する（`sonar_local.js:538-541`、TD-03） | 品質ゲートとして数えられない | 使い始める前 |
| `docs/operation/bouquet/` の運用手順書が未作成 | 環境操作のルールが参照する手順がない | 環境を作るとき |
