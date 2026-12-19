# 技術の一覧

## WEB ショップの技術

**決まっていません。** 言語、WEB フレームワーク、データベース、テストの道具を選んだ記録も、設定ファイルもありません。技術スタックの文書と ADR は未作成です（`docs/design/bouquet/index.md`、`docs/adr/bouquet/index.md`）。下の表は、すべて開発を支える道具のものです。

## 言語と実行環境

| 名前 | 版 | 使う場所 | 根拠 |
| :--- | :--- | :--- | :--- |
| Node.js | 26 以上 | 運用スクリプト | `package.json` の `engines`、`Dockerfile`、`ops/nix/shells/shell.nix` |
| JavaScript（ES Modules） | 版の指定なし | 運用スクリプト | `package.json` の `type` |
| Python | 3.11（文書サイトのコンテナ） | MkDocs | `ops/docker/mkdoc/Dockerfile` |
| Ubuntu | 24.04 | 開発コンテナ | `Dockerfile` |

## npm のライブラリ

| 名前 | `package.json` の指定 | 固定された版 |
| :--- | :--- | :--- |
| gulp | `^5.0.0` | 5.0.1 |
| dotenv | `^17.2.3` | 17.2.3 |
| marked | `^18.0.9` | 18.0.9 |
| plantuml-encoder | `^1.4.0` | 1.4.0 |
| @k2works/claude-code-booster | `^8.0.0` | 8.0.0 |

すべて `dependencies` にあり、`devDependencies` はありません。

## コンテナと文書サイト

| 名前 | 版 | 根拠 |
| :--- | :--- | :--- |
| SonarQube | `community`（版は固定していない） | `ops/docker/sonarqube-local/docker-compose.yml` |
| PostgreSQL | `16-alpine`（SonarQube 専用） | 同上 |
| PlantUML サーバー | `jetty`（版は固定していない） | `docker-compose.yml` |
| MkDocs、Material、pymdown-extensions、plantuml-markdown | 指定なし | `ops/docker/mkdoc/Dockerfile` |
| Mermaid | 11.17.2 | `mkdocs.yml` |
| MathJax | 3 系 | `mkdocs.yml` |
| Playwright | 1.65.1（Chromium 入り） | `Dockerfile` |

Playwright は開発コンテナに入っているだけで、設定もテストもありません。

## Nix で用意されている言語の環境

| 環境 | 入っている主なもの |
| :--- | :--- |
| `node` | Node.js 26、TypeScript |
| `java` | JDK、Maven、Gradle |
| `scala` | Scala 3、sbt |
| `python` | Python 3、uv、MkDocs |
| `go` | Go、golangci-lint |
| `rust` | rustc、cargo、clippy |
| `dotnet` | .NET SDK |
| `ruby`、`php`、`elixir`、`clojure`、`haskell` | それぞれの実行環境と道具 |

JDK のように版を書いていないものは、`flake.lock` の nixpkgs（`e713fda5ec9f`）で決まります。実際の版は、動かしていないため確かめていません。

## CI/CD

GitHub Actions を使います。使っているアクションは、`actions/checkout@v4`、`actions/setup-node@v4`、`peaceiris/actions-gh-pages@v4`、`docker/setup-buildx-action@v3`、`docker/login-action@v3`、`docker/metadata-action@v5`、`docker/build-push-action@v5` です。
