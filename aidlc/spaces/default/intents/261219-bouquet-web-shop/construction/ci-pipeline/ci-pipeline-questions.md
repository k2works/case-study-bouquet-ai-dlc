# CI Pipeline 質問票

回答は、各質問の `[Answer]:` の行に、選択肢の記号（A, B, ...）を書いてください。A を選ぶ場合は `[Answer]: A` だけで足ります。`X` を選ぶ場合は、内容も書いてください。

## 背景（事実）

次は、リポジトリと記録から読んだ事実です。

- 既存の CI は `.github/workflows/verify.yml`（GitHub Actions）。`push` の対象は `pure-aidlc` ブランチだけ。`pull_request` の起動はない。
- 3 つのジョブがある。
  - `verify`: `./gradlew installBrowsers` の後に `./gradlew verify`（整形、検査、単体、統合、画面、行の割合）。制限時間 20 分。失敗時は `build/reports/` を 7 日だけ残す。
  - `container`: `docker/test/bouquet-test.sh`（空の保存場所からの起動、待ち受け、上げ方、戻し方）。制限時間 20 分。
  - `security`: gitleaks（秘密の値）と osv-scanner（重大か高い問題。CVSS 7.0 以上で失敗）。道具は版と SHA256 で固定。制限時間 20 分。
- 部品は SHA 固定、`permissions: contents: read`、`persist-credentials: false`。秘密の値は使っていない。
- `team.md`: 変更は `pure-aidlc` に直接 push。push の前に手元で全テスト、push の後に GitHub で同じ確認（CI）。失敗したら次の作業より先に直す。手元の PC だけで動かし、自動の配置はしない。
- `project.md` の Forbidden: 明示の許可なしに `pure-aidlc` 以外へ push すること、force push すること。
- Build and Test の `BT-05`（CI を動かす）は、この段階が所有していて、まだ `N/A`。`GAP-NFR13.10`（CI の時間の目標）は未測定。
- `./gradlew verify` は直近の実測で約 19 分（18 分 52 秒）。制限時間 20 分とほぼ同じで、余裕がない。
- `perfTest`（速さの測定）は `verify` に入っていない。負荷の高い PC では目標に届かない回が残る（`test-results.md`）。`e2eTest` は `verify` に入っている（Chromium と WebKit。209 件）。
- `verify.yml` の足りない点（候補）:
  - `pull_request` や `main` への起動がない（直接 push 運用なら、なくてよい）。
  - `verify` が約 19 分で、制限時間 20 分に近い。時間の上限と、遅くなったときの扱いが決まっていない。
  - 品質ゲートの「失敗したらどうするか」（直す前に次へ進まない）が、道具では守られず、運用の約束だけになっている。
  - 成果物（jar、イメージ）を残していない。
  - 試験の結果（JUnit の報告、行の割合）を、成功したときは残していない。

## Q1. CI ツール

どの CI ツールを使いますか。

- A. GitHub Actions を使い続ける。既存の `verify.yml` を直し、ジョブ（`verify`、`container`、`security`）を残す。（推奨）
  理由: すでに動いていて、`team.md` の「push の後に GitHub で同じ確認」を満たす。手元の PC だけで動かす方針とも合い、AWS の道具（CodePipeline、CodeBuild）を足す必要がない。
- B. GitHub Actions に、自分で動かすランナー（手元の PC）を足す。
- C. CodePipeline と CodeBuild に移す。
- D. Jenkins を使う。
- X. Other (please specify)

[Answer]: A

## Q2. ブランチ戦略

どのブランチ戦略で、CI をどこで動かしますか。

- A. 今のまま、`pure-aidlc` に直接 push し、push の後の CI（`./gradlew verify`、`docker/test/bouquet-test.sh`、security）で確かめる。push の前は手元で全テストを通す。`pure-aidlc` 以外へは push しない。force push もしない。（推奨）
  理由: `team.md` と `project.md` の Forbidden にそのまま合う。`verify.yml` の `on: push: branches: [pure-aidlc]` も変えずに済む。
