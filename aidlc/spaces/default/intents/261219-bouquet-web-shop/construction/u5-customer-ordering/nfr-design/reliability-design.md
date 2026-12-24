# U5 の信頼性と正しさの設計

もと: `nfr-requirements/reliability-requirements.md`、`functional-design/functional-spec.md`、`rules.md`（BR29 から BR35）、U1 から U4 の実コード（`Transactions`、`ConcurrencyLimit`、`ConnectionPools`、`CatalogStore`、`Passwords`、`Accounts`）、U4 の `reliability-design.md`。

測っていない数は「未測定の見積もり」と書く。確かめる時は、Code Generation の測定と Build and Test。

## 1 実コードで確かめた前提

| 前提 | 実物 | この設計への効き方 |
|---|---|---|
| 同時の門 | `Transactions.runChangingStock` が、取引を始める前に `ConcurrencyLimit(8, 5 秒)` を通る。公平な順番。入れ子は加わるだけ | 確定はこれで始める。門の席は、押さえを待つ間も持ち続ける |
| 接続 | `ConnectionPools.main`: 20 本、接続待ち 5 秒、`lock_timeout` 5 秒、`statement_timeout` 10 秒、`idle_in_transaction_session_timeout` 30 秒 | 変えない。書き込みは門で 8 件に絞られる |
| 取引の水準 | `runInOneTransaction` は READ COMMITTED（既定）。`readAtOnePoint` は REPEATABLE READ の読み取り専用。`readWithin` は取引の外だけ | 確定の確かめ直しは READ COMMITTED に頼る（NFR7.16）。暦と案内は `readWithin` |
| 単品の押さえ | `Catalog.lockItems(codes)` は、コードの順に `FOR UPDATE`。ないコードは含めない | そのまま使う |
| 商品の押さえ | `CatalogStore.lockProduct` は `FOR UPDATE` だけで、部品の外へ出ていない（U2 の内部） | K4 に、mode つきの入口を足す（3 の「K4 の変更」） |
| 使われた印 | `markUsed(kind, code)` は、その種類の行だけを `AND NOT is_used` の条件で更新する。何度でも同じ | U5 は商品と単品に付ける。仕入先には付けない（仕入先の行を押さえず、U2 の仕入先から先の順と逆にならない） |
| 使用予定 | `planned_use` は `UNIQUE (order_number, item_code)`。K5 の `putPlannedUses` が書く | `reserveUses` が、判定の後にこれを呼ぶ |
| ログインの状態の表 | `login_session` に `account_kind IN ('staff', 'customer')` がすでにある | U5 は使わない（理由は `security-design.md` の 2） |
| 失敗の取引の扱い | 結果が完了でなければ `setRollbackOnly`。例外は戻る | 材料不足は `Result.refused` で、全部が戻る |

## 2 確定の取引の作り（NFR7.15、NFR7.16、NFR7.17）

### 2.1 順番（取引の外と中）

```mermaid
sequenceDiagram
    participant B as ブラウザ
    participant W as CustomerWeb
    participant O as Ordering
    participant G as 確定の門（6 席）
    participant T as runChangingStock（門 8 席）
    participant C as Catalog
    participant S as StockPlanning
    participant D as PostgreSQL
    B->>W: POST confirm（送信ごとの番号、入力、合言葉）
    W->>W: ログインの確かめ、入力の確かめ（保存を知らない計算）
    W->>O: confirm
    O->>D: 同じ送信の番号の受注があるか読む（取引の外）
    O->>D: 重複でなければ、下書きを上書き（短い取引。入力を失わないため）
    O->>C: 商品と構成を読む（取引の外）
    O->>G: 席を取る（最大 5 秒）
    G->>T: 取引を始める（門の空きを最大 5 秒）
    T->>D: ① 得意先を更新で押さえる
    T->>D: ② 同じ送信の番号を読み直す
    T->>C: ③ 単品をコードの順に押さえる
    T->>C: ④ 商品を押さえる（使われた印があれば共有）
    T->>D: ⑤ 注文番号を取る（連番。押さえなし）
    T->>S: ⑥ reserveUses（判定と使用予定）
    T->>D: ⑦ 受注と材料の写しを入れる
    T->>C: ⑧ 使われた印を付ける
    T->>D: ⑨ 下書きを消す
    T-->>O: 確定（または断り）
    O->>G: 席を返す
    O-->>W: 結果（断りなら、取引の外で近い日を計算）
    W-->>B: 完了、または入力を残した案内
```

<!-- Text fallback: 画面は入力と合言葉を確かめ、Ordering の confirm を呼ぶ。Ordering は、下書きの上書きと、同じ送信の番号の読み取りと、商品の読み取りを取引の外で済ませ、確定の門の席を取ってから、runChangingStock の取引を始める。取引の中は、得意先、同じ送信の番号の読み直し、単品、商品、注文番号の連番、reserveUses、受注と材料の写し、使われた印、下書きの削除の順。終わったら席を返し、断りなら取引の外で近い日を計算する。 -->

### 2.2 手順の表

