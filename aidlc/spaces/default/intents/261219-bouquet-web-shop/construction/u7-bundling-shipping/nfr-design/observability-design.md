# U7 の見守りと使いやすさの設計

もと: `nfr-requirements/observability-requirements.md`、U1 の見守りの設計（`RequestLog`、`OperationalLogFormat`、`HealthProbe`）、U5 と U6 の `nfr-design/observability-design.md`、`security-design.md`（記録に出さないもの）。

表記について: U5 と U6 の NFR と BR を引くときは、「NFR 10.21」のように空白を入れる（U7 自身の ID と区別し、センサーが上流の引用を孤立 ID と判定しないため。U6 と同じ形式）。

## 1 記録（NFR10.29 から NFR10.33）

動作の記録は、U1 の形（1 行、`event`、キーと値）を使う。入れる項目は、出来事ごとの許す一覧だけ（個人情報を入れる場所を作らない。NFR4.14）。届け先の氏名、住所、電話番号、メッセージ、贈り主、得意先の氏名は、どの出来事にも入れない。**動作の記録の出来事の名前と、操作の記録（K3）の種類の名前は、取り違えないよう、別にする**。

| 出来事 | 水準 | 入れる項目 | 出すとき |
|---|---|---|---|
| `order.bundle-completed` | 情報（2 秒を超えたら警告） | 担当者の ID、`orderCount`（選んだ受注の数）、`allocatedOrderCount`（割り当ての対象にした受注の数）、`lockedItemCount`（押さえた単品の数）、`touchedLotCount`（減らした入荷分の数）、`changeRowCount`（書いた在庫の増減の行の数）、`millis`（答えまで）、`laneWaitMillis`（結束の列の待ち）、`waitMillis`（共通の門と接続の待ち）、`txMillis`（最初の単品の押さえから確定まで） | 結束したとき |
| `order.ship-completed` | 情報（2 秒を超えたら警告） | 担当者の ID、`orderCount`、`millis`、`waitMillis`（`StaffReadGate` の待ち）、`txMillis` | 出荷済みにしたとき |
| `order.could-not-ship-completed` | 情報（2 秒を超えたら警告） | 注文番号、担当者の ID、`releasedUseRows`（外した使用予定の行の数）、`millis`、`waitMillis`、`txMillis` | 出荷できずにしたとき |
| `order.bundling-instruction-read` | 情報（2 秒を超えたら警告） | 担当者の ID、`today`（出荷日が今日か）、`orderCount`（出荷日の受付済みの受注の数）、`millis`、`waitMillis`（`StaffReadGate` と `CalendarGate` の待ちの合計） | 結束指示を表示したとき |
| `order.could-not-ship-counted` | 情報 | 担当者の ID、`monthCount`、`millis`、`waitMillis` | 月ごとの件数を表示したとき（一覧の表示は、U5 の `searchOrders` の出来事のまま） |
| `order.bundle-rejected` | 情報（`lock-timeout` は警告） | 担当者の ID、`operation`（`instruction`、`bundle`、`ship`、`could-not-ship`、`count`）、`reason`、`cause`（`lock-timeout` のとき `lock`、`connection`、`gate`、`deadlock`）、`waitedMillis`、`failedOrderCount`（できなかった受注の数。`transition-not-allowed`、`changed-by-other`、`materials-not-available` のとき）、`shortItemCount`（足りない単品の数。`materials-not-available` のとき）、`detail`（`date-passed`＝出荷日が今日より前で過ぎた。0 時またぎのとき。`not-yet`＝出荷日が今日より後でまだ来ていない。画面を通らない送信など）。`operation` には `summary`（S2 の `readShipmentSummary`。まれ）もある。S2 での打ち切りは `todo.source-failed`（`cause = timeout`）で残り、この出来事ではない | 断ったとき。`reason` は `not-found`、`transition-not-allowed`、`invalid-input`、`materials-not-available`、`changed-by-other`、`lock-timeout` |
| `order.reconciliation-gap` | エラー | 注文番号、ずれの種類（U5 と U6 の種類に、`bundle-record-missing`、`bundle-quantity-mismatch`、`bundle-record-orphan`、`planned-use-left` を足す） | 確認用の命令が、ずれを見つけたとき |

