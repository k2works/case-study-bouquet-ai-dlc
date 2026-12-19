# 調査結果：case-study-bouquet-ai-dlc

## Developer Code Scan Results

対象コミットは `630b136398bbfca3ea79be2f13199d4f221498ca` です。ファイルを読むだけで、テスト、ビルド、プログラムは動かしていません。「動かない見込み」と書いたものは、コードを読んだ判断です。

### Scan Coverage

- **Analyzed deeply**:
  - `apps/`
  - `ops/`
  - `.github/`（`workflows/` の 2 ファイルだけがある）
  - `.devcontainer/`
  - `docs/requirements/`
  - `docs/strategy/`
  - `docs/adr/`
  - `docs/design/`
  - `docs/development/`
  - `docs/journal/`
  - `docs/operation/`
  - `docs/review/`
  - `docs/article/`
  - `docs/assets/`
  - `docs/index.md`
  - `docs/log.md`
  - `package.json`
  - `gulpfile.js`
  - `Dockerfile`
  - `docker-compose.yml`
  - `flake.nix`
  - `flake.lock`
  - `mkdocs.yml`
  - `README.md`
  - `AGENTS.md`
  - `CLAUDE.md`
  - `.gitignore`
  - `.gitattributes`
  - `.env.example`（変数名だけを見た）
- **Skimmed only**:
  - `docs/reference/`（汎用の開発ガイド 52 件。一覧と、アプリの置き場と環境構築に関わる見出しだけを見た）
  - `docs/template/`（テンプレート。一覧と、開発環境セットアップ手順書の見出し、README だけを見た）
  - `.agents/`（他の AI ツール用のスキル置き場。存在だけを確かめた）
  - `package-lock.json`（直接の依存 5 つの版だけを見た）
  - `.env.vault`（暗号化されたファイル。復号していない）
- **Left out**:
  - `node_modules/`（依存。`.gitignore` の対象）
  - `.idea/`（IDE の設定。`.gitignore` の対象）
  - `.claude/`、`aidlc/`（AI-DLC の導入物と作業場所）

### Packages Found

- `case-study-bouquet-ai-dlc`（0.0.0）— npm パッケージ — JavaScript（ES Modules）— 文書サイトと運用作業の Gulp タスク。WEB ショップのアプリではない
- `apps/bouquet/` — 空の置き場（`.gitkeep` だけ）— 言語なし — WEB ショップのアプリを置く予定の場所

### Build System

- **Type**: npm と Gulp。ほかに Docker、Docker Compose、Nix Flakes、MkDocs
- **Config Files**: `package.json`、`package-lock.json`、`gulpfile.js`、`Dockerfile`、`docker-compose.yml`、`ops/docker/mkdoc/Dockerfile`、`ops/docker/sonarqube-local/docker-compose.yml`、`flake.nix`、`flake.lock`、`ops/nix/`、`mkdocs.yml`、`.devcontainer/devcontainer.json`
- **Build Dependencies**: `gulpfile.js` → `ops/scripts/` の 7 モジュール（mkdocs、manual、journal、vault、ssh、sonar_local、okf）。mkdocs、okf、sonar_local → `shared.js`。`release.js` はどこからも読み込まれていない

### APIs Discovered

- HTTP API、GraphQL、gRPC、メッセージ — なし — 0 件
- Gulp タスク — `ops/scripts/` と `gulpfile.js` — 登録済み 35 件と `spec`、未登録 13 件（`release.js`）
- npm scripts — `package.json` — 16 件
- JavaScript の公開関数 — `shared.js` 3 件、`ssh.js` 4 件
- 外部 API の呼び出し — `sonar_local.js` — SonarQube Web API 4 種類

### Frameworks & Libraries

- gulp — 5.0.1 — タスクの実行
- dotenv — 17.2.3 — `.env` の読み込み
- marked — 18.0.9 — マニュアルの HTML 変換
- plantuml-encoder — 1.4.0 — PlantUML の図の URL 作成
- @k2works/claude-code-booster — 8.0.0 — AI エージェント用テンプレートの導入
- WEB のフレームワーク、データベース、ORM、テスト、Lint のライブラリ — なし

### Test Coverage

- **Test Directories**: なし
- **Test Frameworks**: なし
- **Coverage Config**: absent

### Code Quality Indicators

- **Linting**: 設定なし（ESLint、Prettier、EditorConfig、TypeScript のいずれもない）
- **CI/CD**: `.github/workflows/mkdocs.yml`（main への push で文書サイトを公開）、`.github/workflows/docker-publish.yml`（タグの push で開発コンテナを公開）。テスト、Lint、プルリクエストの検査はない
- **Documentation**: `README.md` と `docs/` は詳しい。運用スクリプトの多くに JSDoc がある。`AGENTS.md` は未記入の欄が多い

### Technical Debt Signals

- `ops/scripts/release.js` が `gulpfile.js` に登録されていない。前提の npm scripts（`lint`、`test`、`build`、`test:e2e`。355、360、365、370 行）も、タスク `deploy:prd`（428〜430 行）も、リポジトリにない
- `release.js` は版を上げたあと `package.json` と `CHANGELOG.md` だけをコミットし（236 行）、`npm version` が書き換える `package-lock.json` を含めない
- `sonar_local.js` の `sonar-local:setup` は、環境変数の DB パスワードを、git で管理している `ops/docker/sonarqube-local/docker-compose.yml` に書き込む
- `sonar_local.js` の既定のスキャン対象は、ルートの `src`。このフォルダはなく、`sonarqube.config.json` もない
- `mkdocs:stop` は `docker compose down`（`mkdocs.js` 66 行）なので、同じ compose にあるほかのサービスも止める
- `.env.example` の `MKDOCS_PORT` は使われておらず、ポートは 8000 に固定されている
- `.gitignore` に `target/`、`bin/`、`obj/`、`.gradle/` などがない
- `ops/nix/shells/shell.nix`（27、37 行）は、利用者のホームの `.vimrc` と `.tmux.conf` を置き換える

## Handoff Summary

- **Intent-relevant finding**: 作る対象のアプリは、コードが 1 行もない。`apps/` と `apps/bouquet/` には空の `.gitkeep` があるだけで、画面、API、データベース、テスト、アプリ用のビルド設定のいずれもない。変更や互換を考えるべき既存のアプリはなく、使えるのは周りの土台（開発環境、文書サイト、運用スクリプト）と計画文書だけである
- **Risks / follow-up**:
  - 要件定義の初稿（`docs/requirements/bouquet/requirements_definition.md`）は計画であり、実装ではない。しかも、承認済みの最初の版の範囲と食い違う。現在の在庫と入荷予定の直接入力、スタッフのログインが、初稿のユースケース、画面、業務ルールにない
  - 最初の版では出荷を登録しないため、受注を「受注済」から先に進める手段がない。在庫を使う順（入荷日の古い順か）も決まっていない。どちらも在庫推移の計算に影響する
  - テスト、Lint、CI は一から要る。組織のルール（`org.md`）が mvp に求める、カバレッジ 80% とマージ前の CI 実行を支えるものはまだない
  - 設計、ADR、運用手順書は、すべて「未作成」の一覧だけである
