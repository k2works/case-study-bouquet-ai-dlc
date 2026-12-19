# 依存関係

版は [technology-stack.md](technology-stack.md) にまとめています。ここには、何が何に頼っているかを書きます。

## アプリの依存

WEB ショップのアプリがないため、依存もありません。パッケージどうしの依存もなく、npm の `workspaces` も設定されていません。

## リポジトリの中の依存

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

文章で表すと、次のとおりです。`gulpfile.js` が 7 つのモジュールを読み込み、そのうち `mkdocs.js`、`sonar_local.js`、`okf.js` が `shared.js` を使います。`release.js` は、どこからも読み込まれていません。循環する依存はありません。

## ライブラリの使われ方

| ライブラリ | 使う場所 |
| :--- | :--- |
| gulp、dotenv | `gulpfile.js` |
| marked、plantuml-encoder | `manual.js` |
| @k2works/claude-code-booster | スクリプトからは使わない。AI ツールのテンプレートの更新に使う（`CLAUDE.md`） |

## PC に要るもの

| もの | 使う場所 |
| :--- | :--- |
| Docker | 文書サイト、SonarQube、開発コンテナ |
| git | `journal.js`、`release.js`、`okf.js` の `setup` |
| curl | `sonar_local.js` の API の呼び出し |
| Python | `okf.js` |
| ssh、scp | `ssh.js` |
| Nix | `flake.nix` を使うとき |

## 気をつける依存

- **AI ツールのフォルダへの依存**: `okf:check` と `okf:upgrade` は、`.claude/skills/migrating-okf/scripts/okf_check.py` を動かす。`.claude/` を外すと使えなくなる
- **外部の公開サーバーへの依存**: マニュアルの図は、既定で外部の PlantUML サーバーに描かせる。文書サイトの Mermaid と MathJax は、CDN から読み込む
- **版を固定していないもの**: 文書サイトの Python パッケージ、開発コンテナに入れる AI ツール、SonarQube と PlantUML のイメージは、作る時期で版が変わる
- **CI の依存の入れ方**: `.github/workflows/mkdocs.yml` は `npm ci` ではなく `npm install` を使う

ライブラリの脆弱性は調べていません（検査の道具を動かしていないため）。