| 段 | 内容 | 押さえと門 | 失敗のとき |
|---|---|---|---|
| 0 | 画面が、ログインの確かめ（K2）、合言葉、入力の確かめ（計算の部品）を済ませる。ここまでは接続も門も持たない | なし | 入力の誤りは項目のそばに示し、入力は残る |
| 1 | 同じ送信の番号の受注を読む（取引の外）。同じ得意先のものなら、内容を比べ、同じなら 1 回目の結果を返して終わる（`duplicate-submission`。下書きは書かない）。中身が違う、またはほかの得意先のものなら `invalid-input` で、中身は返さない（NFR3.26） | なし | 商品の停止や日付が変わった後の再送も、ここで 1 回目の結果になる |
| 2 | 重複でなければ、下書きを、送られた入力で上書きする（1 文の upsert、短い取引。門の外）。どの失敗でも入力が残る土台（NFR7.23） | 下書きの行の更新（一瞬） | 保存場所の失敗は、失敗の画面（この要求は確定に進まない） |
| 3 | 商品と構成、価格、届け日の範囲を読んで確かめる（取引の外）。押さえる単品の集まり（コードの昇順、重複なし）を知る | なし | 商品の停止、届け日の範囲外は、入力を残して、その点だけ示す |
| 4 | 確定の門（`OrderGate`。6 席、空きを待つのは 5 秒）の席を取る | 門 1 席 | 待ちきれなければ `lock-timeout`（原因 gate）。何も始めていない |
| 5 | `runChangingStock(Actor.customer(得意先の番号), …)` で取引を始める（共通の門の空きを待つのは最大 5 秒） | 共通の門 1 席、接続 1 本 | 待ちきれなければ `BusyException` を `lock-timeout`（原因 gate）にする |
| ① | 得意先の行を `FOR UPDATE` で押さえ、使える得意先であることを確かめる（K2 の `requireActiveCustomer`。更新の押さえつきの形を足す）。同じ得意先の確定、パスワード変更、停止、個人情報の消去は、ここで順番になる（BR31.2、BR35.1） | 得意先（更新） | 停止か消去なら、確定せず、ログインを終える |
| ② | 同じ送信の番号の受注を読み直す。READ COMMITTED なので、先の確定の結果が見える。あれば 1 回目の結果を返し、判定に進まない（NFR7.16）。同時に届いた重複が、段 2 で作り直した下書きは、**下書きの内容が 1 回目の受注の内容と同じときに限り**、この取引の中で消す（確定済みの届け先が、次の注文の画面に残らないため。違う内容の下書きは、別のタブの新しい入力として残す） | 下書きの行 | — |
| ③ | `Catalog.lockItems(コードの昇順)`。段 3 で知った集まりと、押さえた単品が一致することを確かめる | 単品（更新、コードの順） | 単品が停止していれば、その点だけ示して戻す |
| ④ | `Catalog.lockProduct(商品, mode)`（K4 の変更。3 参照）。使われた印がある商品は共有、まだなら更新。構成を読み直し、段 3 の集まりと違えば、全部戻して「構成が変わりました」とし、取引の外から 1 回だけやり直す | 商品（共有または更新） | 商品の停止、構成の変化は、入力を残して示す |
| ⑤ | 注文番号を `nextval('order_number_seq')` で取る（押さえなし。取引が戻っても戻らない） | なし | 上限（999999）を超えると、データベースが断る。「注文番号が上限に達しました。」（NFR7.20） |
| ⑥ | K7 の `reserveUses(注文番号, 出荷日, 構成)`。判定を、単品を押さえたまま行い、受けられなければ `materials-not-available` で全部戻す。受けられれば、K5 の `putPlannedUses` が使用予定を置く | 単品（⓷で押さえ済み） | 全部戻す。連番は戻らず欠番になる |
| ⑦ | 受注と材料の写しを入れる。送信ごとの番号の一意の索引の違反は、取引ごと戻し、取引の外で 1 回目の結果を読み直す（同じ得意先のもの）。別の得意先のものなら `invalid-input` | 受注の行（新しい行） | — |
| ⑧ | 商品と、構成のすべての単品に使われた印を付ける（`markUsed`。すでに付いていれば何もしない）。仕入先には付けない | すでに押さえた行 | — |
| ⑨ | その得意先の下書きを消す | 下書きの行 | — |
| 6 | 確定する。席（共通の門、確定の門）を返す。取引の外で、結果を整える | — | — |
| 7 | 断り（`materials-not-available`）なら、取引の外で `judgeShipDates` を読み取りで計算し、選べる届け日を近い順に 3 つまで示す（BR31.4）。この間、門の席も押さえも持たない（NFR1.26） | なし | 計算が失敗しても、断りの案内は出す（日付の案内だけが欠ける） |

押さえる順は、**得意先、単品（コードの順）、商品、受注**で、U2（仕入先、単品、商品）、U3（単品）、U4（単品、発注、数え場所）、U6 と U7（単品、受注）と、向きが同じである。受注の行は、確定では新しく入れる行なので、ほかの操作は待たない。U5 の確定は、仕入先と、U4 の発注と数え場所を押さえない。得意先を最初に押さえるのは U5 の確定だけで、ほかの単位の操作は、得意先の行を、単品より後に押さえない（K9 の停止と消去は、U8 が、受注の確認の取引の中ではなく、その前に単独で行う。U8 の引き継ぎ）。そのため、輪はできない。

### 2.3 同時の確定の扱い（NFR7.16、NFR7.17）

| 場面 | 結果 | 根拠の段 |
|---|---|---|
| 同じ得意先、同じ番号の 50 通 | 先の 1 通が確定。後の 49 通は、段 2 の読み取りか段 ② で 1 回目の結果を返す。受注と使用予定は 1 組だけ。判定に進まないので、最後の 1 個分でも「受けられない」と案内しない | ①②、一意の索引 |
| 同じ得意先、別の番号の 2 通（最後の 1 個分） | ①で順番になる。先が成功、後は⑥で `materials-not-available` | ①⑥ |
| 別の得意先 50 人、最後の 1 個分 | ③で単品を押さえる順番になる。先の 1 人が成功、残りは⑥の判定で断られ、入力を残して近い日を示される。順に行った件数と同じ | ③⑥ |
| 使われた印のない商品への、同時の初めての確定 | ④の更新の押さえで順番になる。2 件目以降は共有に切り替わらないので、1 件ずつ。初めの 1 回だけ | ④ |
| 確定の途中で U2 が商品を変える | U2 は、単品、商品の順で押さえる。確定の④が先なら U2 が待ち、U2 が先なら確定は④で待ち、構成が変わっていれば戻して 1 回だけやり直す | ④ |
| 確定の途中で得意先が停止される | 停止は得意先の行を更新で押さえるので、確定の後になる。確定は①で停止を確かめて進み、停止の処理は、確定の取引が終わるまで待つ（U8 の「出荷前の受注の確認」に取りこぼしが出ない） | ① |

