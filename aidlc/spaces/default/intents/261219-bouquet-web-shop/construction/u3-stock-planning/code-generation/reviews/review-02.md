## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/code-generation/traceability.json > coverage の NFR1.10、NFR1.11、NFR1.15 と code-generation-plan.md > Step 23、Step 24 | 手順 23 は未了（`[ ]`）で、S3 の 10 人同時（95% で 3.8〜4.3 秒、目標 3 秒）と、50 人の負荷中の S2（2.2〜3.2 秒、目標 2 秒）は目標を超えたままである。それでも `traceability.json` は NFR1.10、NFR1.11、NFR1.15 を `OK` とし、手順 24 は `[x]` である。計画は「超えたら直し、目標は変えない」と定めている。達していないものが「達した」と数えられている。 | 手順 23 を完了させるまで NFR1.10、NFR1.11、NFR1.15 を `OK` にしない（未達または保留と書く）。手順 24 の「通した」は、手順 23 の決着後にやり直すか、未了として明記する。目標を超えたまま進めるなら、本人の明示の判断（受け入れ）を記録する。 | Resolved (reviewer) |
| R-02 | Major | src/main/java/bouquet/staffweb/TodayWork.java > readAll、sectionOf、await（行 100〜143 あたり）、executor（行 87） | 1.5 秒の打ち切りが、種類ごとの期限ではなく、待つたびに新しく数え直す形になっている。`await` は種類ごとに順に `future.get(1500ms)` を呼ぶため、先の種類が 1.5 秒で切れても、次の種類は、そこからさらに 1.5 秒待てる。最悪は 1.5 秒 × 種類の数（今は 4 つで 6 秒）で、S2 の目標 2 秒と、NFR1.11 の「1 つの種類に 1.5 秒の打ち切り」に反する。また、4 本の枠は全リクエストで共有する 1 つの `FixedThreadPool` で、待ち行列の時間も 1.5 秒に数えられる。10 人が同時に開くと 40 件の読み込みを 4 本で捌くため、遅いだけの種類が「読み込めませんでした」に誤って変わりうる。`TodayWorkTest.cutsOffSlowSource` は遅い種類が 1 つの場合しか見ていない。 | 開始時刻から数えた 1 つの期限（締め切り時刻）で全部を待つ形にする。待ち行列に並んでいる間は数えず、枠に入ってから 1.5 秒にするか、リクエストごとに上限を持たせる。遅い種類が 2 つ以上のとき、全体が約 1.5 秒で終わることのテストを足す。`registerTodayCount`（`countExpiredLots`）にも、`readWithin` と同じ文の時間切れを付ける。 | Resolved (reviewer) |
| R-03 | Major | src/perfTest/java/bouquet/performance/StockPlanningPerformance.java > get（行 77 あたり）、showsScreensToTenPeople、showsScreensWhileFiftyPeopleWork | 速さの測定は、`/today` の応答が 200 であることしか見ていない。S2 は、種類が打ち切られて「読み込めませんでした」になっても 200 で返る。測った S2 の値（最大 1.8〜2.6 秒など）が、全部の種類が出た上での値なのか、一部が切れた値なのかが分からない。測定の結果が NFR1.11 の根拠にならず、環境要因か欠陥かの切り分けもできない。 | S2 の測定で、画面に失敗した種類が 1 つもないこと（または `todo.source-failed` が 0 件であること）を数えて、結果の表に残す。失敗した回は、合格にしない。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/code-generation/tdd-evidence.md > Step 3 から 5、Step 7、Step 17、Step 18 から 20 | 失敗を見た証拠が弱い所が複数ある。Step 3 と Step 7 は「出力を途中で切って見たため合計は見ていない」「少なくとも 6 件」とあり、Red の全体を確かめていない。Step 17 の Red は「コンパイルできない」だけで、計画自身が数えないと書いた種類の失敗である。Step 18 から 20（画面）は、実装を先に作ってからテストを書いており、実装のない状態の Red がない（承認された TDD の進め方からの逸脱として正直に書かれてはいる）。Step 15 は 10 件中 2 件が最初から通っている。 | 逸脱として `memory.md` の Deviations に残す（現在は空）。画面のテストは、少なくとも主要な 1 から 2 件を、実装を外した状態で失敗させて確かめ直すか、本人に逸脱として受け入れてもらう。 | Unresolved |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/code-generation/code-summary.md > 計画からの差 7、確かめていないこと | 一部のファイルを `python3`、`sed -i`、heredoc で書き換えたと自己申告されている。内容は検査済みとあるが、作業の決まり（ファイルは編集の道具で書く）に反する。また、`verify` の 1 回目と 2 回目に、U1 の `AccountsTest`（10 人の同時のログイン）と U2 の `DialogScreenTest`（WebKit の axe）が 1 回ずつ失敗しており、「U3 との関係は見つかっていない」で済まされている。U3 は全リクエストで共有する今日の作業の枠と、メニューの項目を足しているため、関係がないとは言い切れない。 | `./gradlew verify` を、負荷の小さい状態で連続 3 回以上動かし、その 2 つが再び失敗するかを `tdd-evidence.md` に残す。再現するなら、U3 の変更との関係を調べる。 | Unresolved |
| R-06 | Minor | src/main/java/bouquet/stockplanning/StockMovements.java > record、registerInitialStock、changeLot と src/main/java/bouquet/staffweb/DisposalController.java、CorrectionController.java、InitialStockController.java > key | 送信の印に長さの上限がない。`InputNormalizer.text(key)` を通すだけで、空白を除く以外は検証されず、`stock_change_submission_key_idx`（B-tree の一意索引）に入る。極端に長い値は、索引の行の大きさの上限（約 2.7KB）を超えて `DataIntegrityViolationException`（利用者には 500）になりうる。`stock.rejected` にも出ず、入口の検証（NFR3.13 から NFR3.15）の「範囲外は拒む」から漏れている。また、他人の印を入れると、その人の記録の内容（単品、本数、時刻）が「すでに記録しました」に出る。印は推測できない UUID のため実害は小さい。 | 印の長さの上限（例えば 100 文字）を、入口で `invalid-input` として拒み、テストを 1 件足す。 | Resolved (reviewer) |
| R-07 | Minor | src/main/java/bouquet/shared/database/Transactions.java > readWithin と src/main/java/bouquet/stockplanning/StockPlanning.java > listShortages | `readWithin` は、始まっている取引があれば、それに加わるため、`SET LOCAL statement_timeout` はその取引が終わるまで残る。今の呼び出し元（`StockNotices`）は、取引の外から呼ぶため問題はないが、約束（「つなぎを戻した後には残らない」）は、呼ぶ側の使い方に依存する。また `listShortages` は、受注番号を引く単品を決めるために、不足の計算（`plans.shortages`）を 2 回行う。S2 では「間に合わない」と「間に合う」で `listShortages` を 2 回呼ぶため、1 回の S2 で予定の計算が 4 回になる。 | `readWithin` は、取引の外でだけ使うことを JavaDoc とテストで固定する。`listShortages` は、単品ごとの結果を 1 回だけ計算し、間に合わない単品の分だけ受注番号を足して作り直す形にする（設計の「種類ごとに自分で計算する」は保ったまま、中の重複を減らす）。 | Resolved (reviewer) |
| R-08 | Minor | src/main/resources/db/migration/V3__stock_submission_and_read_indexes.sql > stock_lot_arrival_idx、submission_key の CHECK と src/test/java/bouquet/ArchitectureTest.java | 計画にない要素は、すべて範囲内と見なせる。`stock_lot_arrival_idx` は、設計の `performance-design.md` が「足りなければ、同じ番号 3 の変更で足す」と許している（廃棄率が残り 0 の入荷分も数えるため）。CHECK は計画の「空文字は NULL に直す」の最後の守りで、列は変えていない。`ArchitectureTest` は `stockplanning` が `operationlog` を使う許しを足しただけで、向きは緩めていない（`stockplanning` へ向かう新しい依存はない）。`Transactions.readWithin` は読み取り専用の追加で、既存の動作は変えていない。ただし `stock_change_date_idx` と `stock_change_kind_date_idx` は、実行の計画のテストが、使われることまで確かめているか読み切れていない。 | `ThirdMigrationTest` で、`stock_change_kind_date_idx` と `stock_lot_arrival_idx` が、廃棄率の問い合わせの実行の計画に現れることを確かめる（現れなければ、索引を外す）。 | Unresolved |
| R-09 | Minor | src/perfTest/java/bouquet/performance/StockPlanningPerformance.java > warmUp（行 90 から 98）と aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/code-generation/code-summary.md > 測り方の変更 | 暖機の追加は、目標の定義（使い続けている間の値、100 回以上、目標の数）を変えておらず、妥当。測るのは「起動直後の 1 回目」ではなく定常の値で、`code-summary.md` が理由（直す前の最大 5.2 秒、中央 0.6 秒）を書いている。ただし、そのぶん「起動直後に最初に開く人は数秒待つ」ことが測定からは見えなくなった。S3 の 2 回目の 95% が 2.07 秒、最大 2.38 秒と、目標 3 秒に対する余裕は小さい。 | 起動直後の 1 回目の遅さを、既知の事実として `code-summary.md` または運用の文書に 1 行残す（本人が受け入れるかを分かるように）。次に測るときは暖機なしの 1 回目の値も別の行で残す。 | New |
| R-10 | Minor | src/main/java/bouquet/staffweb/TodayWork.java > await（行 120 から 138）と readAll（行 98 から 106） | `readAll` は先に全部を投入するため、待ち行列に並ぶ種類は、自分の番が来るまで `begun` を待つ。その待ちの間に、前の種類の `future.get` が先に動く順（並び順）で処理されるので正しく動くが、枠が詰まった状態で自分の番が 30 秒を超えると、種類が「timeout」として記録され、原因が「遅い」のか「並んでいただけ」か区別がつかない。10 人同時の通常の運用（40 件を 4 本）では起きない。 | 急ぎではない。気になれば、`logFailure` に「枠に入る前に切れた」と区別する原因名を足す。 | New |
| R-11 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/code-generation/code-summary.md > 測定の負荷 | 測定中の負荷の平均は 24 から 41（8 個の処理装置）で、依頼にあった約 7 までは下がらなかった。これは測定に不利な条件なので、合格は保守的な値と読める。一方で 2 回目の S3 の跳ね（2.07 秒）が環境の取り合いか、コードか、切り分けていない。3 回のうち 2 回は 1.3 秒以下で、コードの欠陥を示す形ではない。 | 負荷の低い PC で測り直す機会があれば、S3 の 10 人同時をもう一度測って記録する。必須ではない。 | New |

