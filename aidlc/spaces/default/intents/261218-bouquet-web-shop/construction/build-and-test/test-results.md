# 試験の結果：mvp（U1〜U9）

対象は統合先 `claude/windows-aidlc-run`（`c9b8f7e`）です。動かし方は [build-instructions.md](build-instructions.md) と [integration-test-instructions.md](integration-test-instructions.md)、目標ごとの判定は [build-and-test-summary.md](build-and-test-summary.md) の Target Verification Matrix にあります。

## 組み立ての状態

| 項目 | 結果 |
| :--- | :--- |
| コマンド | `npx gulp bouquet:verify`（中身は `mvn verify`） |
| 終了コード | 0（BUILD SUCCESS） |
| 書き方の検査 | Spotless 通過、Checkstyle 違反 0 件（警告でも失敗する設定、CyclomaticComplexity max 10） |
| コンパイル | `javac -Xlint:all -Werror` で警告 0 |
| 道具 | Java 25.0.1、Maven 3.9.9、Node 22.23.4、gulp 5.0.1、Chrome 159、Edge 159 |

## verify の結果

| 回 | 時刻（UTC） | 時間 | `*Test` | `*IT` | 失敗、エラー、スキップ | カバレッジ |
| :--- | :--- | ---: | ---: | ---: | :--- | :--- |
| 1 回目 | 2026-12-24T23:31Z〜2026-12-25T00:06Z | 35:05 min | 1,443 | 246 | 0、0、0 | All coverage checks have been met. |
| 2 回目（再開のあと） | 2026-12-25T03:25:46Z〜03:54:24Z | 28:31 min | 1,443 | 246 | 0、0、0 | All coverage checks have been met. |

2 回とも同じ数で通りました。PC のセッションが止まったため、coordinator の指示で 2 回目を流し直しています。

## Unit ごとの結果（`mvn verify -Dgroups=uN`）

| Unit | `*Test` | `*IT` | 終了コード |
| :--- | ---: | ---: | :--- |
| U1 | 402 | 61 | 0（12:36 min、coverage checks met） |
| U2 | 174 | 46 | 0 |
| U3 | 428 | 18 | 0 |
| U4 | 268 | 23 | 0 |
| U5 | 198 | 24 | 0 |
| U6 | 71 | 19 | 0 |
| U7 | 117 | 38 | 0 |
| U8 | 171 | 32 | 0 |
| U9 | 144 | 21 | 0 |

Unit ごとの `test -Dgroups=uN` は、同じ Unit の `verify -Dgroups=uN` の test の段に含まれるため、別には動かしていません。

## 速さの試験の結果（`npx gulp bouquet:perf`）

- 時刻：2026-12-25T03:54:44Z〜04:29:03Z（34:14 min）、終了コード 0、24 件で失敗 0
- 1 回目（2026-12-25T00:55Z）は、PC のセッションが止まって途中で終わった（終了コード 4、Playwright の EOFException）。コードの誤りではないため、流し直した結果を正とした
- 報告は `apps/bouquet/target/perf/*.md`

| 報告 | 中身 | 結果 |
| :--- | :--- | :--- |
| screens.md | 画面と操作 19 項目（花材 100、受注 1,000） | すべて 20/20 が 2 秒以内。最大 551 ms（C2 注文の入力） |
| projection.md | 在庫推移 6 項目 | すべて 2 秒以内。最大 532 ms。365 日前の入力でも 490 ms |
| catalog.md | 花材、花束、写真 16 項目 | すべて 20/20。最大 1,092 ms（花束の保存の先の変更）。写真の確かめ最大 1,034 ms |
| photo-large.md | 上限の写真 3 種類 | 5/5 が 5 秒以内。最大 1,541 ms |
| photo-memory.md | 写真の確かめのメモリー | 1 枚で増えた最大 61.2 MB（上限 64 MB） |
| order-speed.md | WEB 受注 16 項目 | すべて 20/20。最大 28 ms。画面での確かめ最大 32.3 ms（Chrome）、18.0 ms（Edge）（上限 0.2 秒） |
| order-desk.md | S2 受注一覧 18 項目 | すべて 20/20。最大 236 ms |
| past-orders.md | 過去 5,200 件の S2 | 20/20。最大 245 ms |
| phone-order.md | S7 電話の注文 41 項目 | すべて 20/20。最大 414 ms。画面での確かめ最大 17.6 ms（Chrome）、16.4 ms（Edge） |
| order-cancel.md | 取り消し 17 項目 | すべて 20/20。最大 218 ms |
| login-results.md | ログインの結果 5 場合 | すべて 20/20。最大 736 ms |
| login.md、login-rejected.md、login-suspended.md | ログインの時間の差 | 真ん中の値の差 0.5%、2.1%、1.4%（目標 20% 以内） |
| session-timeout.md | 知らせの窓と時間切れ | すべて 2 秒以内。最大 338 ms |
| concurrent.md | 8 人が 1 分間（-Xmx512m） | すべての操作が 2 秒以内。最大 532 ms。失敗 0、受注番号の重なり 0 |
| concurrent-projection.md | 在庫推移の 30 日間を含む 8 人 | すべての操作が 2 秒以内。最大 261 ms。失敗 0 |
| data-file-size.md | 上限いっぱいのあとのファイル | 325.5 MB（上限 350 MB） |
| reset.md | 写真 50 枚のデータからの作り直し | 3 回とも 1 分以内。最大 555 ms |
| （`SavedDataSurvivesIT`） | 強制終了のあとにデータが残るか | 在庫、入荷予定、入荷した、注文で 10 回ずつ、すべて残った（6 件、794.5 s） |

