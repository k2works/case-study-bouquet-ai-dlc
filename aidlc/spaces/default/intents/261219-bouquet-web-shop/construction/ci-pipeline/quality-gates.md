# 品質ゲート

**Collaborator:** aidlc-pipeline-deploy-agent

Q3 の回答は A（現状のゲートを正式にする）。ゲートの命令は、Build and Test が記録した命令と同じにした。1 件ずつ、記録との一致を確かめた。

**道具が止めるのは、ジョブの失敗までである。** 失敗したら次の作業より先に直す、という決まりは、約束だけで守る（Q5 A）。ブランチ保護は使わない。この文書の内容は、GitHub 上では、まだ動かして確かめていない（`ci-config.md`）。

## Sources

- `code-summary`: 8 Unit 分の `construction/u*/code-generation/code-summary.md`（ゲートが守る対象のコードと、暫定値）。
- `build-and-test-summary`: `construction/build-and-test/build-and-test-summary.md` の `## テスト種別の一覧`、`## 範囲の期待`、`## Target Verification Matrix`。
- `build-test-results`: `construction/build-and-test/test-results.md` の命令の表（`./gradlew verify`、`docker/test/bouquet-test.sh`、`./gradlew perfTest -Punit=<u>`）。
- `.github/workflows/verify.yml`（読んだだけ）。`build.gradle.kts` の `verify`、`totalCoverage`、`calculationCoverage`、`perfTest` の定義。
- `team.md` の Testing Posture（行の 80% 以上、push の前に手元で全部、push の後に CI、失敗したら先に直す）。
- 質問票の Q3、Q5、Q6（すべて A）。

## 品質ゲートの表

| ゲート名 | 動く場所 | 命令 | 閾値 | 失敗時の扱い | Build and Test の記録 |
|---|---|---|---|---|---|
| 整形、検査、単体、統合、画面、行の割合 | CI `verify` ジョブ。手元でも push の前に | `./gradlew --console=plain verify`（その前に `./gradlew --console=plain installBrowsers`） | 終了 0。単体 369、統合 840、画面 209（Chromium と WebKit）の失敗 0。全体の行 80% 以上（`totalCoverage`、直近の実測 92.5%）。計算のパッケージごとに 95% 以上（`calculationCoverage`）。制限時間 20 分 | ジョブが失敗する。`build/reports/` を Actions の成果物に 7 日残す。次の作業より先に直す | 一致（`test-results.md` の `./gradlew verify`、`BT-01`、`BT-02`、`BT-03`、`BT-07`） |
| 入れ物での通し | CI `container` ジョブ | `docker/test/bouquet-test.sh` | 失敗 0（直近の記録は成功 569）。空の保存場所からの起動、待ち受け、上げ方、戻し方、`pg_restore`。制限時間 20 分 | ジョブが失敗する。次の作業より先に直す | 一致（`BT-04`） |
| 秘密の値の検出 | CI `security` ジョブ | gitleaks 8.30.1（`gitleaks git --no-banner --redact --verbose .`、全部の履歴） | 見つかる秘密の値 0。見つけた値そのものは記録に出さない | ジョブが失敗する。次の作業より先に直す | Build and Test の命令にはない（`security-test-instructions.md` の範囲外の追加ゲート） |
| 外部の部品の問題の検出 | CI `security` ジョブ | osv-scanner 2.8.0（`gradle.lockfile`、`buildscript-gradle.lockfile`） | CVSS 7.0 以上は失敗。点数のない問題も失敗。調べられなかった（終了番号 2 以上）ときも失敗 | ジョブが失敗する。次の作業より先に直す | Build and Test の命令にはない（追加ゲート） |
| 時間 | CI `verify` ジョブの制限時間 | `timeout-minutes: 20`（Q6 A） | `verify` が 20 分以内。直近の実測は約 19 分 | 時間切れで失敗する。制限時間を上げる前に、遅いテストを調べる | `GAP-NFR13.10` の目標の値（測定は、最初の CI の後） |

3 つのジョブは、互いに待たず、並べて動く。1 つが失敗しても、ほかは最後まで動く。

## ゲートにしないもの

| 項目 | 理由 | 扱い |
|---|---|---|
| 速さの測定 `./gradlew perfTest -Punit=<u1..u8>` | `verify` に入っていない。CI の PC は負荷が読めず、目標に届かない回が出る（Q3 の A を選び、C と D は選ばなかった） | CI では動かさない。静かな PC で、手元から測り直す。`Not Met` 17 件と `Unverified` 15 件の残りは、このゲートが守らない |
| 成功した回の報告（JUnit、行の割合） | 残さない（Q4 A） | 必要なら、B に切り替える |
| 成果物（jar、イメージ）の保管 | 置かない（Q4 A） | 手元の `./bouquet` と Git の履歴 |
| pull request での確認、ブランチ保護 | 直接 push の運用（Q2 A、Q5 A） | なし |

## 守られないこと（残るリスク）

1. **ゲートが見るのは `verify`、入れ物の通し、秘密の値、外部の部品だけ。** 性能の `Not Met` と `Unverified` は、CI が通っても、残る。
2. **「失敗したら先に直す」は約束だけ。** 道具では止まらない。失敗した状態で、次の push が入りうる。
3. **`verify` の不安定さ。** 同時書き換えの `Retention` のテストは不安定になりうる。e2e の WebKit の Tab 操作は、高負荷で 1 回失敗した（`build-and-test-summary.md` の `Known limitations` 3）。GitHub 上で偽の失敗が出うる。単独の再実行で通るかを、人が見る。
4. **Build and Test の記録の欠け。** `BT-08`（TDD の赤の記録）と U6 の追跡の欠けは、CI のゲートで見えない。

## Assumptions & Open Questions

- [assumption] 上の閾値の数（単体 369、統合 840、画面 209、成功 569、行 92.5%）は、各件数の記録（`test-results.md`）による。ゲート自体は件数ではなく、終了番号と `totalCoverage`、`calculationCoverage` で止める。
- [assumption] gitleaks と osv-scanner は、Build and Test の命令にないが、既存の `verify.yml` が動かしており、Q3 A の「現状のゲート」に含まれる。
- 未検証: GitHub 上で、この表のゲートが実際に動くかどうか。
- 人の判断待ち: 最初の CI の結果の確認。偽の失敗が続くときの扱い（再実行か、テストの直しか）。
