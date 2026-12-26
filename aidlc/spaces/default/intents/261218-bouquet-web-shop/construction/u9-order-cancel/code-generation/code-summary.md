# U9 受注の取り消し（u9-order-cancel）のコードのまとめ

承認された計画（`code-generation-plan.md`）の Step 1 から 43 を、6 つの段階に分けて作りました。Step 44（最後の承認に渡す）は、このまとめです。コミットは PC のブランチ `bolt/u9-order-cancel` だけにあり、push もマージもしていません。

| 段階 | コミット |
| :--- | :--- |
| 1 契約の文書と構造の変更 | 119c93e（refactor、Step 2）、3b6e8d7（refactor、Step 3）。契約の文書（CT5）の直しは `aidlc/` の中なので、コミットしていません |
| 2 Ordering の取り消し | 762c428 |
| 3 取り消しの記録 | 032f5e3 |
| 4 S2 の取り消し | 207cba5 |
| 5 画面の試験 | f0298e2 |
| 6 測りと仕上げ | 559d9ce（文書）、a59c2a7（試験と測り） |
| 試験のロケーターの直し（Q20） | bc33fe7（test、構造の変更） |
| コードの見直し（review-01）の直し | 1447c20（test、R-05、Q22）、69a7389（style、1447c20 の書式）、cb391ac（docs、R-04） |
| 不安定な試験の直し（Q23） | 947b2df（test） |

構造の変更（refactor、ロケーターの直し）と動作の変更（feat）は、別のコミットにしました。bc33fe7 は、段階 4 と 5 のコミットより前に来ています（下の「計画との違い」）。`aidlc/` はコミットしていません。

## 作ったもの、直したもの

- 受注（`ordering`）
  - domain：取り消せるかの決まり `Cancellation`（出荷日の前日の 23:59:59 まで、日本時間）と、受注の状態 `OrderState`
  - application：`Ordering.cancelOrder(number, now)` と、その答え `CancelOutcome`（`Cancelled`、`AlreadyCancelled`、`TooLate`、`NotFound`）、取り消しの手順 `OrderCancellation`。答えは受注番号だけで、`OrderDetail` を返しません（CT5、Q2）
  - `OrderDetail` に、取り消せるかと取り消した日時を足しました。`OrderRepository` と `JdbcOrderRepository` に、状態の読み出しと、条件付きの 1 回の更新（`status='accepted'` のときだけ `cancelled` にする）を足しました
- 記録（`shared/operationlog`）：`op=cancelOrder` の `kind=done|refused|fault|slow` の行。受注番号の形を確かめてから書きます
- S2 受注一覧（`staffui`）
  - S2 の組み立てを `OrderDeskScreen` に移し（Step 2）、電話の知らせの選び方を `DetailReading` で受け取るようにしました（Step 3）
  - 内容に、取り消せるか、取り消した日時、「取り消し」の目印（`.status-mark`。電話の受注は「電話、取り消し」）を示します
  - 「この受注を取り消す」で確かめの POST（`/staff/orders/cancel-check`）を送り、確認の窓を開きます。「はい、取り消す」で取り消しの POST（`/staff/orders/cancel`）を送り、`OrderCancelController` が `cancelOrder` を呼んで、S2 に `&cancel=done|already|tooLate|notFound` で移ります
  - 移った先に取り消しの知らせ `CancelNotice` を出し、RD75 の移す先に操作の場所を移します。一覧や内容を読めないとき、期限を過ぎていたとき、すでに取り消されていたとき、見つからないときの画面があります
  - S7 から送り直して、取り消した受注が返ったときは、取り消されていると伝えます（`PhoneOrderNotice`）
  - スクリプトがなくても、確認の窓は画面として示し、「はい、取り消す」で取り消せます。「取り消さずに戻る」は `type="button"` のボタンなので、スクリプトがないときは押しても窓は閉じません。ブラウザーの「戻る」か、ほかのリンクで S2 に戻ります（Q19。ひな型は変えていません）
- 得意先の画面（`storefrontui`）：取り消しを呼ばないことを、部品の境目の検査（`ComponentBoundaryTest`）で確かめます（BR46.1）
- 運用の文書：手順書の最小の流れに、受注を 1 件取り消し、「取り消し」の目印と出庫予定が減ることを見ることを足しました。記録のファイルで `op=cancelOrder kind=done` の行を数える PowerShell の命令と、記録の 3 つの行の説明、測りの結果の場所を書きました。運用のタスク（`ops/scripts/`）は足していません

