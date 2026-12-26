# 質問 - CI Pipeline（最後の段階）

CI はすでにあります（`.github/workflows/bouquet-ci.yml`。Pull Request と `main` への push で、`apps/bouquet/gradlew -p apps/bouquet verifyAll` を動かします。U1 で作り、U2〜U9 で足りることを確かめてきました）。この段階では、既存の CI が、Build and Test の確かめを守れているかを確かめて記録し、構築から運用への境目の確認を書きます。答えは、推奨の答えを選んであります（このやり方の指示を、オーナーからいただいています）。

## Q1. [オーナー] CI の道具と、CI の設定ファイル

A. GitHub Actions のまま。`bouquet-ci.yml` は変えない。`docker-publish.yml`（タグを付けたときのイメージの公開）は、この計画に含めないので触らない。`mkdocs.yml` は文書のサイトの設定で、アプリの CI とは別
B. 設定を直す（実行の時間、キャッシュ、並列化など）。直すと、CI を実際に動かして確かめる必要があるが、今は push しない決めなので確かめられない

X. Other (please specify)

[Answer]: A

## Q2. [オーナー] マージの前の確かめ（品質の関門）

A. 今の `verifyAll` のとおり。ビルド、lint（Checkstyle、Spotless、ESLint、Prettier）、全テスト（単体と画面からの通し）、カバレッジ 80% 以上を、1 つでも守れなければ `main` に入れない。速さの測定（`measureSpeed`、20 人の負荷テストを含む）は、チーム規則どおり CI に含めず、手元で動かして報告する
B. 速さの測定も CI で動かす。約 35 分かかり、CI の機械の速さで結果が揺れるので、今までの決まりに反する

X. Other (please specify)

[Answer]: A

## Q3. [オーナー] 成果物の置き場（アーティファクトのリポジトリ）

A. 作らない。最初のバージョンは、開発者のパソコンと CI で動くところまで（チーム規則）。失敗したときのテスト結果と画面の写真だけを、GitHub Actions に 7 日間残す（今のまま）
B. イメージの置き場を足す。今の計画に含まれないデプロイの話になる

X. Other (please specify)

[Answer]: A

## Q4. [オーナー] 構築から運用への境目の確認

Build and Test の横断の対応の検査に、3 件の未達（AC5.3.1、FR10.4、NFR8）が残っています。AC5.3.1 と、それに伴う FR10.4 は、オーナーが U7 の手動の確かめを実機で行い、記録の欄に書くことで解消します。NFR8 は、検査が NFR8.56 の対象を読み違えたもので、10 秒の測定が未了です。

A. 境目の確認の結果を「条件付きで通過」と書く。未達の 3 件と、確かめられていない 4 件（NFR8.56、NFR6.22 と AC5.3.1、NFR3.2、読み上げソフト）は、オーナーの手での確かめが済み次第、判定を直す項目として、持ち主と手順を添えて記録する。運用の段階（デプロイなど）は今の計画に含まれないので、境目の確認で止めても、先に進むものがない
B. 未達が解消するまで「通過しない」と書き、この段階を承認しない。オーナーの確かめが済むまで、ここで止まる

X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Q1 CI の道具：GitHub Actions のまま。`bouquet-ci.yml` は変えない
- Q2 品質の関門：今の `verifyAll` のとおり。速さの測定は CI に含めない
- Q3 成果物の置き場：作らない。失敗時のテスト結果と画面の写真を 7 日間残すのは今のまま
- Q4 境目の確認：「条件付きで通過」。未達 3 件と確かめられていない 4 件は、オーナーの手での確かめ後に直す項目として記録する

次のとおり、成果物を書きます。

- `ci-config.md`：今の CI の中身（動く契機、手順、Java 25、Node.js 26、Action をコミットの番号で固定、失敗時の成果物の保存）と、変えないこと
- `quality-gates.md`：Build and Test の確かめ（`verifyAll` の中身、カバレッジ 80%、警告 0、複雑度 10 以下、全テストの成功）と、CI がそれを守る対応表。CI に含めないもの（速さの測定、負荷テスト）と、その理由
- `verification/phase-check-construction.md`：境目の確認の結果（条件付きで通過）と、未達の一覧
- コード、CI の設定ファイル、Compose、`.env.example` は変えない

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
