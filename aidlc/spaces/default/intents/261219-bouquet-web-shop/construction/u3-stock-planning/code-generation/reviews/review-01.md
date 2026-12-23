## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/code-generation/traceability.json > coverage の NFR1.10、NFR1.11、NFR1.15 と code-generation-plan.md > Step 23、Step 24 | 手順 23 は未了（`[ ]`）で、S3 の 10 人同時（95% で 3.8〜4.3 秒、目標 3 秒）と、50 人の負荷中の S2（2.2〜3.2 秒、目標 2 秒）は目標を超えたままである。それでも `traceability.json` は NFR1.10、NFR1.11、NFR1.15 を `OK` とし、手順 24 は `[x]` である。計画は「超えたら直し、目標は変えない」と定めている。達していないものが「達した」と数えられている。 | 手順 23 を完了させるまで NFR1.10、NFR1.11、NFR1.15 を `OK` にしない（未達または保留と書く）。手順 24 の「通した」は、手順 23 の決着後にやり直すか、未了として明記する。目標を超えたまま進めるなら、本人の明示の判断（受け入れ）を記録する。 | New |
| R-02 | Major | src/main/java/bouquet/staffweb/TodayWork.java > readAll、sectionOf、await（行 100〜143 あたり）、executor（行 87） | 1.5 秒の打ち切りが、種類ごとの期限ではなく、待つたびに新しく数え直す形になっている。`await` は種類ごとに順に `future.get(1500ms)` を呼ぶため、先の種類が 1.5 秒で切れても、次の種類は、そこからさらに 1.5 秒待てる。最悪は 1.5 秒 × 種類の数（今は 4 つで 6 秒）で、S2 の目標 2 秒と、NFR1.11 の「1 つの種類に 1.5 秒の打ち切り」に反する。また、4 本の枠は全リクエストで共有する 1 つの `FixedThreadPool` で、待ち行列の時間も 1.5 秒に数えられる。10 人が同時に開くと 40 件の読み込みを 4 本で捌くため、遅いだけの種類が「読み込めませんでした」に誤って変わりうる。`TodayWorkTest.cutsOffSlowSource` は遅い種類が 1 つの場合しか見ていない。 | 開始時刻から数えた 1 つの期限（締め切り時刻）で全部を待つ形にする。待ち行列に並んでいる間は数えず、枠に入ってから 1.5 秒にするか、リクエストごとに上限を持たせる。遅い種類が 2 つ以上のとき、全体が約 1.5 秒で終わることのテストを足す。`registerTodayCount`（`countExpiredLots`）にも、`readWithin` と同じ文の時間切れを付ける。 | New |
| R-03 | Major | src/perfTest/java/bouquet/performance/StockPlanningPerformance.java > get（行 77 あたり）、showsScreensToTenPeople、showsScreensWhileFiftyPeopleWork | 速さの測定は、`/today` の応答が 200 であることしか見ていない。S2 は、種類が打ち切られて「読み込めませんでした」になっても 200 で返る。測った S2 の値（最大 1.8〜2.6 秒など）が、全部の種類が出た上での値なのか、一部が切れた値なのかが分からない。測定の結果が NFR1.11 の根拠にならず、環境要因か欠陥かの切り分けもできない。 | S2 の測定で、画面に失敗した種類が 1 つもないこと（または `todo.source-failed` が 0 件であること）を数えて、結果の表に残す。失敗した回は、合格にしない。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/code-generation/tdd-evidence.md > Step 3 から 5、Step 7、Step 17、Step 18 から 20 | 失敗を見た証拠が弱い所が複数ある。Step 3 と Step 7 は「出力を途中で切って見たため合計は見ていない」「少なくとも 6 件」とあり、Red の全体を確かめていない。Step 17 の Red は「コンパイルできない」だけで、計画自身が数えないと書いた種類の失敗である。Step 18 から 20（画面）は、実装を先に作ってからテストを書いており、実装のない状態の Red がない（承認された TDD の進め方からの逸脱として正直に書かれてはいる）。Step 15 は 10 件中 2 件が最初から通っている。 | 逸脱として `memory.md` の Deviations に残す（現在は空）。画面のテストは、少なくとも主要な 1 から 2 件を、実装を外した状態で失敗させて確かめ直すか、本人に逸脱として受け入れてもらう。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/code-generation/code-summary.md > 計画からの差 7、確かめていないこと | 一部のファイルを `python3`、`sed -i`、heredoc で書き換えたと自己申告されている。内容は検査済みとあるが、作業の決まり（ファイルは編集の道具で書く）に反する。また、`verify` の 1 回目と 2 回目に、U1 の `AccountsTest`（10 人の同時のログイン）と U2 の `DialogScreenTest`（WebKit の axe）が 1 回ずつ失敗しており、「U3 との関係は見つかっていない」で済まされている。U3 は全リクエストで共有する今日の作業の枠と、メニューの項目を足しているため、関係がないとは言い切れない。 | `./gradlew verify` を、負荷の小さい状態で連続 3 回以上動かし、その 2 つが再び失敗するかを `tdd-evidence.md` に残す。再現するなら、U3 の変更との関係を調べる。 | New |
| R-06 | Minor | src/main/java/bouquet/stockplanning/StockMovements.java > record、registerInitialStock、changeLot と src/main/java/bouquet/staffweb/DisposalController.java、CorrectionController.java、InitialStockController.java > key | 送信の印に長さの上限がない。`InputNormalizer.text(key)` を通すだけで、空白を除く以外は検証されず、`stock_change_submission_key_idx`（B-tree の一意索引）に入る。極端に長い値は、索引の行の大きさの上限（約 2.7KB）を超えて `DataIntegrityViolationException`（利用者には 500）になりうる。`stock.rejected` にも出ず、入口の検証（NFR3.13 から NFR3.15）の「範囲外は拒む」から漏れている。また、他人の印を入れると、その人の記録の内容（単品、本数、時刻）が「すでに記録しました」に出る。印は推測できない UUID のため実害は小さい。 | 印の長さの上限（例えば 100 文字）を、入口で `invalid-input` として拒み、テストを 1 件足す。 | New |
| R-07 | Minor | src/main/java/bouquet/shared/database/Transactions.java > readWithin と src/main/java/bouquet/stockplanning/StockPlanning.java > listShortages | `readWithin` は、始まっている取引があれば、それに加わるため、`SET LOCAL statement_timeout` はその取引が終わるまで残る。今の呼び出し元（`StockNotices`）は、取引の外から呼ぶため問題はないが、約束（「つなぎを戻した後には残らない」）は、呼ぶ側の使い方に依存する。また `listShortages` は、受注番号を引く単品を決めるために、不足の計算（`plans.shortages`）を 2 回行う。S2 では「間に合わない」と「間に合う」で `listShortages` を 2 回呼ぶため、1 回の S2 で予定の計算が 4 回になる。 | `readWithin` は、取引の外でだけ使うことを JavaDoc とテストで固定する。`listShortages` は、単品ごとの結果を 1 回だけ計算し、間に合わない単品の分だけ受注番号を足して作り直す形にする（設計の「種類ごとに自分で計算する」は保ったまま、中の重複を減らす）。 | New |
| R-08 | Minor | src/main/resources/db/migration/V3__stock_submission_and_read_indexes.sql > stock_lot_arrival_idx、submission_key の CHECK と src/test/java/bouquet/ArchitectureTest.java | 計画にない要素は、すべて範囲内と見なせる。`stock_lot_arrival_idx` は、設計の `performance-design.md` が「足りなければ、同じ番号 3 の変更で足す」と許している（廃棄率が残り 0 の入荷分も数えるため）。CHECK は計画の「空文字は NULL に直す」の最後の守りで、列は変えていない。`ArchitectureTest` は `stockplanning` が `operationlog` を使う許しを足しただけで、向きは緩めていない（`stockplanning` へ向かう新しい依存はない）。`Transactions.readWithin` は読み取り専用の追加で、既存の動作は変えていない。ただし `stock_change_date_idx` と `stock_change_kind_date_idx` は、実行の計画のテストが、使われることまで確かめているか読み切れていない。 | `ThirdMigrationTest` で、`stock_change_kind_date_idx` と `stock_lot_arrival_idx` が、廃棄率の問い合わせの実行の計画に現れることを確かめる（現れなければ、索引を外す）。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `./gradlew verify`、`./gradlew perfTest -Punit=u3`、`docker/test/bouquet-test.sh` | 実行していない（この見直しは読み取りだけで、PC の負荷が高いため）。`code-summary.md` の記録（`test` 111、`integrationTest` 357、`e2eTest` 149、全体 95.96%、計算 100%、`bouquet-test.sh` 139 成功）と `build/reports/performance/u3.md` を、見直しの根拠にした | 記録された数は検証していない。人が確認すること |
| U1、U2 のテストの差分（`git diff`）の確認 | 期待の弱めは見つからなかった | `SecondMigrationTest`（1 → 2）、`CommandLineTest`（2 → 3）は、V3 を足した分の数の更新である。`StaffAndLogScreenTest`、`SharedScreenTest` は、メニューに 2 項目が増えた分を足しただけで、管理者だけの項目の差は保っている。`DialogScreenTest` は、切り替えが 1 つ増えた分の矢印を 1 回足しただけで、目的の画面は同じである。いずれも期待は強まった（または同じ）。`tdd-evidence.md` の説明とも合う |
| 設計との突き合わせ（BR13 から BR20） | 内容は合う | `StockMovements` が、1 取引の中で入荷分の更新、増減、操作の記録を行う（BR20.1、NFR7.6）。単品の行を先に押さえ、印の重複を見てから入荷分を押さえ、版を確かめる（BR15.6、NFR7.7）。印は、NULL を許し、空でないものだけ一意で、重複は `DuplicateKeyException` を拾って 1 回目の内容で断る（NFR7.8）。`sumDisposed` は `origin = 'purchase'`、`disposed` と `damaged` だけを、`business_date` の両端を含めて数える（BR16.1）。日付は `calendar.today()` で、選べない（BR14.3）。計算は `calculation/` に分かれ、`java..` だけに頼る。S2 は、種類ごとに自分で計算し、種類ごとに 10 件までで、専用の 4 本の枠、`SET LOCAL statement_timeout = '1500ms'` を使う（打ち切りの期限の取り方に上の指摘あり） |
| セキュリティ | 重大な欠陥なし | `th:utext`、`innerHTML`、`eval` は新しい画面と `dialog-form.js` にない。完了後の案内の文は、場所に書かれた値を信じず、`findLot` と数の範囲で確かめてから出している。入口は `RequestFacts.IDENTITY` を使い、本数、理由、日数、日付は型と範囲を入口で確かめる。確かめ（GET）で版と印を発行し、記録（POST）で CSRF の隠し値を U1 の仕組みで受ける。残りは、送信の印の長さの上限だけ |

