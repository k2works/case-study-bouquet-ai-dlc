# アーキテクチャ

## Architecture Analysis

### System Overview

WEB ショップの構造は、まだありません。今あるのは、開発を支える道具の集まりです。Gulp のタスクが入り口になり、Docker、SSH、SonarQube、Python のツールを呼び出します。WEB ショップの計画上の構成は、最後の「計画上の構成」に分けて示します。

### Architectural Style

アプリの様式（モノリス、マイクロサービスなど）は、判断する対象がありません。道具の部分は、`gulpfile.js` が `ops/scripts/` のモジュールを読み込み、各モジュールが自分のタスクを登録する形です。

リポジトリは、`docs/<分類>/<project>/` と `apps/<project>/` を同じ識別子で対応させる規約です（`docs/reference/ドキュメント構成ガイド.md` の 112〜130 行）。このプロジェクトの識別子は `bouquet` です。

### Component Relationships

```mermaid
flowchart LR
    dev["開発者"] --> npm["npm scripts"]
    npm --> gulp["Gulp タスクランナー"]
    gulp --> docs["ドキュメントサイト"]
    gulp --> manual["ユーザーマニュアル生成"]
    gulp --> journal["ジャーナル生成"]
    gulp --> vault["Vault"]
    gulp --> ssh["SSH 運用"]
    gulp --> sonar["ローカル SonarQube"]
    gulp --> okf["OKF ツール"]
    release["リリース（未登録）"] -.->|"登録されていない"| gulp
    docs --> compose["Docker Compose"]
    sonar --> compose
    ci["CI/CD ワークフロー"] --> npm
    ci --> ghcr["GitHub Container Registry"]
    docs --> pages["GitHub Pages"]
    app["bouquet アプリ置き場（空）"]
```

文章で表すと、次のとおりです。開発者は npm scripts か Gulp から、7 つのモジュールのタスクを動かします。文書サイトと SonarQube は Docker Compose で動きます。リリースのモジュールはファイルがあるだけで、Gulp に登録されていません。CI は、文書サイトを GitHub Pages に、開発コンテナを GitHub Container Registry に公開します。アプリの置き場は空で、どの部品ともつながっていません。部品ごとの説明は [component-inventory.md](component-inventory.md) にあります。

### Data Flow

業務データの流れはなく、アプリ用のデータベースもありません。道具が扱うデータは、次のとおりです。

| 元 | 処理 | 先 |
| :--- | :--- | :--- |
| `docs/`、`mkdocs.yml` | MkDocs | `site/`、GitHub Pages |
| `docs/manual/`（まだない） | `manual.js` | `apps/manual/` |
| git の履歴 | `journal.js` | `docs/journal/YYYYMMDD.md` |
| `.env` | `vault.js`（AES-256-GCM） | `.env.vault` |

### Key Design Decisions

コードと設定から読み取れる判断です。ADR は 1 件もなく、理由の記録はありません。

- 運用の操作は Gulp のタスクにまとめ、環境ごとの値は環境変数で渡す
- 開発環境を Docker と Nix の両方で用意し、12 の言語に対応する。つまり、アプリの言語はまだ選ばれていない
- 文書は OKF v0.2 の形式で管理し、MkDocs で公開する

### Improvement Opportunities

アプリを作る前に知っておく点です。詳しくは [code-quality-assessment.md](code-quality-assessment.md) にあります。

- Docker Compose の `dev` は、ポートを公開していない。このコンテナの中で WEB アプリを動かしても、PC のブラウザからは開けない（`docker-compose.yml` 2〜11 行）
- アプリ用のデータベースのサービスがない
- `mkdocs:stop` は compose 全体を止める。同じファイルにアプリやデータベースを足すと、巻き込まれる

### 計画上の構成

`docs/strategy/inception_deck.md` の 6 章にある概念図を、最初の版に関わる部分だけ写したものです。**実装ではありません。**

```mermaid
flowchart TD
    customer["得意先"] --> cui["顧客向け画面"]
    staff["スタッフ"] --> aui["管理画面"]
    cui --> order["受注管理"]
    aui --> order
    aui --> stock["在庫管理"]
    aui --> product["商品管理"]
    order --> db[("データベース")]
    stock --> db
    product --> db
```

文章で表すと、次のとおりです。得意先は顧客向け画面から注文し、スタッフは管理画面から受注、在庫、商品を扱います。どれも 1 つのデータベースを使う想定です。

## Interaction Diagrams

### 業務の流れ

注文、受注の確認、在庫推移の表示などの業務は、どの部品にも実装されていません。示せる実装の流れがないため、図は載せません。計画上の業務フローは、`docs/requirements/bouquet/requirements_definition.md` の「業務フロー」にあります。

### 文書サイトの公開

```mermaid
sequenceDiagram
    participant D as 開発者
    participant G as GitHub Actions
    participant T as Gulp mkdocs:build
    participant M as MkDocs コンテナ
    participant P as GitHub Pages
    D->>G: main に push
    G->>G: npm install
    G->>T: npm run docs:build
    T->>M: docker compose run --rm mkdocs mkdocs build
    M-->>T: site/ を作る
    G->>P: site/ を gh-pages に公開
```

文章で表すと、次のとおりです。main に push すると、GitHub Actions が依存を入れ、Gulp 経由で MkDocs のコンテナを動かし、できた `site/` を `gh-pages` ブランチに公開します（`.github/workflows/mkdocs.yml`、`ops/scripts/mkdocs.js`）。

### ローカルの品質検査

```mermaid
sequenceDiagram
    participant D as 開発者
    participant T as Gulp sonar-local:check
    participant S as スキャナー
    participant Q as SonarQube
    D->>T: 実行する
    T->>T: SONAR_TOKEN と対象の設定を読む
    T->>S: 対象ごとにスキャンする
    S->>Q: 結果を送る
    T->>Q: Quality Gate の状態を問い合わせる
    Q-->>T: 状態と条件を返す
    T-->>D: 表示する
```

文章で表すと、次のとおりです。タスクは、対象ごとにスキャナーを動かして結果を SonarQube に送り、続けて Quality Gate の状態を表示します。Quality Gate が不合格でも、タスクは失敗になりません（`ops/scripts/sonar_local.js` の `sonar-local:gate`）。今は対象のアプリがなく、既定の対象も存在しないフォルダです。
