# Developer Scan — case-study-bouquet-ai-dlc

## Developer Code Scan Results

対象コミットは `cad8ea0f0daafe2cd32f6dadc1994a63b55faaa3` です。ファイルの読み取りだけを行い、テスト、ビルド、スクリプトは実行していません。したがって、以下の「動かない」という指摘は、すべてコードを読んで判断したものです。

**アプリケーションコード、API、データベース、テストは、まだ 1 つも存在しません。** `apps/` と `apps/bouquet/` にあるのは空の `.gitkeep` だけです。存在するのは、ドキュメント（`docs/`）と、運用・ドキュメント用のツール群です。

### Scan Coverage

- **Analyzed deeply**:
  - `apps/`（空であることを確認）
  - `ops/scripts/`（全 9 ファイル）
  - `ops/docker/`
  - `ops/nix/environments/`（12 言語）
  - `ops/nix/shells/shell.nix`
  - `.github/workflows/`
  - `.devcontainer/`
  - `gulpfile.js`、`package.json`、`mkdocs.yml`、`Dockerfile`、`docker-compose.yml`、`flake.nix`、`flake.lock`
  - `.env.example`、`.gitignore`、`.gitattributes`（AI-DLC の区間を除く）
  - `README.md`、`AGENTS.md`、`CLAUDE.md`
  - `docs/strategy/`、`docs/requirements/`
  - `docs/adr/`、`docs/article/`、`docs/design/`、`docs/development/`、`docs/journal/`、`docs/operation/`、`docs/review/`（いずれも索引のみ）
  - `docs/assets/`、`docs/index.md`、`docs/log.md`
- **Skimmed only**:
  - `docs/reference/`（汎用ガイド 52 件と索引。本文を通して読んだのは `ドキュメント構成ガイド.md` など一部で、残りは見出しとキーワード検索だけ）
  - `docs/template/`（テンプレート 18 件と索引。手順書は見出しだけ）
  - `.agents/skills/`（汎用スキル 62 件。名前と概要だけ）
  - `ops/nix/shells/.vimrc`、`ops/nix/shells/.tmux.conf`（個人用のエディター・端末設定）
  - `package-lock.json`（直接依存の版、件数、ライセンス、インストールスクリプトの有無だけを検索）
- **Left out**:
  - `node_modules/`（依存フォルダー）
  - `.idea/`（IDE の設定）
  - `.env.vault`（暗号化された秘密情報。開いていない）
  - AI-DLC の導入物（`.claude/`、`aidlc/`、共有ファイル内の AI-DLC 区間）

### Packages Found

- `case-study-bouquet-ai-dlc`（ルート、0.0.0）— npm パッケージ — JavaScript（ES Modules）— 運用・ドキュメント用の Gulp タスク。アプリケーションではありません。`package.json:4` の `main` が指す `index.js` は存在しません。
- `apps/bouquet` — 空のディレクトリ — 言語は未定 — WEB ショップ本体の予定地

### Build System

- **Type**: npm + Gulp（タスクランナー）、MkDocs（ドキュメント）、Docker / Docker Compose、Nix flake（開発シェル）
- **Config Files**: `package.json`、`package-lock.json`、`gulpfile.js`、`mkdocs.yml`、`Dockerfile`、`docker-compose.yml`、`ops/docker/mkdoc/Dockerfile`、`ops/docker/sonarqube-local/docker-compose.yml`、`flake.nix`、`flake.lock`、`.devcontainer/devcontainer.json`
- **Build Dependencies**:
  - `gulpfile.js` → `ops/scripts/{mkdocs,manual,journal,vault,ssh,sonar_local,okf}.js`
  - `ops/scripts/{mkdocs,okf,sonar_local}.js` → `ops/scripts/shared.js`
  - `ops/scripts/release.js` → どこからも読み込まれていない
  - アプリケーションをビルドする設定はない

### APIs Discovered

- アプリケーションの API — なし — 0 件
- 開発者向けの入口 — `gulpfile.js` から使える Gulp タスク 36 件（`ops/scripts/` の 35 件と `spec`）と、`package.json` の npm scripts 16 件

### Frameworks & Libraries