- B. A に加えて、手動で起動できる入口（`workflow_dispatch`）を足す。再実行や、時間の測り直しがしやすくなる。
- C. A に加えて、毎夜の定期起動（`schedule`）で、`perfTest` などの重い確認を回す。
- D. 作業用ブランチを切り、pull request で CI を通してから `pure-aidlc` に入れる。（`team.md` を変える必要がある）
- X. Other (please specify)

[Answer]: A

## Q3. マージ前（push の後）の品質ゲート

どの品質ゲートを必須にしますか。複数を選ぶときは、記号をカンマで並べてください（例: `A, C`）。

- A. 現状のゲートを正式なものにする（推奨）: `./gradlew verify`（整形、検査、単体 369、統合 840、画面 209、行の割合 80% 以上）、`docker/test/bouquet-test.sh`、gitleaks、osv-scanner（CVSS 7.0 以上で失敗）。いずれかが失敗したら、次の作業より先に直す。
  理由: 既存のジョブが、Build and Test の記録した命令と同じで、`BT-05` と「CI のゲートが Build and Test の命令を守る」の確認を満たせる。
- B. A に、時間のゲートを足す。`verify` が制限時間の 20 分に近い（約 19 分）ため、制限を 30 分に広げ、遅くなったら警告にする。（`GAP-NFR13.10` を測る）
- C. A に、`perfTest` を足す。ただし、CI の PC は負荷が読めず、目標に届かない回が出るため、失敗にはせず、結果の記録だけにする。
- D. A に、`perfTest` を失敗の条件として足す。
- X. Other (please specify)

[Answer]: A

Unit 8 の e2e と perf の扱い: `e2eTest` は `verify` に入っているので A で守られる。`perfTest` は `verify` に入っていない。C は記録だけ、D は失敗の条件になる。迷う場合は A だけを推奨する（`perfTest` は、静かな PC で手元から測り直す。`test-results.md` の分類 A）。

## Q4. 成果物リポジトリ

ビルドの成果物（jar、イメージ）をどこに置きますか。

- A. 置かない。手元の PC だけで動かし、自動の配置もしない。失敗時の報告だけを、GitHub Actions の成果物（7 日）に残す。（推奨）
  理由: `team.md` の Deployment が「手元の PC だけ。自動の配置はしない」。前の版に戻す手順は `./bouquet` と、Git の履歴から取り出す方法（`docker/test/bouquet-test.sh` が確かめている）で足りる。
- B. A に加えて、成功したときの報告（JUnit の結果、行の割合）も、GitHub Actions の成果物に残す。
- C. GitHub Packages（GHCR）に、イメージを版ごとに置く。
- D. ECR や CodeArtifact に置く。
- X. Other (please specify)

[Answer]: A

## Q5. （追加）CI が失敗したときの運用

`team.md` は「失敗したら、次の作業より先に直す」と決めています。これを、どう守りますか。

- A. 約束だけで守る。失敗の通知は GitHub の標準（メール、Actions の画面）に任せる。（推奨）
  理由: 1 人で直接 push する運用で、道具を足さずに済む。
- B. A に加えて、`pure-aidlc` の直前の CI が失敗している間は、新しい作業を始めない決まりを、`quality-gates.md` に書く（道具では止めない）。
- C. ブランチ保護で止める。（直接 push と合わないため、非推奨）
- X. Other (please specify)

[Answer]: A

## Q6. （追加）CI の時間の目標

`GAP-NFR13.10`（CI の時間の目標）が未測定です。`verify` は直近で約 19 分でした。

- A. 目標は「`verify` ジョブが 20 分以内」とし、今の制限時間を目標として使い続ける。超えたら、制限時間を上げる前に、遅いテストを調べる。（推奨）
  理由: 設定を変えずに済み、約 19 分と合っている。
- B. 目標は 15 分以内とし、テストを並べ直す（ジョブを分ける）。手間は小さくない。
- C. 目標は置かず、実測だけを記録する。
- X. Other (please specify)

[Answer]: A