READ COMMITTED で足りる理由: 判定に使う単品の状態は③の押さえの後に読み、同じ単品を使う確定は、押さえで順番になる。得意先の行を押さえた後の読み取りは、先の確定の結果を見る（PostgreSQL は、行の押さえを待った後の文で、最新の確定の内容を読む）。分離の水準を上げると、後の確定が「読み取りの時点の不整合」で失敗しうるので、上げるときは②の確かめ直しを見直す。

### 2.4 失敗のテスト（NFR7.15）

確定の取引の⑥、⑦、⑧、⑨の各段で失敗を差し込み（テスト用の差し込み口を、K5 と K4 の呼び出しと表の書き込みに置く。製品の経路には入れない）、受注、材料の写し、使用予定、使われた印、下書きがすべて前のままであることを確かめる。連番は進んでよい。

## 3 契約の足し（K1、K4、K9。NFR7.18、NFR5.10）

U5 は、完了済みの U1（K1）と U2（K4、K9 の持ち主）に、次の足しを必要とする。Code Generation の最初の手順は、この 3 つである。種類は、(a) 契約への足し（K1 の `Actor.customer`、K4 の `lockProduct`）と、(b) 契約にある入口の、得意先の分の実装と、挙動の書き足し（K9。名前と入力は変えない）に分かれる。

| 変更 | 内容 | 手順 |
|---|---|---|
| K1 `Actor.customer(customerId)` | `shared.Actor` に、`Kind.CUSTOMER`（すでにある）の `Actor` を作る入口を足す（今は `staff` と `system` だけ）。確定の `runChangingStock` と、K9 の呼び出しが、操作する人として使う。`isStaff()` は偽のまま | (0) `contract-summary.md` の K1 に `added_by: U5` で書き、`Actor` の小さなテストを足す |
| K4 `lockProduct(productCode, mode)` | 入力は商品コードと mode（`SHARED` または `UPDATE`）。出力は `getProducts` と同じ形に `isUsed` を足したもの。mode が `SHARED` のとき `FOR SHARE`、`UPDATE` のとき `FOR UPDATE`。商品がなければ空。U2 の内部の `CatalogStore.lockProduct`（更新だけ）は、この入口の `UPDATE` に置き換え、U2 の `changeProduct` は同じ入口を使う。実行時に確かめるのは、取引の中であること（`TransactionSynchronizationManager.isActualTransactionActive`）だけにする（どの単品を押さえたかを覚える場所は作らない）。単品、商品の順は、`OrderConfirmation` の呼び出しの順のテスト（取引の中の問い合わせの注釈 `catalog.lockItem`、`catalog.lockProduct` の並びを記録して比べる）で守る | (1) `contract-summary.md` の K4 に `added_by: U5` で書く。(2) U2 の既存のテストを先に動かして通す。(3) K4 の呼び出しのテストを書き、実装する |
| K9 `issueTemporaryPassword`（`accountKind` が customer の分）| 契約には、`accountKind` に customer がすでにあり、得意先の分は U5 が実装する（K9 の「得意先は U5」）。名前と入力は変えない（得意先の番号と、S9 が渡した得意先の `version`）。出力は仮のパスワード、期限。契約の挙動の欄に、「customer のとき、その得意先のログインの状態をすべて終え、ログインの試行の行を消す。同じ取引で行う」を `added_by: U5` で書き足す（NFR5.10）。U2 の担当者の分（`reissueAdminPassword`）は変えない | U2 の担当者の分のテストが通ることを確かめる。U2 の契約とコードを読み、担当者の分と得意先の分の挙動が食い違わないことを確かめる（技術の確認） |

U2 の `changeProduct` が単品、商品の順であること、K4 の `markUsed` が、その種類の行だけを更新することは、実コードで確かめた。U2 の仕入先の停止が、仕入先の行から先に単品の行を押さえる経路があるかは、Code Generation で U2 の実装を読んで確かめる未決の点（U4 と同じ）。U5 の確定は仕入先を押さえないので、輪にはならない。

## 4 待ちの上限、門、接続（NFR7.19）

| 設定 | 値 | 持ち主 | 備考 |
|---|---|---|---|
| 共通の門 | 同時 8 件、空きを待つのは 5 秒 | U1（`Transactions`） | 変えない。U3、U4 の書き込みと確定が通る |
| 確定の門（`OrderGate`） | **6 席**、空きを待つのは 5 秒（`ConcurrencyLimit(6, 5 秒)`） | U5（`ordering`） | 共通の門の席の 8 のうち、確定が持てるのは 6 まで。U3、U4 の変更に、常に 2 席を残す。確定の取引は、必ずこの席を取ってから、`runChangingStock` で始める（ArchUnit） |
| ロックの待ち | 5 秒 | U1 の接続の初期設定のまま | U5 は設定しない |
| 取引の文の時間切れ | 10 秒 | U1 のまま | 取引の中の 1 文の上限 |
| 接続の数と待ち | 20 本、5 秒 | U1 のまま | 書き込みは共通の門で 8 本まで。残りの 12 本を、暦、履歴、ログイン、下書きの読み書きが使う |
| 暦の計算の同時の数 | 6（`CalendarGate`）、空きを待つのは 3 秒 | U5 | 暦と案内の読み取りが、接続を使い切らないため（`performance-design.md`） |
| パスワードの確かめの同時の数 | 枠を 2 つに分ける。得意先は初めは 6、測定に合格したら `min(コア数, 8)`（確かめの間、接続も門も持たない）。担当者は 2（U2 の枠 4 から下げる。確かめの間に接続を持つため、最大 2 本に抑える）。空きを待つのは、どちらも 5 秒 | U2 の `Passwords` の枠（4）を、担当者の枠 2 に直し、得意先の枠 6 を足す（`security-design.md` の 3） | 確かめの間、接続も門も持たない（`security-design.md`） |

