# Reverse Engineering Timestamp

## Run Record

- Date: 2026-12-18
- Commit: cad8ea0f0daafe2cd32f6dadc1994a63b55faaa3

リポジトリ全体を対象にした初回のスキャンです。アプリケーションコードは存在しませんでした。汎用のガイド、テンプレート、AI スキルは流し読みにとどめたため、下の記録は `kind: partial` としています。テストやスクリプトは実行していません。

## Scope of Analysis

```yaml
scope_version: 1
kind: partial
intent: bouquet-webshop
fingerprint: 30a426ceb1a848155322fb9215248755ef205c44
analyzed:
  paths:
    - .devcontainer/
    - .env.example
    - .gitattributes
    - .github/workflows/
    - .gitignore
    - AGENTS.md
    - CLAUDE.md
    - Dockerfile
    - README.md
    - apps/
    - docker-compose.yml
    - docs/adr/
    - docs/article/
    - docs/assets/
    - docs/design/
    - docs/development/
    - docs/index.md
    - docs/journal/
    - docs/log.md
    - docs/operation/
    - docs/requirements/
    - docs/review/
    - docs/strategy/
    - flake.lock
    - flake.nix
    - gulpfile.js
    - mkdocs.yml
    - ops/docker/
    - ops/nix/environments/
    - ops/nix/shells/shell.nix
    - ops/scripts/
    - package.json
  components:
    - apps-bouquet
    - gulp-entrypoint
    - mkdocs-tasks
    - manual-tasks
    - journal-tasks
    - vault-tasks
    - ssh-tasks
    - sonar-local-tasks
    - okf-tasks
    - release-tasks
    - shared-helpers
    - mkdocs-site
    - sonarqube-local-stack
    - dev-container
    - nix-dev-shells
    - github-workflows
shallow:
  paths:
    - .agents/skills/
    - docs/reference/
    - docs/template/
    - ops/nix/shells/.tmux.conf
    - ops/nix/shells/.vimrc
    - package-lock.json
```
