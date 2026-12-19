## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T12:48:13Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/code-generation/traceability.json > coverage 項目 NFR10.4、NFR14.3、NFR13.1 | 3 件が OK になっているが、裏付けが足りない。NFR10.4（30 日で消す。全体 1 GB を超えたら古いものから消す）の対応先 OperationalLogTest.java は、30 日の削除（211 行目）しか確かめず、1 GB の上限のテストがない。NFR14.3（インターネットを切っても起動できる）の対応先は命令 `bouquet` そのもので、テストではなく、code-summary.md も「試していない」と書いている。NFR13.1 の対応先は tdd-evidence.md という文書である。 | 3 件は、確かめた範囲を書くか、確かめていない分を未確認として記録する。1 GB の上限は、小さな上限を設定して古いファイルから消えることを確かめるテストを足すと確かめられる。NFR14.3 は、外への通信がない入れ物で起動するテストを足すか、手で確かめる前提で残す。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/code-generation/code-summary.md > テストの結果 | 行の割合が「2,691 行のうち 2,520 行（93.6%）」と書かれている。この見直しで `./gradlew totalCoverage -Punit=u1` を動かすと、jacocoTestReport.xml は 2,691 行のうち 2,525 行（約 93.8%）だった。差は小さく、下限 80% は十分に超えているが、書いた数字をこの見直しでは再現できなかった。 | 数字を、動かした結果の値に直すか、「約 93〜94%」のように範囲で書く。 | New |
| R-03 | Minor | src/main/java/bouquet/accounts/Accounts.java > checkLogin と recordFailure | 5 回続けて失敗すると login-locked に変わる。ただし登録のない ID は何回でも login-failed のままなので、同じ ID を 5 回試せば、その ID が実在するかを外から見分けられる。BR3.2「5 回目の答えから、止めたことを案内する」の通りの動きで、BR3.1 の「同じ文で断る」との間にある設計の食い違いである。コードが決まりから外れているわけではない。 | 提案。この PC の中だけで使う間は許せる。公開するときは、登録のない ID の失敗も数える、または止めた案内を実在する ID と同じ形で出す、のどちらかを決める。 | New |
| R-04 | Minor | Dockerfile、compose.yaml > eclipse-temurin:25-jre-noble、postgres:18.7 | 入れ物の元の画像を、タグだけで指している（digest で固定していない）。タグの中身が変わると、「前の版に戻せる」はずの版でも、組み直したときに中身が変わるおそれがある。 | 提案。版を上げる手順で digest を記録するか、digest で固定することを検討する。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `./gradlew test -Punit=u1 --rerun-tasks` | PASS: 40 件（成功 40、失敗 0、飛ばした 0） | code-summary.md の件数と一致 |
| `./gradlew integrationTest -Punit=u1 --rerun-tasks` | PASS: 149 件（成功 149、失敗 0、飛ばした 0）。3 分 33 秒 | 本物の PostgreSQL とつないだテスト。件数が一致 |
| `./gradlew e2eTest -Punit=u1 --rerun-tasks` | PASS: 63 件（成功 63、失敗 0、飛ばした 0）。4 分 20 秒 | ブラウザのテスト。件数が一致 |
| `./gradlew calculationCoverage -Punit=u1 --rerun-tasks` | PASS: BUILD SUCCESSFUL（下限 95% の検査を通った） | 計算の部分の下限を満たす |
| `./gradlew totalCoverage -Punit=u1` | PASS: 2,525 / 2,691 行（約 93.8%）。テストは前の実行の結果を使った | 下限 80% を超える。書かれた 2,520 行とは 5 行の差 |
| `aidlc engine sensor-traceability --stage code-generation ...` | PASS: `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | 構造は満たす。対応先はファイル単位で、中身は抜き取りで確かめた |
| `docker/test/bouquet-test.sh`（`verify` の外。`bouquet-pure-trial` の名前だけを使う） | PASS: 成功 77、失敗 0 | setup、起動、番号の取り合い、上げ方、戻し方、表まで戻すところまで、書いてあるとおりに動いた |

動かせなかったもの: `.github/workflows/verify.yml` の実行（push していないため）、Gitleaks、OSV-Scanner、Safari と VoiceOver、インターネットを切っての起動。これらは code-summary.md が「動かしていない確かめ」と書いており、書いた内容とも合っている。

抜き取りで確かめたもの:
- BR3.2、BR3.4、BR3.8、BR3.14: Accounts.java、StaffMember.java、StaffSession.java は、行ごとに決まりと合う。AccountsTest.java は、5 回目の失敗、15 分の 1 秒前と 15 分ちょうど、10 件の同時の失敗（4 件が login-failed、6 件が login-locked、回数 5）、仮のパスワードがちょうど 24 時間のとき失敗の回数を増やさないこと、8 時間ちょうどで切れること、残り時間の問い合わせで期限が延びないことを実際に確かめている。
- BR5.1 から BR5.5: ForecastCalculator.java は、使う順番、期限の日の廃棄、今日より前の入荷予定を含めないことまで決まりと合う。
- BR7.3 とログ: EntryText.java は連絡先の値を残さない。ErrorSummary、LoginEvents、RequestLog は、例外の文と入力の値を出さず、登録のない ID の文字も残さない。
- 権限とログインまわり: StaffGateFilter.java は、許す入口だけを並べ、ほかをすべて拒む。ReturnPath.java は、登録された画面以外の進む先を受け付けない。Cookie は HttpOnly、SameSite=Lax。compose.yaml は、公開を 127.0.0.1 に限り、読み取り専用、cap_drop ALL。
- docs/operations.md と `bouquet` の命令、引数、終了番号は一致していた。

### Summary

U1 の Code Generation は、設計（BR、K1 から K5、K9、K11、NFR）とコードの食い違いを見つけられなかった。指定された 5 つの命令と、`docker/test/bouquet-test.sh` の 77 件がすべて成功した。Critical と Major はなく、残るのは、対応表の過大な記録と、数字の小さな差、設計上の提案である（Minor 4 件）。READY とする。