確定の門を足す理由: 押さえを待つ確定も、共通の門の席を持ち続ける。同じ単品に確定が集中すると、共通の門の 8 席が確定で埋まり、公平な順番のため、U3 と U4 の変更が、前にいる確定の分だけ待つ。確定の門で 6 席に絞れば、U3、U4 は、2 席に常に入れる。選ばなかった道: (a) 門を足さない（U3 と U4 が、確定の列の後ろに並ぶ。同じ単品の列が 40 件なら 4 秒以上待たされうる）。(b) 共通の門を 8 から増やす（U1 の値で、接続 20 本との配分を崩す。変えない）。

### 4.1 待ちの見積もり（未測定の見積もり）

取引の中の、押さえてから確定までの時間を、典型と上限の 2 つで見積もる。

| 操作 | 典型 | 上限（95%） |
|---|---|---|
| 確定の取引（得意先から確定まで） | 0.08 秒 | 0.5 秒（NFR1.25）。平均 0.1 秒以下（NFR1.25） |
| 断られる確定（⑥の判定で断り、全部戻す） | 0.05 秒 | 0.3 秒 |

| 場面 | 計算 | 判定 |
|---|---|---|
| 別々の単品に 50 人が同時に確定（通常の場合） | 確定の門 6 席で 50 件を処理。1 件 0.1 秒なら 50 × 0.1 ÷ 6 ≒ 0.83 秒で全件終わる。同じ単品の列がないので、押さえの待ちは短い | `lock-timeout` は 0 件。応答の 95% は 2 秒以内に収まる見込み |
| 同じ単品に 50 人が同時に確定（集中の場合） | 同じ単品の押さえで 1 件ずつの順番（1 件 t 秒）。確定の門に入れるのは 6 件。m 番目（m > 6）は、(m − 6) 件が終わるまで確定の門の空きを待つ。待ちは (m − 6) × t 秒。5 秒を超えると `lock-timeout`（原因 gate）。門の中の列のロック待ちは、前の 5 件分で、最大 5 × t 秒で 5 秒に収まる | t = 0.10 秒: 最後（m = 50）の待ちは 44 × 0.10 = 4.4 秒で、0 件。t = 0.12 秒: m = 48 から 50 の 3 件が超え、`lock-timeout` は 3 件（6%）。t = 0.13 秒: m = 45 から 50 の 6 件（12%）で、基準の 5 件（10%）を超える。平均 0.12 秒までが、基準の範囲。測って 0.12 秒を超えるときは、取引の中の時間を縮めるか、待ちの上限を見直す（本人に相談する） |
| 集中の間の、U3 と U4 の変更 | 共通の門の 8 席のうち、確定は 6 席まで。U3、U4 の変更は、残りの 2 席に入る。前に並ぶのは、同じ 2 席の使い手（最大でも 1 件の変更 0.5 秒）だけ | 集中の間も、別の単品の確定と U3、U4 の変更が 5 秒以内に返る（NFR7.19 の基準）。同じ単品の変更（U3、U4）は、単品の押さえで、集中の列と順番になる |
| 門が埋まっていても | 暦、履歴、ログイン、下書きの保存、S6、S9 は、門を通らず、接続の 12 本を使う | 影響を受けない（NFR7.19 の基準） |

6 席という数、0.1 秒と 0.12 秒、0.8 秒は、設計者の見積もりで、測っていない。Code Generation の測定で、典型と上限を測り、合わなければ席の数と待ちの上限を直す。共通の門の数（8）、待ち（5 秒）、接続の数（20）は U1 の値で、U5 の都合では変えない。

### 4.2 `lock-timeout` の返し方

ロック（`55P03`）、接続、共通の門または確定の門（`BusyException`）の待ちきれ、行き詰まり（`40P01`）は、取引ごと戻し、同じ形の再試行できる失敗にする。

- 種類は `lock-timeout`、原因は `lock`、`connection`、`gate`、`deadlock` のどれか。待った時間（ミリ秒）つき。
- 画面は、「混み合っています。もう一度お試しください。」と示し、入力を残して、同じ送信の番号で、もう一度確定できるようにする。段 1 で下書きに入力が入っているので、画面を閉じても残る。
- 1 つの要求は、接続を 1 本だけ持つ。取引の中で別の接続を取らない。
- 行き詰まりは、順を守れば起きない。起きたら同じく戻して記録し、原因の手がかりを残す。

## 5 注文番号の数え場所（NFR7.20）

| 項目 | 設計 |
|---|---|
| 実体 | データベースの連番 `order_number_seq`（`AS bigint MINVALUE 1 MAXVALUE 999999 START 1 NO CYCLE`）。取引に縛られず進み、押さえを持たない（NFR2.16）。取り消しても戻さない（戻らない）。欠番が出てよい |
| 取り方 | 確定の取引の中で `SELECT nextval('order_number_seq')`。番号の形は計算の部品が作る（`"O"` と 6 桁の 0 埋め）。取引が戻っても番号は戻らない |
| 上限 | 最大を超えると PostgreSQL が `55000` で断る。確定は戻し、`order-number-exhausted` として「注文番号が上限に達しました。」を示す。エラーとして記録する（NFR10.19） |
| 控えから戻した後 | `advanceOrderNumberTo()`（入力なし、出力は進めた後の値）。受注の表の最大の注文番号（形で絞った後の数）と、連番の今の値（`is_called` が偽なら 0）の大きい方まで、`setval(…, 大きい方, true)` で進める。戻した直後、確定を受け付ける前に、U8 が呼ぶ。進めるだけで、戻さない。連番に `UPDATE` の権限が要る |
| 重ならない範囲 | 戻した後の表に残る受注に対してだけ。控えの後に確定して、戻したことで失われた受注の番号は、戻した後の新しい受注に再び使われうる（未決の問い。事業責任者に確かめる） |
| 90% の警告 | 取った番号が 899999 を超えたら警告を記録する（NFR10.19） |
| 断られた確定でも番号が減る | 番号は⑥の判定より前に取る（BR31.2。`reserveUses` が番号つきで判定するため）。材料不足で断られても、番号が 1 つ欠ける。登録は誰でもでき、確定に回数の制限がないので、1 人が繰り返し送ると、約 100 万回の要求で上限に達しうる。この PC の中だけの間は受け入れる。公開前に見直す一覧に足す（`security-design.md` の 9）。取り方を「判定を先に読み取りで行い、受けられるときだけ番号を取る」順に直す案は、判定が単品の押さえの後でないと確かでないので採らない（判定を 2 回行うことになる） |

