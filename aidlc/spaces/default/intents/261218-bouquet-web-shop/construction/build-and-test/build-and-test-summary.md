# Build and Test のまとめ：mvp（U1〜U9）

## 状態

- 対象：統合先 `claude/windows-aidlc-run`（`c9b8f7e`）、アプリのコード `apps/bouquet/`
- 組み立て：**成功**（`npx gulp bouquet:verify` 終了コード 0。Spotless 通過、Checkstyle 違反 0 件、`javac -Xlint:all -Werror` 通過）
- 試験：**すべて通った**（`*Test` 1,443 件、`*IT` 246 件、`*Perf` などの速さの試験 24 件。失敗、エラー、スキップは 0）
- カバレッジ：全体の行 **96.37%**（5,068 / 5,259）、分岐 90.04%。domain の各部品は 96.49%〜100%
- Target Verification Matrix：目標 **295 件**（NFR の細目 286 件、チームと Testing Contract 9 件）のうち **Met 281 件、Not Met 0 件、Unverified 13 件、N/A 1 件**
- Unit をまたぐ追跡：sensor の判定は **fail**（170 件のうち 169 件が covered。uncovered は NFR9 で、U5 の NFR9.20 が人の確認待ち）。詳しくは [cross-unit-traceability.md](cross-unit-traceability.md)
- **段階の判定：まだ合格にできない**。Not Met はなく、コードと試験の誤りもありません。Unverified はどれも人の確かめ（確認の表、読み上げ、PC での最小の流れ）で、AI の道具では確かめられないものです。進め方は gated なので、失敗の段の 4（halt-and-ask）に従い、人の判断を仰ぎます。直し方の案は [test-results.md](test-results.md) の「失敗の段での扱い」にあります

## 試験の種類

| 種類 | 数 | 動かしたコマンド | 結果 | 手順 |
| :--- | ---: | :--- | :--- | :--- |
| 部品の試験（`*Test`、surefire） | 1,443 | `npx gulp bouquet:verify` | 失敗 0 | 各 Unit の `unit-test-instructions.md` |
| 境目と流れの試験（`*IT`、failsafe。Playwright で Chrome と Edge） | 246 | `npx gulp bouquet:verify` | 失敗 0 | [integration-test-instructions.md](integration-test-instructions.md) |
| Unit ごとの試験（`verify -Dgroups=u1`〜`u9`） | 9 回 | `mvn verify -Dgroups=uN`（Unit の手順のとおり） | 9 回とも終了コード 0 | 各 Unit の `unit-test-instructions.md` |
| 速さ、同時の利用、強制終了（`-Pperf`） | 24 | `npx gulp bouquet:perf` | 失敗 0 | [build-instructions.md](build-instructions.md) |
| 契約の試験 | — | — | 対象なし | Unit どうしは 1 つの jar の中のメソッド呼び出しで、外に出す API がないため。境目は ArchUnit（`ComponentBoundaryTest`）で確かめた |
| セキュリティの試験 | 部品と IT に含む | `npx gulp bouquet:verify` | 失敗 0 | NFR4〜NFR8 の行を参照 |
| 人の確かめ | 13 件 | — | 記録なし | 下の Unverified の行 |

## カバレッジ

| 対象 | 下限 | 実際 | 判定 |
| :--- | ---: | ---: | :--- |
| 全体の行（Testing Contract、チーム） | 80% | 96.37% | Met |
| `com.example.bouquet.*.domain` の行（Testing Contract、チームの業務の規則 90%） | 90% | inventory 100%、inventoryprojection 100%、ordering 98.85%、productcatalog 96.49%、staffaccess 100% | Met |
| application（参考） | — | catalogremoval 93.33%、inventory 98.68%、inventoryprojection 100%、ordering 99.17%、productcatalog 91.64%、staffaccess 96.76% | — |

在庫推移の計算（`InventoryProjection` 50/50 行、`MaterialForecast` 7/7 行）、注文の規則（`OrderInputRules` 55/55、`Ordering` 147/147）、取り消し（`Cancellation` 8/8）は、行がすべて通っています。根拠は `apps/bouquet/target/site/jacoco/jacoco.csv`。

## Target Verification Matrix

Expected は各 Unit の `nfr-requirements/*-requirements.md` の確かめ方を短くしたものです（全文は Source のファイル）。速さの数字は `apps/bouquet/target/perf/*.md`（2026-12-25 12:55〜13:29 JST に測った。CPU 16 スレッド、メモリー 61.8 GB、Java 25.0.1、Chrome 159、Edge 159）から取りました。ブラウザーを使う行は、Playwright が本物の Chrome と Edge（channel `chrome`、`msedge`）を起動して動かしています。

### チームと Testing Contract の目標

| Target ID | Source | Expected | Actual | Evidence | Owning Stage | Verdict |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| TC-COV-LINE | 各 Unit の Testing Contract、team.md Testing Posture | 全体の行 80% 以上 | 96.37% | `jacoco:check`「All coverage checks have been met.」、`jacoco.csv` | build-and-test | Met |
| TC-COV-DOMAIN | 各 Unit の Testing Contract、team.md Testing Posture | 業務の規則（domain）の行 90% 以上 | 最低 96.49%（productcatalog） | `jacoco:check`（PACKAGE 規則 0.90） | build-and-test | Met |
| TC-OBLIGATIONS | 各 Unit の Testing Contract（standard、1 部品 5〜8 件の目安） | 各 Unit の obligations の試験がそろい、通る | 9 Unit とも `verify -Dgroups=uN` が通った（u1 402/61、u2 174/46、u3 428/18、u4 268/23、u5 198/24、u6 71/19、u7 117/38、u8 171/32、u9 144/21） | Unit ごとの verify の出力 | build-and-test | Met |
| TC-ALL-GREEN | org.md Testing Posture、team.md | 組み立てと試験がすべて通る | `*Test` 1,443、`*IT` 246、perf 24。失敗 0 | verify 2 回、perf 1 回の出力 | build-and-test | Met |
| TEAM-LINT | team.md Code Style | 書き方の検査の警告 0 件 | Spotless 通過、Checkstyle 違反 0、javac の警告 0 | `spotless:check`、`checkstyle:check`、`-Werror` | build-and-test | Met |
| TEAM-COMPLEXITY | team.md Code Style | 関数ごとの循環的複雑度 10 以下 | Checkstyle `CyclomaticComplexity` max 10 で違反 0 | `checkstyle:check` | build-and-test | Met |
| TEAM-ONE-COMMAND | team.md Testing Posture | 書き方、試験（カバレッジの下限を含む）、組み立てを 1 つのコマンドで PC で通す | `npx gulp bouquet:verify` 終了コード 0（28:31 min） | verify 2 回目の出力 | build-and-test | Met |
| TC-CI | 各 Unit の Testing Contract（CI before merge）、org.md Testing Posture | 統合先に入れる前に CI で試験を動かす | — | — | ci-pipeline | N/A — CI Pipeline, later in this plan, sets up CI to run these tests before merge |
| TEAM-MIN-FLOW | team.md Deployment、手順書 5 章 | PC でアプリを起動し、花材と花束の登録、注文、受注の確認、在庫推移の表示が動く | 行っていない。`bouquet:reset`（「はい」）と `bouquet:staff`（パスワード）が本物の端末（`System.console()`）からしか答えを受け付けない | 自動の代わり：`OrderToProjectionScreenIT`、`ResetCommandTest`、`PackagedJarIT` が通った | 人の確かめ（Step 12） | Unverified |

### 非機能の要件（NFR の細目、286 件）

