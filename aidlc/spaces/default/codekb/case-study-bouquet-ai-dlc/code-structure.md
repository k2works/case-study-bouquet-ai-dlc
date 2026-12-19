# コードの構成

## フォルダの構成

| 場所 | 中身 | 区分 |
| :--- | :--- | :--- |
| `apps/` | `.gitkeep` と `bouquet/` だけ | アプリの置き場（空） |
| `apps/bouquet/` | `.gitkeep` だけ | WEB ショップの置き場（空） |
| `ops/scripts/` | JavaScript 9 ファイル（2,418 行） | 運用スクリプト |
| `ops/docker/` | 文書サイトの Dockerfile、SonarQube の compose | 設定 |
| `ops/nix/` | 共通と 12 言語の開発環境、Vim と tmux の設定 | 設定 |
| `.github/workflows/` | ワークフロー 2 件 | CI/CD |
| `.devcontainer/` | Dev Container の設定 | 設定 |
| `docs/` | 戦略、要件、各分類の索引、ガイド、テンプレート | 文書 |
| ルート | `package.json`、`gulpfile.js`、`Dockerfile`、`docker-compose.yml`、`flake.nix`、`mkdocs.yml` など | 設定 |

AI ツール用のフォルダは、`.claude/`、`.agents/`（スキルの置き場）、`aidlc/` があります。アプリのコードではないため、調べていません。

## ソースファイルの分類

| ファイル | 行数 | 分類 | 役割 |
| :--- | ---: | :--- | :--- |
| `gulpfile.js` | 29 | 設定 | 7 つのモジュールを読み込み、タスクを登録する |
| `ops/scripts/shared.js` | 40 | 共通関数 | Docker の確認、URL を開く |
| `ops/scripts/mkdocs.js` | 82 | 運用タスク | 文書サイトの起動、停止、ビルド |
| `ops/scripts/manual.js` | 198 | 運用タスク | マニュアルの HTML 変換 |
| `ops/scripts/journal.js` | 180 | 運用タスク | git の履歴から作業履歴を作る |
| `ops/scripts/vault.js` | 299 | 運用タスク | `.env` の暗号化と復号 |
| `ops/scripts/ssh.js` | 190 | 運用タスク、共通関数 | SSH と SCP |
| `ops/scripts/sonar_local.js` | 726 | 運用タスク | ローカルの SonarQube |
| `ops/scripts/okf.js` | 272 | 運用タスク | 文書の形式の検証と可視化 |
| `ops/scripts/release.js` | 431 | 運用タスク（未登録） | 版の更新、CHANGELOG、タグ |

モデル、コントローラー、サービス、リポジトリ、マイグレーション、テストに当たるファイルは、1 つもありません。

## コードの書き方

運用スクリプトに共通する形です。

- ES Modules（`package.json` の `"type": "module"`）を使い、各モジュールが `gulp` を受け取る関数を既定で公開する
- タスク名は `<領域>:<操作>` の形（例：`mkdocs:serve`）。`help` のタスクを持つものが 3 つある（ssh、sonar-local、okf）
- 失敗は `done(error)` か例外で Gulp に伝える
- 設定は環境変数から読み、多くは既定値を持つ
- 関数に日本語の JSDoc を付ける。`journal.js` だけは英語のコメント

## これから作るアプリの置き場

- 規約では `apps/bouquet/` に置く（`docs/reference/ドキュメント構成ガイド.md` の 112〜130 行）
- `AGENTS.md` の「ディレクトリ構成」は、ルートの `src/` と `tests/` を示している。これは未記入のひな型が残ったもので、どちらのフォルダもない
- `apps/manual/` は、マニュアルの生成先として `.gitignore` と `manual.js` が使う。タスクは、このフォルダを消して作り直す
- `release.js` は、`apps/*/` と `packages/*/` のうち `package.json` があるものだけを版の更新の対象にする。npm を使わないアプリは対象にならない