## 6 先に変わっていた、版（NFR8.7）

| 対象 | 設計 |
|---|---|
| 受注の状態 | `changeStatus(orderNumber, 版, 新しい状態, …)`。`UPDATE … WHERE order_number = ? AND version = ? AND status = 移れる元の状態`。0 行なら、受注を読み直して、版が違えば `changed-by-other`、状態が移れない元なら `invalid-transition`。状態が `shipped` なら `shipped_on`、`could-not-ship` なら `could_not_ship_on` を、同じ 1 回の更新で書く（表の制約が、状態と日付の組を守る。U4 の入荷の教訓） |
| 仮のパスワードの発行 | S9 が表示のときに読んだ得意先の `version` を渡す。取引の中で行を押さえ、版が違えば断り、先に返した仮のパスワードを使えるまま残す。発行、停止、消去、パスワードの変更は版を進める。ログインの成否は進めない（ログインの試行は別の表。`security-design.md`） |
| 2 人の同時 | 得意先の行の更新の押さえで順番になり、後の人は版が違うので断られる |

## 7 下書きの消し方（NFR7.22、NFR7.23）

| 仕組み | 設計 |
|---|---|
| (1) 読む、保存する、確定するとき、その得意先の分 | 読むときは、`updated_at` が 24 時間（定数 `DraftLimits.LIFETIME`。仮の値）より前なら、無いものとして扱い、その行を消す。保存するとき、確定するときに、期限切れなら消してから書く |
| (2) ログイン、保存、確定のたびの一括 | `SweepThrottle`（最大で 30 秒に 1 回、同時に 1 つ。`Clock` で数える）を通ったときだけ、別の 1 本の実行役（`java.util.concurrent` の単一スレッド。新しい部品ではない）が、`DELETE FROM order_draft WHERE customer_id IN (SELECT customer_id FROM order_draft WHERE updated_at < :期限 ORDER BY updated_at LIMIT 100 FOR UPDATE SKIP LOCKED)` を、短い取引で行う。確定の門と共通の門を通らず、要求の答えを待たせない。同じ機会に、期限切れのログインの状態（60 分）とログインの試行（15 分）も、同じ形で消す（NFR2.17）。**追いつかない場合の扱い**: 1 つの機会では、表ごとに 100 件の削除を、消せた件数が 100 件なら続けて、最大 20 回（表ごとに 2,000 件）まで繰り返す（1 回ごとに別の短い取引）。1 時間に 120 回の機会があれば、表ごとに最大 240,000 件を消せる。それでも、実行役の終わりに、表の行数の見積もり（`pg_class.reltuples`）が、ログインの試行 100,000、ログインの状態 100,000、下書き 10,000 を超えていれば、警告 `sweep.backlog`（表の名前と行数）を残す（`observability-design.md`）。登録のないメールアドレスへの大量の試行は、確かめの枠の限り、1 時間で十万件規模になりうるが、この PC の中だけの間は受け入れる（公開前の見直しの、接続元ごとの回数の制限で防ぐ） |
| (3) U8 の 1 日 1 回の起動 | 入口 `purgeExpiredDrafts()`（入力なし、出力は消した数）。(2) と同じ文で、100 件ずつ、空になるまで繰り返す。U8 の取り込む事項 |
| 個人情報の消去 | 入口 `deleteDraftOfCustomer(customerId)`（U8 が呼ぶ。得意先の行を押さえた取引の中） |

60 分でログインが切れても、確定が失敗しても、商品が停止しても、門の待ちが切れても、下書きは 24 時間残る。商品の停止と届け日の変化は、その点だけを示し、届け先、贈り主、メッセージは消さない（段 1 の上書きは、確かめに通らない値もそのまま残す。ただし電話番号は桁数を確かめず、下書きの表の長さの制約だけを持つ）。

## 8 受注と使用予定のずれ（NFR7.21）

| 項目 | 設計 |
|---|---|
| ずれの定義 | 受付済み（`accepted`）で出荷日が今日以降の受注について、受注ごとの材料の行数と本数の合計が、使用予定の同じ受注番号の行数と本数の合計に一致する。使用予定の受注番号が、受付済みで出荷日が今日以降の受注にない場合も、ずれ。**ただし、注文番号が `CHECK-` で始まる使用予定は、比べる対象から除く**（U1 の確認用のデータ `CheckData` が K5 経由で置くもので、受注に対応しない。判定は `CheckData.isCheckNumber` と同じ。`plannedUseTotals` の中で除く） |
| 確かめる部品 | `Ordering.acceptedTotals(今日)`（受注番号から、行数と本数の合計）と、`StockPlanning.plannedUseTotals(今日)`（同じ形。`CHECK-` を除く）を、命令の部品（`cli`、確認用の命令 `CheckOrders`）が比べる。`ordering` は `planned_use` の表を直接読まない。規模は最大 9,000 件で、1 回の読み取りで足りる |
| 出す | ずれた受注番号と件数。ずれが 0 でないとき、エラーとして記録する（NFR10.21） |
| 確認用の受注 | **製品の部品としては作らない**。`CheckData`（`stockplanning`）は、受注を作らず、今のとおり使用予定だけを置く（`ordering` を呼ぶと、`stockplanning` と `ordering` の輪になるため）。使用予定が `CHECK-` で、ずれの確認から除かれるので、確認用のデータがある間も、確認はずれ 0 になる。5 つの状態の受注を作って確かめるのは、**つないだテストの部品**（`src/integrationTest` の `OrderCase`。テストだけが `ordering` を呼ぶ）で、U6 と U7 が状態を移すのと同じ取引で使用予定を消す形を、テストの中で再現する |
| 規模のデータの番号と行数 | U3 の `ScaleData` は、使用予定を注文番号 `LOAD-J-<日>-<番号>`、1 受注 3 行、365 日分（過ぎた日を含む）で作る。V5 の受注の番号の形（`^O[0-9]{6}$`）に合わない。U5 の Code Generation で、`ScaleData`（と、その番号を読む perfTest）を直す。(1) 使用予定の注文番号を、`O` と 6 桁（日の順、日ごとの番号の順に 1 から 36,500）に変える。(2) 受注を、使用予定と 1 対 1 で作る（36,500 件。出荷日、材料の写しの本数と単品が、使用予定の 3 行と同じ）。材料の写しは 1 受注 3 行（約 109,500 行）。(3) 全件を受付済みにする（出荷日が過ぎた分を含む。U7 が動かない規模のデータだけの形で、確認は今日以降だけを比べる）。(4) 5 つの状態の混ざった受注は、使用予定を持たない別の受注 5,000 件（`O036501` から）として足す。合計 41,500 件。NFR2.14 の「材料の写し 2 から 5 行 / 件」と「36,500 件に 5 つが混ざる」は、この測定用の形に読み替える（`scalability-design.md`）。(5) 使用予定の件数 109,500 は変えないので、U3 と U4 の測定の条件は変わらない |