- `order.bundle-rejected` は、U5 の `order.rejected` と U6 の `order.change-rejected` と**同じ形**（`reason`、`cause`、`waitedMillis`）にして、数え方をそろえる（NFR10.32）。名前を分けたのは、U5 の `order.rejected` が得意先の確定、U6 の `order.change-rejected` が変更と取り消しの出来事だから。U5 と U6 の出来事の項目を変えない。
- **S2 の読み込みの失敗**は、要件が書いた `notice.failed` という新しい名前を足さず、**既存の `todo.source-failed`**（`TodayWork` が、知らせの読み込みの失敗で出す。U1 から使っている）に、種類 `shipment-unrecorded` と `shipping-count` を足して使う（ずれの 4。traceability.json）。ほかの知らせは出る（K10）。
- 取引が途中で失敗して戻ったことは、`order.bundle-rejected` ではなく、U1 の失敗の記録（`request.failed`）に、原因の手がかり（例外の種類と起きた場所。値は入れない）と日時を残す（U5 と U6 と同じ）。
- 日付をまたいだ断り（0 時またぎ）は、`reason` が `transition-not-allowed`、`detail` が `date-passed` で、種類として数えられる（NFR10.32）。
- `txMillis`、`waitMillis`、`laneWaitMillis` は、`Ordering` の入口が `System.nanoTime()` の差で測る（U6 の `DeliveryChanges` と同じ作り）。結束の列を取る前から列を取るまでが `laneWaitMillis`、列を取った後、共通の門を通り、取引の中の最初の処理（単品の押さえ）が始まるまでが `waitMillis`、そこから確定を含めて戻るまでが `txMillis`。これが、要件の取引の長さ（NFR1.39、NFR1.40）、門の残り 2 席の取り合い（NFR7.35、NFR7.40）、上限の件数の妥当性（NFR1.40）を、実際の動きから確かめる入口（NFR10.29）。
- 要求の記録（`RequestLog`）の `staffId` は、`ActorLabel` から出る（U5 の設計のまま）。

### 1.1 操作の記録（K3。NFR10.33、NFR4.14）

| 種類 | 内容 | 出すとき |
|---|---|---|
| `order.bundled` | 注文番号。結果の言葉だけ（「結束済みにした」）。担当者は K3 の項目（`staffId`）に、日時は K3 の項目に | 結束の取引の中（結束済みにする受注 1 件ごとに 1 件。戻れば 1 件も残らない） |
| `order.shipped` | 注文番号。「出荷済みにした」 | 出荷の取引の中（受注 1 件ごとに 1 件） |
| `order.could-not-ship` | 注文番号。「出荷できずにした」 | 出荷できずの取引の中 |

3 つとも、`StaffWebConfiguration` の `registerOperationKind`（U6 が `order.cancelled` を足した場所と同じ）の登録に足す。ラベルは、「結束済みに記録」「出荷済みに記録」「出荷できずに記録」。登録した種類の名前は、動作の記録の出来事の名前と別（`order.bundled` と `order.bundle-completed` を取り違えない）。S11（操作の記録の画面）の種類と担当者の絞り込みに出る。個人情報は入れない（`personalContent` を使わない）。直す操作は作らないので、記録は増えるだけ（BR44.2）。

### 1.2 数えるもの

U1 の「見る数」の表（`docs/operations.md`）に、次を足す。