| Target ID | Source | Expected | Actual | Evidence | Owning Stage | Verdict |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| NFR1.1 | U1 performance | 画面ごとに 20 回開き、19 回以上が 2 秒以内 | 19 項目 20/20 が 2 秒以内、最大 551 ms | bouquet:perf `target/perf/screens.md` | build-and-test | Met |
| NFR1.2 | U1 performance | 操作ごとに 20 回行い、19 回以上が 2 秒以内 | 19 項目 20/20 が 2 秒以内、最大 551 ms | bouquet:perf `target/perf/screens.md` | build-and-test | Met |
| NFR1.3 | U1 performance | NFR1.1 と同じ | 19 項目 20/20 が 2 秒以内、最大 551 ms。6 項目 2 秒以内、最大 532 ms | bouquet:perf `target/perf/screens.md`、`target/perf/projection.md` | build-and-test | Met |
| NFR1.4 | U2 performance | 20 回開き、19 回以上が 2 秒以内 | 19 項目 20/20 が 2 秒以内、最大 551 ms | bouquet:perf `target/perf/screens.md` | build-and-test | Met |
| NFR1.5 | U2 performance | 操作ごとに 20 回行い、19 回以上が 2 秒以内 | 19 項目 20/20 が 2 秒以内、最大 551 ms | bouquet:perf `target/perf/screens.md` | build-and-test | Met |
| NFR1.6 | U6 performance | 期間ごとに 20 回開き、19 回以上が 2 秒以内 | 6 項目 2 秒以内、最大 532 ms | bouquet:perf `target/perf/projection.md` | build-and-test | Met |
| NFR1.7 | U6 performance | 操作ごとに 20 回行い、19 回以上が 2 秒以内。期間は 7 日間から 30 日間への… | 6 項目 2 秒以内、最大 532 ms。18 項目 20/20、最大 236 ms | bouquet:perf `target/perf/projection.md`、`target/perf/order-desk.md` | build-and-test | Met |
| NFR1.8 | U6 performance | 起動した直後の 1 回を除いて 1 回開き、2 秒以内 | 6 項目 2 秒以内、最大 532 ms（365 日前の入力で 490 ms） | bouquet:perf `target/perf/projection.md` | build-and-test | Met |
| NFR1.9 | U3 performance | 画面と操作ごとに 20 回行い、19 回以上が 2 秒以内 | 16 項目 20/20、最大 1,092 ms、写真のアドレス 20/20 が 1 秒以内 | bouquet:perf `target/perf/catalog.md` | build-and-test | Met |
| NFR1.10 | U3 performance | 操作ごとに 20 回行い、19 回以上が 2 秒以内 | 16 項目 20/20、最大 1,092 ms、写真のアドレス 20/20 が 1 秒以内 | bouquet:perf `target/perf/catalog.md` | build-and-test | Met |
| NFR1.11 | U3 performance | ふつうの写真（5 MB、1,200 万画素の JPEG と PNG）は、20 回のうち 1… | 16 項目 20/20、最大 1,092 ms。上限の写真 5/5 が 5 秒以内、最大 1,541 ms | bouquet:perf `target/perf/catalog.md`、`target/perf/photo-large.md` | build-and-test | Met |
| NFR1.12 | U3 performance | C1 を 20 回開き、19 回以上が 2 秒以内。写真のアドレスは 20 回のうち 19… | 16 項目 20/20、最大 1,092 ms、写真のアドレス 20/20 が 1 秒以内 | bouquet:perf `target/perf/catalog.md` | build-and-test | Met |
| NFR1.13 | U4 performance | 画面と結果ごとに 20 回行い、19 回以上が 2 秒以内 | 16 項目 20/20、最大 28 ms | bouquet:perf `target/perf/order-speed.md` | build-and-test | Met |
| NFR1.14 | U4 performance | 結果ごとに 20 回行い、19 回以上が 2 秒以内 | 16 項目 20/20、最大 28 ms | bouquet:perf `target/perf/order-speed.md` | build-and-test | Met |
| NFR1.15 | U4 performance | 結果ごとに 20 回行い、19 回以上が 2 秒以内 | 16 項目 20/20、最大 28 ms | bouquet:perf `target/perf/order-speed.md` | build-and-test | Met |
| NFR1.16 | U4 performance | Chrome と Edge で 20 回ずつ測り、どちらも 19 回以上が 0.2 秒以内 | 画面の確かめ最大 32.3 ms（Chrome）、18.0 ms（Edge） | bouquet:perf `target/perf/order-speed.md` | build-and-test | Met |
| NFR1.17 | U5 performance | 開き方ごとに 20 回開き、19 回以上が 2 秒以内 | 18 項目 20/20、最大 236 ms | bouquet:perf `target/perf/order-desk.md` | build-and-test | Met |
| NFR1.18 | U5 performance | 操作ごとに 20 回行い、19 回以上が 2 秒以内 | 18 項目 20/20、最大 236 ms | bouquet:perf `target/perf/order-desk.md` | build-and-test | Met |
| NFR1.19 | U5 performance | 操作ごとに 20 回行い、19 回以上が 2 秒以内 | 18 項目 20/20、最大 236 ms（JavaScript なしを含む） | bouquet:perf `target/perf/order-desk.md` | build-and-test | Met |
| NFR1.20 | U5 performance | 場合ごとに 20 回行い、19 回以上が 2 秒以内 | 18 項目 20/20、最大 236 ms（故障と 404 を含む） | bouquet:perf `target/perf/order-desk.md` | build-and-test | Met |
| NFR1.21 | U7 performance | 場合ごとに 20 回行い、19 回以上が 2 秒以内 | 5 場合 20/20、最大 736 ms | bouquet:perf `target/perf/login-results.md` | build-and-test | Met |
| NFR1.22 | U7 performance | 区切りの中の時間を 20 回測り、19 回以上が 100 ミリ秒以内 | 試験が通った | bouquet:verify `StaffLoginTransactionTest` | build-and-test | Met |
| NFR1.23 | U7 performance | 20 回行い、19 回以上が基準のとおり | 5 項目 全回 2 秒以内、最大 338 ms | bouquet:perf `target/perf/session-timeout.md` | build-and-test | Met |
| NFR1.24 | U7 performance | 場合ごとに 20 回行い、19 回以上が 2 秒以内 | 5 項目 全回 2 秒以内、最大 338 ms | bouquet:perf `target/perf/session-timeout.md` | build-and-test | Met |
| NFR1.25 | U8 performance | 画面と結果ごとに 20 回行い、19 回以上が 2 秒以内 | 41 項目 20/20、最大 414 ms | bouquet:perf `target/perf/phone-order.md` | build-and-test | Met |
| NFR1.26 | U8 performance | 結果ごとに 20 回行い、19 回以上が 2 秒以内 | 41 項目 20/20、最大 414 ms | bouquet:perf `target/perf/phone-order.md` | build-and-test | Met |
| NFR1.27 | U8 performance | 結果ごとに 20 回行い、19 回以上が 2 秒以内 | 41 項目 20/20、最大 414 ms | bouquet:perf `target/perf/phone-order.md` | build-and-test | Met |
| NFR1.28 | U8 performance | 2 つの場合ごとに 20 回行い、19 回以上が 2 秒以内。どの回も、受注は 1 件だけ… | 41 項目 20/20、最大 414 ms | bouquet:perf `target/perf/phone-order.md` | build-and-test | Met |
| NFR1.29 | U8 performance | Chrome と Edge で 20 回ずつ測り、どちらも 19 回以上が 0.2 秒以内 | 画面の確かめ最大 17.6 ms（Chrome）、16.4 ms（Edge） | bouquet:perf `target/perf/phone-order.md` | build-and-test | Met |
| NFR1.30 | U9 performance | 結果ごとに 20 回行い、19 回以上が 2 秒以内 | 17 項目 20/20、最大 218 ms | bouquet:perf `target/perf/order-cancel.md` | build-and-test | Met |
| NFR1.31 | U9 performance | 結果ごとに 20 回行い、19 回以上が 2 秒以内。見つからないは 2 通りをそれぞれ … | 17 項目 20/20、最大 218 ms | bouquet:perf `target/perf/order-cancel.md` | build-and-test | Met |
| NFR1.32 | U9 performance | 場合ごとに 20 回行い、19 回以上が 2 秒以内。書き込みができない場合は、どの回も受… | 17 項目 20/20、最大 218 ms | bouquet:perf `target/perf/order-cancel.md` | build-and-test | Met |
| NFR1.33 | U9 performance | 20 回行い、19 回以上が 2 秒以内。どの回も受注が増えない | 取り消した受注の送り直し 20/20、最大 168 ms | bouquet:perf `target/perf/phone-order.md` | build-and-test | Met |
| NFR2.1 | U1 scalability | 8 人分の操作を同時に流し、操作ごとに 95% 以上が 2 秒以内。失敗は 0 件 | 8 人 1 分、全操作 2 秒以内、最大 532 ms、失敗 0、番号の重なり 0 | bouquet:perf `target/perf/concurrent.md` | build-and-test | Met |
| NFR2.2 | U1 scalability | 5 人が同時に確定し、受注が 5 件、番号が 5 つ | 試験が通った | bouquet:verify `OrderPlacementTest` | build-and-test | Met |
| NFR2.3 | U1 scalability | この量のデータで、NFR1.1 を満たす | 19 項目 20/20 が 2 秒以内、最大 551 ms。8 人 1 分、全操作 2 秒以内 | bouquet:perf `target/perf/screens.md`、`target/perf/concurrent.md` | build-and-test | Met |
| NFR2.4 | U2 scalability | 操作ごとに 95% 以上が 2 秒以内。故障は 0 件 | 8 人 1 分、全操作 2 秒以内、最大 532 ms、失敗 0 | bouquet:perf `target/perf/concurrent.md` | build-and-test | Met |
| NFR2.5 | U2 scalability | 開く、保存、「入荷した」がすべて成功し、2 秒以内 | 行の多い花材で 4 項目 20/20、最大 237 ms | bouquet:perf `target/perf/screens.md` | build-and-test | Met |
| NFR2.6 | U6 scalability | 操作ごとに 95% 以上が 2 秒以内。故障は 0 件 | 8 人 1 分、全操作 2 秒以内、最大 261 ms、失敗 0 | bouquet:perf `target/perf/concurrent-projection.md` | build-and-test | Met |
| NFR2.7 | U6 scalability | NFR2.6 の試験で、待ちすぎによる故障が 0 件 | 失敗 0 | bouquet:perf `target/perf/concurrent-projection.md` | build-and-test | Met |
| NFR2.8 | U3 scalability | 操作ごとに 95% 以上が 2 秒以内。写真の確かめは NFR1.11 の時間以内。故障は… | 8 人 1 分、全操作 2 秒以内、写真を選ぶ最大 532 ms、失敗 0 | bouquet:perf `target/perf/concurrent.md` | build-and-test | Met |
| NFR2.9 | U3 scalability | 上限の写真（5,000 万画素の JPEG と PNG、1,200 万画素のプログレッシブ… | 1 枚で増えた最大 61.2 MB（上限 64 MB） | bouquet:perf `target/perf/photo-memory.md` | build-and-test | Met |
| NFR2.10 | U3 scalability | 同じスタッフがログインし直したり、写真を 10 回選び直したりしても、預かりは 1 枚のま… | 試験が通った | bouquet:verify `PendingPhotosTest` | build-and-test | Met |
| NFR2.11 | U3 scalability | 作り直した直後と、50 種類すべての写真を 2 回ずつ取り替え、アプリを起動し直したあとの… | 試験が通った | bouquet:verify `DatabaseCompactionTest` | build-and-test | Met |
| NFR2.12 | U4 scalability | 操作ごとに 95% 以上が 2 秒以内。故障は 0 件 | 8 人 1 分、全操作 2 秒以内、最大 532 ms、失敗 0 | bouquet:perf `target/perf/concurrent.md` | build-and-test | Met |
| NFR2.13 | U4 scalability | NFR1.1 と同じ（20 回のうち 19 回以上が 2 秒以内） | 19 項目 20/20 が 2 秒以内、最大 551 ms | bouquet:perf `target/perf/screens.md`、`target/perf/concurrent.md` | build-and-test | Met |
| NFR2.14 | U4 scalability | 作り直したあとに 1,000 件を入れ、アプリを起動し直したあとのファイルの大きさが 35… | 325.5 MB（上限 350 MB） | bouquet:perf `target/perf/data-file-size.md` | build-and-test | Met |
| NFR2.15 | U5 scalability | HTTP の要求を送ってから答えが届くまでの時間で、操作ごとに 95% 以上が 2 秒以内… | 8 人 1 分、全操作 2 秒以内、失敗 0 | bouquet:perf `target/perf/concurrent.md` | build-and-test | Met |
| NFR2.16 | U5 scalability | 保存先の試験で、過去の受注を 1,000 件入れ、1 ページの読み取りが返す行が 50 で… | 試験が通った | bouquet:verify `OrderListQueriesTest` | build-and-test | Met |
| NFR2.17 | U5 scalability | 今日以降の範囲で、選べる出荷日の数が、データの今日以降の出荷日の種類の数と同じ | 試験が通った | bouquet:verify `OrderListQueriesTest` | build-and-test | Met |
| NFR2.18 | U5 scalability | 開き方ごとに 20 回開き、19 回以上が 2 秒以内 | 過去 5,200 件で 2 項目 20/20、最大 245 ms | bouquet:perf `target/perf/past-orders.md` | build-and-test | Met |
| NFR2.19 | U7 scalability | HTTP の要求を送ってから答えが届くまでの時間で、操作ごとに 95% 以上が 2 秒以内… | 8 人 1 分、ログイン最大 188 ms、全操作 2 秒以内、失敗 0 | bouquet:perf `target/perf/concurrent.md` | build-and-test | Met |
| NFR2.20 | U7 scalability | 業務の規則の試験で、(1) 10,001 個の違う名前で 1 回ずつ誤ったあと、持つ名前が… | 試験が通った | bouquet:verify `LoginFailuresTest` | build-and-test | Met |
| NFR2.21 | U7 scalability | 保存先の試験で、30 分から 24 時間前の行と、24 時間以上前の行を入れてからログイン… | 試験が通った | bouquet:verify `StaffRepositoriesTest` | build-and-test | Met |
| NFR2.22 | U8 scalability | HTTP の要求を送ってから答えが届くまでの時間で、操作ごとに 95% 以上が 2 秒以内… | 8 人 1 分、S7 の 3 操作最大 29 ms、失敗 0 | bouquet:perf `target/perf/concurrent.md` | build-and-test | Met |
| NFR2.23 | U8 scalability | 1,000 件のうち 100 件を電話の受注にしたデータで、U5 の S2 と U6 の … | 18 項目 20/20、最大 236 ms。6 項目 2 秒以内、最大 532 ms | bouquet:perf `target/perf/order-desk.md`、`target/perf/projection.md` | build-and-test | Met |
| NFR2.24 | U9 scalability | HTTP の要求を送ってから答えが届くまでの時間で、操作ごとに 95% 以上が 2 秒以内… | 8 人 1 分、取り消しの 3 操作最大 26 ms、失敗 0 | bouquet:perf `target/perf/concurrent.md` | build-and-test | Met |
| NFR2.25 | U9 scalability | 1,000 件のうち 100 件を取り消した受注にしたデータで、U5 の S2 と U6 … | 18 項目 20/20、最大 236 ms。17 項目 20/20、最大 218 ms | bouquet:perf `target/perf/order-desk.md`、`target/perf/order-cancel.md` | build-and-test | Met |
| NFR3.1 | U1 reliability | 保存の途中で失敗を起こし、受注も番号も増えていない | 試験が通った | bouquet:verify `OrderPlacementTest` | build-and-test | Met |
| NFR3.2 | U1 reliability | 行を入れ替える途中で失敗を起こし、前の在庫が残っている | 試験が通った | bouquet:verify `UnitOfSavingTest` | build-and-test | Met |
| NFR3.3 | U1 reliability | 成功の答えを受け取った直後にアプリを強制で終わらせ、起動し直して読む。受注と在庫で 10 … | 在庫、入荷予定、入荷した、注文で 10 回ずつすべて残った | bouquet:perf `SavedDataSurvivesIT`（6 件、失敗 0） | build-and-test | Met |
| NFR3.4 | U1 reliability | 同時に 2 回送る試験を 20 回行い、毎回 1 件で、同じ番号が返る | 試験が通った | bouquet:verify `OrderPlacementTest` | build-and-test | Met |
| NFR3.5 | U2 reliability | 在庫に足したあと、予定を消す前に失敗を起こす。在庫も予定も前のまま | 試験が通った | bouquet:verify `ReceiveArrivalSavingTest` | build-and-test | Met |
| NFR3.6 | U2 reliability | 行を置き換える途中で失敗を起こし、前の予定が残っている | 試験が通った | bouquet:verify `ArrivalPlanRepositoryTest` | build-and-test | Met |
| NFR3.7 | U2 reliability | 同時に 2 回送る試験を 20 回行い、毎回、成功が 1 件で、足された本数が 1 回分 | 試験が通った | bouquet:verify `ReceiveArrivalSavingTest` | build-and-test | Met |
| NFR3.8 | U2 reliability | 成功の答えの直後にアプリを強制で終わらせ、起動し直して読む。2 つの操作で 10 回ずつ行… | 在庫、入荷予定、入荷した、注文で 10 回ずつすべて残った | bouquet:perf `SavedDataSurvivesIT`（6 件、失敗 0） | build-and-test | Met |
| NFR3.9 | U6 reliability | 例 1 から例 3 を最初の試験にする。日ごとの本数に加え、期限切れ、確認待ち、内訳も比べ… | 試験が通った | bouquet:verify `MaterialForecastTest` | build-and-test | Met |
| NFR3.10 | U6 reliability | 2 つの試験で確かめる。1 つ目は、読み取りの途中に「入荷した」を差し込む、順番の決まった… | 試験が通った | bouquet:verify `ProjectionReadingTest` | build-and-test | Met |
| NFR3.11 | U6 reliability | 決まった種から作った 1,000 通りのデータで、下の 4 つが毎回成り立つ。入力日が 3… | 試験が通った | bouquet:verify `ForecastBalanceTest` | build-and-test | Met |
| NFR3.12 | U3 reliability | 構成の行と写真を書く途中、在庫と入荷予定を片づける途中で失敗を起こす。どれも前の内容のまま… | 試験が通った | bouquet:verify `CatalogSavingTest` | build-and-test | Met |
| NFR3.13 | U3 reliability | 下の「重ねる組み合わせ」を、同時に流す試験で 20 回ずつ行う。毎回、どの操作も 5 秒以… | 試験が通った | bouquet:verify `CatalogLockingTest` | build-and-test | Met |
| NFR3.14 | U3 reliability | 順番を決めた試験で、それぞれの組み合わせの両方の順を行う | 試験が通った | bouquet:verify `CatalogSavingTest` | build-and-test | Met |
| NFR3.15 | U3 reliability | 写真を預け、花束を 1 つ保存してから起動し直す。保存した写真は残り、預かりの番号で保存す… | 試験が通った | bouquet:verify `StartupIT` | build-and-test | Met |
| NFR3.16 | U4 reliability | 4 つの断りをそれぞれ起こし、前とあとで受注の数、次の受注番号、花束の版の番号を比べる | 試験が通った | bouquet:verify `OrderingTest` | build-and-test | Met |
| NFR3.17 | U4 reliability | 得意先 5 人が同じ花束を確定するのと同時に、スタッフが価格と構成を直す試験を 20 回行… | 試験が通った | bouquet:verify `PlacementWithBouquetChangeTest` | build-and-test | Met |
| NFR3.18 | U4 reliability | C3 と C2 を 5 回行き来してから確定し、もう一度直して送る。受注は 1 件で、2 … | 試験が通った | bouquet:verify `OrderRoundTripTest` | build-and-test | Met |
| NFR3.19 | U5 reliability | 試験の側で、入れたデータ（出荷日、受注日時、受注番号）から決まりのとおりに期待する並びを作… | 試験が通った | bouquet:verify `OrderListQueriesTest` | build-and-test | Met |
| NFR3.20 | U5 reliability | 受注のあとに、花束の構成と価格と花材の名前を直してから、内容を開く（AC3.3.2） | 試験が通った | bouquet:verify `OrderingTest` | build-and-test | Met |
| NFR3.21 | U7 reliability | 保存先の試験で、ログイン中の状態の削除で失敗を起こす。スタッフのパスワードと利用の状態が元… | 試験が通った | bouquet:verify `StaffChangeTransactionTest` | build-and-test | Met |
| NFR3.22 | U7 reliability | コマンドのあとにアプリを起動し、新しいパスワードでログインでき、停止した人はログインできな… | 試験が通った | bouquet:verify `StaffCommandsTest` | build-and-test | Met |
| NFR3.23 | U7 reliability | 保存先の試験で、ログイン中の状態の保存で失敗を起こす。故障の画面（U1 の BR9.2）に… | 試験が通った | bouquet:verify `StaffLoginTransactionTest` | build-and-test | Met |
| NFR3.24 | U7 reliability | 4 つの操作のそれぞれで、最後の操作から 20 分たったときにその操作をし、そこから 15… | 試験が通った | bouquet:verify `SessionTimeoutScreenIT` | build-and-test | Met |
| NFR3.25 | U8 reliability | 必要な花材の保存の途中で失敗させ、受注と受注番号が増えていない。受け付けて起動し直したあと… | 在庫、入荷予定、入荷した、注文で 10 回ずつすべて残った | bouquet:perf `SavedDataSurvivesIT`（6 件、失敗 0） | build-and-test | Met |
| NFR3.26 | U8 reliability | 画面の試験で、「戻る」と押し直し、結果が分からない状態での押し直しを行い、受注は 1 件。… | 試験が通った | bouquet:verify `PhoneOrderSavingTest` | build-and-test | Met |
| NFR3.27 | U8 reliability | 受け付けのあとの S2 の読み込みだけを壊し、2 つの場合で BR39.4 の文と受注番号… | 試験が通った | bouquet:verify `PhoneOrderScreenIT` | build-and-test | Met |
| NFR3.28 | U8 reliability | 受け付けたあとに読み直し、知らせが出ず、受注の内容が示される。アドレスに 2 つの値がない | 試験が通った | bouquet:verify `PhoneOrderHistoryIT` | build-and-test | Met |
| NFR3.29 | U9 reliability | 取り消しの書き込みを壊し（速さの要件の「故障の起こし方」）、状態が accepted で取… | 試験が通った | bouquet:verify `OrderCancelSavingTest` | build-and-test | Met |
| NFR3.30 | U9 reliability | Ordering の試験で、同じ受注を 2 つの処理から同時に取り消し、cancelled… | 試験が通った | bouquet:verify `OrderCancelScreenIT` | build-and-test | Met |
| NFR3.31 | U9 reliability | AC7.1.2 の例（12/21 のバラ（赤）8 本のうち 5 本の受注を取り消すと 3 … | 試験が通った | bouquet:verify `OrderCancelSavingTest` | build-and-test | Met |
| NFR3.32 | U9 reliability | 電話の受注を受け付けて取り消したあと、確認の画面に戻って押し直し（取り消しは別のタブで行い… | 試験が通った | bouquet:verify `PhoneOrderCancelledHistoryIT` | build-and-test | Met |
| NFR3.33 | U9 reliability | 取り消しのあとの S2 の読み込みだけを壊し、2 つの場合で「取り消しは済んでいます」の文… | 試験が通った | bouquet:verify `OrderCancelNoticeTest` | build-and-test | Met |
| NFR4.1 | U1 security | 同じ版の番号で 2 つの保存を同時に流し、成功が 1 件、断りが 1 件 | 試験が通った | bouquet:verify `UnitOfSavingTest` | build-and-test | Met |
| NFR4.2 | U2 security | 同じ版の番号で 2 つの保存を同時に流す試験を 20 回行い、毎回、成功が 1 件、断りが… | 試験が通った | bouquet:verify `ArrivalPlanRepositoryTest` | build-and-test | Met |
| NFR4.3 | U2 security | 在庫の保存との組と、入荷予定の保存との組を 20 回ずつ同時に流す。毎回、成功は 1 件。… | 試験が通った | bouquet:verify `ReceiveArrivalSavingTest` | build-and-test | Met |
| NFR4.4 | U2 security | 同時に流す試験を 20 回行い、毎回、両方が成功し、両方の内容が残る | 試験が通った | bouquet:verify `ReceiveArrivalSavingTest` | build-and-test | Met |
| NFR4.5 | U2 security | 2 つの画面で、片方が「入荷した」を押したあとに、もう片方が保存し直す。予定にその行がなく… | 試験が通った | bouquet:verify `ArrivalPlanScreenIT` | build-and-test | Met |
| NFR4.6 | U3 security | 2 つの保存を同時に流す試験を 20 回行い、毎回、同じ名前の花材は 1 件だけ | 試験が通った | bouquet:verify `CatalogSavingTest` | build-and-test | Met |
| NFR4.7 | U3 security | 花材と花束で、2 つの保存を同時に流す試験を 20 回ずつ行う。毎回、版の番号は 1 だけ… | 試験が通った | bouquet:verify `CatalogLockingTest`、`UnitOfSavingTest` | build-and-test | Met |
| NFR5.1 | U1 security | 保存された値に元の文字がない。100 文字のパスワードで、最後の 1 文字だけが違うと入れ… | 試験が通った | bouquet:verify `StaffSecretsTest` | build-and-test | Met |
| NFR5.2 | U1 security | 一連の操作のあとに、記録とアドレスを自動で調べる。リポジトリも調べる | 試験が通った | bouquet:verify `RepositorySecretsTest` | build-and-test | Met |
| NFR5.3 | U1 security | 渡した印の設定と、ログインの前後で値が変わることを調べる | 試験が通った | bouquet:verify `StaffSecretsTest` | build-and-test | Met |
| NFR5.4 | U1 security | 登録のある名前とない名前で 20 回ずつ測り、真ん中の値の差が、短いほうの 20% 以内 | 真ん中の値の差 0.5% | bouquet:perf `target/perf/login.md` | build-and-test | Met |
| NFR5.5 | U7 security | 再設定の前とあとで、保存された値が違い、どちらも元の文字を含まない。前のパスワードではログ… | 試験が通った | bouquet:verify `StaffAccessTest` | build-and-test | Met |
| NFR5.6 | U7 security | 目印になる架空のパスワードで登録と再設定をしたあと、記録のファイル、保存先、コマンドの出力… | 試験が通った | bouquet:verify `StaffCommandsTest` | build-and-test | Met |
| NFR5.7 | U7 security | 組の中の場合ごとに 20 回ずつ測り、真ん中の値を比べる。`rejected` の組は、ど… | 断る理由ごとの差 2.1%、止めている名前の差 1.4%（目標 20% 以内） | bouquet:perf `target/perf/login-rejected.md`、`target/perf/login-suspended.md` | build-and-test | Met |
| NFR5.8 | U7 security | 画面の試験で、ログイン、操作、時間切れ、ログアウトのあとに、保存場所のすべての値を読み、印… | 試験が通った | bouquet:verify `SessionTimeoutScreenIT` | build-and-test | Met |
| NFR6.1 | U1 security | 待ち受けている場所を調べる。PC のほかのアドレスでつながらない | 試験が通った | bouquet:verify `StartupIT` | build-and-test | Met |
| NFR6.2 | U1 security | アプリの起動中に、アプリのほかの待ち受けがない | 試験が通った | bouquet:verify `StartupIT` | build-and-test | Met |
| NFR7.1 | U1 security | 画面を使わずに、誤った値を直接送る | 試験が通った | bouquet:verify `CatalogScreensTest`、`StaffAccessTest` | build-and-test | Met |
| NFR7.2 | U1 security | 名前、住所、メッセージ、花材名、花束名に HTML とスクリプトの形の文字を入れ、動かずに… | 試験が通った | bouquet:verify `OrderListScreenTest`、`OrderDeskScreenTest` | build-and-test | Met |
| NFR7.3 | U1 security | 引用符を含む値を保存して読む。書き方の見直しでも確かめる | 試験が通った | bouquet:verify `CatalogRepositoriesTest` | build-and-test | Met |
| NFR7.4 | U1 security | 確かめの値（CSRF トークン）がない操作と、違う操作が断られ、何も変わらない | 試験が通った | bouquet:verify `EntryTest`、`SessionExpiryTest` | build-and-test | Met |
| NFR7.5 | U1 security | アプリが受け付けるアドレスの一覧を取り出し、得意先用と S1 のほかが、ログインなしではす… | 試験が通った | bouquet:verify `EntryTest` | build-and-test | Met |
| NFR7.6 | U2 security | U1 のアドレスの一覧の試験（NFR7.5）に、足した操作がすべて載り、断られる | 試験が通った | bouquet:verify `ReceiptScreenTest` | build-and-test | Met |
| NFR7.7 | U2 security | 画面を使わずに直接送る。どれも、在庫と入荷予定が変わらない | 試験が通った | bouquet:verify `ReceiptScreenTest` | build-and-test | Met |
| NFR7.8 | U2 security | 答えなしと、知らない値で直接送る。どちらも何も変わらない | 試験が通った | bouquet:verify `ReceiveArrivalTest` | build-and-test | Met |
| NFR7.9 | U2 security | 花材名に HTML とスクリプトの形の文字を入れ、どの場所でもそのまま見える | 試験が通った | bouquet:verify `ReceiptScreenTest` | build-and-test | Met |
| NFR7.10 | U6 security | それぞれのアドレスを、ログインせずに開く。ログインの画面に移り、花材の名前も本数も返事に入… | 試験が通った | bouquet:verify `ProjectionScreenTest` | build-and-test | Met |
| NFR7.11 | U6 security | 期間に 0、負の数、31、とても大きい数、文字、空、同じ項目の 2 回の指定を入れて開くと… | 試験が通った | bouquet:verify `ProjectionScreenTest` | build-and-test | Met |
| NFR7.12 | U6 security | アドレスと花材名に、HTML とスクリプトの形の文字を入れて開く。動かず、アドレスの値は画… | 試験が通った | bouquet:verify `ProjectionScreenTest` | build-and-test | Met |
| NFR7.13 | U3 security | 下の「写真の試験の一覧」のすべてを、画面を通さずに、写真を預けるアドレスと花束の保存の両方… | 試験が通った | bouquet:verify `PhotoCheckTest` | build-and-test | Met |
| NFR7.14 | U3 security | 写真のアドレスに 5,102,400 バイトと 5,102,401 バイトを送る。花束の保… | 試験が通った | bouquet:verify `PhotoAddressesTest` | build-and-test | Met |
| NFR7.15 | U3 security | ほかのスタッフの預かりの番号、正しくない番号、ログアウトしたあとの番号で開くと、ないものと… | 試験が通った | bouquet:verify `PhotoAddressesTest` | build-and-test | Met |
| NFR7.16 | U3 security | 値なし、古い値、ほかの値で送ると断られ、何も預からず、何も変わらない | 試験が通った | bouquet:verify `PhotoAddressesTest` | build-and-test | Met |
| NFR7.17 | U3 security | 名前、説明、ファイルの名前に、HTML とスクリプトの形の文字を入れる。どの画面でも動かな… | 試験が通った | bouquet:verify `CatalogScreensTest` | build-and-test | Met |
| NFR7.18 | U3 security | 価格、本数、日数、版の番号に、文字、負の数、とても大きい数、空を入れて送る。名前と説明に … | 試験が通った | bouquet:verify `CatalogSavingTest` | build-and-test | Met |
| NFR7.19 | U4 security | 入力の例の表のすべての行を、画面を通さずに `/order/confirm` と `/or… | 試験が通った | bouquet:verify `OrderInputExamplesTest` | build-and-test | Met |
| NFR7.20 | U4 security | 下の「画面と受け取る側の比べ方」の 3 つの比べ方で、食い違いを 0 件にする（Q6、Q8… | 試験が通った | bouquet:verify `OrderInputExamplesTest` | build-and-test | Met |
| NFR7.21 | U4 security | 見えない欄の価格、構成、花束の番号、届け日、名前を書き換えて送る。決まった断り（quote… | 試験が通った | bouquet:verify `PlacementAnswersTest` | build-and-test | Met |
| NFR7.22 | U4 security | HTML とスクリプトの形の文字、上限を超える値を見えない欄に入れて送る。C2 の欄にその… | 試験が通った | bouquet:verify `OrderEditTest` | build-and-test | Met |
| NFR7.23 | U4 security | 値なし、古い値、ほかの値で `/order/place` と `/order/edit` … | 試験が通った | bouquet:verify `OrderEditTest` | build-and-test | Met |
| NFR7.24 | U4 security | 全部の欄に HTML とスクリプトの形の文字を入れ、C2 の誤りの一覧、欄の下の文、C3、… | 試験が通った | bouquet:verify `EntryRulesTest` | build-and-test | Met |
| NFR7.25 | U4 security | 名前、住所、メッセージ、メールアドレスを、見た目の文字数と符号の数の上限ちょうどにして送る… | 試験が通った | bouquet:verify `OrderEditTest` | build-and-test | Met |
| NFR7.26 | U5 security | 値ごとに、空、文字、記号、SQL とスクリプトの形の文字、1,000 文字の値、とても大き… | 試験が通った | bouquet:verify `OrderDeskAddressTest` | build-and-test | Met |
| NFR7.27 | U5 security | HTML とスクリプトの形の文字を入れた架空の受注と花材の名前で、内容を開く。動かずに、そ… | 試験が通った | bouquet:verify `OrderDeskScreenTest` | build-and-test | Met |
| NFR7.28 | U5 security | 開く、範囲を変える、絞り込む、ページを移る、内容を開く、の前とあとで、受注の数と、花束と花… | 試験が通った | bouquet:verify `OrderDeskScreenTest` | build-and-test | Met |
| NFR7.29 | U7 security | 4 回誤ったあと、誤りの試み 20 回を同じ名前で同時に送る。`rejected` が 1… | 試験が通った | bouquet:verify `StaffAccessTest` | build-and-test | Met |
| NFR7.30 | U7 security | 業務の規則の試験で、5 回目が 10:00:00 のとき 10:14:59 は `susp… | 試験が通った | bouquet:verify `LoginFailureTest` | build-and-test | Met |
| NFR7.31 | U7 security | 画面の試験で、場合ごとの答えの HTML を比べ、入れたログイン名のほかに違いがない（AC… | 試験が通った | bouquet:verify `SessionExpiryTest` | build-and-test | Met |
| NFR7.32 | U7 security | U1 の NFR7.5 の一覧の検査に、このアドレスを例外として足す。答えの中身を調べる。… | 試験が通った | bouquet:verify `EntryTest` | build-and-test | Met |
| NFR7.33 | U7 security | 確かめの値なしで送ったログアウトが断られ、ログイン中の状態が残る。ほかのサイトからのリンク… | 試験が通った | bouquet:verify `SessionGateTest` | build-and-test | Met |
| NFR7.34 | U7 security | 同じ名前で 2 つの登録を同時に流し、`registered` が 1 件、`alread… | 試験が通った | bouquet:verify `StaffChangeTransactionTest` | build-and-test | Met |
| NFR7.35 | U8 security | U4 の入力の例の表を S7 と C2 の両方の受け付けに通し、進めるかどうか、誤りの種類… | 試験が通った | bouquet:verify `PhoneOrderRulesTest` | build-and-test | Met |
| NFR7.36 | U8 security | 空、欠けた欄、31 桁、33 桁、大文字の 16 進、16 進でない文字、前後の空白付きの… | 試験が通った | bouquet:verify `PhoneOrderKeyTest` | build-and-test | Met |
| NFR7.37 | U8 security | 決まった形でない値（`phoneOrder=x`、`differs=no`、`order=… | 試験が通った | bouquet:verify `PhoneOrderNoticeTest` | build-and-test | Met |
| NFR7.38 | U8 security | S7 と C3 の送りに `channel=web`、`channel=phone` を足… | 試験が通った | bouquet:verify `PhoneOrderPlacementTest` | build-and-test | Met |
| NFR7.39 | U8 security | ログインせずに S7 の 4 つのアドレスを開くか送ると、S7 を示さず、ログインの画面に… | 試験が通った | bouquet:verify `PackagedJarIT` | build-and-test | Met |
| NFR7.40 | U9 security | 2 つの POST に、空、欠けた欄、2 つの値、`B-1`、長い値、`<script>`… | 試験が通った | bouquet:verify `OrderCancelCheckTest` | build-and-test | Met |
| NFR7.41 | U9 security | ログインせずに 2 つのアドレスに POST すると、ログインの画面に移り、受注が変わらな… | 試験が通った | bouquet:verify `OrderCancelCheckTest` | build-and-test | Met |
| NFR7.42 | U9 security | 部品の境目の検査（ArchUnit）に、StorefrontUI の部品から `cance… | 試験が通った | bouquet:verify `StorefrontCancelAbsenceTest` | build-and-test | Met |
| NFR8.1 | U1 security | 目印になる架空の値で注文し、成功と故障の両方で、記録とアドレスにその値がない | 試験が通った | bouquet:verify `OrderScreensTest`、`OrderDeskScreenTest` | build-and-test | Met |
| NFR8.2 | U1 security | 別のブラウザーで同じアドレスを開いても、注文が見えない | 試験が通った | bouquet:verify `OrderScreenIT`、`OrderDeskScreenTest` | build-and-test | Met |
| NFR8.3 | U1 security | 画面の返事の設定を調べる | 試験が通った | bouquet:verify `EntryTest`、`OrderDeskScreenTest` | build-and-test | Met |
| NFR8.4 | U6 security | 目印になる架空の値で注文してから開く。返事とアドレスに、その値も受注番号もない。記録は、開… | 試験が通った | bouquet:verify `ComponentBoundaryTest` | build-and-test | Met |
| NFR8.5 | U3 security | 目印になる架空の名前と説明で写真を預けて保存する。故障も起こす。どのアドレスにも、どの記録… | 試験が通った | bouquet:verify `CatalogLogTest` | build-and-test | Met |
| NFR8.6 | U3 security | 試験と作り直しのデータに入れる写真を、生成するコードか、置き場で確かめる | 試験が通った | bouquet:verify `ResetCommandTest` | build-and-test | Met |
| NFR8.7 | U4 security | 目印になる架空の値で、誤り、戻る操作、4 つの断り、保存できなかった、時間がかかった、を起… | 試験が通った | bouquet:verify `PlacementRecordsTest` | build-and-test | Met |
| NFR8.8 | U4 security | 答えの設定を調べる。U1 の NFR8.3 と同じ設定が付いている | 試験が通った | bouquet:verify `OrderEditTest` | build-and-test | Met |
| NFR8.9 | U4 security | 2 つのブラウザーで同じ花束を注文し、片方が断られたとき、その答えに、もう片方の入力と受注… | 試験が通った | bouquet:verify `PlacementAnswersTest` | build-and-test | Met |
| NFR8.10 | U5 security | 目印になる架空の値で注文してから、一覧と内容を開き、故障と見つからないときも起こす。どのア… | 試験が通った | bouquet:verify `OrderDeskScreenTest` | build-and-test | Met |
| NFR8.11 | U5 security | 答えの設定を調べる。U1 の NFR8.3 と同じ設定が付いている | 試験が通った | bouquet:verify `OrderDeskScreenTest` | build-and-test | Met |
| NFR8.12 | U5 security | ログインせずに、値を付けた S2 のアドレスを開く。答えに受注の内容がなく、ログインの画面… | 試験が通った | bouquet:verify `OrderDeskScreenTest` | build-and-test | Met |
| NFR8.13 | U7 security | 画面の試験で、S2 の内容を開き、S4 に保存していない入力を残し、消す確かめの窓を開いた… | 試験が通った | bouquet:verify `SessionTimeoutScreenIT` | build-and-test | Met |
| NFR8.14 | U7 security | 画面の試験で、ログイン中のタブを残したまま、別のタブで、印を送らない S1 を開く、古い … | 試験が通った | bouquet:verify `SessionTimeoutScreenIT` | build-and-test | Met |
| NFR8.15 | U8 security | 目印になる架空の名前、住所、電話番号、メールアドレス、メッセージで、確認、戻る、受け付け、… | 試験が通った | bouquet:verify `PhoneOrderPlacementTest` | build-and-test | Met |
| NFR8.16 | U8 security | スタッフの名前と印の値が、記録のファイルにない。花材の番号の確かめは、記録の部品の試験で、… | 試験が通った | bouquet:verify `MaterialRecordsTest` | build-and-test | Met |
| NFR8.17 | U9 security | 目印になる架空の名前、住所、電話番号、メールアドレス、メッセージの受注で、窓を開く、取り消… | 試験が通った | bouquet:verify `OrderCancelCheckTest` | build-and-test | Met |
| NFR9.1 | U1 reliability | 通常の表示、誤りのある表示、空の表示で検査する（axe） | 試験が通った | bouquet:verify `CatalogAndStockScreenIT` | build-and-test | Met |
| NFR9.2 | U1 reliability | 自動の試験で主な流れを通し、人が確認の表で確かめる | 自動の部分は通った（`OrderScreenIT`）。人の確かめの記録がない | verify（Chrome、Edge）と確認の表 `inception/refined-mockups/accessibility-checklist.md` | 人の確かめ（Step 12） | Unverified |
| NFR9.3 | U2 reliability | 予定なし、確認待ちあり、誤りあり、先の変更の知らせ、入荷の窓、確認の窓の 6 つで検査する | 試験が通った | bouquet:verify `ReceiveArrivalScreenIT` | build-and-test | Met |
| NFR9.4 | U2 reliability | 自動の試験で通し、人が確認の表で確かめる | 自動の部分は通った（`ReceiveArrivalScreenIT`）。人の確かめの記録がない | verify（Chrome、Edge）と確認の表 | 人の確かめ（Step 12） | Unverified |
| NFR9.5 | U2 reliability | 欄と文の結び付き、知らせの役割を自動で調べる。実際の読み上げは、人が確かめる | 自動の部分は通った（`ReceiveArrivalScreenIT`）。読み上げの記録がない | verify（Chrome、Edge）と確認の表 | 人の確かめ（Step 12） | Unverified |
| NFR9.6 | U6 reliability | 7 日間、30 日間、内訳、未入力の花材の内訳、絞り込みで知らせあり、絞り込みで 0 件の… | 試験が通った | bouquet:verify `ProjectionScreenIT` | build-and-test | Met |
| NFR9.7 | U6 reliability | 自動の試験で通し、人が確認の表で確かめる | 自動の部分は通った（`ProjectionScreenIT`）。人の確かめの記録がない | verify（Chrome、Edge）と確認の表 | 人の確かめ（Step 12） | Unverified |
| NFR9.8 | U6 reliability | 目印の文字、見出しとの結び付き、数の知らせの役割を自動で調べる。実際の読み上げは、人が確か… | 自動の部分は通った（`ProjectionScreenIT`）。読み上げの記録がない | verify（Chrome、Edge）と確認の表 | 人の確かめ（Step 12） | Unverified |
| NFR9.9 | U3 reliability | それぞれの状態を作り、axe で検査する | 試験が通った | bouquet:verify `CatalogEditScreenIT` | build-and-test | Met |
| NFR9.10 | U3 reliability | Playwright で、キーボードだけで操作を終える | 試験が通った | bouquet:verify `CatalogEditScreenIT` | build-and-test | Met |
| NFR9.11 | U3 reliability | 欄の名前と説明の結び付きを検査し、人が読み上げで確かめる | 自動の部分は通った（`CatalogEditScreensTest`）。読み上げの記録がない | verify（Chrome、Edge）と確認の表 | 人の確かめ（Step 12） | Unverified |
| NFR9.12 | U3 reliability | U3 のコードがそろったあとに、確認の表に結果を残す | 自動の部分は通った（`CatalogEditScreenIT`）。確認の表の記録がない | verify（Chrome、Edge）と確認の表 | 人の確かめ（Step 12） | Unverified |
| NFR9.13 | U4 reliability | 状態ごとに axe を動かす | 試験が通った | bouquet:verify `EntryFaultScreenIT` | build-and-test | Met |
| NFR9.14 | U4 reliability | 画面の試験で、キーボードだけで流れを通し、(1) から (3) の場所を確かめる | 試験が通った | bouquet:verify `EntryFlowScreenIT` | build-and-test | Met |
| NFR9.15 | U4 reliability | 欄の結び付け（`aria-describedby`）、誤りの印（`aria-invalid`）… | 試験が通った | bouquet:verify `EntryValidationScreenIT` | build-and-test | Met |
| NFR9.16 | U4 reliability | 確認の表で人が確かめる | 画面の写真 28 枚（`target/u4-stage5/`）を用意。人の確かめの記録がない（traceability では `not_applicable`） | 確認の表 | 人の確かめ（Step 12） | Unverified |
| NFR9.17 | U5 reliability | 状態ごとに axe を動かす | 試験が通った | bouquet:verify `OrderDeskUsabilityIT` | build-and-test | Met |
| NFR9.18 | U5 reliability | Playwright で、キーボードだけで操作し、操作の場所を確かめる（Chrome と … | 試験が通った | bouquet:verify `OrderDeskScreenIT` | build-and-test | Met |
| NFR9.19 | U5 reliability | 知らせの場所（`role="status"`）が 1 つで、入れ替えのあとに文が答えのとお… | 試験が通った | bouquet:verify `OrderDeskUsabilityIT` | build-and-test | Met |
| NFR9.20 | U5 reliability | 確認の表で人が確かめる | `OrderDeskUsabilityIT` が通り、写真 26 枚（`target/u5-screens/`）を用意。人の確かめの記録がない（traceability では `not_built`、Deferred） | 確認の表 | 人の確かめ（Step 12） | Unverified |
| NFR9.21 | U7 reliability | 知らせの窓を開いた S2 から S6 で、axe の違反が 0 件。画面の試験で、上の動き… | 自動の部分は通った（`SessionTimeoutScreenIT`）。人の確かめの記録がない | verify（Chrome、Edge）と確認の表 | 人の確かめ（Step 12） | Unverified |
| NFR9.22 | U7 reliability | 場合ごとに S1 を開き、操作の場所が文にあり、axe の違反が 0 件 | 試験が通った | bouquet:verify `SessionExpiryTest` | build-and-test | Met |
| NFR9.23 | U8 reliability | axe で、S7 の入力の画面（誤りなし、9 か所の誤り）、確認の画面、断りの画面、花束が… | 試験が通った | bouquet:verify `PhoneOrderUsabilityIT` | build-and-test | Met |
| NFR9.24 | U8 reliability | 人の確認で、accessibility-checklist の A-02、M-04、M-0… | 自動の部分は通った（`PhoneOrderScreenIT`）。人の確かめの記録がない | 確認の表 | 人の確かめ（Step 12） | Unverified |
| NFR9.25 | U9 reliability | axe で、上のそれぞれの状態を検査し、違反が 0 件（Q8） | 試験が通った | bouquet:verify `OrderCancelScreenIT` | build-and-test | Met |
| NFR9.26 | U9 reliability | 人の確認で、accessibility-checklist の M-17、A-02、M-0… | 自動の部分は通った（`OrderDeskUsabilityIT`）。人の確かめの記録がない | 確認の表 | 人の確かめ（Step 12） | Unverified |
| NFR10.1 | U1 reliability | 同じ画面の試験を 2 つのブラウザーで動かす | Chrome と Edge で通った | bouquet:verify `OrderScreenIT` | build-and-test | Met |
| NFR10.2 | U1 reliability | その幅で、画面が横にはみ出さないことを調べる | 試験が通った | bouquet:verify `OrderToProjectionScreenIT` | build-and-test | Met |
| NFR10.3 | U2 reliability | 同じ画面の試験を 2 つのブラウザーで動かす。幅 1,280 と 768 で、はみ出しと並… | Chrome と Edge で通った | bouquet:verify `ReceiveArrivalScreenIT` | build-and-test | Met |
| NFR10.4 | U6 reliability | 同じ画面の試験を 2 つのブラウザーで動かす。幅 1,280 で、はみ出しと、動かしたあと… | Chrome と Edge で通った | bouquet:verify `ProjectionScreenIT` | build-and-test | Met |
| NFR10.5 | U3 reliability | Chrome と Edge の最新版で、その幅で開く | Chrome 159 と Edge 159 で通った | bouquet:verify `CatalogEditScreenIT` | build-and-test | Met |
| NFR10.6 | U4 reliability | 2 つのブラウザーと、その幅で確かめる | Chrome と Edge で通った | bouquet:verify `EntryFlowScreenIT` | build-and-test | Met |
| NFR10.7 | U4 reliability | JavaScript を止めたブラウザーで流れを通す（Q7） | 試験が通った | bouquet:verify `EntryFlowScreenIT` | build-and-test | Met |
| NFR10.8 | U5 reliability | 2 つのブラウザーと、その幅で確かめる | Chrome と Edge で通った | bouquet:verify `OrderDeskUsabilityIT` | build-and-test | Met |
| NFR10.9 | U5 reliability | JavaScript を止めたブラウザーで流れを通す | 試験が通った | bouquet:verify `OrderDeskUsabilityIT` | build-and-test | Met |
| NFR10.10 | U7 reliability | 画面の試験を両方のブラウザーで動かす。タブどうしの試験は、同じブラウザーの中の 2 つのペ… | Chrome と Edge で通った | bouquet:verify `SessionTimeoutScreenIT` | build-and-test | Met |
| NFR10.11 | U7 reliability | JavaScript を止めた Chrome で、ログイン、5 回の誤り、時刻を進めたあと… | 試験が通った | bouquet:verify `SessionTimeoutScreenIT` | build-and-test | Met |
| NFR10.12 | U8 reliability | 2 つのブラウザーで、2 つの幅と 200% の拡大を確かめる（Q10） | Chrome と Edge で通った | bouquet:verify `PhoneOrderUsabilityIT` | build-and-test | Met |
| NFR10.13 | U8 reliability | JavaScript を止めたブラウザーで、誤り、確認、受け付け、読み直しを行う（Q10） | 試験が通った | bouquet:verify `PhoneOrderScreenIT` | build-and-test | Met |
| NFR10.14 | U9 reliability | 2 つのブラウザーで、2 つの幅と 200% の拡大を確かめる | Chrome と Edge で通った | bouquet:verify `OrderCancelScreenIT` | build-and-test | Met |
| NFR10.15 | U9 reliability | JavaScript を止めたブラウザーで、窓を開く、取り消さずに戻る、取り消す、読み直す… | 試験が通った | bouquet:verify `OrderCancelScreenIT` | build-and-test | Met |
| NFR11.1 | U1 observability | 保存先の失敗を起こし、各画面の文を見る | 試験が通った | bouquet:verify `EntryTest`、`CatalogScreensTest`、`OrderScreensTest` | build-and-test | Met |
| NFR11.2 | U1 observability | 同じ失敗の画面の番号で、記録の行を 1 つ見つけられる | 試験が通った | bouquet:verify `EntryTest`、`CatalogScreensTest`、`OrderScreensTest` | build-and-test | Met |
| NFR11.3 | U1 observability | 価格に 0 を入れたときと、保存先の失敗とで、記録の種類が違う | 試験が通った | bouquet:verify `CatalogScreensTest` | build-and-test | Met |
| NFR11.4 | U1 observability | NFR8.1 と NFR5.2 の試験を、故障のときも行う | 試験が通った | bouquet:verify `CatalogScreensTest`、`OrderScreensTest` | build-and-test | Met |
| NFR11.5 | U2 reliability | 両方の枠に入力してから、片方だけを保存する。「入荷した」の前に、ほかの行を直しておく。それ… | 試験が通った | bouquet:verify `ReceiptScreenTest` | build-and-test | Met |
| NFR11.6 | U2 reliability | 花材の切り替え、画面の中のリンク、ログアウトで、窓が出る。入力がないときは出ない | 試験が通った | bouquet:verify `ReceiveArrivalScreenIT` | build-and-test | Met |
| NFR11.7 | U2 observability | 保存先の失敗を起こし、画面の番号で記録の行を 1 つ見つける | 試験が通った | bouquet:verify `ReceiptScreenTest` | build-and-test | Met |
| NFR11.8 | U2 observability | それぞれの操作のあと、記録の行を調べる | 試験が通った | bouquet:verify `ArrivalScreenTest`、`ReceiptScreenTest` | build-and-test | Met |
| NFR11.9 | U2 observability | 先の変更と、保存先の失敗とで、記録の種類と重さが違う | 試験が通った | bouquet:verify `ArrivalScreenTest`、`ReceiptScreenTest` | build-and-test | Met |
| NFR11.10 | U6 observability | 花材、在庫、入荷予定、出庫予定のそれぞれの読み取りで失敗を起こす。画面に本数がなく、画面の… | 試験が通った | bouquet:verify `ProjectionScreenTest` | build-and-test | Met |
| NFR11.11 | U6 observability | 開く、絞り込む、内訳を見る、正しくない値で開く、のあとに、記録の行が増えていない | 試験が通った | bouquet:verify `ProjectionScreenTest` | build-and-test | Met |
| NFR11.12 | U3 reliability | S5 と S6 で、それぞれの結果を起こし、入力と小さな写真が残ることを見る | 試験が通った | bouquet:verify `CatalogEditScreensTest` | build-and-test | Met |
| NFR11.13 | U3 observability | 保存先の失敗を、花材の保存、花束の保存（写真を含む）、削除、写真の確かめのそれぞれで起こす… | 試験が通った | bouquet:verify `CatalogFaultsTest` | build-and-test | Met |
| NFR11.14 | U3 observability | それぞれの操作のあとに、記録の行が 1 つ増え、名前、説明、ファイルの名前が入っていない | 試験が通った | bouquet:verify `CatalogLogTest` | build-and-test | Met |
| NFR11.15 | U3 observability | それぞれを起こしたあとに、故障の記録が増えていない。先の変更は、違う種類の行が 1 つ増え… | 試験が通った | bouquet:verify `CatalogFaultsTest` | build-and-test | Met |
| NFR11.16 | U3 observability | NFR7.14、NFR7.16、NFR2.9 の試験のあとに、決まった理由の行が残る | 試験が通った | bouquet:verify `PhotoAddressesTest` | build-and-test | Met |
| NFR11.17 | U4 reliability | 6 つの確定の結果、戻る操作の 2 つの結果、確認の故障を起こし、どれも入力が残っているこ… | 試験が通った | bouquet:verify `PlacementAnswersTest` | build-and-test | Met |
| NFR11.18 | U4 observability | 4 つの操作で保存先の故障を起こし、画面の文が BR27.2、BR26.3、BR26.1、… | 試験が通った | bouquet:verify `BouquetListTest` | build-and-test | Met |
| NFR11.19 | U4 observability | 4 つの断りを起こし、3 つは情報の行が 1 行ずつあり、invalidInput の行は… | 試験が通った | bouquet:verify `PlacementRecordsTest` | build-and-test | Met |
| NFR11.20 | U4 observability | 保存先を遅らせて確定する。画面は「結果を確かめられませんでした」になり、記録には時間と受注… | 試験が通った | bouquet:verify `PlacementLogTest` | build-and-test | Met |
| NFR11.21 | U4 observability | 同じ submissionKey で、同じ内容と直した内容を送り直す。それぞれ、送り直しの… | 試験が通った | bouquet:verify `PlacementLogTest` | build-and-test | Met |
| NFR11.22 | U5 observability | 3 つの故障（一覧、内容の受注、内容の花材の名前）を起こし、HTTP の状態と画面の文が … | 試験が通った | bouquet:verify `OrderDeskScreenTest` | build-and-test | Met |
| NFR11.23 | U5 observability | 開く、範囲を変える、絞り込む、ページを移る、内容を開く、見つからない受注番号で開く、読めな… | 試験が通った | bouquet:verify `OrderDeskScreenTest` | build-and-test | Met |
| NFR11.24 | U5 reliability | 画面の試験で通信を止めて、範囲の切り替え、絞り込み、ページの移動、受注番号を押す、を行う。… | 試験が通った | bouquet:verify `OrderDeskScreenIT` | build-and-test | Met |
| NFR11.25 | U7 observability | 場面ごとに 1 回起こし、記録の行が 1 つ増え、操作の名前、種類、重さが表のとおり（Q1… | 試験が通った | bouquet:verify `StaffAccessLogTest` | build-and-test | Met |
| NFR11.26 | U7 observability | 目印になる架空の名前とパスワードで、登録、誤り、止める、時間切れ、再設定、停止を行い、記録… | 試験が通った | bouquet:verify `StaffAccessLogTest`、`StaffAccessTest` | build-and-test | Met |
| NFR11.27 | U7 observability | 保存先の失敗を起こして、コマンドの出力と記録の行を結び付けられる。同じ名前の登録で、故障の… | 試験が通った | bouquet:verify `StaffCommandsTest` | build-and-test | Met |
| NFR11.28 | U8 observability | WEB と電話の両方で、受け付け、送り直し、3 つの断り、時間がかかったとき、保存できなか… | 試験が通った | bouquet:verify `PlacementRecordsTest` | build-and-test | Met |
| NFR11.29 | U8 observability | NFR7.36 の値を送り、行が 1 つ増え、値がない（Q5） | 試験が通った | bouquet:verify `PhoneOrderKeyTest` | build-and-test | Met |
| NFR11.30 | U8 observability | 故障の起こし方（速さの要件）でそれぞれ起こし、画面の番号と記録の行の番号が同じ | 試験が通った | bouquet:verify `PhoneOrderPlacementTest` | build-and-test | Met |
| NFR11.31 | U8 observability | 記録の部品（`shared.operationlog` の `OperationLog`）… | 試験が通った | bouquet:verify `MaterialRecordsTest` | build-and-test | Met |
| NFR11.32 | U9 observability | 4 つの結果を起こし、行がそれぞれ 1 つ増え、形のとおり。確かめの POST と GET… | 試験が通った | bouquet:verify `CancelLogTest` | build-and-test | Met |
| NFR11.33 | U9 observability | 故障の起こし方（速さの要件）でそれぞれ起こし、画面の番号と記録の行の番号が同じ（Q2） | 試験が通った | bouquet:verify `OrderCancelTest` | build-and-test | Met |
| NFR11.34 | U9 observability | 時計を差し替えた試験で、10 秒ちょうどと 9.999 秒の場合を起こし、10 秒のときだ… | 試験が通った | bouquet:verify `CancelLogTest` | build-and-test | Met |
| NFR12.1 | U1 reliability | JaCoCo。下回ると検査のコマンドが失敗する | 全体 96.37%、domain 最低 96.49%（productcatalog） | bouquet:verify の jacoco:check（`target/site/jacoco/jacoco.csv`） | build-and-test | Met |
| NFR12.2 | U1 reliability | Spotless と Checkstyle。1 件でもあると失敗する | Spotless 通過、Checkstyle 違反 0 件、javac の警告 0 | bouquet:verify の spotless:check、checkstyle:check | build-and-test | Met |
| NFR12.3 | U1 reliability | ArchUnit の試験 | 試験が通った | bouquet:verify `ComponentBoundaryTest` | build-and-test | Met |
| NFR12.4 | U1 reliability | 何も入っていない状態から 1 回で通る | 1 つのコマンドで、書き方、組み立て、試験、カバレッジまで通った | `npx gulp bouquet:verify` 終了コード 0 | build-and-test | Met |
| NFR12.5 | U2 reliability | 承認済みの検査のコマンド `npx gulp bouquet:verify` が通る | 全体 96.37%、domain 最低 96.49%、Checkstyle 0 件 | bouquet:verify の jacoco:check（`target/site/jacoco/jacoco.csv`） | build-and-test | Met |
| NFR12.6 | U2 reliability | U2 の画面だけの名前や文が、共通の部分に入っていない。見直しで確かめる | 試験が通った | bouquet:verify `ScreenScriptsTest` | build-and-test | Met |
| NFR12.7 | U6 reliability | 承認済みの検査のコマンド `npx gulp bouquet:verify` が通る。`d… | inventoryprojection の domain 100%、application 100% | bouquet:verify の jacoco:check（`target/site/jacoco/jacoco.csv`） | build-and-test | Met |
| NFR12.8 | U6 reliability | 例 1 から例 3 と 1,000 通りの試験を、アプリもデータベースも起動せずに動かせる | 試験が通った | bouquet:verify `ForecastBalanceTest` | build-and-test | Met |
| NFR12.9 | U3 reliability | JaCoCo で、`productcatalog` と `catalogremoval`（… | 試験が通った。productcatalog の domain 96.49%、catalogremoval 93.33% | bouquet:verify `CatalogRulesTest`、jacoco:check | build-and-test | Met |
| NFR12.10 | U3 reliability | Checkstyle | Checkstyle 違反 0 件（CyclomaticComplexity max 10） | bouquet:verify の checkstyle:check | build-and-test | Met |
| NFR12.11 | U4 reliability | JaCoCo。下回ると検査のコマンドが失敗する | ordering の domain 98.85%、application 99.17%（OrderInputRules 100%、Ordering 100%） | bouquet:verify の jacoco:check（`target/site/jacoco/jacoco.csv`） | build-and-test | Met |
| NFR12.12 | U4 reliability | Checkstyle | Checkstyle 違反 0 件（CyclomaticComplexity max 10） | bouquet:verify の checkstyle:check | build-and-test | Met |
| NFR12.13 | U4 reliability | security-requirements.md の確かめが、1 つの検査コマンドで動く | 試験が通った | bouquet:verify `EntryValidationScreenIT` | build-and-test | Met |
| NFR12.14 | U5 reliability | JaCoCo で、`pom.xml` の下限は変えない。下回ると検査のコマンドが失敗する。… | 試験が通った。下限は変わっていない | bouquet:verify `OrderSearchTest`、jacoco:check | build-and-test | Met |
| NFR12.15 | U5 reliability | `npx gulp bouquet:verify` が、S3 の試験を変えずに通る。S2 … | 試験が通った | bouquet:verify `OrderListScreenTest` | build-and-test | Met |
| NFR12.16 | U7 reliability | 1 つの検査コマンド（`npx gulp bouquet:verify`）で、カバレッジの… | 試験が通った | bouquet:verify `LoginFailureTest` | build-and-test | Met |
| NFR12.17 | U8 reliability | `npx gulp bouquet:verify` が通る（Q11） | 全体 96.37%、domain 最低 96.49%、Checkstyle 0 件 | bouquet:verify の jacoco:check（`target/site/jacoco/jacoco.csv`） | build-and-test | Met |
| NFR12.18 | U9 reliability | `npx gulp bouquet:verify` が通る（Q10） | 全体 96.37%、ordering の domain 98.85%（Cancellation 100%） | bouquet:verify の jacoco:check（`target/site/jacoco/jacoco.csv`） | build-and-test | Met |
| NFR13.1 | U1 reliability | 作り直したあとにスタッフを登録し、注文から在庫推移までを通す | 試験が通った（PC の端末での手順は TEAM-MIN-FLOW） | bouquet:verify `ResetCommandTest` | build-and-test | Met |
| NFR13.2 | U1 reliability | 起動中に動かし、データが変わっていない | 試験が通った | bouquet:verify `StartupIT` | build-and-test | Met |
| NFR13.3 | U2 reliability | 作り直したあとに、S4 で 3 つとも見えて「入荷した」を押せる | 試験が通った | bouquet:verify `ResetCommandTest` | build-and-test | Met |
| NFR13.4 | U2 reliability | 古い形のファイルで起動し、文と、ファイルが変わらないことを見る | 試験が通った | bouquet:verify `DatabaseSchemaTest` | build-and-test | Met |
| NFR13.5 | U6 reliability | 違う日付で作り直し、S3 に 5 つの目印があることを見る | 試験が通った | bouquet:verify `ResetCommandTest` | build-and-test | Met |
| NFR13.6 | U6 reliability | U2 の形のファイルで起動し、在庫推移が開く | 試験が通った | bouquet:verify `StartupIT` | build-and-test | Met |
| NFR13.7 | U3 reliability | 作り直したあとに、S5、S6、C1 を開いて、それぞれがあることを見る | 試験が通った | bouquet:verify `StartupIT` | build-and-test | Met |
| NFR13.8 | U3 reliability | 形の番号 5 のファイルで起動し、データが残って形の番号が 6 になる。重なりのあるファイ… | 写真 50 枚のデータからの作り直しが 3 回とも 1 分以内、最大 555 ms | bouquet:perf `target/perf/reset.md` | build-and-test | Met |
| NFR13.9 | U4 reliability | 作り直したあとに、形の番号を調べ、placed と 4 つの断りを順に起こす | 試験が通った | bouquet:verify `ResetCommandTest` | build-and-test | Met |
| NFR13.10 | U5 reliability | 作り直したあとに、形の番号を調べ、S2 で範囲の切り替え、絞り込み、内容を開くを通す。次の… | 試験が通った | bouquet:verify `ResetCommandTest`、`OrderDeskScreenIT`、`ProjectionScreenIT`、`OrderToProjectionScreenIT` | build-and-test | Met |
| NFR13.11 | U7 reliability | 作り直しのあとに登録し、ログインして、最小の流れを確かめる（U1 のまま） | 試験が通った（PC の端末での手順は TEAM-MIN-FLOW） | bouquet:verify `ResetCommandTest` | build-and-test | Met |
| NFR13.12 | U8 reliability | 作り直したあとに、最小の流れと、電話の注文の受け付けを行う | 試験が通った（PC の端末での手順は TEAM-MIN-FLOW） | bouquet:verify `OrderDeskScreenIT` | build-and-test | Met |
| NFR13.13 | U9 reliability | 作り直したあとに、最小の流れと、受注の取り消しを行う（Q11） | 試験が通った（PC の端末での手順は TEAM-MIN-FLOW） | bouquet:verify `ResetCommandTest` | build-and-test | Met |
| NFR14.1 | U1 reliability | 時刻の設定を変えて、同じ試験が通る | 試験が通った | bouquet:verify `JapanClockTest`、`OrderSearchTest` | build-and-test | Met |
| NFR14.2 | U1 reliability | 12/31 23:59:59 と 1/1 0:00:00、2028/2/29 の前後で試す | 試験が通った | bouquet:verify `OrderingTest` | build-and-test | Met |
| NFR14.3 | U1 reliability | 保存の形と、型を調べる | 試験が通った | bouquet:verify `DatabaseSchemaTest` | build-and-test | Met |
| NFR14.4 | U2 reliability | 前の日、当日、次の日の 3 つと、23:59:59 と 0:00:00 で試す。年末をまた… | 試験が通った | bouquet:verify `ReceiveArrivalTest` | build-and-test | Met |
| NFR14.5 | U2 reliability | 23:59 に開き、0:00 のあとに、昨日になった予定をそのまま保存すると成功し、直して… | 試験が通った | bouquet:verify `ArrivalPlanTest` | build-and-test | Met |
| NFR14.6 | U6 reliability | 同じデータを 23:59:59 と 0:00:00 で計算し、列が 1 日進み、境目の本数… | 試験が通った | bouquet:verify `InventoryProjectionTest` | build-and-test | Met |
| NFR14.7 | U6 reliability | 12/31 と 1/1、2028/2/29 をまたぐデータで、7 日間と 30 日間を計算… | 試験が通った | bouquet:verify `MaterialForecastTest` | build-and-test | Met |
| NFR14.8 | U3 reliability | 時計を決めた試験で、23:59 と 0:00 をまたぐ変更と、期限の 29 分と 31 分… | 試験が通った | bouquet:verify `CatalogEditScreenIT` | build-and-test | Met |
| NFR14.9 | U4 reliability | 12/19 23:59:59 に C3 を開き、12/20 0:00:00 に確定と戻る操… | 試験が通った | bouquet:verify `OrderRoundTripTest` | build-and-test | Met |
| NFR14.10 | U5 reliability | 時計を決めた試験で、12/19 23:59:59 と 12/20 0:00:00 に開き、… | 試験が通った | bouquet:verify `OrderSearchTest` | build-and-test | Met |
| NFR14.11 | U7 reliability | 業務の規則の試験で、23:50 の 5 回目と 0:05 の試み、23:45 の最後の操作… | 試験が通った | bouquet:verify `SessionTimeoutTest` | build-and-test | Met |
| NFR14.12 | U8 reliability | 受け取る側の時計を 23:59:59 と 0:00:00 にして、S7 を開いてから受け付… | 試験が通った | bouquet:verify `PhoneOrderMidnightTest` | build-and-test | Met |
| NFR14.13 | U9 reliability | 受け取る側の時計を差し替えた試験（Q12） | 試験が通った | bouquet:verify `OrderCancelMidnightTest` | build-and-test | Met |