## カバレッジ

`apps/bouquet/target/site/jacoco/jacoco.csv`（2 回の verify で同じ値）

| 対象 | 行 | 判定 |
| :--- | ---: | :--- |
| 全体 | 96.37%（5,068 / 5,259）、分岐 90.04% | 下限 80% を満たす |
| inventory.domain | 100% | 下限 90% を満たす |
| inventoryprojection.domain | 100% | 下限 90% を満たす |
| ordering.domain | 98.85% | 下限 90% を満たす |
| productcatalog.domain | 96.49% | 下限 90% を満たす |
| staffaccess.domain | 100% | 下限 90% を満たす |

## PC での最小の流れ

**行っていません（Unverified）**。手順書 5 章の `npx gulp bouquet:reset`（「はい」の答え）と `npx gulp bouquet:staff`（パスワード）は、アプリが本物の端末（`System.console()`）からだけ答えを受け付けます。AI の道具からは答えを打てないため、試験用の場所のデータとスタッフを作れません。依頼者のデータ（`apps/bouquet/var/`）を使うことも、独自のスクリプトで代わりにすることもしていません。アプリは起動していないため、止めたものもありません。

自動の代わりとして、次の試験が通っています。人の確かめの代わりにはなりません。

- `OrderToProjectionScreenIT`：花材と花束の登録、注文、受注の確認、在庫推移の表示を、試験の中のアプリで Chrome と Edge で通す
- `ResetCommandTest`：作り直しのあとにスタッフを登録し、流れを通す
- `PackagedJarIT`、`StartupIT`：組み立てた jar が起動し、ほかのアドレスで待ち受けない

## Target Verification Matrix の数え

| 判定 | 数 |
| :--- | ---: |
| Met | 281 |
| Not Met | 0 |
| Unverified | 13 |
| N/A | 1（TC-CI。CI Pipeline, later in this plan, sets up CI to run these tests before merge） |

## 失敗の段での扱い

- Not Met は 0 件です。コードや試験の誤りは見つかっていません。
- Unverified が 13 件あるため、段階の判定は合格にできません。どれも人の確かめで、この段階の中で直せる設定の誤りでも、コードの誤りでもありません。
- いまの進め方は gated なので、失敗の段の 4（halt-and-ask）に従って止め、承認の場で依頼者の判断を仰ぎます。

### Unverified の中身と、直し方の案

| 対象 | 足りないもの | 直し方の案 | 影響の見積もり |
| :--- | :--- | :--- | :--- |
| NFR9.2、9.4、9.7、9.12、9.16、9.20、9.21、9.24、9.26 | 確認の表（`inception/refined-mockups/accessibility-checklist.md`）での人の確かめの記録 | 依頼者が、写真（`apps/bouquet/target/u4-stage5/` の 28 枚、`apps/bouquet/target/u5-screens/` の 26 枚）と画面で、表の項目を確かめて記録する | コードの変更なし。人の作業はおよそ 1〜2 時間。不合格が出たら、その Unit の code-generation に戻る |
| NFR9.5、9.8、9.11 | スクリーンリーダーでの実際の読み上げ | 依頼者が Windows のナレーターなどで、S4、S3、S5、S6 の読み上げを確かめて記録する | コードの変更なし。およそ 30 分 |
| TEAM-MIN-FLOW | PC の端末で最小の流れを通したこと | 依頼者が手順書 5 章のとおり、試験用の場所（架空のデータ）で `bouquet:reset`、`bouquet:staff`、`bouquet:start` を動かし、ブラウザーで流れを確かめる | コードの変更なし。およそ 15 分。依頼者のデータには触れない |
| （指摘）traceability.json の載せ漏れ | U1、U6、U7 の NFR11 の観測の細目 15 件に、対応する試験が書かれていない | 試験はあり、通っている（summary の NFR11 の行）。承認の場で受け入れるか、各 Unit の traceability.json に対応を足す | 記録だけの変更。コードへの影響なし |

### 気づいたこと

perf を流しているあいだ（2026-12-25 12:55〜13:31 JST）、この依頼とは別に、同じプロジェクトで `gulp bouquet:verify` が動いていました（自分が起動したものではないため、止めていません）。同じ `apps/bouquet/target/` を使うため、成果物を書き換え合うおそれがありましたが、perf は 24 件とも通り、そのあとの `failsafe-summary.xml`（246 件、失敗 0）と `jacoco.csv`（全体 96.37%）も 2 回目の verify と同じ値でした。コードは `c9b8f7e` のまま変わっていないため、結果は有効と判断しました。