| 数 | 出どころ | 目安 |
|---|---|---|
| 結束の時間と規模 | `order.bundle-completed` の `millis`、`txMillis`、`orderCount`、`lockedItemCount` | `txMillis` が `orderCount` に比べて要件の式（`F + n × c`）を大きく超える、`txMillis` の 95% が 1.5 秒を超える（件数の上限を下げる合図。NFR1.40）。`laneWaitMillis` が 2 秒を超える（結束が詰まる） |
| 門の待ち | `order.bundle-completed`、`order.ship-completed`、`order.could-not-ship-completed` の `waitMillis` | 1 秒を超える（`lock-timeout` の前触れ。共通の門の残り 2 席と `StaffReadGate` の取り合いの徴候） |
| 指示の表示の時間 | `order.bundling-instruction-read` の `millis`、`waitMillis` | `millis` の 95% が 2 秒を超える、`waitMillis` が 1 秒を超える（暦の門と `StaffReadGate` の混み） |
| `lock-timeout` | `order.bundle-rejected` の `cause` ごとの件数 | 通常の場合は 0 件。`gate` が出たら、席の配分を見直す（reliability-design.md の 5、6） |
| 断りの内訳 | `order.bundle-rejected` の `reason`、`detail` ごとの件数 | `materials-not-available` が多いとき、材料の不足が続いている。`date-passed` が出たら、0 時をまたぐ作業の徴候。`not-yet` が出たら、画面を通らない送信（画面の不具合または不正な呼び出し）の徴候 |
| 結束、出荷、出荷できずの回数 | 各 `*-completed` の日ごとの件数 | 結束 1 日 10 回前後、出荷できず 1 日 5 回前後（NFR7.40 の仮置き）を大きく超えるとき、事業責任者に確かめる |
| 出荷できずの月ごとの件数 | `order.could-not-ship-counted` と画面 | 事業の目標（0 件に近づける）の数。増える月があれば、事業責任者へ |

## 2 動いているかの確かめ（NFR10.34）

U7 は表を足さないので、`HealthProbe`（U1 の入口「データを読み書きできるか」）は変えない。U5 の受注の表と U6 の履歴の表の読み取りが、そのまま結束と出荷の表（受注、入荷分、在庫の増減）をカバーする。V7 の索引の欠落（V7 を適用していない）は、`SeventhMigrationTest` と実行の計画のテストが見つける（`HealthProbe` では見ない）。

## 3 ずれの確認（NFR10.34）

U5 の確認用の命令 `check-orders`（`CheckOrders`）に、reliability-design.md の 11 の 4 つの確認を足す。`Ordering.bundlingGaps()` を呼ぶ（U6 の `deliveryChangeGaps()` と同じ作り。`cli` から）。ずれは 0 であるべきで、0 でないときは、`order.reconciliation-gap` をエラーとして記録し、命令の終了の状態を失敗にする（U5 と U6 と同じ）。確認用の番号（`CHECK-`）は除く（U5 の実コードのとおり）。結束と出荷と出荷できずの後に、ずれを作るテスト（結束の行を消す、本数を変える、使用予定を残す、結束の行の受注番号を結束済みでない受注に変える）で確かめる。

## 4 画面と経路（NFR11.15、NFR11.16、NFR12.8）

画面の経路と中身は、security-design.md の 5 の表のとおり。S2 に足す 2 つは、K10 の仕組みで、既存の知らせの表示に加わる。

| 画面 | 中身 |
|---|---|
| S7 結束指示 | 出荷日の選択（今日が初期値）、商品ごとの作る数、単品ごとの合計、今日のとき入荷分の割り当て、足りる受注と足りない受注（足りない単品と本数）、受注の選択、結束のボタン、出荷できずへの導線。「出荷する」「出荷できずの件数」への並びのリンク |
| 「出荷する」の区切り | 結束済みの受注（注文番号の順に 100 件ずつ）、届け先の氏名、住所、電話番号、メッセージ、受注の選択、出荷のボタン |
| 出荷できずの確かめの画面 | 注文番号、届け先、確定のボタン、戻るリンク |
| 月ごとの件数 | 月、件数（0 件を含む）。月のリンクが一覧へ |
| S2 の知らせ | 「対応が必要」に、出荷の記録がない受注（注文番号、出荷日、S6 へのリンク。10 件まで、総数）。「今日の予定」に、「結束と出荷  n件」（リンクは今日を選んだ S7） |