### 数え

| 判定 | チームと Testing Contract | NFR の細目 | 合計 |
| :--- | ---: | ---: | ---: |
| Met | 7 | 274 | 281 |
| Not Met | 0 | 0 | 0 |
| Unverified | 1 | 12 | 13 |
| N/A | 1 | 0 | 1 |
| 合計 | 9 | 286 | 295 |

Unverified の 13 件：NFR9.2、9.4、9.5、9.7、9.8、9.11、9.12、9.16、9.20、9.21、9.24、9.26（確認の表と読み上げを人が確かめる）と、TEAM-MIN-FLOW（PC の端末で最小の流れを人が確かめる）。どれも、自動で確かめられる部分は verify で通っています。

## 準備の状態の評価

- コードと試験の面では、統合先に入れる準備ができています。組み立て、書き方の検査、部品と境目と流れの試験、速さと同時の利用と強制終了の試験が、すべて通りました。速さの目標は、いちばん遅い操作（花束の保存の先の変更、1,092 ms）でも 2 秒の目標の内側です。
- 業務の規則（在庫推移の計算、注文、取り消し）の行のカバレッジは 96%〜100% で、チームの 90% を上回っています。
- 合格にできない理由は、人の確かめ 13 件が記録されていないことだけです。これは AI の道具で代わりに確かめてよいものではないため、承認の場で依頼者に判断を仰ぎます。
- CI での実行は、このあとの CI Pipeline の段階で整えます（TC-CI は N/A）。

## 残っていること

1. 依頼者が `inception/refined-mockups/accessibility-checklist.md` の確認の表と読み上げで、NFR9 の 12 件を確かめ、結果を記録する（写真は `apps/bouquet/target/u4-stage5/` と `apps/bouquet/target/u5-screens/`）
2. 依頼者が、手順書 `docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md` の 5 章のとおり、試験用の場所で最小の流れを確かめる（端末での「はい」とパスワードの入力が要る）
3. U1、U6、U7 の traceability.json に、NFR11 の観測の細目 15 件の対応が載っていないことを直すか、承認の場で受け入れる（[cross-unit-traceability.md](cross-unit-traceability.md)）
4. CI Pipeline の段階で、同じ検査を GitHub でも動かす
