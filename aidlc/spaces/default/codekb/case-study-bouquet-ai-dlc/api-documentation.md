# API の一覧

## WEB ショップの API

**ありません。** HTTP API、GraphQL、gRPC、メッセージ、OpenAPI の定義のいずれも見つかりませんでした。認証と権限の仕組みもありません。計画文書にも、API の仕様はありません。

## 開発者向けの入り口

### npm scripts（`package.json`）

| 名前 | 動くもの |
| :--- | :--- |
| `start` | `gulp spec`（文書サイトを起動して開く） |
| `docs:serve`、`docs:stop`、`docs:build` | `mkdocs:*` |
| `manual:build` | `manual:build` |
| `journal` | `journal:generate` |
| `vault:encrypt`、`vault:decrypt`、`vault:view`、`vault:rekey` | `vault:*` |
| `okf:check`、`okf:viz` | `okf:*` |
| `claude:yolo`、`copilot:yolo`、`codex:yolo`、`gemini:yolo` | 各 AI ツールを、確認を減らした設定で起動する |

`npm start` は文書サイトを開くもので、WEB ショップは起動しません。`build`、`test`、`lint`、`dev` はありません。

### Gulp タスク

| モジュール | 件数 | タスク |
| :--- | ---: | :--- |
| `mkdocs.js` | 4 | `serve`、`build`、`stop`、`open` |
| `manual.js` | 1 | `manual:build` |
| `journal.js` | 2 | `journal:generate`、`journal:generate:date`（`--date=YYYY-MM-DD` が必須） |
| `vault.js` | 4 | `encrypt`、`decrypt`、`view`、`rekey` |
| `ssh.js` | 4 | `ping`、`login`、`info`、`help` |
| `sonar_local.js` | 13 | `setup`、`open`、`start`、`stop`、`restart`、`status`、`logs`、`clean`、`scan`、`gate`、`issues`、`check`、`help`（前に `sonar-local:` が付く） |
| `okf.js` | 7 | `check`、`upgrade`、`setup`、`viz`、`viz:open`、`enrich`、`help` |
| `release.js`（未登録） | 13 | `release:preflight` と 5 つの検査、`release:patch`、`minor`、`major`、`dry-run`、`release:deploy:*` |

`docs/operation/index.md` に載っているのは、`okf:*` だけです。

### 公開している関数

| ファイル | 関数 | 役割 |
| :--- | :--- | :--- |
| `shared.js` | `cleanDockerEnv()` | `DOCKER_HOST` を除いた環境変数を返す |
| `shared.js` | `isDockerAvailable()` | Docker が動いているかを返す |
| `shared.js` | `openUrl(url)` | 既定のブラウザで開く（Windows、macOS、Linux） |
| `ssh.js` | `getSSHConfig(prefix)` | 接続先の設定を返す。ホストか利用者がなければ例外 |
| `ssh.js` | `sshExec(command, options)` | リモートでコマンドを動かす |
| `ssh.js` | `scpUpload(...)`、`scpDownload(...)` | ファイルを送る、受け取る |

`ssh.js` の関数のうち、`getSSHConfig` と `sshExec` は `ssh.js` の中のタスクだけが使い、`scpUpload` と `scpDownload` はどこからも使われていません。デプロイのタスクはありません。

## 呼び出している外部の API

| 相手 | 呼び出し | 認証 | 場所 |
| :--- | :--- | :--- | :--- |
| SonarQube Web API | `/api/qualitygates/project_status`、`/api/measures/component`、`/api/duplications/show`、`/api/issues/search` | `SONAR_TOKEN` による Basic 認証 | `sonar_local.js` |
| PlantUML サーバー | `/svg/<図の内容>` の画像 URL を HTML に埋め込む。既定は外部の公開サーバーで、図の内容が URL に入る | なし | `manual.js` |
| GitHub Pages、GitHub Container Registry | 公開先 | `GITHUB_TOKEN` | `.github/workflows/` |

## 計画上の外部とのやり取り

要件定義の初稿にあるのは、仕入先への発注の連絡と、届け日変更の結果の連絡だけです。どちらも後の版で、手段は未確定です（`requirements_definition.md` の「イベントモデル」）。
