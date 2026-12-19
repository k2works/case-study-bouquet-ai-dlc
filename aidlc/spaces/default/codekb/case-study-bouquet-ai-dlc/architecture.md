# Architecture

## Architecture Analysis

### System Overview

**WEB ショップのアプリケーションは、まだ存在しません。** 画面、サーバー、データベース、API のコードや設定は 1 つもなく、`apps/bouquet/` は空です。アーキテクチャを決めた文書や ADR もありません（`docs/design/bouquet/index.md`、`docs/adr/bouquet/index.md`）。

今あるのは、ドキュメントを作って公開する仕組みと、開発環境を用意する仕組みです。この文書では、その仕組みを説明します。計画段階の概念アーキテクチャは `docs/strategy/inception_deck.md:97-144` にありますが、実装ではないため、ここには図を載せません。

### Architectural Style

アプリケーションとしての様式は未定です。既存のツール群は、Gulp を入口にしたタスクの集まりです。各スクリプトは `export default function (gulp)` の形で自分のタスクを登録し（例：`ops/scripts/mkdocs.js:33`）、重い処理は Docker や外部コマンドに任せます。

### Component Relationships

```mermaid
flowchart TD
  dev["開発者"] --> npm["npm scripts"]
  npm --> gulp["gulp-entrypoint"]
  gulp --> docs_tasks["mkdocs-tasks"]
  gulp --> sonar_tasks["sonar-local-tasks"]
  gulp --> other_tasks["manual / journal / vault / ssh / okf の各タスク"]
  release["release-tasks（未登録）"] -.-> gulp
  docs_tasks --> site["mkdocs-site（Docker）"]
  sonar_tasks --> sonar["sonarqube-local-stack（Docker）"]
  site --> bundle["docs-bundle"]
  ci["github-workflows"] --> npm
  ci --> devc["dev-container イメージ"]
  apps["apps-bouquet（空）"]
```

テキストでの説明：

- 開発者と GitHub Actions は npm scripts を呼び、npm scripts は `gulpfile.js` のタスクを呼びます。
- ドキュメントのタスクは MkDocs のコンテナを、SonarQube のタスクは SonarQube のコンテナを動かします。
- リリースのタスクは書かれていますが、`gulpfile.js` に登録されていません（点線）。
- GitHub Actions は、開発コンテナのイメージも公開します。
- `apps-bouquet` は空で、どこともつながっていません。

### Data Flow

- **ドキュメント**：`docs/` の Markdown と `mkdocs.yml` から、コンテナ内の MkDocs が `site/` を作ります。main への push では、GitHub Actions が `site/` を GitHub Pages に公開します。
- **秘密情報**：`.env` を `vault:encrypt` で暗号化して `.env.vault` に保存し、こちらだけを Git で管理します。
- **業務データ**：保存先も流れも、まだありません。

### Key Design Decisions

ADR はないため、次はコードから読み取れる範囲の判断です。

| 判断 | 根拠 | 影響 |
| :--- | :--- | :--- |
| アプリケーションは `apps/<project>/` に置き、`docs/` と同じ識別子を使う | `docs/reference/ドキュメント構成ガイド.md:110-130` | WEB ショップは `apps/bouquet/` に置くことになる |
| 運用の操作は `ops/scripts/` の Gulp タスクにまとめる | `CLAUDE.md`、`gulpfile.js:17-24` | デプロイや DB 操作も、正式なタスクとして追加する |
| ドキュメントのビルドは Docker に閉じ込める | `docker-compose.yml:13-28`、`ops/scripts/mkdocs.js:54` | ローカルにも CI にも Docker が必要 |
| 開発環境は Docker と Nix の 2 通りで用意する | `Dockerfile`、`flake.nix` | Nix は 12 言語に対応しており、言語の選定を縛らない。Docker に入っているのは Node.js と Python だけ |

### Improvement Opportunities

アーキテクチャの面では、次の 3 点が WEB ショップの構築に影響します。詳細と根拠の行番号は [code-quality-assessment.md](code-quality-assessment.md) にあります。

- 開発用の Compose に、アプリケーションのポートとデータベースがありません（TD-05）。
- リリースタスクは、`apps/bouquet/` の下に複数のパッケージを置く構成に対応していません（TD-02）。
- コンテナイメージの名前がリポジトリ名と同じで、開発コンテナが使っています。アプリケーションのイメージには別の名前が要ります（TD-06）。

## Interaction Diagrams

業務の取引（注文、在庫推移の確認など）を実装したコンポーネントはないため、業務のシーケンス図は書けません。計画段階の業務フローは `docs/requirements/bouquet/requirements_definition.md:383-533` を参照してください。以下は、今あるツール群の処理です。

### ドキュメントの公開

```mermaid
sequenceDiagram
  participant D as 開発者
  participant A as GitHub Actions
  participant G as Gulp mkdocs:build
  participant C as MkDocs コンテナ
  participant P as GitHub Pages
  D->>A: main に push
  A->>A: npm install
  A->>G: npm run docs:build
  G->>G: 既存の site を削除
  G->>C: docker compose run で mkdocs build
  C-->>G: site を出力
  A->>P: site を gh-pages ブランチへ公開
```

テキストでの説明：main に push すると、GitHub Actions が `npm install` と `npm run docs:build` を実行します。Gulp が `site/` を消してから MkDocs のコンテナでビルドし、その結果を GitHub Pages に公開します（`.github/workflows/mkdocs.yml`、`ops/scripts/mkdocs.js:46-60`）。

### ローカルの品質確認（SonarQube）

```mermaid
sequenceDiagram
  participant D as 開発者
  participant G as Gulp sonar-local
  participant S as SonarQube コンテナ
  D->>G: sonar-local:setup
  G->>G: Compose ファイルを書き出す
  G->>S: 起動して最大 5 分待つ
  D->>G: sonar-local:check
  G->>S: スキャン結果を送る
  G->>S: Quality Gate を問い合わせる
  S-->>G: 合否
  G-->>D: 合否を表示
```

テキストでの説明：`sonar-local:setup` が Compose ファイルを書き出してコンテナを起動します。`sonar-local:check` はスキャンのあとに Quality Gate の合否を表示します。対象になるアプリケーションのコードはまだなく、不合格でもタスクは正常終了します（TD-03）。