## 9 表の変更（V5）と戻し（NFR14.8、NFR9.11）

### 9.1 V5 の内容

番号 5 の表の変更（`V5__customer_ordering.sql`）で、次を足す。V1 から V4 の表と列は変えない。制約は、形、長さ、組の整合だけを持つ。数の上限（注文番号の最大、届け日の範囲、下書きの 24 時間）は、仮の値なので、Java の定数だけが持つ（U4 と同じ考え方）。ただし、注文番号の形（`O` と 6 桁）は、桁をそろえた文字の順に頼るので、形の制約に入れる。

```sql
-- 得意先（accounts）。個人情報を消した後は、氏名、メールアドレス、パスワードの情報が NULL になる。
CREATE TABLE customer (
  customer_id          text COLLATE "C" PRIMARY KEY CHECK (customer_id ~ '^[0-9a-f]{32}$'),
  name                 text CHECK (char_length(name) BETWEEN 1 AND 50),
  email                text COLLATE "C" CHECK (char_length(email) BETWEEN 3 AND 254),
  password_proof       text,
  is_temporary         boolean     NOT NULL DEFAULT false,
  temporary_expires_at timestamptz,
  is_active            boolean     NOT NULL DEFAULT true,
  anonymized_at        timestamptz,
  version              integer     NOT NULL DEFAULT 1 CHECK (version >= 1),
  created_at           timestamptz NOT NULL,
  CHECK (is_temporary = (temporary_expires_at IS NOT NULL)),
  CHECK (
    (anonymized_at IS NULL AND name IS NOT NULL AND email IS NOT NULL AND password_proof IS NOT NULL)
    OR
    (anonymized_at IS NOT NULL AND name IS NULL AND email IS NULL AND password_proof IS NULL
       AND NOT is_active AND NOT is_temporary))
);
-- 使える（個人情報を消していない）得意先どうしで、メールアドレスは重ならない。小文字にそろえて持つ。
CREATE UNIQUE INDEX customer_email_idx ON customer (email) WHERE anonymized_at IS NULL;

-- ログインの状態。値そのものは置かず SHA-256 だけを置く（社内の login_session とは別の表）。
CREATE TABLE customer_session (
  session_hash text PRIMARY KEY CHECK (session_hash ~ '^[0-9a-f]{64}$'),
  customer_id  text        NOT NULL REFERENCES customer,
  started_at   timestamptz NOT NULL,
  last_used_at timestamptz NOT NULL,
  CHECK (last_used_at >= started_at)
);
CREATE INDEX customer_session_customer_idx ON customer_session (customer_id);
CREATE INDEX customer_session_last_used_idx ON customer_session (last_used_at);

-- ログインの試行。メールアドレスの要約（SHA-256 の 16 進数）ごと。登録のないものも同じに数える。
CREATE TABLE customer_login_attempt (
  email_digest text PRIMARY KEY CHECK (email_digest ~ '^[0-9a-f]{64}$'),
  attempts     integer     NOT NULL CHECK (attempts >= 0),
  locked_until timestamptz,
  updated_at   timestamptz NOT NULL
);
CREATE INDEX customer_login_attempt_updated_idx ON customer_login_attempt (updated_at);

-- 注文番号の連番。取引に縛られず、押さえを持たない。
CREATE SEQUENCE order_number_seq AS bigint MINVALUE 1 MAXVALUE 999999 START 1 NO CYCLE;

-- 受注。個人情報の 5 つ（recipient_*、sender_name、message）は、個人情報を消した後に NULL になる。
CREATE TABLE shop_order (
  order_number      text COLLATE "C" PRIMARY KEY CHECK (order_number ~ '^O[0-9]{6}$'),
  customer_id       text        NOT NULL REFERENCES customer,
  submission_key    text        NOT NULL CHECK (submission_key <> '' AND char_length(submission_key) <= 100),
  product_code      text COLLATE "C" NOT NULL REFERENCES product,
  product_name      text        NOT NULL,
  price             integer     NOT NULL CHECK (price >= 0),
  delivery_date     date        NOT NULL,
  ship_date         date        NOT NULL,
  recipient_name    text CHECK (char_length(recipient_name) BETWEEN 1 AND 50),
  recipient_address text CHECK (char_length(recipient_address) BETWEEN 1 AND 100),
  recipient_phone   text CHECK (recipient_phone ~ '^[0-9]{10,11}$'),
  sender_name       text CHECK (char_length(sender_name) BETWEEN 1 AND 50),
  message           text CHECK (char_length(message) <= 100),
  status            text        NOT NULL DEFAULT 'accepted'
                      CHECK (status IN ('accepted', 'bundled', 'shipped', 'could-not-ship', 'cancelled')),
  ordered_at        timestamptz NOT NULL,
  shipped_on        date,
  could_not_ship_on date,
  anonymized_at     timestamptz,
  version           integer     NOT NULL DEFAULT 1 CHECK (version >= 1),
  CHECK (ship_date = delivery_date - 1),
  CHECK ((status = 'shipped') = (shipped_on IS NOT NULL)),
  CHECK ((status = 'could-not-ship') = (could_not_ship_on IS NOT NULL)),
  CHECK (
    (anonymized_at IS NULL AND recipient_name IS NOT NULL AND recipient_address IS NOT NULL
       AND recipient_phone IS NOT NULL AND sender_name IS NOT NULL)
    OR
    (anonymized_at IS NOT NULL AND recipient_name IS NULL AND recipient_address IS NULL
       AND recipient_phone IS NULL AND sender_name IS NULL AND message IS NULL))
);
CREATE UNIQUE INDEX shop_order_submission_key_idx ON shop_order (submission_key);
CREATE INDEX shop_order_customer_idx   ON shop_order (customer_id, order_number DESC);
CREATE INDEX shop_order_status_delivery_idx ON shop_order (status, delivery_date);
CREATE INDEX shop_order_status_ship_idx     ON shop_order (status, ship_date);
-- 商品の削除、停止のたびの外部キーの確かめが、全件の読み取りにならないように（V1 の product_recipe_line_item_idx と同じ理由）。
CREATE INDEX shop_order_product_idx         ON shop_order (product_code);

CREATE TABLE shop_order_material (
  order_number text COLLATE "C" NOT NULL REFERENCES shop_order,
  item_code    text COLLATE "C" NOT NULL REFERENCES item,
  quantity     integer          NOT NULL CHECK (quantity >= 1),
  PRIMARY KEY (order_number, item_code)
);
-- 単品の削除のたびの外部キーの確かめのため。
CREATE INDEX shop_order_material_item_idx ON shop_order_material (item_code);

-- 入力の途中。商品への外部キーは持たない（U2 が使われていない商品を消せるように。読むとき、ない商品は未選択として扱う）。
CREATE TABLE order_draft (
  customer_id       text        PRIMARY KEY REFERENCES customer,
  product_code      text COLLATE "C",
  delivery_date     date,
  recipient_name    text CHECK (char_length(recipient_name) <= 50),
  recipient_address text CHECK (char_length(recipient_address) <= 100),
  recipient_phone   text CHECK (char_length(recipient_phone) <= 20),
  sender_name       text CHECK (char_length(sender_name) <= 50),
  message           text CHECK (char_length(message) <= 100),
  updated_at        timestamptz NOT NULL
);
CREATE INDEX order_draft_updated_idx ON order_draft (updated_at);

GRANT SELECT, INSERT, UPDATE ON customer, shop_order TO bouquet_app;
GRANT SELECT, INSERT ON shop_order_material TO bouquet_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON customer_session, customer_login_attempt, order_draft TO bouquet_app;
GRANT USAGE, SELECT, UPDATE ON SEQUENCE order_number_seq TO bouquet_app;

-- 最後の文。使用予定に残っている O と 6 桁の番号の最大まで、連番を進める（上げ直しのとき、新しい受注の使用予定と重ならないため）。
-- 形で絞った後に数へ変える。最大が 1 以上のときだけ進める（0 のとき setval は最小値 1 を下回って失敗するため）。
-- 最大が 999999 のときも、setval は上限の内なので失敗しない。次の nextval が上限を超えて断られる（NFR7.20）。
SELECT setval('order_number_seq', m, true)
  FROM (SELECT max(CASE WHEN order_number ~ '^O[0-9]{6}$' THEN CAST(substr(order_number, 2) AS integer) END) AS m
          FROM planned_use) AS latest
 WHERE m >= 1;
```

