## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Critical | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-design/reliability-design.md > 1 つの取引の作り「入荷」の順 と security-design.md > NFR3.18 の CHECK | 入荷の順は「2 発注を received へ更新」の後に「3 receiveLot」「4 発注に入荷分の印（lotId）を書く」と進む。一方 CHECK は「status = 'received' のときだけ、入荷日、本数、入荷分の印、入荷の送信ごとの番号が入る」と、received なら印が必須の形に読める。lotId は K5 の receiveLot の戻り値（StockLot）でしか分からないため、手順 2 の時点では印が空で、CHECK 違反になる。PostgreSQL の CHECK は後回し（DEFERRABLE）にできない。このままだと入荷が毎回失敗する。functional-design の entities.md も lotId に StockLot への参照を付けている | 次のどちらかに決めて、reliability-design と security-design に書く。(a) CHECK は「received 以外のとき 4 つが空」の一方向だけにし、received のときの印は、同じ取引の手順 4 を終えた後に有効になる扱いと明記する（印の必須は取引の最後の確かめで守る）。(b) 入荷分の識別子を先に決めてから手順 2 で一緒に書く（その場合、K5 の receiveLot にその識別子を渡せるか contract-summary で確かめる）。いずれの場合も、段ごとに失敗を差し込むテスト（NFR7.9）に、この順で制約を満たすことを足す | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-design/reliability-design.md > 押さえる順とロック待ち、scalability-design.md > NFR2.12、performance-design.md > NFR1.19、NFR1.22 | ロック待ち 3 秒と、同じ単品の待ち行列の数が合っていない。取引の中の目安は入荷 0.5 秒（95%）、発注の記録 0.3 秒。同じ単品に 10 人が同時に操作すると、最後の人の待ちは目安の上限で 10 × 0.5 = 5 秒、発注の記録だけでも 3 秒で、3 秒の上限（NFR7.14 の「10 人 × 20 回で lock-timeout 0」）に届くか超える。scalability-design は数え場所の待ち（10 × 0.1 = 1 秒）だけを確かめ、単品の押さえの待ちを足していない。また、50 回の同時入荷は、待っている要求も接続を 1 本持ち続けるので、接続 20 本では 30 件が接続待ちになる。「最後の 1 件の待ちは 1 秒に届かない」は、断り 1 件が数十ミリ秒として 49 件分の合計であり、20 ミリ秒を超えれば 1 秒を超えるため、根拠が足りない | 同じ単品の待ち行列を含めた最悪の待ちを計算し直す（取引の中の「目安」でなく、測った典型の時間と上限の両方で）。接続の数（20）と、待っている要求が接続を持ち続ける点を含めて、NFR7.10 の 50 回、NFR7.14 の 10 人 × 20 回のそれぞれで、lock-timeout が 0 になることを数で示す。足りなければ、ロック待ちか接続の数の仮置きを直す（要件の仮置きの確認の相手と時は要件のとおり） | New |
| R-03 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-design/reliability-design.md > 発注番号の数え場所の更新（擬似コード）、scalability-design.md > NFR2.12 | 数え場所の更新が `MAX(number_part) FROM purchase_order` を使うが、functional-design の entities.md に `number_part` という列はなく（purchaseNumber は「P」と 6 桁の文字）、V4 の索引の一覧（performance-design.md > 索引）にも載っていない。この読み取りは、数え場所の行を押さえたまま行われ、3 年で約 11 万件の表を全件読むと「押さえる時間 0.1 秒」の目安を超え、10 人の最悪の待ち 1 秒の見積もりも崩れる | 最大の番号を、主キー（purchase_number、桁をそろえた文字なので文字の順と数の順が同じ）の索引の端から 1 行で読む形に書き直すか、`number_part` の列と索引を V4 に足す。擬似コードと列の定義をそろえ、実行の計画を確かめるテスト（NFR2.11）の対象に加える | New |
| R-04 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-design/security-design.md > NFR3.17、NFR3.18、nfr-requirements/tech-stack-decisions.md > 仮の値 | 仮の値（本数の上限 100000 など）は「確かめの部品と表の制約の両方が `PurchaseLimits` の 1 つの定数を使う」と書かれているが、V4 の CHECK は SQL に書かれる固定の数で、Java の定数を参照できない。事業責任者の確認の後に定数だけを直すと、表の制約と食い違い、確かめを通った本数が表の制約で断られる（または逆）。tech-stack-decisions の「その定数だけを直す」と合わない | 上限を表の制約に入れるなら、定数を直すときに新しい移行（V 番号）を足す手順を決めて書く。または、上限の CHECK は表に持たず（`>= 1` と倍数の関係だけ）、上限は確かめの部品だけで守ると決める。どちらかを選び、tech-stack-decisions と security-design をそろえる | New |
| R-05 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-design/performance-design.md > NFR1.16 と 索引、scalability-design.md > NFR2.11 | 一覧は「発注番号の新しい順、直前の最後の番号より小さいものを 50 件」で、状態の絞り込みは `(status, expected_arrival_date)` の索引で引くとあるが、この索引は発注番号の順を持たない。入荷済み（年約 3.6 万件）や取り消し（少数）で絞って 50 件ずつ読むと、主キーの逆順を絞り込みつきで走査する（取り消しは全件近くを読む）か、絞った全件を並べ替えることになり、「読む行数は件数で決まる」「3 年でも索引が使われる」という記述が成り立たない | 状態で絞った一覧の並びに合う索引（例 `(status, purchase_number DESC)`）を V4 に足す。または、絞り込みつきの一覧の並びを入荷予定日の順に決め直し、前の画面の「最後の位置」の取り方もそれに合わせる。実行の計画のテストを、状態の絞り込みごと（入荷済み、取り消し、入荷待ち、未入荷）に書く | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-design/performance-design.md > 取引の外の読み取りの順序 手順 2 と 5 | 前の不足の保管は「ログインの一時の保管に、発注番号をキーに 5 分」とあるだけで、次が決まっていない。保管するもの（不足の一覧の何を、どれだけの大きさで）、保管の持ち主（担当者ごとの保管か。発注番号だけをキーにすると、別の担当者の同じ発注と混ざらないことの根拠）、結果の画面を再読み込みしたときの扱い（保管を使い切るのか、5 分間は何度でも比べるのか）、確定が断られた（重複の送信、期限切れ）ときの保管の残り方、5 分を過ぎた後の欠落（「比べられません」）の文言と記録。個人の情報は含まない前提も書かれていない。この一時の保管が U1 の設計にあるものかも、この単位の文書では確かめられない | 保管の内容、持ち主、使い切りか否か、5 分と欠落時の表示と記録を 1 段落で書き、保管が U1 の既存の仕組みであることを U1 の安全の設計の参照で示す。前の不足の読み取りは、重複の送信の断りでも走る点（無駄な 1 回）も扱いを書く | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-design/logical-components.md > 頼り方、テストの進め方の設計 | 「今日の作業の部品（U3）」は purchasing を呼び、purchasing は stockplanning（K5、K6）を呼ぶ。今日の作業の部品が stockplanning のパッケージの中にあると、stockplanning → purchasing → stockplanning の輪になる。ArchUnit で守る対象は、calculation が保存と画面に頼らないことと、purchasing が外へ送る部品に頼らないことだけで、「stockplanning と catalog は purchasing を呼ばない」と、今日の作業の部品の置き場所は規則に入っていない | 今日の作業の部品の置き場所を明記し、「stockplanning と catalog は purchasing に頼らない」「パッケージの輪がない」を ArchUnit の規則とテストの一覧に足す | New |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-design/reliability-design.md > 送信ごとの番号、security-design.md > NFR3.17 | 送信ごとの番号は「空でもよい」としながら、入口の確かめは「32 桁の 16 進数」を求める。空を許すなら、空のときは二重の送信を防げない（発注の記録の 2 回目が別の発注になる）ことになる。「空でないものだけ一意」の索引の条件（NULL か空文字か）も定まっていない | 画面を通る送信は必須とし、空を許すのは確認用のデータの投入だけか、空は断るのかを決める。索引の条件を `WHERE col IS NOT NULL` の形で書く | New |
| R-09 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/nfr-design/reliability-design.md > 控えと戻し NFR14.7 | 戻す手順は「2 つの表を落とす」だけだが、Flyway の履歴の行（V4）と、U3 の版が動くことを確かめる手順（履歴の行を消す、権限の付与を戻す）が書かれていない。押さえる順は単品、発注、数え場所と書かれているが、K4 の markUsed の押さえる行、planned_arrival の行がこの順のどこに入るかは書かれていない | 戻す手順に履歴の行の扱いと権限の戻しを足す。数え場所の後に取る押さえ（markUsed の行など）が、ほかの操作で逆の順に取られないことを 1 行で示す | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| nfr-design/traceability.json と nfr-requirements の ID の突き合わせ | 要件の表の NFR ID は全部 coverage にある。coverage にあって U4 の要件の表にないものは NFR1.1、NFR1.11、NFR1.14、NFR1.15、NFR2.9 の 5 件（どれも U1 から U3 の要件で、「U3 で満たす」と書いて OK にしている）。upstream_ids と coverage は 42 件で一致 | 手で足した分の追加自体は不整合ではない。ただし、これらの OK は U4 の設計が満たす意味ではなく、上流の単位が満たす意味なので、status を OK とするより別の表記（上流で満たす）にするのが読み手に正確。軽い指摘にとどめる。上の Critical は、traceability では OK と書かれているが（NFR7.9、NFR3.18）、設計の文書の中で順が矛盾している |
| テストの実行（`./gradlew verify` など） | 実行していない。この段階は設計で、コードがまだない | 80% と 95% の方針（logical-components.md > テストの進め方の設計）は、U1 から U3 と同じで、設計として妥当 |

### Summary

主な問題は、入荷の取引の順（発注を received へ更新した後で lotId を書く）が、`received` のとき印を必須にする CHECK と矛盾し、このままでは入荷が毎回失敗する点。次に、同じ単品の待ち行列と接続 20 本を含めた最悪の待ちが 3 秒の上限に収まることを数で示せていない点、数え場所の `number_part` が存在しない列である点、上限の定数と表の制約の食い違い、状態で絞った一覧の索引が並びに合わない点が、実装前に直すべき Major である。Major が 4 件、Critical が 1 件あり、NOT-READY とする。それ以外（前の不足の一時の保管、ArchUnit の規則、送信ごとの番号の空の扱い、戻す手順）は軽い。

Verdict: NOT-READY