保存する表と列は変えていません。表の形の番号は 6 のままです。依頼者のデータのファイルの作り直しは要りません。新しいライブラリと `pom.xml` の依存の追加はありません。本番の jar に試験の部品が入っていないことを `PackagedJarIT` で確かめています（Step 37。書き換えずに通りました）。`app.js` は変えていません。

## 試験

U9 で足した試験は 89 件です（見直しの直しの 1 件を含む）（`@Test` と `@ParameterizedTest` の数。chrome と msedge で 2 回流れる画面の試験は 1 件と数えています）。新しい試験のファイルは 15 個です。

- `npx gulp bouquet:verify`（段階 4 から 6 をまとめて、03:02 終わり）：surefire 1,443 件、failsafe 244 件、失敗 0、Checkstyle の違反 0、カバレッジの下限を満たす（NFR12.18）。行カバレッジは全体 96.37%、業務の規則（`domain`）98.43%（U8 のあとは 96.21% と 98.41%）
- 次の `npx gulp bouquet:verify`（a59c2a7 の上、04:06 終わり）：surefire 1,443 件は通り、Checkstyle の違反 0。failsafe 244 件のうち、書き直すと決めていない `OrderDeskScreenIT.keepsListWhenAnswerMissing(String)[1]`（chrome）が「Clicking the checkbox did not change its state」で 1 件落ちました。Q15 と同じ試験と同じ文で、U9 の前の verify でも落ちていたものです。Q15 のとおり、この試験だけを動かし直すと 12 件すべて通りました（04:10）。そのあとで、もう一度 verify を流しました（下）
- `npx gulp bouquet:verify`（a59c2a7 の上、05:11 終わり）：surefire 1,443 件、failsafe 244 件、失敗 0、Checkstyle の違反 0、カバレッジの下限を満たす（NFR12.18）。行カバレッジは全体 96.37%、業務の規則 98.43%
- 見直しの直しのあとの最後の `npx gulp bouquet:verify`（69a7389 の上、05:58 終わり）：surefire 1,443 件、failsafe 246 件（`movesFocusAfterCancel` の chrome と msedge の 2 件が増えた）、失敗 0、Checkstyle の違反 0、カバレッジの下限を満たす。行カバレッジは全体 96.37%、業務の規則 98.43%。製品のコードは変えていないので、perf は流し直していません
- 不安定な試験の直し（Q23）のあとの最後の `npx gulp bouquet:verify`（947b2df の上、08:01 終わり）：surefire 1,443 件、failsafe 246 件、失敗 0、Checkstyle の違反 0、カバレッジの下限を満たす。行カバレッジは全体 96.37%、業務の規則 98.43%。直したあと、`keepsListWhenAnswerMissing` を 30 回（chrome と msedge で 60 件）、`PhoneOrderHistoryIT.restoresChoicesAfterFailedPart` を 5 回（10 件）続けて流し、どれも通りました。製品のコードは変えていないので、perf は流し直していません
- 最後の `npx gulp bouquet:perf`（a59c2a7 の上、04:36 終わり）：24 件、失敗 0。その前の実行（03:27 終わり）で、U9 で足した S7 の測りが試験の作りで落ちたので、直してからコミットしました（下の「計画との違い」）
- 取り消しの速さ（`target/perf/order-cancel.md`、04:17 の測り）：17 の操作のどれも、20 回中 20 回が 2 秒以内（NFR1.30 から NFR1.32）。95% の値は、確かめ（窓を開く、期限を過ぎていた、取り消してあった、見つからない）159 から 168 ms、取り消した 151 ms、すでに取り消されていた 112 ms、期限を過ぎていた 157 ms、見つからない 153 から 157 ms、故障の 6 つ 138 から 161 ms。最大は 218 ms。区間は、取り消しの 303 の答えまで 5 ms、S2 の 200 の答えまで 10 ms（PD39）
- S7 から、取り消した受注を送り直したとき（`target/perf/phone-order.md`）：20 回中 20 回が 2 秒以内、95% の値 86 ms、最大 88 ms（NFR1.33）
- 同時の利用（`target/perf/concurrent.md`、04:13 の測り）：8 人が 1 分間、失敗 0 件。スタッフの取り消し（開く、確かめ、取り消す）は 9 回とも 2 秒以内で、95% の値は 26 ms、12 ms、8 ms。ほかの操作も 100% が 2 秒以内（NFR2.24）
- 取り消した受注を 1 割混ぜた S2（`target/perf/order-desk.md`、04:17 の測り）：どの操作も 20 回中 20 回が 2 秒以内（95% の最大 112 ms、NFR2.25）
- 赤の確かめ：書いた時点で通った試験（段階 5 の画面の試験 7 つ、段階 6 の 2 つ）は、比べる値を一時的に変えてどれも失敗することを確かめ、Edit で元に戻しました（`memory.md` の Deviations）
- 画面の写真：`apps/bouquet/target/u9-screens/` に 44 枚（chrome と msedge、取り消しの 11 の状態、幅、200% の拡大）。NFR9.26 の人の確認に使ってください
- 要件と決まりの対応：`traceability.json`（sensor の結果は pass、75 件すべて OK）