- **CHECK と書き込みの順の矛盾を避ける**（U4 の教訓）。(1) 受注は、入れるとき `status = 'accepted'`、`shipped_on` と `could_not_ship_on` は NULL で、すべての CHECK を満たす。(2) `shipped` への移りは、`status` と `shipped_on` を、`could-not-ship` への移りは、`status` と `could_not_ship_on` を、**同じ 1 回の更新**で書く（U7 への引き継ぎ）。(2a) U6 が届け日を変えるときは、`delivery_date` と `ship_date`（前日）を、**同じ 1 回の更新**で書く（`CHECK (ship_date = delivery_date - 1)` のため。U6 への引き継ぎ。機能設計の「届け日が変わるとき出荷日も一緒に変わる」の実現）。(3) 個人情報の消去は、5 つの値と `anonymized_at` を同じ更新で書く（U8 への引き継ぎ）。(4) 得意先の個人情報の消去は、`name`、`email`、`password_proof`、`temporary_expires_at`、`is_temporary`、`is_active`、`anonymized_at` を同じ更新で書く。(5) 下書きは、確かめに通らない値も入れるので、長さの上限だけを持つ（電話番号は 20 文字まで。10 桁か 11 桁の形は、確定のときの受注の表の制約が守る）。
- **得意先の失敗の回数と締め出しの期限は、`customer` に列を持たない**。理由は、(a) 登録のないメールアドレスも同じに数える（NFR5.9）。(b) ログインの失敗で版が進まない（NFR8.7）ので、S9 を開いた後にログインに失敗しても、仮のパスワードの発行が通る。(c) 確かめの間、得意先の行を押さえない。機能設計の `Customer.failedCount` と `lockedUntil` は、`customer_login_attempt` で実現する。
- `login_session` の `account_kind = 'customer'` は使わない。NFR3.22 の「保存する表が別」に従う。

### 9.2 戻し、上げ直し

