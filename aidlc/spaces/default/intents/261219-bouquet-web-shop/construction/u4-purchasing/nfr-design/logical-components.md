# U4 の論理的な部品

もと: 同じ場所の 5 つの設計の文書、`functional-spec.md`、`contract-summary.md`（K1、K4、K5、K6、K10、K11）、`components.md`。

## 全体

```mermaid
graph TD
    Browser["ブラウザ（この PC）"]
    subgraph App["仕組み（1 つ。U1 から U3 と同じ）"]
        Web["staffweb<br/>S4、S5、S2 の未入荷、不足の行の入口"]
        Todo["今日の作業の部品（U3）<br/>未入荷の種類を足す"]
        Purch["purchasing<br/>発注、入荷、取り消し、日付変更、見込み"]
        PCalc["purchasing/calculation<br/>保存を知らない計算と確かめ"]
        Stock["stockplanning<br/>K5、K6"]
        Cat["catalog<br/>K4"]
        Log["operationlog"]
    end
    DB[("PostgreSQL 18<br/>purchase_order、purchase_number_counter")]
    Browser --> Web
    Web --> Todo
    Web --> Purch
    Todo --> Purch
    Purch --> PCalc
    Purch --> Stock
    Purch --> Cat
    Purch --> Log
    App --> DB
```

<!-- Text fallback: ブラウザは staffweb を呼ぶ。staffweb は purchasing と今日の作業の部品を呼ぶ。今日の作業の部品は purchasing から未入荷を読む。purchasing は保存を知らない計算の部分、stockplanning（K5、K6）、catalog（K4）、operationlog を使う。発注の保存先は同じ PostgreSQL。 -->

## 部品に足すもの

| 部品 | 足す受け持ち | 使う守り |
|---|---|---|
| staffweb | S4 発注（記録、一覧、取り消し、見込み）、S5 入荷（入荷、日付変更）、S2 と S3-1 の不足の行の「この不足から発注する」。社内の関門の下に登録 | 社内の関門、合言葉、送信ごとの番号 |
| 今日の作業の部品（U3 の枠） | 「未入荷」の種類（order 30）と「今日の入荷予定」の件数を、K10 で登録。ほかの種類と別々に並べて読む | 打ち切り 1.5 秒、失敗の分離 |
| purchasing | 発注の保存、入荷の記録、取り消し、日付変更、見込みの組み立て、番号の数え場所。取引は K1 で始める | 版、条件つき更新、押さえる順、同時の門（8 件、待ち 5 秒。取引は `runChangingStock` で始める）、ロック待ち 5 秒、送信ごとの番号 |
| purchasing/calculation | 切り上げ、本数と日付の確かめ、状態（未入荷）の決め、余りと差、発注番号の形、仮の値の定数（`PurchaseLimits`） | 保存を知らない（ArchUnit が守る） |
| stockplanning | 呼ばれる（K5 の `putPlannedArrival`、`removePlannedArrival`、`receiveLot`、K6 の `listShortages`、`simulate`）。U4 が増やすものはない | U4 の取引に加わる |
| catalog | 呼ばれる（K4 の読み取りと `markUsed`） | U4 の取引に加わる |
| operationlog | 4 つの操作の種類を足す。失敗の出来事 `purchase.rejected`、`purchase.duplicate-submission` | 入れる項目の限り（NFR4.9） |

## 保存する場所（番号 4 の変更、V4 想定）

| 表 | 内容 |
|---|---|
| `purchase_order` | 発注。控え（仕入先の名前と連絡先、購入単位数）、状態、入荷した日と本数、入荷分の印、版、送信ごとの番号 2 つ（NULL でもよい。空でないものだけの一意の索引）。制約は形だけで、数の上限は入れない。制約と索引は `security-design.md`、`performance-design.md` のとおり |
| `purchase_number_counter` | 1 行だけ。`last_number`。最初は 0 |

どちらも、U1 の設定の権限（アプリのための権限。発注は SELECT、INSERT、UPDATE、数え場所は SELECT、UPDATE）に加える。U1 の予定の表（`planned_arrival`）、入荷分、増減の表は変えない。戻す手順（履歴の行と権限を含む）は `reliability-design.md` のとおり。

## 失敗の範囲

| 失敗 | 広がる範囲 |
|---|---|
| 発注、入荷、取り消し、日付変更の取引 | その発注と、その単品の入荷予定、入荷分だけ。ほかは変わらない |
| ロックか接続の待ちきれ | その要求だけ。何も変えない |
| 見込み、前後の不足の比較 | その表示だけ。確定には影響しない |
| 今日の作業の未入荷の種類 | その種類だけ |
| データベース | 仕組み全体（U1 のまま） |