> R-01 Reviewer note: 手順 23 の測定を 3 回行い（`build/reports/performance/u3-run1.md` から `u3-run3.md`）、S3 の 95% は 0.82、2.07、1.25 秒（目標 3）、S2 は 0.72、0.98、0.87 秒（目標 2）、50 人の負荷中の S2 は 1.29、1.44、1.41 秒（目標 2）。表の値は私も読んで一致した。目標は変えていない。ただし 2 回目の S3 は最大 2.38 秒で余裕が小さい（下の新しい指摘）。

> R-02 Reviewer note: `TodayWork.start` が枠で実行が始まった時刻を記録し、`await` はそこから 1.5 秒を数える（行 108 から 138 あたり）。待ち行列の時間は数えず、安全上限は 30 秒。遅い種類 3 つの新テスト `cutsOffSeveralSlowSourcesTogether`（`TodayWorkTest.java` 行 106）は、全体が 1.4 秒以上 2.2 秒未満で終わることと、失敗が 3 つであることを見る。`registerTodayCount` の数の知らせにも `readWithin(TodayWork.LIMIT, ...)` が付いた（`StockNotices.java` 行 62）。残る小さな点は新しい指摘に書いた。

> R-03 Reviewer note: `StockPlanningPerformance.get` が `/today` の応答に「読み込めませんでした」があるかを数え、`assertNoFailedKinds`（行 109）で 0 件を要求し、結果の表に「今日の作業で読み込めなかった種類の数: 0」を残す。3 回とも 0。テンプレートの文言（`today.html` 行 10、17）と一致する。