- **確かめの画面は、小窓でなく独立した画面にする**（要件 NFR11.16 の「小窓は閉じ込められ、Esc で閉じる」からのずれの 5。traceability.json）。理由: 画面は JavaScript を使わない（U1 から U6 の決まり）。小窓（`<dialog>`）の開閉と Esc、閉じ込めは JavaScript が要る。U6 の取り消しの確かめも、独立した画面にした。**代わりの守り**: 確かめの画面は、最初のフォーカスを「戻る」のリンクに置き、確定のボタンは Tab で 1 つ進んだところに置く（押し間違えを防ぐ）。Esc では閉じない（ブラウザの戻るで戻れる）。
- **キーボードの流れ（NFR11.16）**: 指示を開く（出荷日の欄で Enter）、受注を選ぶ（チェックボックス。「全部選ぶ」「解く」のボタン）、結束を確定する（ボタン）、結果の `status` へ、次に「出荷する」のリンクへ移る、受注を選ぶ、出荷を確定する、出荷できずは、受注の行の「出荷できずにする」のリンクで確かめの画面へ、確定する。操作は、Tab と Enter、Space だけで終わる。上限（1 か所の定数。測るまで 100）を超える選択は、確定のボタンを押せない状態（`disabled`。理由を文字で示す）にする。JavaScript を使わない代わりに、サーバー側の確かめ（`invalid-input`）が必ず働く（security-design.md の 3）。
- **文字と記号で状態を示す（NFR11.15）**: 結果（結束できます、材料が足りません、結束した、出荷した、出荷できずにした、先に変わっています）は、色だけに頼らず、文字と記号を付ける。`status` の役割で読み上げられる。足りない受注と理由は、受注ごとに示し、誤りは項目のそばに示す。選んだ内容は、断られた後も残る（受注の選択を、隠しの項目と画面の状態で戻す）。出荷の区切りの届け先とメッセージは、受注ごとのまとまり（見出し、定義の並び）で、読み上げで順に読める。S2 の知らせは、U3 から U5 の知らせと同じ形で、見出しと件数を読み上げる。自動の検査（axe）で違反が 0 件。
- **画面の幅（NFR12.8）**: S7 の画面の幅 1280、1024、768 で、横にはみ出さず読める。1,024 以上は、一覧と内容を上下に並べる。768 でも、受注の選択、結束、出荷が使える（作業場でタブレットを使う想定。設計者の仮置き）。表は、幅が狭いとき、行の中で折り返す。確かめは、U5 と U6 の S6 の幅のテストに足す（画面の幅ごとの画像の確認）。
- 画面の応答は、`Cache-Control: no-store`（`EntryFilter` が付ける）。

## 5 時刻と文言（NFR15.8）

- 日付は日本時間。今日は `BusinessCalendar.today()`。出荷済みにした日と出荷できずにした日は、`changeStatus` が書く日本時間の今日。在庫の増減の業務の日付も、取引の中の日本時間の今日。月ごとの件数の月の境目は、日本時間の日付で決まる。
- 日付の境目（23:59 に指示を開いて 00:00 に結束）は、`transition-not-allowed`（`detail = date-passed`）で断り、「出荷日を過ぎたため、結束済みにできません。出荷できずにする、届け日を変える、取り消すのどれかを選んでください。」と示す（機能設計のとおり）。選んだ内容は残さず、指示を読み直す。出荷日が今日より後の受注（`detail = not-yet`）は「出荷日が来ていないため、結束済みにできません。出荷日の当日に結束してください。」と分けて示す。選ばなかった受付済みの受注が境目で増えた場合は、再試行できる拒み（`changed-by-other`。「受付済みの受注が増えました。指示を読み直して、もう一度お試しください。」）。reliability-design.md の 2.2 と 8。
- 文言は、日本語に統一する（U1 から U6 と同じ。`messages` の場所にまとめる）。拒みの文言は、reliability-design.md の 7 の表。
- 出荷できずの確定の後の案内: 「得意先への連絡が必要です」（案内だけ。送信しない。BR42.2）。結束の完了: 「n 件を結束済みにしました」。出荷の完了: 「n 件を出荷済みにしました」。受付済みを出荷しようとしたとき: 「先に結束してください」。
