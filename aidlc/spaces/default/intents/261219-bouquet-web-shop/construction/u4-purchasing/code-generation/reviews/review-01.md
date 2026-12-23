## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | src/main/java/bouquet/purchasing/Purchasing.java > recordInTransaction（`store.insert`）と src/main/java/bouquet/catalog/CatalogStore.java > lockSuppliers（FOR UPDATE）、aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/code-generation/code-summary.md > 実物の確かめ 1 行目 | U2 と U4 で仕入先と単品を押さえる順が逆なのは事実で、U2 の `CatalogStatus.setActive` と `Catalog.changeItem` は仕入先を FOR UPDATE で押さえてから単品を押さえる。U4 の `record` は単品を FOR UPDATE で押さえた後に `purchase_order` へ INSERT する。この表の `supplier_id` は supplier への外部キーなので、INSERT は仕入先の行に FOR KEY SHARE を要求し、U2 の FOR UPDATE と衝突する。その結果、同じ単品の「停止、再開、変更」と「発注の記録」が重なると、`markUsed` と関係なく、必ず待ち合って行き詰まる。code-summary は原因を `markUsed(SUPPLIER)` とし「`is_used` がまだ偽の間だけで幅は狭い」と書いているが、これは誤り。`markUsed` は `WHERE NOT is_used` で、該当しない行は押さえず、しかも U2 は単品の登録や変更のときに仕入先を使用済みにするので、実際には何も起きない。本当の経路は外部キーの検査で、発注を記録するたびに起きる。被害は、PostgreSQL が約 1 秒で片方を 40P01 で終わらせ、データは変わらないことに限られる。U4 側は `lock-timeout`（原因 deadlock）で返るが、U2 側の `runInOneTransaction` には対応する変換がなく、エラー画面になりうる。本物の同時の再現はしていない（自己申告）。1 店舗の少人数の運用では起きる確率は非常に低い。 | (1) code-summary の原因の説明を、外部キー（FOR KEY SHARE と FOR UPDATE の衝突）に直し、「`markUsed` の幅は狭い」を削る。(2) 本人に、次のどちらかを決めてもらう。a. 直す: U4 の `record` で、単品の仕入先を読み、仕入先を押さえてから単品を押さえ、押さえた後に仕入先が変わっていないか確かめる（U2 の `lockSuppliersOf` と同じ形）。Catalog に公開の押さえ口が要る。b. 受け入れる: 起こる条件と結果を operations.md か未決の問いに書く。いずれにせよ、同じ単品の「停止」と「記録」の同時の実行で、データが壊れず、U4 が `lock-timeout`（deadlock）で返ることを確かめる統合テストを 1 件足すのが望ましい。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/code-generation/memory.md > Deviations と Open questions | code-summary の「計画からの差」6 に書いた規則の逸脱（`sed -i.bak` を `PurchaseConcurrencyTest` に、`sed -i` を `/dev/null` に、heredoc の `cat >>` を `tdd-evidence.md` と `contract-summary.md` に、空の python3 heredoc）が、memory.md の Deviations にない。code-summary には誠実に書かれているが、Deviations が逸脱の記録の正本である。また、U2 と U4 の押さえる順の逆と、仮の値 3 つの未確認が、Open questions にない。 | memory.md の Deviations に 4 つの逸脱を、Open questions に押さえる順の逆と仮の値 3 つを足す。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/code-generation/tdd-evidence.md > 手順 21、22、15、23 | 手順 21、22 の画面の部品は、テストより先に書かれ（Red なし）、ArchUnit の 4 規則（輪、calculation の純粋さ、外へ送らない、門を通る）は、違反するコードで Red を見ていない。TDD の進め方（team.md）からの逸脱で、開示はされている。後から書いたテストが欠陥を 1 件見つけたので、テストは本物だが、`purchasingChangesStockThroughTheGate` の規則が本当に効くことは確かめられていない。 | 一時的に `purchasing` から `runInOneTransaction` を呼ぶコードを足して、規則が失敗することを 1 回確かめ、結果を tdd-evidence.md に足す（コードは元に戻す）。 | New |
| R-04 | Minor | src/main/java/bouquet/purchasing/Purchasing.java > receiveInTransaction（手順 2 と 3 の順） | 設計 BR24.4 は「receiveLot、removePlannedArrival、発注の更新」の順だが、実装は「receiveLot、発注の更新、removePlannedArrival」。同じ取引の中で、押さえも済んでいるので、結果は同じで害はない。`changeArrival`、`cancel` の中の `putPlannedArrival`、`removePlannedArrival` の返り値は見ていないが、中の取引は外に合流して rollback-only にするので、部分的な変更は残らない（例外になる）。 | 設計の文言を実装の順に合わせるか、実装を合わせる。返り値を見ない理由を 1 行の注釈に書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u4-purchasing/code-generation/code-summary.md > 速さの測定、container の時間 | 測定は混雑下（負荷の平均 15 から 32）の 3 回で、目標を大きな余裕で達した（最大でも S2 の 1.05 秒、目標 2 秒）。混雑下の値は静かな PC の値より悪くなる向きなので、結論は弱まらず、開示も正しい。`container` の時間が未測定で、最初の push で測る約束は正しいが、27 分 53 秒の手元の値は、12 分と 15 分の閾値の約 2 倍なので、push 後に超えている可能性が高い。 | 最初の push の直後に `container` の時間を測り、cicd-pipeline.md か operations.md に 1 行足す。超えていれば、計画どおり本人に相談する。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `./gradlew calculationCoverage` | BUILD SUCCESSFUL（up-to-date。以前の成功の結果を再利用） | 2 つのパッケージの 95% の規則は成立。設定は 2 規則に分かれ（`element = PACKAGE`、`includes`）、tdd-evidence に片方を外すと割った側の名前で失敗した記録がある。再計測はしていない |
| source-manifest.json と git の変更ファイルの突き合わせ（aidlc/ を除く） | 差 0（manifest にない変更も、変更のない manifest の項目もなし） | 変更ファイル一覧は完全 |
| `./gradlew verify` | 再実行せず | 依頼どおり。開発担当の成功の報告（test 143、integrationTest 464、e2eTest 163、全体 95.1%、目標 80%）を、そのまま受け取った。独立の確認はしていない |

### Summary

設計と実装は一致している。4 つの書き込みはすべて `runChangingStock` から始まり、押さえる順は単品、発注、数え場所で、送信ごとの番号は部分一意索引と `DuplicateKeyException` の処理で二重の送信を 1 件にし、上限値は Java のみ（CHECK は形だけ）で、50 本の同時の入荷、10 人 × 20 回の同時の記録などのテストは期待を弱めていない。U2 と U4 の逆順は本物の行き詰まりの危険だが、開発担当の原因の見立て（`markUsed`）は誤りで、本当の原因は発注の INSERT の外部キー（仕入先への FOR KEY SHARE）であり、起きる条件は想定より広い。ただし、結果は片方の取引が終わるだけでデータは壊れず、確率も低いので、Critical ではなく Major とし、直すか受け入れるかを本人が決める。READY。
