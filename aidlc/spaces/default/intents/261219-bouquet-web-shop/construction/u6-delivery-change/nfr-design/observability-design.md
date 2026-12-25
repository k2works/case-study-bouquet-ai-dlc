# U6 の見守りと使いやすさの設計

もと: `nfr-requirements/observability-requirements.md`、U1 の見守りの設計（`RequestLog`、`OperationalLogFormat`、`HealthProbe`）、U5 の `nfr-design/observability-design.md`、`security-design.md`（記録に出さないもの）。

## 1 記録（NFR10.24 から NFR10.26）

動作の記録は、U1 の形（1 行、`event`、キーと値）を使う。入れる項目は、出来事ごとの許す一覧だけ（個人情報を入れる場所を作らない。NFR4.13）。得意先の氏名、届け先、電話番号、メッセージは、どの出来事にも入れない。**動作の記録の出来事の名前と、操作の記録（K3）の種類の名前は、取り違えないよう、別にする**。

| 出来事 | 水準 | 入れる項目 | 出すとき |
|---|---|---|---|
| `order.delivery-change-checked` | 情報（3 秒を超えたら警告） | 注文番号、担当者の ID、`outcome`（`changeable`、`not-changeable`、`out-of-range`、`same-date`、`not-accepted` のどれか）、`nearCount`（近い日の数。0 から 3）、`millis`（答えまで）、`waitMillis`（暦の門の待ち） | 可否の調べに答えたとき |
| `order.delivery-changed` | 情報（2 秒を超えたら警告） | 注文番号、担当者の ID、`millis`（答えまで）、`waitMillis`（共通の門、接続の待ちの合計）、`txMillis`（最初の単品の押さえから確定まで） | 届け日を変えたとき |
| `order.cancel-completed` | 情報（2 秒を超えたら警告） | 同上 | 取り消したとき |
| `order.change-rejected` | 情報（`lock-timeout` は警告） | 注文番号（ないときは省く）、担当者の ID、`operation`（`check`、`suggest`、`change-delivery`、`cancel`）、`reason`、`cause`（`lock-timeout` のとき `lock`、`connection`、`gate`、`deadlock`）、`waitedMillis` | 断ったとき。`reason` は `not-found`、`transition-not-allowed`、`out-of-range`、`invalid-input`、`materials-not-available`、`changed-by-other`、`lock-timeout` |
| `order.reconciliation-gap` | エラー | 注文番号、ずれの種類（U5 の種類に、`history-mismatch`、`history-chain-broken` を足す） | 確認用の命令が、ずれを見つけたとき |

- `order.change-rejected` は、U5 の `order.rejected` と**同じ形**（`reason`、`cause`、`waitedMillis`）にして、数え方をそろえる（NFR10.26）。名前を分けたのは、U5 の `order.rejected` が得意先の確定の出来事で、項目に得意先の番号を持つため。U5 の出来事の項目を変えない。
- 取引が途中で失敗して戻ったことは、`order.change-rejected` ではなく、U1 の失敗の記録（`request.failed`）に、原因の手がかり（例外の種類と起きた場所。値は入れない）と日時を残す（U5 と同じ）。
- `txMillis` と `waitMillis` は、`Ordering` の変更と取り消しの入口が、`System.nanoTime()` の差で測る（U5 の `OrderConfirmation` と同じ作り）。`runChangingStock` を呼ぶ前から、取引の中の最初の処理（単品の押さえ）が始まるまでが `waitMillis`。そこから、確定を含めて戻るまでが `txMillis`。これが、要件の 0.5 秒と、共通の門の残り 2 席の取り合い（NFR7.30）の、実際の動きから確かめる入口（NFR10.24）。
- 可否の調べの `millis` は、要求を受けてから、近い日の計算を含めて答えるまで（NFR1.31、NFR1.32 を、実際の動きから確かめる。NFR10.25）。
- 要求の記録（`RequestLog`）の `staffId` は、`ActorLabel` から出る（U5 の設計のまま）。

### 1.1 操作の記録（K3。NFR10.24、NFR4.13）

| 種類 | 内容 | 出すとき |
|---|---|---|
| `order.delivery-date-changed` | 注文番号、前の届け日、後の届け日。担当者はK3 の項目（`staffId`）に、日時は K3 の項目に | 届け日の変更の取引の中（変更の確定と同じ取引。戻れば残らない） |
| `order.cancelled` | 注文番号。理由は残さない | 取り消しの取引の中 |

`order.delivery-date-changed`、`order.cancelled` は、`OperationLog` の許す種類の登録に足す（U5 が `customer.temporary-password-issued` を足した場所と同じ。登録した種類の名前は、動作の記録の出来事の名前と別。`order.cancelled` と `order.cancel-completed` を取り違えない）。S11（操作の記録の画面）の種類の絞り込みに、2 つの種類が出る。

### 1.2 数えるもの