- gulp — `^5.0.0`（lock は 5.0.1）— タスクランナー
- dotenv — `^17.2.3`（lock は 17.2.3）— `.env` の読み込み
- marked — `^18.0.9`（lock は 18.0.9）— ユーザーマニュアルの HTML 変換
- plantuml-encoder — `^1.4.0`（lock は 1.4.0）— PlantUML の URL 生成
- @k2works/claude-code-booster — `^8.0.0`（lock は 8.0.0）— AI スキルと雛形の配布
- WEB フレームワーク、ORM、テストライブラリ — なし

### Test Coverage

- **Test Directories**: なし
- **Test Frameworks**: なし
- **Coverage Config**: absent

### Code Quality Indicators

- **Linting**: リンターとフォーマッターの設定はない。SonarQube のローカル環境を作るタスクはあるが、対象を定義する `sonarqube.config.json` がない
- **CI/CD**: `.github/workflows/mkdocs.yml`（main への push で GitHub Pages に公開）、`.github/workflows/docker-publish.yml`（タグの push で開発コンテナを GHCR に公開）。テストや lint を実行するワークフローはない
- **Documentation**: README とドキュメントサイトはある。`ops/scripts/` の JSDoc は整っている。bouquet の設計、ADR、運用手順書はすべて未作成

### Technical Debt Signals

TODO、FIXME、lint の抑止コメントは、`ops/` とルートの設定ファイルにはありません。問題点は次のとおりです。

- `gulpfile.js:9-24` が `ops/scripts/release.js` を読み込まず、リリースタスクを使えない
- `ops/scripts/release.js:355,360,365,370` が、`package.json` にない `lint`・`test`・`build`・`test:e2e` を呼ぶ
- `ops/scripts/release.js:428-430` が、どこにも定義されていない `deploy:prd` を参照する
- `ops/scripts/release.js:19-31` が `apps/` の 1 階層下しか探さない
- `ops/scripts/release.js:236` が `package-lock.json` をステージングしない
- `ops/scripts/sonar_local.js:347-349` が、Git 管理下の Compose ファイルを DB パスワード入りで上書きする
- `ops/scripts/sonar_local.js:538-541` が、Quality Gate の不合格でも正常終了する
- `ops/scripts/sonar_local.js:34-42,302-309` の既定の対象は、存在しないルート直下の `src`
- `ops/scripts/mkdocs.js:47` が、Docker が使えないときに何も作らず正常終了する
- `ops/nix/shells/shell.nix:24-39` が、`$HOME` の `.vimrc` と `.tmux.conf` を確認なしで置き換える
- `docker-compose.yml:2-11` の `dev` にポート公開がなく、データベースのサービスもない
- `ops/scripts/journal.js:49,82,149` が、全コミットの差分をそのまま `docs/journal/` に書き出す
- `gulpfile.js:22` の `ssh:*` タスクは本番（`PRD`）にしか向かない

## Handoff Summary

- **Intent-relevant finding**: WEB ショップは実質的に新規開発です。`apps/bouquet/.gitkeep` しかなく、言語、フレームワーク、データベースはどれも決まっていません（`docs/design/bouquet/index.md:40` の「技術スタック選定」は未作成）。また、要件定義ではフェーズ 1（MVP）に在庫推移の把握（`docs/requirements/bouquet/requirements_definition.md:378`）を含めていますが、在庫を生む入荷と、入荷予定の元になる発注はフェーズ 2 です（同 379〜380 行、在庫推移の構成要素は 634〜639 行）。MVP の範囲だけでは、在庫推移を計算する元データがそろいません。
- **Risks / follow-up**:
  - 要件定義は `status: draft` で、未確定事項が 12 件あります（`docs/requirements/bouquet/requirements_definition.md:1003-1020`）。
  - 決済の扱いが文書の間で食い違っています。ビジネスアーキテクチャは「決済処理を行うシステム」（`docs/strategy/business_architecture.md:340`）とし、インセプションデッキは決済処理の実装をスコープ外（`docs/strategy/inception_deck.md:73`）としています。
  - リリース、SonarQube、CI は、そのままではアプリケーションの品質ゲートとして使えません（上の Technical Debt Signals を参照）。
  - `AGENTS.md:20-26` は存在しない `src/` と `tests/` を示します。実際の配置規約は `docs/reference/ドキュメント構成ガイド.md:110-130` の `apps/<project>/` です。
