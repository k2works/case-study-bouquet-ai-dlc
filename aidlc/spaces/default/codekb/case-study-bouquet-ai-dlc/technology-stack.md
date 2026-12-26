# Technology Stack

## WEB ショップの技術スタック

**未定です。** 言語、フレームワーク、データベース、テストツール、配備先は、どれも決まっていません。「技術スタック選定」は未作成で（`docs/design/bouquet/index.md:40`）、ADR も 0 件です。

`docs/reference/` の Java や TypeScript のガイド、`docs/template/` の AWS の手順書は汎用の資料です。このプロジェクトで採用を決めたものではありません。

以下は、既存のツール群が使っている技術です。版はファイルに書かれた値だけを載せ、「指定なし」は版が固定されていないことを示します。

## 言語と実行環境

| 技術 | 版 | 根拠 |
| :--- | :--- | :--- |
| JavaScript（ES Modules） | — | `package.json:38` |
| Node.js | `>=26.0.0` | `package.json:40`。コンテナは 26（`Dockerfile:5`）、CI は 26（`.github/workflows/mkdocs.yml:26`）、Nix は `nodejs_26` |
| Python（MkDocs 用） | 3.11-slim | `ops/docker/mkdoc/Dockerfile:1` |
| Ubuntu（開発コンテナ） | 24.04 | `Dockerfile:2` |
| Nix（nixpkgs） | `nixos-unstable`。`flake.lock` で `e713fda` に固定 | `flake.nix:5`、`flake.lock:27` |

## npm の直接依存

| パッケージ | 指定 | lock の版 | 用途 |
| :--- | :--- | :--- | :--- |
| `@k2works/claude-code-booster` | `^8.0.0` | 8.0.0 | AI スキルと雛形の配布 |
| `dotenv` | `^17.2.3` | 17.2.3 | `.env` の読み込み |
| `gulp` | `^5.0.0` | 5.0.1 | タスクランナー |
| `marked` | `^18.0.9` | 18.0.9 | Markdown から HTML への変換 |
| `plantuml-encoder` | `^1.4.0` | 1.4.0 | PlantUML の URL 生成 |

## ドキュメント

| 技術 | 版 | 根拠 |
| :--- | :--- | :--- |
| MkDocs、mkdocs-material、pymdown-extensions、plantuml-markdown | 指定なし | `ops/docker/mkdoc/Dockerfile:6-10` |
| Mermaid（CDN） | 11.17.2 | `mkdocs.yml:49` |
| MathJax（CDN） | 3 | `mkdocs.yml:53` |
| plantuml-server | `jetty` タグ | `docker-compose.yml:31` |

## コンテナと品質管理

| 技術 | 版 | 根拠 |
| :--- | :--- | :--- |
| SonarQube | `community` タグ | `ops/docker/sonarqube-local/docker-compose.yml:3` |
| PostgreSQL（SonarQube 専用） | 16-alpine | 同 32 行 |
| Playwright（開発コンテナ） | 1.65.1、Chromium のみ | `Dockerfile:136-137` |
| nvm（開発コンテナ） | v0.40.1 | `Dockerfile:80` |
| Yarn、Gemini CLI、Claude Code、Copilot CLI、Codex CLI | 指定なし | `Dockerfile:76,100,103,106,109` |

## CI/CD

GitHub Actions を使います。参照しているアクションは `actions/checkout@v4`、`actions/setup-node@v4`、`peaceiris/actions-gh-pages@v4`、`docker/setup-buildx-action@v3`、`docker/login-action@v3`、`docker/metadata-action@v5`、`docker/build-push-action@v5` です。

## 開発シェル（Nix）

Node.js、Python、Go、Rust、.NET、Java、Haskell、Ruby、PHP、Clojure、Elixir、Scala の 12 言語分があります（`flake.nix:15-29`）。Java は JDK と Maven と Gradle、Node.js は TypeScript を含みます。言語を選ぶうえでの制約にはなりません。
