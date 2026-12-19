# Code Structure

**アプリケーションコードは、まだ存在しません。** モデル、コントローラー、サービス、リポジトリ、マイグレーション、テストに当たるファイルは 0 件です。手書きのコードは、運用・ドキュメント用の JavaScript、Nix、Docker、YAML だけです。

## ディレクトリ構成

```text
.
├── apps/
│   └── bouquet/            WEB ショップの予定地（.gitkeep だけ）
├── docs/                   ドキュメント（MkDocs のソース）
│   ├── strategy/           企業共通の戦略
│   ├── requirements/ design/ development/ operation/
│   ├── adr/ journal/ review/    それぞれ bouquet/ を持つ。中身があるのは requirements だけ
│   ├── reference/          汎用ガイド 52 件
│   ├── template/           テンプレート 18 件
│   └── assets/             サイト用の CSS と JavaScript
├── ops/
│   ├── scripts/            Gulp タスクの実装
│   ├── docker/             MkDocs と SonarQube のコンテナ定義
│   └── nix/                言語別の開発シェル
├── .github/workflows/      GitHub Actions
├── .devcontainer/          Dev Container の設定
├── .agents/skills/         汎用の AI スキル 62 件
├── gulpfile.js  package.json  mkdocs.yml
└── Dockerfile  docker-compose.yml  flake.nix
```

AI-DLC の導入物（`.claude/`、`aidlc/`）は、プロジェクトのコードではないため除いています。

## ファイルの分類

| 分類 | ファイル |
| :--- | :--- |
| Configuration | `package.json`、`gulpfile.js`、`mkdocs.yml`、`.env.example`、Docker、Nix、Dev Container、GitHub Actions の各設定 |
| Utility/Helper | `ops/scripts/shared.js`、`ops/scripts/ssh.js` の公開関数 |
| 運用タスク | `ops/scripts/` の `mkdocs.js`、`manual.js`、`journal.js`、`vault.js`、`ssh.js`、`sonar_local.js`、`okf.js`、`release.js` |
| Static/Asset | `docs/assets/js/extra.js`、`docs/assets/js/mathjax.js`、`docs/assets/css/extra.css` |
| Model、Controller、Service、Repository、Middleware、Migration、Test | なし |

## 運用スクリプトの規模

| ファイル | 行数 | 登録するタスクの数 |
| :--- | ---: | ---: |
| `ops/scripts/sonar_local.js` | 726 | 13 |
| `ops/scripts/release.js` | 431 | 13（`gulpfile.js` からは読み込まれない） |
| `ops/scripts/vault.js` | 299 | 4 |
| `ops/scripts/okf.js` | 272 | 7 |
| `ops/scripts/manual.js` | 198 | 1 |
| `ops/scripts/ssh.js` | 190 | 4 |
| `ops/scripts/journal.js` | 180 | 2 |
| `ops/scripts/mkdocs.js` | 82 | 4 |
| `ops/scripts/shared.js` | 40 | 0（共通関数） |
| `gulpfile.js` | 29 | 1（`spec`） |

## コードの書き方

新しい運用タスクを追加するときは、次の形に合わせます。

- ES Modules を使い（`package.json:38`）、`export default function (gulp, options)` の中で `gulp.task` を呼びます。
- タスク名は `<領域>:<操作>` の形です（例：`mkdocs:build`、`sonar-local:scan`）。多くの領域に `help` タスクがあります。
- 外部コマンドは `execSync` か `execFileSync` で同期実行し、失敗は `done(error)` に渡します。
- Docker を呼ぶときは `cleanDockerEnv()` で `DOCKER_HOST` を外します（`ops/scripts/shared.js:10-14`）。
- 関数には日本語の JSDoc を付けます。
- インデントは空白 2 つです。`vault.js` だけは空白 4 つです。

## 配置の規約

WEB ショップのコードは `apps/bouquet/` に置きます（`docs/reference/ドキュメント構成ガイド.md:110-130`）。`AGENTS.md:20-26` に書かれた `src/` と `tests/` は雛形のままで、実在しません。

`apps/manual/` は `manual:build` の出力先で、Git の管理から外れています（`ops/scripts/manual.js:11`、`.gitignore:17`）。アプリケーションの置き場所には使えません。
