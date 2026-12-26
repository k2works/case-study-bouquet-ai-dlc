# CI の構成：mvp（U1〜U9）

フレール・メモワール WEB ショップ（`apps/bouquet`）の検査を、push のあとに GitHub Actions でも動かす構成です。決め方は [ci-pipeline-questions.md](ci-pipeline-questions.md) の Q1〜Q4（どれも A）です。

## もとにしたもの

- `build-and-test-summary.md`：PC で通した検査の中身と結果（`*Test` 1,443 件、`*IT` 246 件、失敗 0、行カバレッジ 96.37%）
- `test-results.md`（build-test-results）：Target Verification Matrix と、CI に残した行（TC-CI、N/A。Owning Stage はこの段階）
- U1〜U9 の `code-summary.md`：アプリのコードは `apps/bouquet/` の 1 つの Maven の組み立てにまとまり、ほかに組み立てるものはない
- 今ある運用のタスク：`ops/scripts/bouquet.js` の `bouquet:verify`（`mvn -B -ntp verify`）と `bouquet:perf`（`mvn verify -Pperf`）

## 定義のファイル

`.github/workflows/bouquet-ci.yml`（新しく作った。中身は下の表のとおり）

| 項目 | 決めたこと | 理由 |
| :--- | :--- | :--- |
| 動くきっかけ | `claude/windows-aidlc-run` と `take-2` への push、手で動かすとき（`workflow_dispatch`） | 統合先へは直接入れ、プルリクエストを使わないため。`main` と Mac の作業のブランチ（`claude/project-thread-j9jild`）では動かない |
| 変わったファイルの絞り込み | `apps/bouquet/**`、`ops/scripts/bouquet.js`、`gulpfile.js`、`package.json`、`package-lock.json`、この定義のファイル | AI-DLC の記録だけの push で 30 分の検査を動かさない |
| 動かす機械 | `windows-latest` | PC と同じ Windows で、画面の試験が使う Chrome と Edge が最初から入っている |
| Java | Temurin 25（`actions/setup-java@v4`、Maven の取り込みを残す） | PC と同じ版 |
| Node.js | 26（`actions/setup-node@v4`、npm の取り込みを残す） | `package.json` の `engines` と、今ある `mkdocs.yml` に合わせた |
| 検査 | `npm ci` のあと `npx gulp bouquet:verify` | PC で統合先に入れる前に通す 1 つのコマンドと同じにする（チームのルール） |
| 速さの試験 | 手で動かし、`perf` を選んだときだけ `npx gulp bouquet:perf` | 目標は PC で測る値で、GitHub の機械の値は揃わない。参考の値として残す |
| 残すもの | surefire、failsafe、JaCoCo、Checkstyle の報告（速さの試験を動かしたときは `target/perf/`）を 14 日 | jar は配置しないので公開しない |
| 時間の上限 | 60 分 | PC で 18〜36 分かかった。止まったままにしない |
| 権限 | `contents: read` だけ | 書き込み、パッケージ、秘密の値を使わない |
| 重なり | 同じブランチの前の実行を止める（`concurrency`） | 古い push の結果を待たない |

## 秘密の値と外のサービス

- 秘密の値（`secrets`）は使いません。架空のデータは試験の中で作り、`apps/bouquet/var/` には触れません
- 新しい契約や料金は要りません（公開のリポジトリの GitHub Actions）。使う部品は GitHub の公式の action（`checkout`、`setup-java`、`setup-node`、`upload-artifact`）だけで、今ある 2 つの定義と同じ書き方（メジャー版のタグ）です
- アプリはどこにも配置しません（最初の版は PC の中だけで動かすルール）

## 動いたかどうか

まだ GitHub で動かしていません。push は依頼者が決めるため、私はしていません。この PC には YAML を読む部品がなく、新しい部品も入れていないため、書き方の検査は GitHub で最初に動いたときになります。

push したあとに確かめること：

1. GitHub の Actions の画面で「Bouquet CI」が動き、`verify` の仕事が通る
2. 残した報告の数が、PC の結果（`*Test` 1,443 件、`*IT` 246 件、失敗 0）と同じ
3. 通らなかったときは、PC で同じコミットに `npx gulp bouquet:verify` を動かして比べる。GitHub の機械だけで落ちるときは、画面の試験の待ち時間か、ブラウザーの版の違いを先に疑う

## 戻し方

定義のファイルを消すコミット（`git revert`）で戻せます。アプリとデータには影響しません。
