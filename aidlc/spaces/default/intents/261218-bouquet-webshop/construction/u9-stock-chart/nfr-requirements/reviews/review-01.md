## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/nfr-requirements/security-requirements.md > NFR5.50 | 現在の CSP（`apps/bouquet/src/main/java/com/bouquet/web/ResponseHeaders.java`）は `default-src 'self'` だけで、`style-src` を別に持ちません。そのため `style` 属性と `<style>` ブロックは止まります（既存のテンプレートに `style=` は 0 件で、`app.css` だけで見た目を決めています）。NFR5.50 は「CSP を変えない」「インラインのイベント属性を入れない」とだけ書き、インライン style を禁じていません。棒の位置、高さ、色を `style="height:..."` で出す実装が条件に反しないまま書けてしまい、ブラウザーで棒が出ません。単体テストと MockMvc は、これを見つけられません。 | NFR5.50 に「`style` 属性と `<style>` を使わない。位置と大きさは SVG の属性（x、y、width、height）で、色は `app.css` のクラスで決める」を足します。確かめ方に、ブラウザーを使う画面テストで CSP 違反が 0 件（コンソールに出ない）ことと、SVG の許した属性の一覧に `style` がないことを加えます。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/nfr-requirements/performance-requirements.md > NFR1.44 | 「U6 の条件と同じ」と書きながら、測る量が U6 と違います。U6 の NFR1.32 は、数えた日が 1 年前の単品を、受注 36,500 件（1 日 100 件、1 年分）で測ります。NFR1.44 は、14 日前と 1 年前の両方を受注 9,000 件で測ると読めます。2 秒以内の条件が、U6 より軽い状態でしか確かめられません。 | NFR1.44 を、1 年前の単品は受注 36,500 件、14 日前の単品は 9,000 件（U6 の NFR1.31 と NFR1.32 の分け方）に直します。または、U6 の測定をそのまま再実行すると書きます。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/nfr-requirements/performance-requirements.md > NFR2.30 | 色の対比の値は、実際に満たしています。`bad` #9b1c1c は白地で約 8.15、緑 #1f5c43 は約 7.86 で、4.5 と 3 の両方を超えます。ただし条件は、対比を測る色を決めていません。数値の文字の色（機能設計は「濃い文字」とだけ）、目盛りの線と 0 の線の色が、値で決まっていません。 | 数値と日付の文字は `--text`（#1f2622）など、使う変数を名前で決めます。0 の線は 3 以上、目盛りの線は装飾として対象外と書きます。単体テストが読む色は、`app.css` の変数と同じ値であることを確かめます。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/nfr-requirements/tech-stack-decisions.md > NFR8.71 | 「グラフの部品が失敗しても表は出る」の失敗の範囲と作り方が、決まっていません。U6 の NFR8.56 は、読み取りの失敗のときに途中までの表を出さないと決めています。U9 の機能設計は「グラフだけの失敗の表示は置かない」としています。Thymeleaf の描画の途中で例外が出ると、応答はすでに出ており、表だけを残せません。失敗を黙って捨てると、U6 の NFR10.24（想定外のエラーはログに残す）とも合いません。 | グラフの値と SVG の部品を、描画の前に作り、失敗したらグラフの部品だけを渡さない（ログは NFR10.24 のとおり残す）と決めます。U6 の NFR8.56 との境目（読み取りの失敗は U6 のまま）を 1 行書きます。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u9-stock-chart/nfr-requirements/security-requirements.md > NFR5.50 | 確かめ方の「許した一覧」の中身が、どこにも決まっていません。一覧がテストに埋め込まれるだけだと、条件として見えません。 | 許す要素と属性（svg、g、rect、line、text、title の有無、role、aria-label、class、x、y、width、height、viewBox など）を、NFR5.50 か機能設計に書きます。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 番号の衝突の確認（construction 配下の NFR 番号を検索） | U9 の NFR1.44〜1.46、2.29〜2.32、3.9、5.49〜5.50、8.71、11.25〜11.26 は、ほかの Unit と重ならない。U8 の最大（1.43、2.28、3.8、5.48、8.70、11.24）の続きになっている | 問題なし |
| 対比の計算（WCAG の相対輝度） | #9b1c1c 約 8.15、#1f5c43 約 7.86（白地） | NFR2.30 の 4.5 と 3 を満たす |
| CSP の読み取り（ResponseHeaders.java） | `default-src 'self'; object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'` | インライン SVG の要素は動く。インライン style は止まる（Major の 1 件目） |
| 漏れの確認（NFR4、6、7、9、10 の N/A） | U9 がデータも個人情報も持たず、表も足さないので、N/A は妥当。NFR10 の N/A は、NFR8.71 の失敗のログと食い違う余地がある（Minor） | おおむね妥当 |

### Summary

U6 の条件との整合と番号は取れており、色の対比も足りています。ただし、CSP がインライン style を止めることが条件に書かれておらず（NFR5.50）、1 年前の単品の測定量が U6 より軽くなっています（NFR1.44）。この 2 件の Major は、Major が 2 件以下のため READY の範囲ですが、次の段階に進む前に直してください。
