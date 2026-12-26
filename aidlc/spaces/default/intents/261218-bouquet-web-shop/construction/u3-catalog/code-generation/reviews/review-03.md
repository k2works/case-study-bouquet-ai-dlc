## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | apps/bouquet/src/main/java/com/example/bouquet/productcatalog/application/ProductCatalog.java > updateLockedBouquet | 花束の変更は、直したあとの構成の花材しか押さえていません（`lockMaterials(recipeIds(registration), perRow)`）。設計は「花束、直す前と直したあとの構成の花材すべて」を押さえると定めています（reliability-design.md の押さえる行の表、rules.md の 311 行、contract-summary.md の 245 行）。このため、構成から花材を外す変更の途中でその花材を消すと、削除は変更の終わりを待たずに `inUse` で断られます。受注と削除の確かめがあるので、データは壊れません。ずれは memory.md の Deviations に書かれておらず、これを確かめる試験もありません。行ごとの待ち時間も、直したあとの花材の数だけで割っています | 直す前の構成（`current.get()` の構成）と直したあとの構成の花材を合わせ、番号の小さい順に押さえてください。行ごとの待ち時間の分母も、合わせた数にしてください。「花材を構成から外す変更の途中で、その花材を消すと、削除は変更の終わりを待つ」試験を CatalogLockingTest に足してください | New |
| R-02 | Major | apps/bouquet/src/main/resources/assets/app.js > sendPhoto、PHOTO_FAILED | 写真を預ける途中で故障すると、サーバーは U1 の故障の画面を返します。画面の側は写真の欄がないことだけを見て、「写真を確かめられませんでした。もう一度写真を選んでください」を示すため、記録の番号が利用者に出ません。NFR11.13 と observability-design.md は、番号を示し、画面の番号で記録の行が 1 つ見つかることを求めています。故障の試験は花材の登録と花束の登録だけで（CatalogScreensTest）、花材の変更、花束の変更、削除、写真の確かめの故障の試験はありません | 故障の答えから番号を読み、写真の欄に「写真を受け取れませんでした」と番号を示してください。花材の変更、花束の変更（写真を含む）、削除、写真の確かめで保存先などの故障を起こし、画面の番号で記録の行が 1 つ見つかる試験を足してください | New |
| R-03 | Minor | apps/bouquet/src/main/java/com/example/bouquet/staffui/SaveProblems.java > busy | 「混み合っている」の文が設計と違います。保存のときは、設計の「混み合っているため、保存できませんでした。もう一度「保存する」を押してください」ではなく「混み合っています。少し待ってから、もう一度お試しください」です。預けるときは、設計の「写真を受け取れませんでした。もう一度選んでください」ではなく PhotoPane.BUSY の別の文です。画面で答えが届かないときの文も、rules.md の 205 行と違います | 文を設計に合わせるか、変えた文を設計に反映し、memory.md の Deviations に書いてください | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/code-generation/traceability.json > coverage | U3 の NFR 要件の NFR11.13、NFR11.14、NFR11.15 が対応表にありません。「105 件すべて OK」には、この 3 件が含まれていません。NFR11.13 が抜けていることは、上の故障の番号の漏れと重なります | 3 件を upstream_ids と coverage に足し、それぞれ確かめている試験に結び付けてください | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/code-generation/memory.md > Deviations | テストを先に書く順番が守れなかった箇所があります（段 3 の一部はコンパイルの失敗だけを確かめた、Step 33 は画面の試験より先に app.js を書いた）。このチームの Testing Posture は tdd です。記録はされていますが、承認する人が知ったうえで受け入れる必要があります | 承認のときに依頼者に伝えてください。次の Unit では、画面の動きも試験を先に書いて失敗を確かめてください | New |
| R-06 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > 行 156（BR20.1 の上限）、行 417（BR22.7 の文の分岐） | 現在の決まりの本文に 12,000,000 が残っている。行 156 は「プログレッシブの JPEG が 12,000,000、それ以外が 50,000,000」、行 417 は「limit が 12,000,000 のとき」と書いている。同じ文書の行 11 の変更の記録と行 418 の文は 1,000 万に直っているため、文書の中で食い違う。コードは 10_000_000 で、BR20.1 を読んで実装し直すと 1,200 万に戻る。 | 行 156 と行 417 を 10,000,000（1,000 万画素）に直し、2026-12-25 の変更の記録と食い違わないようにする。 | New |
| R-07 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/contract-design/contract-summary.md > 行 241、行 264（CT3）。construction/u3-catalog/functional-design/entities.md > 行 66（BouquetPhoto の画素数の決まり） | 共有の契約 CT3 が、プログレッシブの JPEG の上限を 12,000,000、photoTooLarge の limit を 12,000,000 と書いたままで、2026-12-25 の変更の記録もない（`2026-12-25` の記載が 0 件）。entities.md 行 66 も 12,000,000 のままで記録がない。計画 Step 45 は entities と contract-summary を直す対象に挙げていたが、直っていない。CT3 は U3 の外の Unit も見る契約なので、実装と契約が食い違う。さらに logical-components.md（行 12、行 60）と tech-stack-decisions.md（行 51）は 2026-12-23 の記録だけで、2026-12-25 の記録がなく、Step 45 の「どの文書にも変更の記録の行を付ける」を満たさない。 | CT3（行 241、行 264）と entities.md 行 66 を 10,000,000 に直す。contract-summary、entities、logical-components、tech-stack-decisions に 2026-12-25 の変更の記録（元の決定は案 A の 1,200 万、理由は NFR2.9 の超過）を足す。 | New |
| R-08 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/code-generation/code-generation-plan.md > Step 46 と、code-summary.md > 「修正 1」と測定の表 | Step 46 の合格の条件は、`PhotoMemoryPerf` の最大が 64 MB の手前に 10 MB 以上の余裕を持つこと。実測は 56.8 MB で、余裕は 7.2 MB であり条件を満たさない。それでも Step 46 は `[x]` で完了になっている。計画は「超えたら止まって伝える」と定めたのは 64 MB を超えた場合だけで、10 MB 未満の場合は定めていない。見積もり（画素数に比例して 46〜54 MB）も外れており（実測 56.8 MB）、比例の前提が誤っていた。code-summary は「見込みより小さい」と書いて開示しているが、人の判断の欄は「さらに下げるかを決める」で終わり、Step 46 の完了と食い違う。 | Step 46 を未達として書き直す（余裕 7.2 MB、条件は 10 MB 以上）。見積もりが外れた理由（比例ではなかった）を残し、依頼者に「このまま 7 MB の余裕で受け入れるか、さらに下げるか」を決めてもらってから完了にする。 | New |
| R-09 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/code-generation/code-summary.md > 「修正 1」の「試験（TDD）」（行 99） | 計画 Step 42 は「失敗のコマンドと出力を code-summary.md に残す」と定めている。記録は「2 件の失敗を確かめてから」の 1 文だけで、コマンド、失敗した試験名、出力がない。行 64 の古い記録（段階 5）と同じ書き方で、この修正の Red の証拠にならない。TDD の順（先に期待を直し、失敗を確かめる）が守られたことを後から確かめる手段がない。 | Red のときに実行したコマンド（例：`PhotoCheckTest` と `CatalogMessagesTest` の実行）と、失敗した 2 件の試験名と失敗の文を書き足す。取れないなら、取れなかったと正直に書く。 | New |
| R-10 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/code-generation/unit-test-instructions.md > 行 111 | 試験データの説明に「1,200 万画素のプログレッシブの JPEG も、試験の中で作る。画素数の境目（プログレッシブの JPEG の 12,000,000 と 12,000,001）は…」とあり、現在の決まりとして 1,200 万が残っている。行 3 と行 68 は直っているため、同じ文書の中で食い違う。実際の試験は 1,000 万画素（4,000×2,500）で、境目は 2,501×3,999 になっている。 | 行 111 を 1,000 万画素と境目の実際の値に直す。 | New |
| R-11 | Minor | apps/bouquet/src/test/java/com/example/bouquet/productcatalog/domain/PhotoCheckTest.java > limitsProgressiveJpegPixels（行 91〜106） | 境目の試験が弱くなった。変更前は 2,557×4,693 = 12,000,001（上限を 1 画素超える）で「1 画素でも多ければ断る」を確かめていた。変更後は 2,501×3,999 = 10,001,499 で、上限を 1,499 画素超える値になり、DisplayName も「上限を超えれば」に弱めている。計画 Step 42 は「1,000 万 + 1」を求めていた。`>=` と `>` の取り違えの一部（1 画素差）を見逃す。基準の 64 MB や試験の条件そのものは弱めていない。 | 上限 + 1 画素になる幅と高さ（例：2,000×5,000 + 1 にはならないので、1 画素だけ超える組み合わせを選ぶか、幅と高さの組が作れないなら理由を書く）にして、「1 画素でも多ければ」の DisplayName に戻す。 | New |
| R-12 | Minor | apps/bouquet/src/test/java/com/example/bouquet/gateway/ConcurrentUsePerf.java > 行 55、aidlc/.../code-generation/code-summary.md > 行 36、行 38 | 5 MB 近くの JPEG と PNG（1,200 万画素、4,000×3,000）はふつうの JPEG と PNG であり、プログレッシブの上限（1,000 万画素）の対象外なので、これらの試験は壊れていない（`PerfPhotos.normalJpeg`、`normalPng` は NORMAL_WIDTH/HEIGHT のまま。プログレッシブを使うのは `largeProgressiveJpeg` と `PhotoMemoryPerf` の断る写真だけ）。ただし code-summary 行 36 は「12 件」の測りの記録のままで、修正 1 の「24 件通過」と数が合わず、どちらが現在の値か読み取れない。 | 行 36 の件数に、修正 1 の後の件数（24 件）との関係（数え方の違いか、件数が増えたか）を注記する。 | New |
| R-13 | Minor | aidlc/.../code-generation/traceability.json、code-generation-plan.md > Step 47 | NFR2.9 は PhotoMemoryPerf.java、NFR1.11 は CatalogSpeedPerf.java を指しており、どちらも実在し、今回の変更で直した試験なので対応は正しい。ただし traceability.json は Git の差分がなく、Step 47 が `[x]` なのに「直した」ことが読み取れない（対象のファイルは変わっていないので、直す必要がなかったのなら、その旨を計画に書くべき）。 | Step 47 に「traceability.json は対象のファイルが変わらないため直していない」と書くか、修正 1 に対応した記載を足す。 | New |
| R-14 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/code-generation/unit-test-instructions.md > 行 111（写真の試験データの節） | 現在の試験の手順に「画素数の境目（プログレッシブの JPEG の 10,000,000 と 12,000,001）」と残っている。1,200 万の時代の「上限 + 1」の値で、実際の試験（`PhotoCheckTest.limitsProgressiveJpegPixels`）は 4,000 × 2,500 と 282 × 35,461（10,000,002 画素）を使う。1 回目で直したはずの行の後半が直っていない | 「10,000,000 と 12,000,001」を「10,000,000 と 10,000,002（幅と高さが 65,535 以下の制約で 10,000,001 は作れない最小値）」に直す | New |
| R-15 | Major | docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md > 行 289（速さの測りの説明） | 現在の手順書に「1,200 万画素のプログレッシブの JPEG」と残っている（`PerfPhotos.largeProgressiveJpeg` と `PhotoMemoryPerf` は 1,000 万画素に変わった）。同じ手順書の写真の扱いの行は 1,000 万に直っているので、手順書の中で食い違う | 行 289 の「1,200 万画素のプログレッシブの JPEG」を「1,000 万画素」に直す | New |
| R-16 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/code-generation/code-generation-plan.md > 行 195（Step 46） | `[x]` を外したのは正しいが、見積もり（余裕 10 MB 以上）が外れた実測 56.8 MB（余裕 7.2 MB）の扱いが依頼者の判断待ちのまま。判断が出るまで、この Unit の修正 1 は完了と言えない。64 MB の基準は守られており、実測と見積もりの外れは code-summary 行 55 と 100 に正直に書かれている | 承認ゲートで、7.2 MB の余裕で受け入れるか上限をさらに下げるかを依頼者に決めてもらい、受け入れるなら Step 46 の基準を「7 MB 以上」に直して `[x]` にする。下げるなら表と文書を同じ手順で直す | New |
| R-17 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/code-generation/code-generation-plan.md > 行 191（Step 42） | `[x]` の Step 42 に「1,000 万 + 1 は photoTooLarge(10_000_000)」と元の計画のまま残り、実際は 10,000,002 画素。code-summary 行 100 には理由が書かれているが、計画の行には書かれていない | Step 42 の行の末尾に「10,000,001 は JPEG の制約で作れないため 10,000,002（282 × 35,461）にした」と一言足す | New |
| R-18 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/code-generation/code-summary.md > 行 100 | 見積もりが外れた理由が「メモリーが画素数に比例せず、固定の分が含まれるためと考えられる（未検証）」と推測のまま。上限をさらに下げるかの判断材料としては弱い | 判断の前に、たとえば 800 万画素など 1 点を測って比例か固定分かを確かめ、結果を書く（任意） | New |

