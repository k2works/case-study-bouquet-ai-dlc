## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/code-generation/traceability.json > coverage NFR8.56、AC4.4.3 | NFR8.56 が OK になっているが、要件の文章（「在庫推移を表示できませんでした。もう一度お試しください。」）は画面に出ない。実際に出るのは共通の失敗の画面の「表示できませんでした」で、「10 秒以内」を確かめるテストもない（`ProjectionAddressTest` は文言の一部を確かめるだけ）。code-summary.md も違いを認めているのに、traceability.json は OK のまま。 | S-07 専用の失敗の文章を実装するか、オーナーの判断で NFR8.56 の文章を共通の文に改めるまで OK にしない。10 秒以内に出ることを確かめるテストを足すか、確かめていないと記す。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/code-generation/traceability.json > coverage AC4.4.3 | AC4.4.3（花束が赤バラ 10 から 12 に変わっても、出庫予定は注文したときの 10 本）が `ProjectionOpenTest` で OK になっているが、同テストに花束の変更を扱うケースがない。計画の Step にある「花束の変更の後に開き直す」テストも、実際には受注の追加、取り消し、入荷予定の修正までで、花束の変更は入っていない。`OrderQueriesTest` にも在庫推移の出庫予定まで通す確かめはない。 | 花束の構成を変えたあとに在庫推移を開いて 10 本のままであることを確かめるテストを足す。足さない場合は、U4 のどのテストが確かめているかを具体的に示して対象を直す。 | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/code-generation/traceability.json > coverage AC4.2.3 | AC4.2.3（数えた日より前の入荷予定は計算に入らない）の対象が `StockCalculationTest` だが、同テストには数えた日より前の入荷予定を渡すケースがない。この決まりは C6 が読み取りで外す（`arrivalsFrom(itemId, countedOn)`）ので、確かめているのは `InventoryPartsTest` の「数えた日の前の入荷予定は返さない」。 | 対象を `InventoryPartsTest` に直す。 | Resolved (reviewer) |
| R-04 | Minor | apps/bouquet/src/main/java/com/bouquet/projection/internal/ProjectionScreenService.java > inputOf（`usable::get`） | C3 が日付の一部の使える最後の日を返さなかったとき、`get` が null を返し、計算の `TreeMap` で NullPointerException になる。故障の画面にはなるが、原因が分かりにくい。 | 欠けた日があれば、明示的に故障として扱う（理由を添えて）か、欠けないことを C3 の契約として確かめるテストを足す。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u6-stock-projection/code-generation/code-summary.md > 計画からのずれ（Step 21） | Step 21（U5 の版が今のデータベースで動くことの確かめ）は未実施と正直に報告されている。コードの取り消しの確かめが残る。V8 も表の追加もないので危険は小さい。 | Build and Test の前に、オーナーが実施するか見送るかを決める。 | Unresolved |
| R-06 | Minor | apps/bouquet/src/main/java/com/bouquet/staffconsole/ProjectionController.java > open（`result instanceof Result.Failed`） | 専用の文章に差し替えるのは `Result.Failed` のときだけで、他の結果（権限なし、対象の単品が見つからないなど）は従来どおり共通の扱いに任せている。今の範囲では矛盾はないが、`Result` に失敗の種類が増えたとき、この分岐が静かに共通の扱いと食い違う。 | Result の種類が増えるときに、この分岐を見直す旨を code-summary.md に一行残す。止める必要はない。 | New |

> R-01 Reviewer note: コミット 7219de3 で、`ProjectionController` が `Result.Failed` のときに専用の文章「在庫推移を表示できませんでした。もう一度お試しください。」を `Pages.failure` で出すようになった。`ProjectionAddressTest` の新しい 3 件（catalog.item、inventory.item_stock、ordering.customer_order_component を改名して読めなくする）が、500、専用の文章、「もう一度読み込む」、途中の表（projection-table、day-row）が出ないことを確かめている。10 秒以内は CI で測らない決まり（cicd-pipeline.md 内訳 B ⑧）で、traceability.json の NFR8.56 の備考に明記されたので、確かめていないことが隠れていない。

> R-02 Reviewer note: コミット 7d7921a で `ProjectionOpenTest` に AC4.4.3 のテストが入った。受注を作ってから `catalog.bouquet_component` の quantity を 12 に変え、在庫推移の出庫予定が 10 のままであることを確かめている。traceability.json の対象と一致する。

> R-03 Reviewer note: traceability.json の AC4.2.3 の対象が `InventoryPartsTest` に直っている。

> R-04 Reviewer note: コミット b30fc4c で、使える最後の日が欠けた入荷日は、その日付を示す `IllegalStateException` になった。`ProjectionInputTest` がメッセージに日付が入ることを確かめている。

> R-05 Reviewer note: Step 21 は未実施のまま。コードの取り消しの確かめが残るが、V8 も表の追加もないので危険は小さい。Build and Test の前にオーナーが実施するか見送るかを決める。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| テストの実行 | 未実施 | この確認ではテストを走らせていない。コミットの差分と traceability.json の読み合わせまでを行った。Build and Test で全体の実行結果を確かめる。 |

### Summary

1 回目の Major 2 件は、専用の文章と花束変更後の出庫予定の確かめが入って解消した。Minor 3 件のうち 2 件も解消し、残りは Step 21 の判断（R-05）だけで、Major も Critical もないので READY。
