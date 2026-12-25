## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25T00:00:00Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | src/main/java/bouquet/ordering/DeliveryChanges.java > requireSameItems | 使用予定の品目が空のときは品目の集合を比べない。設計（reliability-design 2.5）は「一致すること」を求めている。空を許すと、使用予定が欠けた受注（check-orders が「使用予定がありません」と数えるずれ）でも、変更が `reserveUses` で使用予定を黙って作り直して成功する。取り消しは外すものがなく成功する。memory.md には U5 以前の確認用データのためと理由が残っているが、本番のデータが壊れた場合の「止めて拾わせる」働きは弱まっている。 | 設計に空の場合の扱いを追記して承認を取る。または、空を許すのを確認用（CHECK-）の受注に限る。少なくとも、空のとき変更が使用予定を作ることを検査するテストを足す。 | New |
| R-02 | Minor | src/main/java/bouquet/staffweb/OrderChangeView.java > addTo（rangeFrom、rangeTo） | 日付入力の min と max を外したあとも、モデルに `rangeFrom` と `rangeTo` を入れ続けている。テンプレートは使っていない。 | 使わない 2 つの項目を消す。min と max を外した理由（範囲外の入力をサーバー側の確かめで案内するため）を functional-design か code-summary に 1 行残す。 | New |
| R-03 | Minor | src/test/java/bouquet/ArchitectureTest.java > keepsCheckDataAndOperationLogApart、historyStoreStaysInside | 規則 9、10 の例外が、パッケージを問わず単純名 `DeliveryChanges` で決まる。別パッケージに同名のクラスができると、検査をすり抜ける。`historyStoreStaysInside` の 2 つ目の規則（staffweb、customerweb、cli）は 1 つ目に含まれ、重複している。層の規則で `ordering` から `operationlog` への依存を許したため、層の規則は規則 9、10 に頼る形になった。 | 例外を完全修飾名（`bouquet.ordering.DeliveryChanges`）で指定する。重複した規則は 1 つにまとめるか、意図をコメントに書く。 | New |
| R-04 | Minor | src/main/java/bouquet/ordering/Ordering.java > listDeliveryChanges | 履歴の読み取りが Ordering の入口で直接 `DeliveryChangeStore` を使い、変更の取引側と読み取り側（`DeliveryChangeReader`）に分かれた経路を持つ。動作は正しい（`OrderChangeView` が失敗を履歴の節だけに閉じている）が、履歴の読みの場所が 3 つ（Ordering、Reader、Store）になり、`historyStoreStaysInside` が Ordering を例外にしている。 | 次の Unit で、履歴の読みを `DeliveryChangeReader` に集めるか、現状を設計に書く。 | New |

### 確かめた点（所見なし）

- 設計との一致: 変更と取り消しは共通の門で、品目（コード順）、受注の行、使用予定、履歴、操作の記録の順に押さえる。確定の門は使わない。ArchitectureTest の規則 1（`changesGoThroughTheCommonGate`）が呼び出しを縛っている。取引の中の今日で範囲を確かめ直し、版と状態は `updateDelivery` の WHERE でも二重に守る。V6 の履歴表は追加と読み取りだけを `bouquet_app` に渡し、新旧の同日を CHECK で拒む。`plannedItemsOf` の公開追加は読み取りだけで、押さえずに読む旨が書かれている。妥当。
- エラー処理: `runChangingStock` の中の失敗は RuntimeException で全部巻き戻る。待ちきれなかった失敗は `BusyFailures` が lock、deadlock、connection、gate に分け、`lock-timeout` の断りにする。ほかは ERROR で記録して再送出する。履歴の読み取りの失敗は `OrderChangeView.addHistory` が捕まえ、履歴の節だけに案内を出す。確かめの失敗は確かめの節だけ。
- 入力、CSRF、権限: 全入口が `requireStaff` を通る。新しい日は `LocalDate.parse` で読み、範囲は取引の中で確かめる。`SafeLocation` は `newDate` を形と実在で確かめ、`changed`、`cancelled` は true か false だけ。変更と取り消しは POST と 303 の戻りで、再読み込みで再送しない。CSRF の保護は既存の POST の枠に乗っている（変更部分でそれを外す記述はない）。受注の画面の「完了」の知らせは、実際の状態と合うときだけ出す。
- 既存テストの変更: 表の数、移行の数の増加は V6 を足した分の機械的な更新。`SharedScreenTest` は確かめを足して強くしている。`StaffAndLogScreenTest` は遷移の最中の読み取りの失敗だけを読み直し、「パスワードが残らない」の確かめは同じ。20 回で諦めて例外を投げるので、常に通る形ではない。規則 9、10 は `DeliveryChanges` だけを除いた絞り込みで、ほかの経路には保たれている。
- 未達の記録: 手順 32 は 3 回中 1 回しか通らず `[ ]` のまま。traceability.json に NFR1.37 と NFR7.29 が status GAP で載り、`gaps` にも並ぶ。code-summary と tdd-evidence は、失敗した回、最悪の待ち、負荷の平均、静かな PC での再測定が未実施なことを事実どおり書いている。基準を変えず、本人への相談に回す扱いで、計画の危険の表と合う。
- TDD の証拠: tdd-evidence.md は、赤を観測できた手順と、できなかった手順（7 から 13、17 から 20、24、25、34 の直し）を分け、「手順の `[x]` は緑と網羅の確認によるもの」と明記している。テストの実態と合い、実際より良く見せていない。テストは具体的な値と状態を確かめている（BusyFailuresTest の入れ子の原因と否定の例、ArchUnit の規則の赤、規則のテストを外して `calculationCoverage` が落ちることの確認）。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `./gradlew verify --rerun-tasks`（成果物と `logs/u6-verify4.txt` の記録を読んだ。この審査では再実行していない） | BUILD SUCCESSFUL（20 分）。test 224、integrationTest 605、e2eTest 187 | 記録は成果物と一致。再実行の省略は所見として記す。判定の根拠は記録とコードの読み取り |
| `docker/test/bouquet-test.sh`（`logs/u6-docker4.txt`の記録） | 成功 333、失敗 0 | 記録どおり |
| 行の通過 | 93.81%、`DeliveryChangeRules` 100% | 80% の床を満たす |

### Summary

設計とコードは一致し、ロックの順、巻き戻し、履歴の読みの限定、権限と入力の確かめも妥当。未達（手順 32、NFR1.37、NFR7.29）と TDD の順を守れなかった点は、成果物に事実どおり書かれている。Critical も Major も無く、Minor が 4 件（空の使用予定の扱い、使わないモデル項目、ArchUnit の例外の指定、履歴の読みの経路）だけなので READY とする。
