# 花束問題のケーススタディ

[![bouquet CI](https://github.com/k2works/case-study-bouquet-ai-dlc/actions/workflows/bouquet-ci.yml/badge.svg?branch=take-1)](https://github.com/k2works/case-study-bouquet-ai-dlc/actions/workflows/bouquet-ci.yml?query=branch%3Atake-1)
[![Deploy MkDocs](https://github.com/k2works/case-study-bouquet-ai-dlc/actions/workflows/mkdocs.yml/badge.svg)](https://github.com/k2works/case-study-bouquet-ai-dlc/actions/workflows/mkdocs.yml)
[![Build and Push Docker Image](https://github.com/k2works/case-study-bouquet-ai-dlc/actions/workflows/docker-publish.yml/badge.svg)](https://github.com/k2works/case-study-bouquet-ai-dlc/actions/workflows/docker-publish.yml)
[![Heroku デモ](https://img.shields.io/badge/Heroku-デモ環境-430098?logo=heroku&logoColor=white)](https://bouquet-demo-take1-51779e4eda52.herokuapp.com/staff/login)
[![GitHub Pages](https://img.shields.io/badge/GitHub_Pages-AI--DLC_の記録-222?logo=github&logoColor=white)](https://k2works.github.io/case-study-bouquet-ai-dlc/take-1/)
![Java 25](https://img.shields.io/badge/Java-25-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-4169E1?logo=postgresql&logoColor=white)

## 概要

> フラワーショップ「フレール・メモワール」は店舗売りとは切り離してWEBショップ事業を立ち上げた。WEBで注文を受け付けて、指定された日付に指定場所に花束を届けるという形態。
>
> 当初は受注も少なく手作業で管理出来ていたが、受注が増えるにつれシステム化の必要性が出てきた。「新鮮な花を大切な記念日に」を売り文句にしていることもあって、廃棄される在庫が多く、受注の増加にともなって利益が伸びていないため。
>
> *花束問題V1.2 事業と問題の概要*

- [花束問題V1.2](https://www.benkyoenkai.org/contents/Practice/Bouquet1-2)

### take-1 ブランチの目的

このブランチ（`take-1`）は、**AI-DLC の比較検証**のために、花束問題を AI-DLC（`/aidlc`）で作った版です。

| 項目 | 内容 |
| :--- | :--- |
| 検証すること | AI が計画・生成し、人が承認ゲートで検証する進め方で、同じ花束問題をどこまで作れるか |
| 条件 | claude-code-booster **あり**（ガイドは `docs/reference`）、チームの知識（`aidlc/spaces/default/knowledge`）**なし** |
| 進め方 | scope は mvp。Intent `261218-bouquet-webshop` を Unit（U1 ウォーキングスケルトン〜U9 在庫推移のグラフ）に分け、Unit ごとに設計、計画の承認、TDD でのコード生成、Build and Test、CI Pipeline まで進めた |
| 記録 | AI-DLC の記録は `aidlc/spaces/default/intents/261218-bouquet-webshop/` |
| 作るもの | WEB 受注、商品（単品・花束）、在庫と入荷予定、在庫推移の表示とグラフ、電話注文、受注の取り消し、スタッフのログインを持つ Java 25 / Spring Boot / PostgreSQL のアプリ（`apps/bouquet/`） |
| 品質の基準 | 行カバレッジは全体で 80% 以上。書き方の検査の警告は 0 件、1 つの関数の分岐は 10 以下 |
| 範囲 | 最初の版は開発用の PC で動かす。デモ環境だけは Heroku に置く（架空のデータのみ。[手順書](docs/operation/bouquet/デモ環境セットアップ手順書.md)） |

`main` にはマージしません。ほかの条件の版とは、フェーズの区切りごとに成果物を比べるだけにします。

### 目的

### 前提

| ソフトウェア | バージョン | 備考 |
| :----------- | :--------- | :--- |
| nodejs       | 26.x       |      |

## 構成

- [構築](#構築)
- [配置](#配置)
- [運用](#運用)
- [開発](#開発)

## 詳細

### Quick Start

```bash
npm install
npm start
```

### 構築

#### AI アシスタント（Skills）

`.claude/skills/` ディレクトリに定義された Skills により、AI アシスタントがタスクに応じた専門的な指示を自動的に読み込みます。Progressive Disclosure（段階的開示）により、必要なスキルのみがコンテキストに展開されます。

Skills 一覧は [CLAUDE.md の Skills 体系](CLAUDE.md#skills-体系) を参照してください。

新しいスキルの追加・改善には `/skill-creator` プラグインを使用します。テスト・評価・最適化を含むスキル作成ワークフローが自動化されます。

**[⬆ back to top](#構成)**

### 配置

#### GitHub Pages セットアップ

1. **GitHub リポジトリの Settings を開く**
    - リポジトリページで `Settings` タブをクリック

2. **Pages 設定を開く**
    - 左サイドバーの `Pages` をクリック

3. **Source を設定**
    - `Source` で `Deploy from a branch` を選択
    - `Branch` で `gh-pages` を選択し、フォルダは `/ (root)` を選択
    - `Save` をクリック

4. **初回デプロイ**
    - main ブランチにプッシュすると GitHub Actions が自動実行
    - Actions タブでデプロイ状況を確認

**[⬆ back to top](#構成)**

### 運用

#### ドキュメントの編集

1. ローカル環境でMkDocsサーバーを起動
   ```
   docker-compose up mkdocs
   ```
   または、Gulpタスクを使用:
   ```
   npm run docs:serve
   ```

2. ブラウザで http://localhost:8000 にアクセスして編集結果をプレビュー

3. `docs/`ディレクトリ内のMarkdownファイルを編集

4. 変更をコミットしてプッシュ
   ```
   git add .
   git commit -m "ドキュメントの更新"
   git push
   ```

#### Gulpタスクの使用

プロジェクトには以下のGulpタスクが用意されています：

##### MkDocsタスク

- MkDocsサーバーの起動:
  ```
  npm run docs:serve
  ```
  または
  ```
  npx gulp mkdocs:serve
  ```

- MkDocsサーバーの停止:
  ```
  npm run docs:stop
  ```
  または
  ```
  npx gulp mkdocs:stop
  ```

- MkDocsドキュメントのビルド:
  ```
  npm run docs:build
  ```
  または
  ```
  npx gulp mkdocs:build
  ```

##### ユーザーマニュアルタスク

- ユーザーマニュアル（`docs/manual/`）を HTML へ変換:
  ```
  npm run manual:build
  ```
  または
  ```
  npx gulp manual:build
  ```

生成された HTML は `apps/manual/` に出力されます。サイトタイトル・著作権表示・ポータルへの戻りリンクは `.env` の `MANUAL_TITLE` / `MANUAL_COPYRIGHT` / `MANUAL_PORTAL_URL` で設定できます。

##### 作業履歴（ジャーナル）タスク

- すべてのコミット日付の作業履歴を生成:
  ```
  npm run journal
  ```
  または
  ```
  npx gulp journal:generate
  ```

- 特定の日付の作業履歴を生成:
  ```
  npx gulp journal:generate:date --date=YYYY-MM-DD
  ```
  (例: `npx gulp journal:generate:date --date=2023-04-01`)

生成された作業履歴は `docs/journal/` ディレクトリに保存され、各ファイルには指定された日付のコミット情報が含まれます。

#### GitHub Container Registry

このプロジェクトでは、GitHub Container Registry（GHCR）を使用して開発コンテナイメージを管理しています。

##### 自動ビルド・プッシュ

タグをプッシュすると、GitHub Actions が自動的にコンテナイメージをビルドし、GHCR にプッシュします。

```bash
# タグを作成してプッシュ
git tag 0.0.1
git push origin 0.0.1
```

##### イメージの取得・実行

GHCR からイメージを取得して実行するには：

```bash
# イメージをプル
docker pull ghcr.io/k2works/case-study-bouquet-ai-dlc:latest

# または特定バージョン
docker pull ghcr.io/k2works/case-study-bouquet-ai-dlc:0.0.1

# コンテナを実行
docker run -it -v $(pwd):/srv ghcr.io/k2works/case-study-bouquet-ai-dlc:latest
```

または、docker-compose を使用してローカルでビルド・実行することもできます：

```bash
# 開発環境を起動して中に入る
docker-compose run --rm dev bash
```

認証が必要な場合は、以下のコマンドでログインします：

```bash
# GitHub Personal Access Token でログイン
echo $GITHUB_TOKEN | docker login ghcr.io -u <username> --password-stdin
```

##### 権限設定

- リポジトリの Settings → Actions → General で `Read and write permissions` を設定
- `GITHUB_TOKEN` に `packages: write` 権限が付与されています

##### Dev Container の使用

VS Code で Dev Container を使用する場合：

1. VS Code で「Dev Containers: Reopen in Container」を実行
2. または「Dev Containers: Rebuild and Reopen in Container」で再ビルド

**[⬆ back to top](#構成)**

### 開発

#### Nix による開発環境

Nix を使用して、再現可能な開発環境を構築できます。

##### 準備

1. [Nix をインストール](https://nixos.org/download.html)します。
2. Flakes を有効にします（`~/.config/nix/nix.conf` に `experimental-features = nix-command flakes` を追加）。

##### 環境の利用

- **デフォルト環境（共通ツール）に入る:**
  ```bash
  nix develop
  ```

- **Node.js 環境に入る:**
  ```bash
  nix develop .#node
  ```

- **Python/MkDocs 環境に入る:**
  ```bash
  nix develop .#python
  ```

環境から抜けるには `exit` を入力します。

##### 依存関係の更新

```bash
nix flake update
```

#### GitHub Codespaces に SSH 接続

外部ターミナルアプリから GitHub Codespaces に SSH 接続することで、VS Code のエディタスペースを広く使いながら別ウィンドウのターミナルで作業できます。

##### 前提条件

- [GitHub CLI](https://cli.github.com/) がインストール済みであること

##### 手順

1. **Codespace を作成する**

   https://github.com/codespaces から Codespace を作成します。

2. **Codespace 名を確認する**

   ブラウザに表示される Codespace の URL から名前を取得します。

   例: URL が `https://upgraded-cod-rpxpjr97jrwcxxw7.github.dev/` の場合、Codespace 名は `upgraded-cod-rpxpjr97jrwcxxw7` です。

3. **SSH 接続する**

   ```bash
   gh codespace ssh -c <codespace名>
   ```

   例:
   ```bash
   gh codespace ssh -c upgraded-cod-rpxpjr97jrwcxxw7
   ```

接続後は `npm run build` や `git log` など通常のターミナル操作が可能です。

##### 参考

- [GitHub Codespaces に SSH 接続する](https://zenn.dev/hirokisakabe/articles/fdd7eb730423c0)

**[⬆ back to top](#構成)**

## 参照
