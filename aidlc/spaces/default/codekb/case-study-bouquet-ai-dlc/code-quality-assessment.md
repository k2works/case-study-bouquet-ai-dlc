# 品質の評価

コードを読んだ判断です。動かして確かめてはいません。

## まとめ

| 観点 | 状態 |
| :--- | :--- |
| アプリのコード | ない。評価の対象がない |
| テスト | ない。フレームワークも、カバレッジの設定もない |
| Lint とフォーマッター | ない |
| アプリの CI | ない |
| 文書 | 戦略と要件の初稿は詳しい。設計、ADR、運用手順書はない |
| 運用スクリプト | 読みやすいが、テストがなく、使えない部分がある |

## アプリを作る前に足りないもの

| # | 足りないもの | 影響 | 根拠 |
| :--- | :--- | :--- | :--- |
| Q-01 | テストの仕組みと、`test`、`lint`、`build` の npm scripts | チームのルールは、失敗するテストを先に書くことを求める。組織のルールは、mvp にカバレッジ 80% とマージ前の CI 実行を求める | `package.json`、`team.md`、`org.md` |
| Q-02 | プルリクエストの検査 | 2 つのワークフローは、main への push、タグの push、手動でしか動かない。壊れた変更を止められない | `.github/workflows/` |
| Q-03 | アプリ用のデータベースと、公開ポート | `dev` のコンテナで動かした WEB アプリは、PC のブラウザから開けない | `docker-compose.yml` 2〜11 行 |
| Q-04 | 運用手順書 | `CLAUDE.md` は「先に手順書を読む」と定めるが、`bouquet` の手順書は 4 件とも未作成。ひな型は `docs/template/` にある | `docs/operation/bouquet/index.md` |
| Q-05 | ビルド出力の除外 | `.gitignore` に `target/`、`bin/`、`obj/`、`.gradle/`、Playwright の出力がない。言語によっては、生成物がコミットに混ざる | `.gitignore` |
| Q-06 | `AGENTS.md` の記入 | 技術、構成、コマンドが未記入で、存在しない `src/` と `tests/` を示す。AI がアプリを違う場所に作るおそれがある | `AGENTS.md` |

## 運用スクリプトの問題

| # | 問題 | 影響 | 根拠 |
| :--- | :--- | :--- | :--- |
| T-01 | リリースのタスクが使えない。登録されておらず、前提の npm scripts 4 つとタスク `deploy:prd` もない | そのまま `gulpfile.js` に登録すると、未定義のタスクの参照で、Gulp 全体が読み込みに失敗する見込み | `release.js` 355、360、365、370、428〜430 行 |
| T-02 | リリースのコミットに `package-lock.json` が入らない | 変更が残り、次のリリースの「作業ツリーがきれいか」の検査で止まる見込み | `release.js` 236 行 |
| T-03 | タグを push すると、どのタグでも開発コンテナが公開される | アプリのリリース用のタグでも動き、公開されるのはアプリではない | `docker-publish.yml` の `on.push.tags` |
| T-04 | SonarQube のセットアップが、DB のパスワードを git 管理のファイルに書く | 既定から変えたパスワードを、誤ってコミットするおそれがある。今も既定のパスワードが直接書かれている（PC の中だけで使う値） | `sonar_local.js` の `sonar-local:setup` |
| T-05 | SonarQube の既定の対象が、存在しない `src` | `sonarqube.config.json` を作るまで、スキャンできない見込み | `sonar_local.js` の `loadProjects`、`runScan` |
| T-06 | 失敗に気づけないタスクがある。Docker が止まっていると、文書サイトのタスクは警告だけで成功になる。SonarQube の起動待ちが時間切れでも、「完了」と表示する。Quality Gate が不合格でも成功になる | 自動の検査に組み込むと、見落としにつながる | `mkdocs.js` の `requireDocker`、`sonar_local.js` の `waitForSonarHealthy`、`sonar-local:gate` |
| T-07 | `mkdocs:stop` が `docker compose down` を使う | 同じファイルにアプリやデータベースを足すと、一緒に止まる | `mkdocs.js` 66 行 |
| T-08 | ジャーナルの出力先が `docs/journal/` の直下 | 文書の規約では `docs/journal/bouquet/` に置く | `journal.js` 130、149 行、`docs/journal/index.md` |
| T-09 | Nix の環境に入ると、ホームの `.vimrc` と `.tmux.conf` がリンクに置き換わる | 自分の設定が、断りなく失われる | `ops/nix/shells/shell.nix` 27、37 行 |

小さな点は次のとおりです。

- `.env.example` の `MKDOCS_PORT` は使われていない。逆に、`SONAR_TOKEN` や `VAULT_PASSWORD` など、使われているのに載っていない変数がある
- Docker Compose の実行と、確認の問いかけの関数が、複数のファイルに重複している。`sonar-local:open` も `shared.js` の `openUrl` と重なる
- Vault のパスワードは、入力した文字が画面に表示される（`vault.js` の `promptPassword`）
- `README.md` は存在しない `npm run build` を例に挙げ、「目的」の欄が空である
- `package.json` の `main` が指す `index.js` は存在しない

## 良い点

- 命名がそろっていて、多くの関数に JSDoc がある
- `.env` と鍵のファイルは `.gitignore` の対象で、共有用には暗号化の仕組みがある
- 依存は `package-lock.json` と `flake.lock` で固定されている
- TODO、FIXME、HACK のコメントはない（`ops/`、ルートの設定、`.github/`、戦略と要件の文書を検索）
- 計画文書は、未確定事項を仮定で埋めずに一覧にしている
