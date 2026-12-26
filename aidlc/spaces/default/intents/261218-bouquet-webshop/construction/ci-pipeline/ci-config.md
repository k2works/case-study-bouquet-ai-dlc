# CI の設定 - bouquet

CI は U1 で作ってあり（`ci(bouquet): Pull Request と main で、すべて確かめるを動かす`、3eba76d）、U2〜U9 のあいだ変えずに使ってきました。この段階では、設定ファイルを変えません。中身と、変えないことを記録します。

## CI の道具

GitHub Actions です。アプリの CI は `.github/workflows/bouquet-ci.yml` の 1 つです（Q1）。

| ファイル | 役目 | この計画での扱い |
| :--- | :--- | :--- |
| `.github/workflows/bouquet-ci.yml` | アプリの確認（すべて確かめる） | 変えない |
| `.github/workflows/docker-publish.yml` | タグを付けたときのイメージの公開 | 含めない。触らない。デプロイは今の計画に含まれない |
| `.github/workflows/mkdocs.yml` | 文書のサイトの設定 | アプリの CI とは別。触らない |

## bouquet-ci.yml の中身

| 項目 | 内容 |
| :--- | :--- |
| 動く契機 | `main` への Pull Request と、`main` への push |
| 実行する場所と時間の上限 | `ubuntu-latest`、30 分 |
| 権限 | `contents: read` だけ。GitHub に登録する秘密の値はない |
| 同時実行 | 同じ Pull Request に新しい変更が来たら、前の実行を止める。`main` の実行は、変更ごとに分けて止めない |
| 手順 | ソースの取り出し、Java 25（Temurin）、Node.js 26、`apps/bouquet/gradlew -p apps/bouquet verifyAll`、失敗したときだけテスト結果と画面の写真の保存（7 日間） |
| Action の固定 | GitHub 公式のものだけを、コミットの番号で固定している。番号は Bolt の終わりごとに見直す |
| 絞り込み | 変えたファイルでは絞らない（文書だけの Pull Request で合格を待ち続けないため） |

## 成果物の置き場（Q3）

作りません。最初のバージョンは、開発者のパソコンと CI で動くところまでです。保存するのは、失敗したときのテスト結果と画面の写真（`apps/bouquet/build/reports/tests/`、`apps/bouquet/build/e2e-artifacts/`）だけで、7 日間です。

## この記録の確かめ

- 「すべて確かめる」（`verifyAll`）は、Build and Test で、何もない状態から成功しています（15 分 7 秒）。CI の上限 30 分に収まります。
- CI を GitHub 上で実際に動かした結果は、まだありません。手元の作業ブランチは push していないためです（オーナーとの決め）。push の後の最初の実行で、この表のとおりに動くことを確かめます。

## Sources

- `ci-pipeline-questions.md`（Q1、Q3）
- `.github/workflows/bouquet-ci.yml`
- `construction/build-and-test/test-results.md`
- 各 Unit の `code-summary.md`（`construction/u1-walking-skeleton/code-generation/code-summary.md` 〜 `construction/u9-stock-chart/code-generation/code-summary.md`）：各 Unit の「すべて確かめる」の結果と、CI で動かすテストの内訳
