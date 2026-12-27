# CI の構成

**Collaborator:** aidlc-pipeline-deploy-agent

採用する CI は、既存の GitHub Actions（`.github/workflows/verify.yml`）を、そのまま使い続ける。質問票（`ci-pipeline-questions.md`）の Q1 から Q6 は、すべて A（推奨）で答えた。`verify.yml` は、この段階で変更していない。

**この構成は、実行を確かめていない。** workflow は `pure-aidlc` への push の後でしか動かない。この段階ではコミットも push もしていないため、GitHub 上での成功と失敗は、まだ見ていない。手元で確かめたのは、ファイルを読んだことと、Build and Test が記録した命令との照合だけである。

## Sources

- `code-summary`: 8 Unit 分の `construction/u*/code-generation/code-summary.md`。`verify` の対象のコードと、暫定値の一覧を読んだ。
- `build-and-test-summary`: `construction/build-and-test/build-and-test-summary.md`。テスト種別の一覧、`Target Verification Matrix`（`BT-05`、`GAP-NFR13.10`）、`Known limitations` を読んだ。
- `build-test-results`: `construction/build-and-test/test-results.md`。各命令の結果と、`verify` が約 19 分（18 分 52 秒）だった記録を読んだ。
- `.github/workflows/verify.yml`（読んだだけ）。
- `aidlc/spaces/default/memory/team.md` の Way of Working、Testing Posture、Deployment。`project.md` の Forbidden。
- 質問票 `ci-pipeline-questions.md` の Q1 から Q6（すべて A）。回答は、k2works の「最終承認まで全部 1 で進めて」の指示による。
- [assumption] `verify.yml` の内容は、質問票の「背景」の記述と、この段階で読んだファイルが一致した。

## 採用した構成

| 質問 | 回答 | 採用した内容 |
|---|---|---|
| Q1 CI ツール | A | GitHub Actions。ジョブは `verify`、`container`、`security` のまま。AWS の道具や自分で動かすランナーは足さない |
| Q2 ブランチ戦略 | A | `pure-aidlc` に直接 push し、push の後に CI を動かす。push の前は手元で全部のテストを通す。`pure-aidlc` 以外へは push しない。force push もしない |
| Q3 品質ゲート | A | 現状のゲートを正式にする。内容は `quality-gates.md` |
| Q4 成果物 | A | jar とイメージは残さない。失敗時の報告だけを、Actions の成果物に 7 日残す |
| Q5 失敗時の運用 | A | 約束だけで守る。通知は GitHub の標準（メールと Actions の画面） |
| Q6 時間の目標 | A | `verify` ジョブが 20 分以内。超えたら、制限時間を上げる前に、遅いテストを調べる |

## 現状のワークフロー

| 項目 | 現状 | 回答との関係 |
|---|---|---|
| 起動 | `on: push: branches: [pure-aidlc]` のみ | Q2 A と合う。変更なし |
| 権限 | `permissions: contents: read`。`persist-credentials: false`。秘密の値は使わない | 変更なし |
| 部品の固定 | 各 `uses:` は SHA 固定 | 変更なし |
| `verify` ジョブ | `./gradlew installBrowsers` の後に `./gradlew verify`。`timeout-minutes: 20` | Q6 A と合う。変更なし |
| 失敗時の報告 | `if: failure()` で `build/reports/` を `retention-days: 7` で残す | Q4 A と合う。変更なし |
| `container` ジョブ | `docker/test/bouquet-test.sh`。`timeout-minutes: 20` | 変更なし |
| `security` ジョブ | gitleaks（履歴の全部）と osv-scanner（CVSS 7.0 以上、点数のない問題も失敗）。道具は版と SHA256 で固定。`timeout-minutes: 20` | 変更なし |

## 必要な変更点

回答の A の方針に合わせて必要な変更を調べた。**`verify.yml` を直す必要はなかった**ため、編集していない。

- 失敗時の報告を 7 日残すこと（Q4 A）と、`verify` の制限時間 20 分（Q6 A）は、すでに `verify.yml` にある。
- Q3 A の 4 つのゲートは、すでに 3 つのジョブに入っている。
- Q2 A は起動の条件を変えない。Q5 A は道具を足さない。

次は、変更しないが、人が知っておくこと。

1. **`verify` の余裕が小さい。** 直近の実測は約 19 分（18 分 52 秒）で、制限時間は 20 分。GitHub のランナーが遅い回は、時間切れで失敗するおそれがある。Q6 A に従い、時間切れの回は、制限時間を上げる前に、遅いテストを調べる。
2. **`GAP-NFR13.10`（CI の時間の目標）は、目標の値を決めた。測定は、最初の CI の実行の後になる。** 目標は「`verify` ジョブが 20 分以内」。実測は、push の後の Actions の記録で取る。この段階では測っていない。
3. **失敗の報告は、成功したときは残らない。** 行の割合と JUnit の結果は、成功した回には残らない（Q4 A の選択）。必要になったら、B に切り替える。
4. **`perfTest` は CI に入れない。** `verify` に入っていない。静かな PC で、手元から測り直す。
5. **失敗したら次の作業より先に直す、という約束は、道具で守られない。** Q5 A の選択。1 人の直接 push の運用で、ブランチ保護は使えない。
6. **この環境の GitHub のランナーでの `./gradlew installBrowsers`、Playwright の WebKit、Docker の動きは、まだ見ていない。** 初回の実行で失敗する可能性がある。

## 成果物（jar、イメージ）の扱い

置かない（Q4 A）。前の版に戻す手順は、`./bouquet` と、Git の履歴から取り出す方法で、`docker/test/bouquet-test.sh` が確かめている。自動の配置はしない（`team.md` の Deployment）。

## Assumptions & Open Questions

- [assumption] CI は `pure-aidlc` への push の後だけで動く。`pull_request` と `main` では動かない。直接 push の運用による。
- [assumption] GitHub のランナーでの `verify` の所要時間は、手元の約 19 分と大きくは変わらない。未測定。
- [assumption] workflow の変更がないため、実行の検証は不要と判断した。ただし、既存の workflow が GitHub 上で成功したかどうかも、この段階では確かめていない。
- 人の判断待ち: 最初の push の後に、3 つのジョブの結果と `verify` の所要時間を見て、Q6 A の目標を確かめる。時間切れが続くなら、目標か制限時間を決め直す。