### Summary

設計どおりの作りは、おおむね実装に現れており、U1 と U2 のテストも緩められていない。しかし、計画の手順 23（性能の測定と、超えたときの修正）が未了のまま、手順 24 が完了とされ、`traceability.json` が NFR1.10、NFR1.11、NFR1.15 を `OK` と数えている。今日の作業の打ち切りは、期限が種類ごとに足し算になる実装で、4 本の共有の枠も待ち行列を数えるため、S2 の超過は環境だけでは説明できない。S2 の測定は失敗した種類を数えていないため、根拠にもならない。S3 の 3.8〜4.3 秒は、同じ測定の中で、より重い 50 人の負荷下の S3 が 1.4〜2.1 秒であること、1 人のときの中央値が 0.25 秒であること、測った PC の負荷の平均が 50 を超えていたことから、環境（処理装置の取り合い）による可能性が高い。

**性能の見立てと勧告（観点 6）**

- S3（一覧）: 計算は、1 人で約 0.25 秒で、画面の作りは 100 行 × 90 日の欄を 1 回で描くだけで、無駄な呼び出し（N+1）は見当たらない。10 人同時の 95% が 4.3 秒（中央 0.9 秒）と、50 人の負荷下の 1.4 秒より悪いのは、同時の 10 人が 8 つの処理装置を、別の仕事（負荷の平均 50 超）と取り合ったためとみるのが自然で、環境要因の可能性が高い。コードの欠陥とは、まだ言えない。
- S2（今日の作業）: 環境要因だけではない。(1) 共有の 4 本の枠で 40 件を捌く構造、(2) 1 回の S2 で予定の計算が 4 回（`listShortages` の 2 回呼び出し × 中で 2 回）、(3) 打ち切りの足し算、が重なっている。1 人のときの中央値が 0.15 秒なので、10 人が同時だと、構造だけで 1 秒を超えるはずで、負荷が重なれば 2 秒を超えうる。
- 勧告: 「直す、再測定、記録して進む」のうち、**先に小さく直し、そのあとで負荷の小さい PC で再測定する**。直す内容は、(a) 打ち切りの期限を開始時刻からの 1 つにする、(b) `listShortages` の重複した計算をやめる、(c) 測定に「失敗した種類 0 件」の確かめを足す。再測定は、PC の負荷の平均を結果に書き、3 回以上行う。それでも S3 が 3 秒を超えるなら、コードの欠陥として直す（描画や計算の見直し）。環境だけが理由で超えるなら、目標は変えずに、本人に「この PC では未達、基準の PC で再測定する」という判断を求めて記録する。測定を飛ばして「記録して先に進む」ことは勧めない（NFR1.10、NFR1.11 は U4、U5 の呼び出しの前提でもあるため）。

Verdict: NOT-READY