> R-01 Not re-checked this round

> R-02 Not re-checked this round

> R-03 Not re-checked this round

> R-04 Not re-checked this round

> R-05 Not re-checked this round

> R-06 Not re-checked this round

> R-07 Not re-checked this round

> R-08 Not re-checked this round

> R-09 Not re-checked this round

> R-10 Not re-checked this round

> R-11 Not re-checked this round

> R-12 Not re-checked this round

> R-13 Not re-checked this round

### 1 回目の指摘への直しの確認

- 現在の決まりの 12,000,000 の直し：rules.md 行 156、417（10,000,000 と 1,000 万）、entities.md 行 68、contract-summary.md 行 243、266、security-requirements.md 行 56、57 は直っていた。残りは上の 2 件（unit-test-instructions 行 111 の後半、手順書の行 289）。過去の記録（2026-12-23 の行、functional-spec の変更表 399、407、logical-components 行 62、計画の行 87 と 18）は意図どおり残っている
- 変更の記録の行：entities.md 行 9、contract-summary.md 行 11、logical-components.md 行 14、tech-stack-decisions.md 行 52 に 2026-12-25 の行があることを確かめた
- Red の記録：code-summary.md 行 99 に `Tests run: 16, Failures: 2` と失敗した 2 件の名前があり、足りている
- Step 46：`[x]` が外れ、code-summary に見積もりの外れと依頼者の判断が書かれている。正直に直った（判断待ちは上の Major）
- PhotoCheckTest の境目：282 × 35,461 = 10,000,002 を計算で確かめた。4,000 × 2,500 = 10,000,000 は通し、DisplayName も直っている。`PhotoCheck.MAX_PROGRESSIVE_JPEG_PIXELS`（行 29）と `CatalogMessages`（行 27、79）の上限と文の数字もそろっている。コードに 12_000_000、2_557、4_693 は残っていない
- 速さの件数：code-summary 行 36 に「修正 1 の前の記録で、修正 1 のあとは 24 件」と注記があり、食い違いは解消した

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| grep（12,000,000、12,000,001、1,200 万 を U3、docs、apps で検索） | 現在の決まりとして残るのは 2 件（unit-test-instructions 行 111、手順書の行 289） | 上の Major 2 件 |
| git diff（apps の 7 ファイル） | 上限の数字、文、試験、PerfPhotos だけの変更 | 範囲が最小で、64 MB の基準と 5 MB、5,000 万画素は動いていない |
| bouquet:verify、bouquet:perf | 依頼者が通過を報告（verify は 1,443 + 246 件、失敗 0、perf は 24 件）。再実行はしていない | 結果は依頼者の報告に基づく |

### Summary

コードと試験の上限はそろい、64 MB の基準は動かしておらず、1 回目の指摘の大半は直っている。残りは文書の数字の取りこぼし 2 件（Major、1 行ずつの直し）と、余裕 7.2 MB の受け入れを依頼者が決める Step 46（Minor、判断待ちとして正直に記録済み）で、Major は 2 件以下のため READY とする。承認の前に、行 111 と行 289 の直しと、Step 46 の判断を求める。