## 頼り方

staffweb → purchasing → purchasing/calculation の一方向。purchasing は、stockplanning（K5、K6）、catalog（K4）、operationlog だけを呼ぶ。今日の作業の部品は、U3 の設計のとおり staffweb の中にあり（stockplanning の中にはない）、purchasing を読むためだけに呼ぶ。そのため、stockplanning → purchasing → stockplanning のような輪はできない。stockplanning、catalog、operationlog は purchasing を呼ばない。U5 以降は、purchasing を呼ばない（U8 の控えと戻しは、データベースの表を直接でなく、自分の命令を持つ）。

## テストの進め方の設計（NFR13.6）

- 失敗するテストを先に書き、通すコードを書き、整える（TDD。チームの進め方）。
- 全体の行の 80% 以上を `./gradlew verify` で確かめる。保存を知らない計算の部分（`purchasing/calculation`）は 95% 以上（U1 から U3 と同じ）。
- 計算の部分に置くもの: 購入単位数への切り上げと上限、入力の確かめ（本数、日付の範囲、送信ごとの番号の形）、状態の決め（入荷待ち、未入荷）、余りと入荷の差、発注番号の形と上限、仮の値の定数。この部分は、保存、画面、時計を知らず（日付は引数で受ける）、小さなテストで先に確かめられる。ArchUnit が、次の規則を守る。`calculation` は保存と画面に頼らない。`purchasing` は外へ送る部品（HTTP の呼び出し、メール）に頼らない。`stockplanning`、`catalog`、`operationlog` は `purchasing` に頼らない。今日の作業の部品は `staffweb` の中にあり、`purchasing` から頼られない。部品のパッケージの間に輪がない（スライスの循環の検査）。
- つないだテスト（`docker/test/bouquet-test.sh`）に足すもの:
  - 取引の各段で失敗を差し込み、全部戻ること（NFR7.9）
  - 同じ発注への 50 回の同時入荷（NFR7.10）
  - 二重の送信と送信ごとの番号の使い回し（NFR7.11、NFR3.19）
  - 同じ単品への 4 つの操作の同時（各 50 回、行き詰まり 0。NFR7.12）
  - 発注番号の同時の記録（10 人 × 20 回で重複 0。NFR7.13）
  - ロックを 6 秒保つ操作を割り込ませて、5 秒で `lock-timeout`（原因 lock）になり何も変わらないこと、8 件を 6 秒保つ操作で門を埋めて 9 件目が 5 秒で `lock-timeout`（原因 gate）になり何も変わらないこと、同じ単品に 10 人 × 20 回で `lock-timeout` が 0 件であること（NFR7.14）。U4 の 4 つの書き込みが `runChangingStock` で始まること（`runInOneTransaction` を直接使わない）を、ArchUnit か呼び出しのテストで確かめる
  - 入荷の取引の各段で、表の制約を満たすこと（状態と入荷分の番号が 1 回の更新で書かれる。NFR7.9）
  - 状態の絞り込みごとの一覧、S2 の読み取り、数え場所の最大の番号の読み取りで、索引が使われること（実行の計画。NFR2.11）
  - ArchUnit の規則（`stockplanning`、`catalog`、`operationlog` が `purchasing` に頼らないこと、パッケージの輪がないこと）
  - `listShortages` を遅らせても確定が NFR1.19 のままであること（NFR1.23）
  - `pg_dump` と `pg_restore` による控えと戻し（NFR9.10）
  - V4 を上げる、発注を入れる、戻す（U4 の入荷予定が `planned_arrival` に残らない）、上げ直す（数え場所の最初の値が残る入荷予定の最大の番号以上で、番号が重ならない）、U3 の版が動くこと（NFR14.7）
  - 表の制約: 状態が received 以外で入荷した日、本数、入荷分の番号のうち 1 つか 2 つだけ入った行が断られること（NFR3.18）
  - 同じ発注への 50 回の同時入荷で、断りの 95 パーセンタイルが 3 秒以内、全件が 4 秒以内であること（NFR7.10。測る区間は、要求を送ってから応答を受けるまで。前の不足の読み取りを含む）
  - 前の不足のクエリが、全長 4KB を超える、単品コードが違う、形が外れている、のとき「比べられません」になること（NFR1.23）
  - `ScaleData` に発注を足した性能の測定（入荷待ちと未入荷が 100 件と 300 件。NFR1.16 から NFR1.21）
  - 画面の自動の検査（axe）と、キーボードだけの流れ（NFR11.8、NFR11.9）
