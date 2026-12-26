# Component Inventory

**業務のコンポーネントは、まだ 1 つもありません。** 以下の 18 件は、空の予定地（apps-bouquet）を除き、運用・ドキュメント・開発環境のためのものです。問題点の番号（TD-xx）は [code-quality-assessment.md](code-quality-assessment.md) を指します。

## アプリケーション

### apps-bouquet

- **場所**：`apps/bouquet/`
- **責務**：WEB ショップ本体の予定地です。中身は `.gitkeep` だけです。
- **依存**：なし

## 運用タスク

### gulp-entrypoint

- **場所**：`gulpfile.js`
- **責務**：`.env` を読み込み、7 つのタスク群を登録します。`npm start` が使う `spec` も定義します。
- **依存**：dotenv、gulp、下の各タスク群（release-tasks を除く）

### mkdocs-tasks

- **場所**：`ops/scripts/mkdocs.js`
- **責務**：ドキュメントサイトの起動、停止、ビルド、表示です。
- **依存**：shared-helpers、mkdocs-site、Docker
- **問題点**：TD-07

### manual-tasks

- **場所**：`ops/scripts/manual.js`
- **責務**：`docs/manual/` の Markdown を HTML に変換し、`apps/manual/` に出力します。変換元はまだありません。
- **依存**：marked、plantuml-encoder、PlantUML サーバー

### journal-tasks

- **場所**：`ops/scripts/journal.js`
- **責務**：Git の履歴から、日付ごとの作業履歴を `docs/journal/` に作ります。
- **依存**：Git
- **問題点**：TD-09

### vault-tasks

- **場所**：`ops/scripts/vault.js`
- **責務**：`.env` を AES-256-GCM で暗号化し、`.env.vault` との間で変換します。
- **依存**：Node.js の標準モジュールだけ
- **問題点**：TD-10

### ssh-tasks

- **場所**：`ops/scripts/ssh.js`
- **責務**：SSH と SCP の共通関数と、接続確認のタスクです。共通関数を使うデプロイスクリプトはまだありません。
- **依存**：`ssh`、`scp`、`<PREFIX>_SSH_*` の環境変数
- **問題点**：TD-08

### sonar-local-tasks

- **場所**：`ops/scripts/sonar_local.js`
- **責務**：ローカルの SonarQube の構築、スキャン、Quality Gate の確認です。sbt、Maven、Gradle、sonar-scanner に対応します。
- **依存**：shared-helpers、sonarqube-local-stack、`curl`、`SONAR_TOKEN`
- **問題点**：TD-03、TD-04

### okf-tasks

- **場所**：`ops/scripts/okf.js`
- **責務**：`docs/` が OKF v0.2 の形式に合うかを確かめ、可視化します。
- **依存**：shared-helpers、Python、`.claude/skills/migrating-okf/scripts/okf_check.py`、外部リポジトリ `open-knowledge-format`

### release-tasks

- **場所**：`ops/scripts/release.js`
- **責務**：品質ゲート、バージョンの更新、CHANGELOG の生成、コミットとタグ付けです。**登録されていないため使えません。**
- **依存**：Git、npm、未定義の npm scripts と `deploy:prd`
- **問題点**：TD-01、TD-02

### shared-helpers

- **場所**：`ops/scripts/shared.js`
- **責務**：Docker の確認、環境変数の整理、ブラウザーの起動です。
- **依存**：Docker CLI
- **利用元**：mkdocs-tasks、okf-tasks、sonar-local-tasks

## ドキュメント

### docs-bundle

- **場所**：`docs/`（`docs/assets/` を除く）
- **責務**：戦略、要件、各カテゴリの索引、汎用ガイド、テンプレートです。bouquet の実文書は要件定義の初稿だけです。
- **依存**：なし

### mkdocs-site

- **場所**：`mkdocs.yml`、`docs/assets/`、`ops/docker/mkdoc/Dockerfile`、`docker-compose.yml` の `mkdocs` と `plantuml`
- **責務**：`docs-bundle` をサイトとして表示、生成します。
- **依存**：docs-bundle、CDN の Mermaid と MathJax、PlantUML サーバー

## 環境と CI

### sonarqube-local-stack

- **場所**：`ops/docker/sonarqube-local/docker-compose.yml`
- **責務**：SonarQube と、その専用の PostgreSQL を動かします。この PostgreSQL は WEB ショップ用ではありません。
- **依存**：Docker
- **問題点**：TD-04

### dev-container

- **場所**：`Dockerfile`、`docker-compose.yml` の `dev`、`.devcontainer/devcontainer.json`
- **責務**：Ubuntu 24.04 の開発環境です。Node.js、Python、Nix、GitHub CLI、AI CLI 4 種、Playwright を含みます。
- **依存**：Docker、各配布元のサイト
- **問題点**：TD-05、TD-11

### nix-dev-shells

- **場所**：`flake.nix`、`flake.lock`、`ops/nix/`
- **責務**：共通シェル 1 つと、12 言語分の開発シェルです。
- **依存**：Nix、nixpkgs（`flake.lock` で固定）
- **問題点**：TD-12

### github-workflows

- **場所**：`.github/workflows/mkdocs.yml`、`.github/workflows/docker-publish.yml`
- **責務**：ドキュメントを GitHub Pages に、開発コンテナを GHCR に公開します。テストは実行しません。
- **依存**：mkdocs-tasks、dev-container
- **問題点**：TD-06

### agent-skills

- **場所**：`.agents/skills/`
- **責務**：分析、開発、運用の手順を書いた汎用の AI スキル 62 件です。今回は名前と概要だけを確認しました。
- **依存**：`@k2works/claude-code-booster` が配布元
