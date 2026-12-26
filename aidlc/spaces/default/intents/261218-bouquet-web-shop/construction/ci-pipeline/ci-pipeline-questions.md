# CI Pipeline の問い

依頼者の指示（2026-12-23、`d7787c0d`「最終承認まで全部1で進めて。push とマージはしない」）に従い、どの問いもおすすめの A で決めました。決めたことは最終承認の一覧に載せます。

## Q1. CI の道具

チームのルールに「push したあとに、GitHub でも同じ検査を動かす」とあります。このリポジトリには、文書サイト（`mkdocs.yml`）とコンテナのイメージ（`docker-publish.yml`）の GitHub Actions がすでにあり、アプリの検査はまだありません。

A. GitHub Actions に、アプリの検査を 1 つ足す（`.github/workflows/bouquet-ci.yml`）。公開のリポジトリなので、新しい契約や料金は要らない
B. CodePipeline と CodeBuild（AWS）。最初の版はクラウドを使わないルールに反する
C. Jenkins などを PC に立てる。新しい道具を入れて保守することになる
X. Other (please specify)

[Answer]: A

## Q2. 検査を動かすきっかけとブランチ

チームのルールでは、変更は統合先 `claude/windows-aidlc-run` に直接入れ、プルリクエストは使いません。Windows の評価用の公開先は `take-2` です。

A. `claude/windows-aidlc-run` と `take-2` への push（アプリ、運用スクリプト、Node の依存、この定義のファイルが変わったときだけ）と、手で動かすとき。`main` と Mac の作業のブランチ（`claude/project-thread-j9jild`）では動かさない
B. すべてのブランチへの push
C. プルリクエストのときだけ。このチームはプルリクエストを使わないので、動く機会がない
X. Other (please specify)

[Answer]: A

## Q3. 入れる前の品質の門

A. PC での `npx gulp bouquet:verify` をそのまま動かす（書き方の検査、組み立て、`-Werror`、部品の試験、Chrome と Edge での画面の試験、カバレッジの下限）。PC と同じ Windows で動かす。速さの試験は、目標が PC で測る値なので、手で動かすときだけ参考の値として動かす
B. A に加えて、push のたびに速さの試験も動かす。30 分ほど長くなり、GitHub の機械では値が揃わない
C. 部品の試験だけにして速くする。PC で通すものと中身が違ってしまう
X. Other (please specify)

[Answer]: A

## Q4. 成果物の置き場

最初の版は PC の中だけで動かし、配置しません。版のタグも付けません。

A. jar を公開する置き場は作らない。試験とカバレッジの報告だけを、GitHub の Actions の成果物として 14 日残す
B. GitHub Packages に jar を公開する。配置しないので使う人がいない
C. S3 や CodeArtifact。クラウドを使わないルールに反する
X. Other (please specify)

[Answer]: A
