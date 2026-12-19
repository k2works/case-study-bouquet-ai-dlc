# 部品の一覧

「アプリでの使い道」には、これから作る WEB ショップから見て、今のまま使えるかどうかを書きます。問題の詳細は [code-quality-assessment.md](code-quality-assessment.md) にあります。

## bouquet アプリ置き場

- **場所**: `apps/bouquet/`
- **役割**: WEB ショップのアプリを置く予定の場所。今は空
- **依存**: なし
- **アプリでの使い道**: ここに一から作る

## Gulp タスクランナー

- **場所**: `gulpfile.js`、`package.json`、`ops/scripts/shared.js`
- **役割**: 運用のタスクを読み込み、登録する。`.env` もここで読み込む
- **依存**: gulp、dotenv、ほかのすべてのスクリプト
- **アプリでの使い道**: 使える。アプリ用のタスク（起動、テスト、ビルド）はまだない

## ドキュメントサイト

- **場所**: `mkdocs.yml`、`ops/scripts/mkdocs.js`、`ops/docker/mkdoc/Dockerfile`、`docs/assets/`、`docker-compose.yml` の `mkdocs` と `plantuml`
- **役割**: `docs/` をサイトにして見せる。Mermaid と PlantUML の図、数式に対応する
- **依存**: Docker
- **アプリでの使い道**: 文書の公開にそのまま使える。`mkdocs.yml` の `nav` に載せた文書だけがメニューに出る

## ユーザーマニュアル生成

- **場所**: `ops/scripts/manual.js`
- **役割**: `docs/manual/` の Markdown を、`apps/manual/` の HTML にする
- **依存**: marked、plantuml-encoder、PlantUML サーバー
- **アプリでの使い道**: マニュアルを書いたあとに使える。今は変換元の `docs/manual/` がなく、動かすとエラーになる

## ジャーナル生成

- **場所**: `ops/scripts/journal.js`
- **役割**: 日ごとのコミットと差分を Markdown にする
- **依存**: git
- **アプリでの使い道**: 使えるが、出力先が文書の規約と合わない

## Vault

- **場所**: `ops/scripts/vault.js`、`.env.vault`
- **役割**: `.env` を暗号化して、git で共有できるようにする
- **依存**: Node.js の crypto。パスワードは `VAULT_PASSWORD` か入力で渡す
- **アプリでの使い道**: 秘密の値の共有に使える

## SSH 運用

- **場所**: `ops/scripts/ssh.js`
- **役割**: サーバーへの接続と、ファイルの転送
- **依存**: `ssh`、`scp`、環境変数。登録のしかたの都合で、タスクは本番（`PRD`）の接続先だけを使う
- **アプリでの使い道**: 最初の版は PC の中だけで動かすため、出番はない

## ローカル SonarQube

- **場所**: `ops/scripts/sonar_local.js`、`ops/docker/sonarqube-local/`
- **役割**: PC の中で SonarQube を動かし、コードを検査する
- **依存**: Docker、`SONAR_TOKEN`。対象の定義は `sonarqube.config.json`（まだない）
- **アプリでの使い道**: 対象の定義を足せば使える。npm、Maven、Gradle、sbt に対応する

## OKF ツール

- **場所**: `ops/scripts/okf.js`
- **役割**: `docs/` が OKF の形式に合うかを確かめ、図にする
- **依存**: Python、`.claude/skills/migrating-okf/scripts/okf_check.py`
- **アプリでの使い道**: 文書を足したときの検査に使える

## リリース（未登録）

- **場所**: `ops/scripts/release.js`
- **役割**: 検査、版の更新、CHANGELOG、コミットとタグ
- **依存**: npm、git と、まだない npm scripts やタスク
- **アプリでの使い道**: 今のままでは使えない

## 開発コンテナ

- **場所**: `Dockerfile`、`docker-compose.yml` の `dev`、`.devcontainer/devcontainer.json`
- **役割**: Ubuntu 24.04 に Node.js 26、Nix、AI ツール、Playwright を入れた開発環境
- **依存**: Docker
- **アプリでの使い道**: 開発の場所として使える。アプリの実行用のイメージではない

## Nix 開発環境

- **場所**: `flake.nix`、`flake.lock`、`ops/nix/`
- **役割**: 共通の環境と、12 言語の環境を用意する
- **依存**: Nix
- **アプリでの使い道**: 言語を選んだあとに使える。データベースは、どの環境にも入っていない

## CI/CD ワークフロー

- **場所**: `.github/workflows/`
- **役割**: 文書サイトと開発コンテナを公開する
- **依存**: GitHub Actions
- **アプリでの使い道**: アプリのテスト、検査、ビルドはない

## プロジェクト文書

- **場所**: `docs/`
- **役割**: 戦略、要件の初稿、各分類の索引、汎用のガイドとテンプレート
- **依存**: なし
- **アプリでの使い道**: 要件の出発点になる。初稿の不足は [business-overview.md](business-overview.md) にある
