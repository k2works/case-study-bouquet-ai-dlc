# API Documentation

## アプリケーションの API

**存在しません。** HTTP のエンドポイント、GraphQL や gRPC の定義、OpenAPI や AsyncAPI の仕様、メッセージの契約は、いずれも 0 件です。認証、レート制限、ミドルウェアもありません。

要件定義にある画面 12 件（`docs/requirements/bouquet/requirements_definition.md:871-884`）と外部へのイベント 2 件（同 888〜891 行）は計画です。API の設計はまだ始まっていません。

以下は、今あるツール群が開発者に提供している入口です。

## 開発者向けのコマンド

### npm scripts

| コマンド | 呼び出し先 |
| :--- | :--- |
| `npm start` | `spec`（`mkdocs:serve` のあとに `mkdocs:open`） |
| `npm run docs:serve` / `docs:stop` / `docs:build` | `mkdocs:serve` / `mkdocs:stop` / `mkdocs:build` |
| `npm run manual:build` | `manual:build` |
| `npm run journal` | `journal:generate` |
| `npm run vault:encrypt` / `vault:decrypt` / `vault:view` / `vault:rekey` | 同じ名前の Gulp タスク |
| `npm run okf:check` / `okf:viz` | 同じ名前の Gulp タスク |
| `npm run claude:yolo` / `copilot:yolo` / `codex:yolo` / `gemini:yolo` | 各 AI CLI を、確認を減らす設定で起動 |

`build`、`test`、`lint`、`test:e2e`、`release:*` は定義されていません（`package.json:5-22`）。

### Gulp タスク

| 領域 | タスク | 前提 |
| :--- | :--- | :--- |
| mkdocs | `serve`、`build`、`stop`、`open` | Docker |
| manual | `build` | `docs/manual/`（まだない。なければエラーになる） |
| journal | `generate`、`generate:date --date=YYYY-MM-DD` | Git の履歴 |
| vault | `encrypt`、`decrypt`、`view`、`rekey` | `VAULT_PASSWORD` または対話入力 |
| ssh | `ping`、`login`、`info`、`help` | `PRD_SSH_HOST`、`PRD_SSH_USER` |
| sonar-local | `setup`、`open`、`start`、`stop`、`restart`、`status`、`logs`、`clean`、`scan`、`gate`、`issues`、`check`、`help` | Docker。スキャンと確認には `SONAR_TOKEN` |
| okf | `check`、`upgrade`、`setup`、`viz`、`viz:open`、`enrich`、`help` | Python。`viz` と `enrich` は事前に `setup` |
| release | 13 件。**登録されていないため使えない** | [code-quality-assessment.md](code-quality-assessment.md) の TD-01 |

## 内部の関数インターフェース

ほかのスクリプトから import できる関数は次のとおりです。

| 関数 | 場所 | 内容 |
| :--- | :--- | :--- |
| `cleanDockerEnv()` | `ops/scripts/shared.js:10` | `DOCKER_HOST` を除いた環境変数を返す |
| `isDockerAvailable()` | `ops/scripts/shared.js:20` | `docker info` の成否を真偽値で返す |
| `openUrl(url)` | `ops/scripts/shared.js:33` | 既定のブラウザーで URL を開く |
| `getSSHConfig(prefix)` | `ops/scripts/ssh.js:14` | `<PREFIX>_SSH_*` を読む。ホストかユーザーがなければ例外を投げる |
| `sshExec(command, options)` | `ops/scripts/ssh.js:36` | リモートでコマンドを実行する |
| `scpUpload(localPath, remotePath, options)` | `ops/scripts/ssh.js:67` | ファイルを送る |
| `scpDownload(remotePath, localPath, options)` | `ops/scripts/ssh.js:92` | ファイルを取得する |

`sshExec` と SCP の 2 関数は、`options.prefix` を省くと本番（`PRD`）につながります。

## 利用している外部 API

| 相手 | 使う場所 | 認証 |
| :--- | :--- | :--- |
| SonarQube の Web API（`/api/qualitygates/project_status`、`/api/measures/component`、`/api/duplications/show`、`/api/issues/search`） | `ops/scripts/sonar_local.js:519,554,586,615` | `SONAR_TOKEN` の Basic 認証 |
| PlantUML サーバーの SVG 生成 | `ops/scripts/manual.js:13-15,48`、`mkdocs.yml:39-43` | なし。既定は公開サーバーへの HTTP 接続 |