## 計画との違い

決めたことは `code-generation-decisions.md` の Q15 から Q22 にあります（Q21、Q22 はコードの見直しの直しで決めたもの）。どれも、依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により、おすすめの A で決めました。

- Q15：書き直すと決めていない画面の試験が、全体の verify の中で Edge だけ落ちたときは、前からの不安定さとみなして進め、最後の verify で落ちなければよいとしました。この扱いは、Q23 で置き換えました
- Q23：依頼者の答え（2619c392 の Q3 = 1）により、`keepsListWhenAnswerMissing` の落ちる原因を調べて直しました。答えが届かないと `app.js` が選び方を元に戻す（RD42）ので、押したあとの選ばれ方を確かめる `check()` が、戻るのが早いと落ちていました。単独では 10 回とも通り、`window.fetch` をすぐ失敗させると Chrome と Edge で必ず同じ文で落ちることを確かめてから、`click()` で押すように直しました。`PhoneOrderHistoryIT.restoresChoicesAfterFailedPart` も同じ作りなので直しました
- Q16：0 時の区切りの試験（`OrderCancelMidnightTest`）は、U8 と同じ `EntryTestApp#at` で書きました
- Q17：故障を起こしている間の試験は、壊す前に CSRF の値を読み、壊している間は POST だけを送るように直しました
- Q18：U9 の入り口の試験が今日以降の受注を足し、U1 の `OrderListScreenTest.ordersByShippingDate` が落ちました。U9 の試験の時計を過去の決まった時刻（2005 年）に固定し、U1 の試験は書き直していません
- Q19：スクリプトがないときの「取り消さずに戻る」は、押しても窓は閉じません（ボタンは `type="button"` のままで、ひな型は変えていません）。ブラウザーの「戻る」か、ほかのリンクで S2 に戻ります。`OrderCancelScreenIT.worksWithoutScripts` は、押しても受注が変わらないことを見てから、ブラウザーの「戻る」で戻ります。NFR10.15 の確かめ方、計画の Step 29、`reliability-design.md` の RD72 には、Q21 でこの注記を足しました
- Q20：S2 の内容に足した取り消しのフォームの見えない欄 `scope` が、試験の `input[name=scope][value=...]` にも当たりました。`PhoneOrderHistoryIT`、`OrderDeskScreenIT`、`OrderDeskUsabilityIT`、`OrderDeskSpeedPerf` のロケーターを、範囲の選択欄 `#order-choice` に絞りました。確かめる内容と製品のコードは変えていません
- 失敗を見てから作るのを守れなかったところ：段階 4 の試験（Step 16、18、20、22、24、26、27）を先にまとめて書いて失敗を確かめてから、Green を順に作りました。段階 5 の画面の試験の多くと、段階 6 の 2 つ（`SavedDataSurvivesIT.keepsCancelAfterForcedStop`、`ResetCommandTest.cancelsOrderAfterRebuilding`）は、書いた時点で実装があり、最初から通りました。どれも比べる値を変えると失敗することを確かめています
- `PhoneOrderNoticeTest` の U9 の分には `u9` の印を付けました（Step 4 で `u9` の試験は 19 件でした）
- verify は段階ごとではなく、段階 4 から 6 をまとめて 1 回流し、その上で 3 つのコミット（bc33fe7、207cba5、f0298e2）を作りました。ロケーターの直しだけを入れるため、差分を索引に当ててコミットしたので、bc33fe7 が段階 4、5 より前に来ています
- `bouquet:perf` の最初の実行で、U9 で足した S7 の測り（取り消した受注の送り直し）が、試験の作り（同じ文脈に別のページを開けない）で落ちました。ページを文脈から作るように直し、単独で通してから段階 6 をコミットしました
- Q21：見直しの R-01 の直しで、NFR10.15（`reliability-requirements.md`）と RD72（`reliability-design.md`）に、追加の形で注記と変更の記録を足しました。計画の Step 29 への注記は、このステージの決まり（計画で変えてよいのはチェックの印だけ）に従い、計画を直さずに Q21 に書きました
- Q22：見直しの R-05 の直しで、移った先の already、tooLate、取り消したあとに一覧や内容を読めないときの操作の場所を、`OrderCancelScreenIT` でブラウザーで確かめるようにしました（`secondPageSeesAlreadyCancelled` に 1 行、新しい `movesFocusAfterCancel`）。機能はすでにあったので、比べる値を一時的に変えて足した 4 つの確かめがどれも落ちることを確かめてから戻しました。`movesFocusAsDecided` の説明は、実際に確かめている範囲に合わせました
- 見直しの R-04 の直しで、手順書の最小の流れの 5 を「取り消した受注の花材の分だけ出庫予定が減る」と言い直し、件数を数える命令を、分かれた古い記録のファイル（`bouquet*.log`）も数える形にしました
- 測りの土台を `EntryTestApp` にしたことは、非機能の設計の `performance-design.md` の PD41 に追加の形で書きました（`aidlc/` の中なのでコミットしていません）