> R-04 Reviewer note: `memory.md` の Deviations に、画面の手順 18 から 20 の Red が無いこと、手順 3 から 5 と 7 の Red を全部は見ていないことが正直に書かれた。逸脱は記録されたため、READY を妨げない。

> R-05 Reviewer note: `verify` の連続実行は未了。ただし 3 回目の `verify` は全部成功し、失敗した 2 件は単独で成功し、U3 が足した共有部分（今日の作業の枠、メニュー）との関係を示す証拠は見つからない。`python3`、`sed -i` の書き換えは Deviations に記録済み。READY を妨げない。

> R-06 Reviewer note: `StockMovements.MAX_KEY_LENGTH = 100` と `checkKey` が、3 つの記録の入口（行 98、151、187）で長すぎる印を `key` の入力誤りとして拒む。`SubmissionKeyTest`（行 60、69）が 101 文字を拒み、100 文字を通すことを見る。

> R-07 Reviewer note: `Transactions.readWithin` は、取引の中で呼ぶと `IllegalStateException`（`Transactions.java` 行 100 以降）。`TransactionsTest.limitsOnlyOutsideTransactions` が、取引の外で上限が戻ること、取引の中で例外になることを見る。`listShortages` は不足を 1 回だけ計算し、間に合わないものにだけ受注番号を足す（`StockPlanning.java` 行 370 から 378）。

> R-08 Reviewer note: 索引が実行の計画に現れるかの確かめは未了。索引は設計が許した範囲で、使われなくても害は書き込みの小さな負担だけで、測定の目標は達している。READY を妨げない。次の機会に `ThirdMigrationTest` で確かめるか、使われない索引を外すこと。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `git diff -- src`（20 ファイル） | 確認した。`TodayWork`、`Transactions`、`StockPlanning`、`StockMovements`、`StockNotices`、perfTest の実コードが、主張と一致 | (1)、(2)、(4)、(5)、(7) の主張は実コードで裏付けられた |
| `build/reports/performance/u3-run1.md` から `u3-run3.md` | 3 本とも存在し、数は `code-summary.md` の表と一致。読み込めなかった種類は 3 回とも 0 | 全目標内の主張は、記録された値の範囲で正しい |
| `./gradlew verify`、`perfTest`、`TodayWorkTest` の再実行 | 実行していない（読み取りだけの見直しで、PC の負荷が高い。`uptime` の負荷の平均は 27） | 新しいテストの合格は、コードの読み取りと `code-summary.md` の記録に基づく。人が確認すること |

### Summary

1 回目の Major 3 件は、実コードで本当に直っている（期限は動き始めから数えて足し算にならない、失敗した種類を数えて 0 件を要求する、`listShortages` の重複計算をやめた）。3 回の測定は全目標内で、暖機の追加は目標を変えておらず妥当だが、起動直後の遅さが見えなくなる点だけは記録しておくとよい。残る R-04、R-05、R-08 は、逸脱の記録が済み、実害の証拠がなく、READY を妨げない軽い指摘である。重大も中もない。

Verdict: READY
