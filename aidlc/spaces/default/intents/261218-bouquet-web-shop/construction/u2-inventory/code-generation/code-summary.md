# コードのまとめ：U2 在庫と入荷予定

2 つの段階がどちらも終わっています。新しい段階を上に書きます。

## 段階 2 のあとの直し（2026-12-20）

| 直したこと | 場所 | 確かめたこと |
| :--- | :--- | :--- |
| 「N 本を在庫に移しました」に、入れた文字ではなく、実際に足した本数を出す。`0015` と入れても「15 本」になる | `ReceiptPane`、`ReceiptController` | 直す前は `ReceiptScreenTest.tellsActualQuantity` が失敗 |
| もう数えたかの答えも、ほかの欄と同じく前後の空白を除き、値がないときは答えがないものとして尋ねる | `Receipt` | 直す前は `ReceiveArrivalTest.decidesWhetherToAdd` の足した 2 組が失敗 |
| 試験だけが使っていた、入荷予定の保存先なしの組み立てを、本番のコードから除く | `Inventory`、試験 3 つ | 動きは同じ。在庫だけの試験は、試験の側で保存先なしを渡す |

試験は 3 件増えます。下の段階 2 の数字は、この直しの前のものです。

## 段階 2：届いた花材を在庫に移す（Step 14 から 22）

### 作ったもの

| 場所 | 中身 |
| :--- | :--- |
| `inventory` | 「入荷した」の操作（`receiveArrival`）、在庫に足すかの決まり（`Receipt`）、在庫の行を押さえて読む操作 |
| `staffui`、`templates/staffui`、`assets/stock.js` | 入荷の窓、「もう数えましたか」の問い、押せないときの理由、窓の開き直し |
| `shared` | 日付の欄の読み取り、動作の記録の `stock=added` と `stock=unchanged` |
| 試験の土台と `bouquet:perf` | 入荷予定のデータ、行の多い花材、足した操作の測定 |
| `docs/operation/bouquet/` | 手順書に、入荷予定と「入荷した」の確かめ方、U1 のデータの作り直しを足した |

### 主な決めごと

- 在庫、入荷予定の順に行を押さえ、押さえたあとに読む。在庫と入荷予定は、1 つのひとまとまりで変える
- 答えの順番は、入力の誤り、花材なし、在庫が未入力、予定がもうない、先の変更、答えが要る、足した本数の上限
- 在庫を最後に入力した日時は、移しても変えない

### 検査の結果（2026-12-20）

`bouquet:verify` は終了コード 0 でした。495 件の試験（surefire 407、failsafe 88）に、失敗、エラー、スキップはありません。行カバレッジは全体 97.4%（2,226/2,286）、`domain` は inventory、productcatalog、inventoryprojection、staffaccess が 100%、ordering が 98.5% でした。

`bouquet:perf` は 2 回動かしました。1 回目は、7 件中 1 件（ScreenSpeedPerf）が、試験の書き誤り（ブラウザーが解釈できない正規表現）で失敗しました。その 1 か所を直し、全部をやり直しました。アプリのコード、基準、断言は変えていません。次の数字は 2 回目のものです。

| 目標 | 結果 |
| :--- | :--- |
| NFR1.1 から 1.5、2.3、2.5（2 秒以内） | 19 の画面と操作とも、20 回すべて 2 秒以内。最大 376 ms（ログイン）。「入荷した」は最大 83 ms、行の多い花材では 131 ms |
| NFR2.1、2.4（8 人の同時利用、1 分） | 失敗 0、先の変更の断り 0、受注番号の重なり 0。最大 167 ms |
| NFR3.3、3.8（強制終了） | 在庫の保存、入荷予定の保存、「入荷した」、注文を 10 回ずつ行い、欠けは 0 |
| NFR5.4（ログインの時間の差 20% 以内） | 1.0% |

データは、花材 100、受注 1,000、入荷予定 525 行です。行の多い花材は、在庫 20 行と入荷予定 30 行です。

### 失敗を先に確かめた記録

コマンドの共通部分は `mvn -B -ntp -f apps/bouquet/pom.xml` です。

| Step | コマンドの続き | 失敗 |
| :--- | :--- | :--- |
| 14 | `test -Dgroups=u2 -Dtest=ReceiveArrivalSavingTest` | 6 件中 5。`acceptsBothSaves` は段階 1 の実装で初めから通った |
| 15 | `test -Dgroups=u2 -Dtest=ReceiveArrivalTest` | 41 件中 41 |
| 17 | `test -Dgroups=u2 -Dtest=ReceiptScreenTest` | 17 件中 16。ログインの守りの 1 件は初めから通った |
| 17 | `verify -Dgroups=u2 -Dit.test=ReceiveArrivalScreenIT`（画面の動きの検査を含む） | 16 件中 14。JavaScript なしの 2 件は初めから通った |
| 19 | 通しの画面の試験と強制終了 | なし。Step 18 までの実装で初めから通った。移す前（30 本）と後（45 本）の両方を確かめる |

Step 18 で `ReceiptScreenTest.keepsWindowOnFault` が 1 件失敗しました。故障を起こす値に、試験のデータが合っていなかったためです。データを直し、断言は変えていません。

### 変えた今までの試験