## 用語集に足す候補

| 業務の言葉 | コードの名前 |
| :--- | :--- |
| 取り消し | `Ordering.cancelOrder`、`OrderStatus.CANCELLED`（`status='cancelled'`） |
| 取り消した日時 | `cancelled_at`、`OrderDetail` の取り消した日時 |
| 取り消せるか | `Cancellation`、`OrderDetail` の取り消せるか |
| 取り消しの結果 | `CancelOutcome`（`Cancelled`、`AlreadyCancelled`、`TooLate`、`NotFound`） |
| 取り消しの頼み | `/staff/orders/cancel-check`、`/staff/orders/cancel`、`OrderCancelController` |
| 取り消しの知らせ | `CancelNotice`（`cancel=done|already|tooLate|notFound`） |
| 取り消しの目印 | `.status-mark` |

## 依頼者に確かめてほしいこと

1. 契約の文書の CT5 の直し（Step 1、`contract-summary.md`）：`cancelOrder` の答えを受注番号だけにした直しでよいか
2. 画面の設計の見本（Q13）：mockups.md の S2 と interaction-spec.md の「確認の窓」の文を、rules.md の文に合わせて直すか
3. 試験の時計を 2005 年に固定したこと（Q18）と、ロケーターを `#order-choice` に絞ったこと（Q20）でよいか
4. 取り消しの目印のクラスの名前 `.status-mark` でよいか
5. `target/u9-screens/` の写真で、取り消しの状態の見え方（NFR9.26）を確かめてください
6. 依頼者のデータのファイル：表の形は変わらないので、作り直しは要りません
7. 統合先（`claude/windows-aidlc-run`）へのまとめと push の時期
8. スクリプトがないときの「取り消さずに戻る」（Q19、Q21）：押しても窓は閉じず、ブラウザーの「戻る」かほかのリンクで S2 に戻る今の形でよいか。ボタンで戻れるようにするなら、ひな型を変えて試験を足します
9. 不安定な試験 `OrderDeskScreenIT.keepsListWhenAnswerMissing`：依頼者の答え（2619c392 の Q3 = 1）により、原因を調べて直しました（Q23）。原因は試験の作りで、答えが届かないときに `app.js` が選び方を元に戻すのと、Playwright の `check()` が押したあとの選ばれ方を確かめるのとが競り合っていました。`click()` で押すように直し、同じ作りの `PhoneOrderHistoryIT.restoresChoicesAfterFailedPart` も直しました。確かめる内容と製品のコードは変えていません
10. 段階 4 の 7 つの Step の試験を先にまとめて書いてから Green を作ったこと（チームの決まり「失敗する試験は、失敗するのに十分なだけ書く」から外れます。`memory.md` の Deviations に記録があります）：次の Bolt では、Step ごとに Red を確かめてから Green に進みます

## 戻しでの見直し（2026-12-25、Build and Test の loop-back 1）

- U3 のプログレッシブの JPEG の画素数の上限（1,200 万 → 1,000 万画素、NFR2.9）が戻しの原因で、U9 の仕組みは影響を受けないため「保つ」と決めた。
- 上の試験の件数は、U9 を作った時点の値。全体の最新は、`bouquet:verify` が 1,443 件と 246 件（失敗 0、カバレッジの基準を達成）、`bouquet:perf` が 24 件通過。