U1 の「見る数」の表（`docs/operations.md`）に、次を足す。

| 数 | 出どころ | 目安 |
|---|---|---|
| 変更の時間 | `order.delivery-changed` の `millis`、`txMillis`、`waitMillis` | `txMillis` の平均が 0.1 秒を超える、`waitMillis` が 1 秒を超える（`lock-timeout` の前触れ。共通の門の残り 2 席の取り合いの徴候） |
| 可否の調べの時間 | `order.delivery-change-checked` の `millis`、`waitMillis` | `millis` の 95% が 2 秒を超える、`waitMillis` が 1 秒を超える（暦の門の混み） |
| `lock-timeout` | `order.change-rejected` の `cause` ごとの件数 | 通常の場合は 0 件。`gate` が出たら、席の配分を見直す（reliability-design.md の 3、4） |
| 変更の回数 | `order.delivery-changed` の日ごとの件数 | 1 日 10 件前後（NFR2.19 の仮置き）を大きく超えるとき、事業責任者に確かめる |
| 断りの内訳 | `order.change-rejected` の `reason` ごとの件数 | `materials-not-available` が多いとき、材料の不足が続いている |

## 2 動いているかの確かめ（NFR10.27）

U1 の入口「データを読み書きできるか」（`HealthProbe`）に、履歴の表の読み取り（`SELECT 1 FROM order_delivery_change LIMIT 1`）を足す（U5 が受注の表を足した続き）。読めなければ、ほかと同じ失敗の答えを返す。表を壊した（V6 を適用していない、権限が欠けた）ときに落ちることを、テストで確かめる。

## 3 ずれの確認（NFR10.28）

U5 の確認用の命令 `check-orders`（`CheckOrders`）に、reliability-design.md の 8 の 2 つの確認を足す。ずれは 0 であるべきで、0 でないときは、`order.reconciliation-gap` をエラーとして記録し、命令の終了の状態を失敗にする（U5 と同じ）。変更と取り消しの後にずれを作るテスト（使用予定を残す、出荷日を替えない、履歴の最新を受注の届け日と違えるなど）で確かめる。

## 4 画面と経路（NFR11.13、NFR11.14、NFR12.7）

| 画面 | 経路 | 中身 |
|---|---|---|
| S6 受注の画面（U5 に足す） | `GET /orders/{orderNumber}`（`newDate` は省略できる） | 今の受注の内容、新しい届け日の入力と「調べる」、調べた結果（可否、足りない単品、日付、本数、近い日の 3 つのボタン）、確定のボタン、取り消しへの導線、変更の履歴（新しい順。前の日、後の日、担当者、日時） |
| 変更の確定 | `POST /orders/{orderNumber}/delivery-date`（`version`、`newDate`、`_csrf`） | 成功したら、`/orders/{orderNumber}?changed=true` へ。失敗は同じ画面で返す |
| 取り消しの確かめ | `GET /orders/{orderNumber}/cancel` | 注文番号と得意先の氏名、取り消しの確定のボタン。何も変えない |
| 取り消しの確定 | `POST /orders/{orderNumber}/cancel`（`version`、`_csrf`） | 成功したら、`/orders/{orderNumber}?cancelled=true` へ |

- すべて、社内の鎖の下（`staffweb`）。得意先の画面（`customerweb`）に足すものはない。
- **キーボードの流れ（NFR11.13）**: 日付の欄にいて、Enter で調べる（欄と「調べる」は 1 つのフォーム。GET）。結果の後、Tab の順は、確定のボタン、近い日のボタン（近い順）の順。近い日のボタンは、押すとその日で調べ直す（`newDate` を替えた GET へのリンク）。確定は、調べた版と日付を隠しの項目で送る。文字と記号で状態を示し、色だけに頼らない（NFR11.14）。画面は、JavaScript を使わない。
- **画面の幅（NFR12.7）**: S6 の画面の幅 1280、1024、768 で、日付の欄、結果、確定のボタン、履歴の表が、横にはみ出さず読める。履歴は、幅が狭いときは、行の中で折り返す。確かめは、U5 の S6 の幅のテストに足す（画面の幅ごとの画像の確認）。
- 結果の画面は、`Cache-Control: no-store`（`EntryFilter` が付ける）。

## 5 時刻と文言（NFR15.7）

- 日付は日本時間。範囲の「今日」は `BusinessCalendar.today()`。履歴の日時（`changed_at`）は日本時間の日時で示す（保存は `timestamptz`）。
- 日付の境目（23:59 に調べて 00:00 に確定）は、範囲の外として断り、「受付できる範囲が変わりました。日付を調べ直してください。」と示す（`out-of-range` の文言と同じ。日付の欄を残す）。reliability-design.md の 6。
- 文言は、日本語に統一する（U1 から U5 と同じ。`messages` の場所にまとめる）。拒みの文言は、reliability-design.md の 5 の表。
