## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-requirements/reliability-requirements.md > NFR7.12, NFR7.10; tech-stack-decisions.md > 押さえる順 | 同じ単品と数え場所を行ロックで順番に押さえるが、ロックを待つ時間の上限と、待ちきれなかったときの扱いがどこにもない。契約の未決の問い（K5「待つ時間の上限」）は NFR の設計で決めるとされているのに、U4 は決めていない。NFR7.10 の 50 回の同時入荷は同じ発注・同じ単品に並ぶため、最後の 1 件の待ちは前の取引の長さの合計になり、NFR1.19 の 2 秒を守れるか合否が付かない。接続の数（プール）の大きさの決めもない。 | ロック待ちの上限（例: 数秒）と、超えたときの結果（何も変えず、再試行できる失敗として示す）を数値で決める。50 回の同時入荷で、最後の 1 件まで含めた 95% の時間か、効いた 1 回以外の断りの返りの時間を、基準に足す。その失敗の種類を NFR10.12 の数える種類にも足す。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-requirements/performance-requirements.md > NFR1.19（根拠: functional-design/rules.md BR24.4、BR24.5） | 入荷の記録は、記録の前後に K6 の listShortages を 1 回ずつ（BR24.5）、さらに 3 つの更新を、同じ取引で行う。listShortages は NFR1.14 で 95% が 1 秒以内なので、2 回で足すと 2 秒に近く、更新と操作の記録を足すと 95% が 2 秒以内は、設計のままでは満たせない見込みが高い。しかも前の読み取りは記録の処理の直前とあり、単品のロックを押さえたまま読む形になりうるので、同じ単品の他の操作の待ちも伸びる。要件に、この内訳も、ロックの外で読むかどうかの決めもない。 | NFR1.19 に、前後の不足の比較の分の予算を書く（例: 前後の読み取り各 0.7 秒以内）。または、比較をロックの外・取引の後に行い、入荷の確定は NFR1.19 の対象とし、比較の表示は別の基準にする。いずれかを選び、確かめ方に、listShortages を遅らせたテストを足す。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-requirements/scalability-requirements.md > NFR2.10、performance-requirements.md > NFR1.18、NFR1.21 | 設計者が置いた目安（発注 36,500 件、入荷待ちと未入荷 100 件前後で多くて 300 件、見込みの 1.5 秒）が、仮の値として確かめる相手と時期を持たない。末尾の「仮の値」は 3 つ（本数、発注番号、入荷予定日）だけを挙げ、これらを挙げていない。36,500 件は NFR2 の受注 36,500 件を発注に写した数で、要件にない。300 件を上限と書きながら、試験は 100 件でしか行わない。1.5 秒は NFR1 の 2 秒の中の配分で、上流にない。 | これらを「設計者の仮置き」と書き、確かめる相手（事業責任者）と時期を、rules.md の未決の問いと同じ扱いで足す。未入荷 300 件の規模でも S2 の試験を行うか、300 を目安から外す。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-requirements/reliability-requirements.md > NFR9.10、NFR7.13 | 控えから戻した後の整合と、数え場所が最大の番号より後ろから始まる条件の確かめ方が「控えと戻しのテスト」だが、控えと戻しの命令は U8 の持ち物（contract-summary の割り当て）で、U4 の時点では存在しない。U4 のテストで何を使って戻すのかが分からない。 | U4 で確かめる手段（データベース標準の保存と復元を使う、または U8 に NFR9.10 の基準を引き継いで U4 では先送りする）を書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-requirements/reliability-requirements.md > NFR7.12 | 押さえる順は「単品、発注、数え場所」だが、入荷は BR24.4 の手順 0 で発注を先に更新してから K5 の receiveLot を呼ぶため、実装次第で順が逆になり行き詰まりうる。基準は結果（重ならない、負にならない）だけで、行き詰まり 0 を言っていない。 | 基準に「同時の操作で行き詰まり（デッドロック）が 0」を足し、入荷でも最初に単品を押さえることを要件に書く。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-requirements/security-requirements.md > NFR3.17、NFR3.19 | NFR3.17 の拒む入力に、本数の上限（100000 本、BR21.9）が入っていない。NFR3.19 の「推測しにくい値」は測れない。 | 上限と、切り上げが上限を超える場合を NFR3.17 に足す。番号の元になる乱数の種類と長さ（例: 128 ビット以上の乱数）か、推測できないことを確かめる方法を決める。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-requirements/traceability.json | 上流の NFR1 から NFR15 を 15 項目に対応させているが、U4 の要件が由来とする機能設計の規則（BR21 から BR28）への対応がなく、NFR1.18 と NFR1.19 のような規則と数値の対応を追えない。各 NFR の「もと」の欄は本文にあるが、機械で確かめられない。 | 規則の ID（BR21.9、BR24.4、BR24.5、BR27.2、BR27.4、BR28.4 など）を coverage の対応先に足す。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 番号の重複の確認（U3 の NFR 番号との照合） | 重複なし（NFR1.16 から、2.10 から、3.16 から、4.9、5.6、6.4、7.9 から、8.6、9.10、10.12 から、11.8、12.5、13.6、14.7、15.5 は U3 の続き） | 番号は整合している |
| traceability.json の ID の解決 | 15 項目すべての id が本文の要件に対応する | 上流の NFR1 から NFR15 に抜けはない |
| K5、K6 の呼び出しの存在（contract-summary） | receiveLot、putPlannedArrival、removePlannedArrival、simulate は契約にある | 参照は解決する |
| 未決の問いの突き合わせ（rules.md の仮の値 3 つ） | 3 つとも tech-stack-decisions.md と scalability に反映されている | 反映は正しい |

### Summary

要件は上流 NFR と機能設計の規則によく対応しており、番号の重複や壊れた参照はない。ただし、ロックの待ちの上限が決まっておらず、入荷の記録の 2 秒には前後の不足の比較の分が収まるか示されていないので、この 2 点（中）は設計で決めたうえで先へ進めるべきである。中が 2 件以内のため判定は READY とする。
