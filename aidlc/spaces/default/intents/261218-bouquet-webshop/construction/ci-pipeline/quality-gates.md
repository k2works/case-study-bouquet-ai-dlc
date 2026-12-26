# 品質の関門 - bouquet

`main` に入れる前に、CI の「すべて確かめる」（`verifyAll`）が、すべて通ることを求めます（Q2）。1 つでも失敗したら、入れません。

## CI が守る関門

| 関門 | 条件 | `verifyAll` のどこで確かめるか | Build and Test の結果 |
| :--- | :--- | :--- | :--- |
| ビルド | コンパイルとパッケージ作成が成功する | `compileJava`、`bootJar` | 成功 |
| コードの形と静的な検査 | 警告 0 件。循環的複雑度 10 以下 | `spotlessCheck`、`checkstyleMain`、`checkstyleTest`、`checkstyleE2eTest`（複雑度を含む） | 警告 0、違反 0 |
| 画面まわりの検査 | JavaScript の lint と書式が通る | `lintJavaScript`、`checkWebFormat` | 成功 |
| 単体と部品のテスト | すべて成功 | `test` | 1,205 件、失敗 0、スキップ 0 |
| 画面からの通しのテスト | すべて成功（Chromium、axe を含む） | `e2eTest` | 111 件、失敗 0、スキップ 0 |
| カバレッジ | 全体の行カバレッジ 80% 以上 | `jacocoTestCoverageVerification` | 97.03% |

## CI に含めないもの（理由つき）

| 確かめ | 理由 | どこで確かめるか |
| :--- | :--- | :--- |
| 速さの測定（1 人）と 20 人の負荷テスト（`measureSpeed`） | 約 35 分かかり、CI の機械の速さで結果が揺れる。チーム規則どおり、手元で動かして報告する | 手元。Build and Test で、20 人の負荷は全体の 95 番目 396 ms、誤り 0 件 |
| 業務ルールの部分の行カバレッジ 90%（目標） | 目標であり、届かなくてもマージは止めない（チーム規則） | `jacocoTestReport` の値を報告（Build and Test：97〜100%） |
| 他のブラウザー、実機、読み上げソフト | 自動では動かせない | オーナーの手。`build-and-test-summary.md` の「残る Unverified」の表 |

## 関門を弱めないこと

カバレッジ 80%、警告 0、複雑度 10 以下、全テスト成功の値は、変えません。届かないときは、値を下げず、コードかテストを直します。

## Sources

- `ci-pipeline-questions.md`（Q2）
- `construction/build-and-test/build-and-test-summary.md`、`test-results.md`
- `aidlc/spaces/default/memory/team.md`（Testing Posture、Code Style）