| 試験 | 変えたことと理由 |
| :--- | :--- |
| InventoryTest、ArrivalPlanTest | 保存先の操作が増えたので、試験用の代わりに `findForUpdate` を足した |
| ArrivalScreenTest | 入力を作る部分を、ほかの試験からも使えるようにした。記録に本数が出ないことの目印を、番号に偶然入らない長い数字にした |
| SavedDataSurvivesIT、OrderToProjectionScreenIT | 試験を 1 つずつ足した |
| ConcurrentUsePerf、ScreenSpeedPerf | U2 の操作を足した。操作の種類は 7 から 10、13 から 19 になった |

### 計画と設計からのずれ

- `ops/scripts/bouquet.js` の説明を、「5 分ほど」から「9 分ほど」に変えた。動きは同じ
- OKF の道具が、`docs/log.md` に更新の記録を 1 行足した

## 段階 1：入荷予定の入力と保存（Step 1 から 13）

### 作ったもの

| 場所 | 中身 |
| :--- | :--- |
| `inventory` | 入荷予定の一覧、入れ替え、同時の変更の確かめ、保存 |
| `staffui`、`templates/staffui`、`assets/stock.js` | S4 の 2 つの枠、先の変更の知らせ、誤りの欄ごとの表示、Enter での保存 |
| `assets/app.js` | 送って画面を入れ替える共通の動き、保存していない入力の確かめ |
| `bootstrap` | 表の形の番号 5（`arrival_plan`、`planned_arrival`、索引）、架空の入荷予定 |

入荷予定は、JOIN の 1 回の読み取りで読みます。2 回に分けて読むと、途中の保存が混ざることを H2 の試しで確かめました。1 回で読むと、ずれは 0 でした。

### 依頼者が了承した決めごと（2026-12-20）

- 花材が見つからないときの文は、U1 の「花材が見つかりません。選び直してください」のままにする。U3 で見直す
- 先の変更の知らせは、保存し直して誤りか故障になったあとも残す

### 検査の結果（2026-12-19）

`bouquet:verify` は終了コード 0 でした。412 件の試験に、失敗、エラー、スキップはなく、行カバレッジは全体 97.2% でした。

### 失敗を先に確かめた記録

| Step | コマンドの続き | 失敗 |
| :--- | :--- | :--- |
| 4、6 | `test -Dgroups=u2` | 42 件中 41。DatabaseSchemaTest 3、ArrivalPlanRepositoryTest 7、ArrivalPlanTest 30 と、DatabasePremiseTest 1。DatabasePremiseTest は試験の書き誤りで、直すと通った |
| 8 | `test -Dgroups=u2 "-Dtest=ArrivalScreenTest,StockPanesTest"` | ArrivalScreenTest 22 件中 18、StockPanesTest 6 件中 6。ログインの守りの 4 件は初めから通った |
| 10 | `verify "-Dgroups=u1\|u2" -Djacoco.skip=true "-Djacoco.argLine=" "-Dit.test=ArrivalPlanScreenIT"` | 14 件中 10 |
| 11 | `test "-Dtest=ScreenScriptsTest"` | 10 件中 8 |
| 12 | `test "-Dtest=ResetCommandTest"` | 13 件中 1 |

先の変更の画面 2 件、JavaScript なしの画面 2 件、入荷予定の強制終了 1 件は、前の Step の実装で初めから通りました。

### 変えた今までの試験

| 試験 | 変えたことと理由 |
| :--- | :--- |
| DatabaseSchemaTest | 表が 2 つ増えたので、期待する表を足した |
| StockScreenTest の 4 件、ClockReadingTest、SavedDataSurvivesIT、ConcurrentUsePerf | 保存の返事が、移動（303）から、画面をそのまま返す形（200）に変わったため |
| CatalogAndStockScreenIT、OrderToProjectionScreenIT、ScreenSpeedPerf | 見出しとボタンの文が、見本のとおりに変わったため |

### 計画と設計からのずれ

- 確認の窓を、画面の中央に出すように `app.css` を直した。全部の画面に効く見た目の直しで、計画にない
- ひな型 2 つを、決めた編集の道具ではなく `sed` で 1 回だけ直した。基準の検査の終わりごろに、次の編集を始めていた。段階の終わりの検査は、編集を止めてから通した

## U2 で足した試験

U1 のまとめにある終わりの数は 313 件です。段階 1 の終わりは 412 件、段階 2 の終わりは 495 件で、U2 で差し引き 182 件増えました。値の組と、Chrome と Edge は、別の件として数えています。

書いたのに動かしていない試験はありません。

## まだ確かめていないこと

- 本物の端末での `bouquet:reset` の「はい」「いいえ」、スタッフの登録、Ctrl+C（U1 から続く）
- 人が行う使いやすさの確認（NFR9.2）と、読み上げソフトでの聞こえ方
- 手順書のとおりに、人の手で通すこと。手順書は、確かめるまで下書きのまま
- 文書サイトの組み立て（MkDocs）

## 知っておくこと

- U1 で作ったデータのファイルでは起動せず、作り直しを求めて止まる。ファイルは変えない（NFR13.4）
- 入荷予定は、U6 までは在庫推移の見込みに入らない。画面にもそう示す
- 画面を開いている間に日付が変わると、過ぎた日になった行を直しても保存できない
- JavaScript が動かないと、「入荷した」は出ない。画面を離れる前の確認も出ない

## 用語集に足す候補

ArrivalPlan（入荷予定）、PlannedArrival（入荷予定の行）、expectedOn（入荷する日）、changedAt（最後に変えた日時）、Receipt（届いた花材の入力）、receiveArrival（入荷した）、alreadyCounted（もう数えたか）、arrivalGone（予定がもうない）
