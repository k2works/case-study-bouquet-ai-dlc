## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/code-generation/traceability.json > coverage NFR8.56、AC4.4.3 | NFR8.56 が OK になっているが、要件の文章（「在庫推移を表示できませんでした。もう一度お試しください。」）は画面に出ない。実際に出るのは共通の失敗の画面の「表示できませんでした」で、「10 秒以内」を確かめるテストもない（`ProjectionAddressTest` は文言の一部を確かめるだけ）。code-summary.md も違いを認めているのに、traceability.json は OK のまま。 | S-07 専用の失敗の文章を実装するか、オーナーの判断で NFR8.56 の文章を共通の文に改めるまで OK にしない。10 秒以内に出ることを確かめるテストを足すか、確かめていないと記す。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/code-generation/traceability.json > coverage AC4.4.3 | AC4.4.3（花束が赤バラ 10 から 12 に変わっても、出庫予定は注文したときの 10 本）が `ProjectionOpenTest` で OK になっているが、同テストに花束の変更を扱うケースがない。計画の Step にある「花束の変更の後に開き直す」テストも、実際には受注の追加、取り消し、入荷予定の修正までで、花束の変更は入っていない。`OrderQueriesTest` にも在庫推移の出庫予定まで通す確かめはない。 | 花束の構成を変えたあとに在庫推移を開いて 10 本のままであることを確かめるテストを足す。足さない場合は、U4 のどのテストが確かめているかを具体的に示して対象を直す。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/code-generation/traceability.json > coverage AC4.2.3 | AC4.2.3（数えた日より前の入荷予定は計算に入らない）の対象が `StockCalculationTest` だが、同テストには数えた日より前の入荷予定を渡すケースがない。この決まりは C6 が読み取りで外す（`arrivalsFrom(itemId, countedOn)`）ので、確かめているのは `InventoryPartsTest` の「数えた日の前の入荷予定は返さない」。 | 対象を `InventoryPartsTest` に直す。 | New |
| R-04 | Minor | apps/bouquet/src/main/java/com/bouquet/projection/internal/ProjectionScreenService.java > inputOf（`usable::get`） | C3 が日付の一部の使える最後の日を返さなかったとき、`get` が null を返し、計算の `TreeMap` で NullPointerException になる。故障の画面にはなるが、原因が分かりにくい。 | 欠けた日があれば、明示的に故障として扱う（理由を添えて）か、欠けないことを C3 の契約として確かめるテストを足す。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/code-generation/code-summary.md > 計画からのずれ（Step 21） | Step 21（U5 の版が今のデータベースで動くことの確かめ）は未実施と正直に報告されている。コードの取り消しの確かめが残る。V8 も表の追加もないので危険は小さい。 | Build and Test の前に、オーナーが実施するか見送るかを決める。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 計算の import の確認（`StockCalculationTest` の ADR-001 の検査と目視） | PASS | `StockCalculation` は `java.*` だけを import している。 |
| 計算の手順の突き合わせ（functional-spec 第 3 節、BR28.1〜28.5） | PASS（目視） | 数えた日より前に期限が切れた行は、数えた日の廃棄にして出庫から外す。不足は持ち越し、入荷は先に不足に充てる。同じ日の不足と廃棄は、残高の不変式（手持ちの合計 − 不足 = 在庫予定数）が保たれる。 |
| 入口の取引の確認（`Entrance.runInSteps`、`ProjectionScreenService.open`） | PASS（目視） | 操作者の確認だけが 1 つの `save` の段で、C3、C6、C5 は `then` の中の取引の外で読む。20 並列のテストがある。 |
| C6 の直し（c9b9419） | PASS（目視） | `PROPAGATION_REQUIRES_NEW` と repeatable read で、外側の read committed の取引の中からでも同じ時点で読む。外側の取引の中から呼ぶテストが足されている。 |
| 許可と個人情報 | PASS（目視） | 仕入スタッフと受注スタッフだけが開ける。S-06 へのボタンは `canEnterStock`（仕入スタッフ）のときだけ出る。応答とログに氏名や注文番号は出ない。`ProjectionAddressTest`、`PermissionTableTest`、`RoleScreenTest` が確かめる。 |
| code-summary.md の件数 | PASS | テスト数（23、18、10、10、1）は実物と一致する。V8 は存在しない。 |
| `clean verifyAll`、`measureSpeed` | 未実行 | 実行していない。報告の数値（991 件、96 件、97.06%）は、開発者の報告に基づく。 |

### Summary

計算、入口の取引の分け方、C6 の直し、許可と個人情報の扱いは、設計どおりで問題は見つからなかった。ただし traceability.json に、確かめていない OK が 2 件ある（NFR8.56 の文章と 10 秒、AC4.4.3 の花束の変更）。Major が 1 件以上あるので、依頼の取り決めにより NOT-READY とする。
