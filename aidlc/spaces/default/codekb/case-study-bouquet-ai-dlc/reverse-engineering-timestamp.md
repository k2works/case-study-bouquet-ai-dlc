# Reverse Engineering Timestamp

## Run Record

- Date: 2026-12-18
- Commit: 630b136398bbfca3ea79be2f13199d4f221498ca

最初の調査で、リポジトリ全体を対象にしました。汎用の開発ガイド（`docs/reference/`）とテンプレート（`docs/template/`）などは一覧と一部の見出しだけを見たため、`kind` は `partial` です。

## Scope of Analysis

```yaml
scope_version: 1
kind: partial
intent: bouquet-web-shop
fingerprint: 445909217cf84b911c8f8fcbfa4f993f83893276
analyzed:
  paths:
    - apps/
    - ops/
    - .github/
    - .devcontainer/
    - docs/requirements/
    - docs/strategy/
    - docs/adr/
    - docs/design/
    - docs/development/
    - docs/journal/
    - docs/operation/
    - docs/review/
    - docs/article/
    - docs/assets/
    - docs/index.md
    - docs/log.md
    - package.json
    - gulpfile.js
    - Dockerfile
    - docker-compose.yml
    - flake.nix
    - flake.lock
    - mkdocs.yml
    - README.md
    - AGENTS.md
    - CLAUDE.md
    - .gitignore
    - .gitattributes
    - .env.example
  components:
    - bouquet アプリ置き場
    - Gulp タスクランナー
    - ドキュメントサイト
    - ユーザーマニュアル生成
    - ジャーナル生成
    - Vault
    - SSH 運用
    - ローカル SonarQube
    - OKF ツール
    - リリース（未登録）
    - 開発コンテナ
    - Nix 開発環境
    - CI/CD ワークフロー
    - プロジェクト文書
shallow:
  paths:
    - docs/reference/
    - docs/template/
    - .agents/
    - package-lock.json
    - .env.vault
```
