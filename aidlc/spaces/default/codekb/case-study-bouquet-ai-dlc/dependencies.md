# Dependencies

**WEB ショップの依存関係は、まだありません。** アプリケーションの依存を宣言するファイルは `apps/` の下に 1 つもありません。以下は、既存のツール群の依存です。版は [technology-stack.md](technology-stack.md) にまとめています。

## 外部パッケージ

ルートの `package.json` の直接依存は 5 件で、すべて `dependencies` に入っています（`devDependencies` はありません）。`package-lock.json`（lockfileVersion 3）には、間接依存を含めて 153 件のパッケージがあります。

- ライセンスは MIT、ISC、Apache-2.0、BSD-2-Clause、BSD-3-Clause だけです。
- インストール時にスクリプトを実行するパッケージは、`fsevents` の 1 件です。
- lock に非推奨の印が付いたパッケージはありません。
- 脆弱性の検査は行っていません。検査する設定（Dependabot など）もありません。

ルートの依存は、運用ツールのためのものです。WEB ショップの依存は `apps/bouquet/` の側で管理すると、両者が混ざりません。

## 内部の依存関係

```mermaid
flowchart LR
  gulpfile["gulpfile.js"] --> mkdocs["mkdocs.js"]
  gulpfile --> manual["manual.js"]
  gulpfile --> journal["journal.js"]
  gulpfile --> vault["vault.js"]
  gulpfile --> ssh["ssh.js"]
  gulpfile --> sonar["sonar_local.js"]
  gulpfile --> okf["okf.js"]
  mkdocs --> shared["shared.js"]
  sonar --> shared
  okf --> shared
  release["release.js"]
```

テキストでの説明：`gulpfile.js` は 7 つのスクリプトを読み込みます。そのうち `mkdocs.js`、`sonar_local.js`、`okf.js` が `shared.js` を使います。`release.js` はどこからも読み込まれず、自分も他のスクリプトを読み込みません。循環参照はありません。

## 実行時に必要な外部のもの

| 必要なもの | 使う側 | ない場合 |
| :--- | :--- | :--- |
| Docker | mkdocs-tasks、sonar-local-tasks | mkdocs は警告だけで正常終了する（TD-07）。sonar-local はエラーになる |
| Python | okf-tasks | エラーになる |
| `.claude/skills/migrating-okf/scripts/okf_check.py` | `okf:check`、`okf:upgrade` | エラーになる。AI スキルを消すと検証も動かなくなる |
| Git | journal-tasks、release-tasks | エラーになる |
| `ssh`、`scp` | ssh-tasks | エラーになる |
| GitHub、npm、PyPI、Docker Hub、nixos.org、NodeSource | 各イメージと環境のビルド | ビルドできない |
| PlantUML の公開サーバー | `manual:build` の出力、Docker を使わない MkDocs のビルド | 図が表示されない |
| jsDelivr（CDN） | ドキュメントサイト | Mermaid の図と数式が表示されない |

## 環境変数

`.env.example` にあるもののうち、`MKDOCS_PORT`（6 行目）はどのコードからも読まれません。ポートは `docker-compose.yml:25` と `ops/scripts/mkdocs.js:39,76` で 8000 に固定されています。

逆に、`SONAR_TOKEN`、`SONAR_HOST_URL`、`SONAR_PROJECT_KEY`、`LOCAL_SONAR_PORT`、`LOCAL_SONAR_DB_PASSWORD`、`VAULT_PASSWORD`、`<PREFIX>_SSH_PORT`、`<PREFIX>_SSH_KEY` は、コードが読むのに `.env.example` に載っていません。