| 項目 | 設計 |
|---|---|
| 上げ | 起動のとき、Flyway が V5 を適用する。V4 までの表と列は変えないので、U4 の版は、V5 の後でも動く（NFR14.8） |
| 戻し | 1 つ前の版の jar に戻しても、V5 の表と連番は残り、1 つ前の版は使わない。表を落とす手順は作らない（得意先と受注が失われるため）。表まで戻すときは、先に控えを作る（手順書に書く。履歴の行 `flyway_schema_history` の V5 を消して、表と連番を `DROP` する手順を、手順書の「表まで戻す」に足す。U4 と同じ形） |
| 上げ直し | 表を落としていなければ、何も起きない。控えから V5 より前の状態に戻した後に上げると、連番は、V5 の最後の文が、使用予定に残る `^O[0-9]{6}$` の形の番号の最大まで進め（なければ 1 から始まる）、重ならない（動かす場所の設計の追加。`infrastructure-design/infrastructure-specification.md`）。V5 の後の控えから戻したときは、`advanceOrderNumberTo` が連番を進める |
| テスト | `FifthMigrationTest`: V4 の状態から V5 を上げ、U4 のテストが通る。使用予定に `O000007` が残るとき連番が 7 になり、`O000000` だけが残るとき（最大が 0）に上げる処理が失敗せず連番が 1 から始まり、`O` 番号がなければ何もしない。V5 の後で、1 つ前の版が動く。上げ直しで連番が重ならない。表の制約（個人情報の組、状態と日付の組）が、組の片方だけの行を断る（`docker/test/bouquet-test.sh` にも足す） |

### 9.3 控えと戻し（NFR9.11）

得意先、ログインの状態、受注、材料の写し、下書き、連番は、U1 と同じデータベースにあり、控えに入る。U5 では、U8 の控えと戻しの命令がないので、`pg_dump` と `pg_restore` を `docker/test/bouquet-test.sh` から使い、戻した後に次を確かめる。

1. 得意先の件数、受注の件数と状態別の本数、受注と材料の写し（1 対 多）が、元と同じ。
2. 受付済みで出荷日が今日以降の受注と使用予定が一致する（確認用の命令。NFR7.21）。
3. 連番は、戻した後に、`advanceOrderNumberTo` を呼んでから、受注の表の最大の注文番号より後ろになる。連番の値が控えの時点に巻き戻っていることも確かめる（巻き戻りは `pg_dump` の性質）。
4. 戻した後に確定した注文の番号が、残っている受注と重ならない。

U8 は、自分の命令で、同じ基準を確かめ直す。

## 10 失敗の分け方

| 失敗 | 扱い |
|---|---|
| 入力の誤り、先に変わっていた、材料不足、重複の送信 | 何も変えずに知らせる。入力は残る（回復できる） |
| `lock-timeout`（lock、connection、gate、deadlock） | 取引ごと戻し、再試行できる失敗で知らせる。入力は残り、同じ番号で確定できる |
| 注文番号の上限 | 確定を断る。エラーとして記録する。事業責任者に連絡する案内を出す |
| 確定の途中の保存場所の失敗 | 取引ごと戻し、失敗の画面（得意先向けの枠）。入力は段 1 の下書きにある |
| 近い日の計算の失敗 | 断りの案内は出し、日付の案内だけが欠ける |
| 暦の計算の失敗、時間切れ | 暦を出さず、もう一度の案内（確かめていない日を選べる形にしない） |
| データベース | 仕組み全体（U1 のまま） |

## 11 テスト（NFR7.15 から NFR7.23、NFR8.7、NFR9.11）

`docker/test/bouquet-test.sh` と、つないだテスト（`src/integrationTest`）に、次を足す。

- 確定の各段（⑥から⑨）で失敗を差し込み、全部戻ること。連番だけが進むこと（NFR7.15）。
- 同じ得意先、同じ番号の 50 通で、受注 1 件、使用予定 1 組、全員に同じ注文番号。一意の索引の違反の読み直しのテスト（NFR7.16）。
- 別の得意先 50 人が最後の 1 個分に確定し、順に行った件数と同じであること。同じ得意先が別の番号で 2 通（NFR7.17）。
- 確定、受注の状態の変更、商品の変更、U3 と U4 の変更を、10 本の流れで合計 200 件（行き詰まり 0。NFR7.18）。
- 通常の場合の 50 人 × 20 回で `lock-timeout` 0 件。集中の場合の 50 人で、5 件以内。ロックを 6 秒保つ操作を割り込ませて 5 秒で `lock-timeout`（原因 lock）。確定の門を 6 件の長い操作で埋め、7 件目が 5 秒で `lock-timeout`（原因 gate）。共通の門を、長い操作（テスト用の差し込み）8 件で埋め、確定が 5 秒で `lock-timeout`（原因 gate）になり何も変わらず、入力が残ること。確定が 6 席を持つ間も、U3 と U4 の変更が残りの 2 席に入って通ること。門が埋まっていても、暦、履歴、ログインが影響を受けないこと（NFR7.19）。
- 連番を取った後に取引を戻し、番号が再び出ないこと。最大の直前から始めること。50 人 × 20 回で重複 0。連番を取った後に取引を長く保つ操作を割り込ませ、別の得意先の別の商品の確定が待たされないこと。`advanceOrderNumberTo` のテスト（NFR7.20、NFR2.16）。
- 5 つの状態の受注を作った後の確認、確定の各段で失敗させた後の確認（NFR7.21）。
- 時刻を固定した下書きの期限（24 時間の 1 秒前と後）、別の得意先のログインで消えること、1,000 件が 100 件ずつで消えること、U8 の入口（NFR7.22）。
- 60 分切れ、確定の失敗、商品の停止、門の待ちきれのそれぞれの後で、入力が残ること（NFR7.23）。
- 2 人が同じ受注の状態を変える、ログインの失敗の後に S9 の発行が通る（NFR8.7）。
- `pg_dump` と `pg_restore`（NFR9.11）。V5 の上げと戻し（NFR14.8）。
