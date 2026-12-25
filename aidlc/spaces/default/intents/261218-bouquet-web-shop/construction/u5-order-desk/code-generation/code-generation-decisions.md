# コードの計画で決めたこと：U5 受注の確認

依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、どの質問もおすすめ（A）を選びました。最後の承認で、まとめて見直せます。

このファイルは、計画を作るために決めたことの記録です。エンジンが計画の承認に使うファイル（`code-generation-questions.md`）とは別のものです。

## Q1 試験の印

U5 で足すか書き直す試験を、どう絞って動かせるようにしますか？

A. JUnit の印 `u5` を付ける。U1 から U4 の試験を書き直したときは、元の印（`u1`、`u3`、`u4`）も残す（おすすめ。U3、U4 と同じ形で、[試験の動かし方](unit-test-instructions.md)のコマンドが 1 つの印で絞れる）
B. クラスの名前の決まりで絞る
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q2 `listOrders` の新しい形と、今の形の扱い

今の `Ordering.listOrders(OrderScope, now)` は、今日以降の全件を返します。CT5 は、OrderQuery（scope、deliveryDate、shippingDate、任意の page）と OrderPage を決めています。

A. `listOrders(OrderQuery, now)` と `OrderPage` に置き換える。page を省いたときは CT5 のとおり全件を返す。今の形を呼んでいるのは `OrdersController` と `OrderingTest` だけなので、両方を新しい形に直し、今の形は残さない（おすすめ。窓口が 1 つになり、「page を省くと全件」の契約もそのまま守れる）
B. 今の形を残し、新しい形を足す。同じことをする窓口が 2 つになる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q3 保存先の窓口（`OrderRepository`）の読み取りの名前と形

LC18 は、件数、選べる出荷日、1 ページ、1 件と必要な花材の読み取りを足すとしています。SC15 は、上限と位置を受注を探す条件から受け取るとしています。

A. 今の `findShippingFrom` を、次の 5 つに置き換える
   - `count(OrderSearch)`：件数
   - `shippingDates(OrderSearch)`：範囲の中の重ならない出荷日（範囲の向きの順）
   - `findPage(OrderSearch)`：並べた受注。上限と位置は `OrderSearch` から読む。ページがないときは全件
   - `find(OrderNumber)`：受注 1 件（なければ空）
   - `requiredMaterials(OrderNumber)`：必要な花材の行

   試験の中で `OrderRepository` を自分で作っている 2 つ（`OrderingTest` と `OrderInputExamplesTest` の中の偽の保存先）は、新しい窓口に合わせて直す。動きを変えない直しなので、構造の変更として別のコミットにする（おすすめ。読み取りごとに 1 つの問い合わせになり、PD23 と PD25 と 1 対 1 で対応する）
B. 1 つの窓口 `list(OrderSearch)` に、3 つの問い合わせの答えをまとめて返させる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q4 S2 の部分の名前、操作の場所の移し先、試験の印

機能の設計の「後のステージに引き継ぐこと」は、名前を Code Generation で決めるとしています。

A. 次のとおりにする。今の試験が使う `order-row`、`order-count`、`notice-info` は、名前も意味も変えない（おすすめ。U1、U6 の今の試験を書き換えずに通せる）
   - 入れ替える部分：`data-part="orders"`。知らせの場所は `data-part-status` の `p` 1 つで、試験の印は `order-count`
   - 操作の場所の移し先：一覧の表の枠 `id="orders-table"`、内容の見出しと見つからない文と読めない文 `id="order-detail-heading"`、届け日の選択欄 `id="delivery-date"`（出荷日は `id="shipping-date"`）
   - 試験の印：`order-scope`（範囲の fieldset）、`delivery-date-filter`、`shipping-date-filter`、`order-pages`（ページの移動）、`order-page-range`（「51 から 100 件 / 全 230 件」）、`order-mark`（目印の欄）、`order-detail`、`order-not-found`、`order-detail-failed`、`orders-failed`、`filter-clear`（「絞り込みを解く」）
B. 部分ごとに新しい名前を付け直し、今の印も変える
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q5 一覧を読めないときの画面

BR32.1 と OD12 は、500 で、S2 の見出しと文と番号だけを示し、入れ替える部分を入れないとしています。

A. 同じひな型 `staffui/orders.html` の中で、故障のときだけ見出しと文と番号を示す形にする。共通の誤りの画面（`gateway/staff-error.html`）は使わない。文の作り方は `SaveProblems.fault` と同じにする（おすすめ。スタッフの見出しの帯と S2 の見出しが残り、ほかの画面の故障の動きを変えない）
B. 新しいひな型 `staffui/orders-failed.html` を作る
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q6 速さの測りの名前と、過去 5,000 件の測りの置き場所

PD27 は、名前を Code Generation で決めるとしています。SC15 は、過去 5,000 件をほかの測りとは別の起動で測るとしています。

A. S2 の項目を `OrderDeskSpeedPerf` にまとめる。過去 5,000 件の測りは、別のクラス `PastOrdersSpeedPerf` にし、自分の試験用のフォルダーと起動を持つ。どちらも `bouquet:perf` で動き、結果は `apps/bouquet/target/perf` に残る（おすすめ。U4 の `OrderSpeedPerf` と同じ形で、5,000 件のデータがほかの測りに混ざらない）
B. 1 つのクラスの中で、測りごとに起動し直す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q7 受注番号に頼る今の試験の直し方

NFR Design の Q8 で、番号を文字で固定せず、最初の状態の受注の件数から期待を作ると決めました。

A. 試験用の部品 `StaffSeed` に `SAMPLE_ORDERS = 7` を置く。`OrderScreenIT` と `SavedDataSurvivesIT` は、期待する番号を `"A-%04d".formatted(StaffSeed.SAMPLE_ORDERS + n)` で作る。`ResetCommandTest` に、作り直したあとの受注の数がこの定数と同じであることの確かめを足す。動きの変更（`SampleData` の 3 件）と同じコミットに入れる（おすすめ。3 件を足すコミットだけを見れば、なぜ試験が変わったかが分かる）
B. 番号を `A-0008` から始まる文字に書き直す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q8 1 ページの件数を StaffUI に伝える形

NFR Design の Q11 で、50 は `ordering.domain` の定数 1 つだけに書き、StaffUI は `ordering.application` の公開の定数を使うと決めました。

A. `ordering.domain` の `OrderSearch.PAGE_SIZE = 50` を正本にし、`ordering.application` の `OrderPage.PAGE_SIZE = OrderSearch.PAGE_SIZE` を置く。StaffUI は `OrderPage.PAGE_SIZE` だけを使う。ArchUnit の今の規則（StaffUI は `application` だけに頼る）で、StaffUI が `domain` を直接使っていないことを確かめる（おすすめ。数の値を書くのが 1 か所になり、部品の境目の規則も変えない）
B. `OrderPage` に、示している件の始まりと終わり（51、100）を持たせ、StaffUI は件数を使わない
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q9 10,000 文字のアドレスの答え（コードの見直し R-01）

NFR7.26 と SD29 は「Tomcat が 400 で断る」と書いていますが、今の Tomcat は 414（アドレスが長すぎる）で断ります。アプリに届かず、故障の記録が増えないことは同じです。

A. 実装のとおり 414 を受け入れ、NFR7.26 の確かめ方と SD29 の「400」を「414」に直し、それぞれの変更の記録に行を足す（おすすめ。断る役は Tomcat で、アプリの動きは変わらない。設定を変えて 400 にすると、守りの上限に手を入れることになる）
B. Tomcat の設定を変えて 400 にする
X. Other (please specify)

[Answer]: A
調整役からの指示（見直しの Minor 6 件の直し。決めることはおすすめの A で決める）により、おすすめを選びました

## Q10 NFR9.20（人による確かめ）の追跡の書き方（コードの見直し R-02）

A. traceability.json の NFR9.20 の行を、自動の試験ではなく、人が確かめるための写真を残す試験（`OrderDeskUsabilityIT`）を指したまま、状態を「人の確認待ち」とわかる形にする。人が写真と画面を確かめるまで、済んだものとして扱わない（おすすめ。追跡の検査は通しつつ、まだ済んでいないことが記録に残る）
B. NFR9.20 を追跡の表から外す
X. Other (please specify)

[Answer]: A
調整役からの指示により、おすすめを選びました

## Q11 `OrderSearch.ordering()` の扱い（コードの見直し R-04）

`ordering()` は本番のコードから呼ばれず、実際の並びは `JdbcOrderRepository` の SQL が決めています。BR29.2 の並びが 2 か所に書かれていました。

A. `ordering()` を本番のコードから消す。偽の保存先（`OrderingTest`）の並びは試験の側に置き、BR29.2 の例（A-9999 の次が A-10000 を含む）は、SQL の並びを確かめる `OrderListQueriesTest.sortsLikeExample` に移す。`OrderSearchTest` の並びの 2 つの試験は、移したので消す（おすすめ。変更が小さく、並びの定義が SQL の 1 か所になる）
B. `ordering()` を残し、SQL と同じ結果になることを確かめる試験との関係をコメントに書く
X. Other (please specify)

[Answer]: A
調整役からの指示により、おすすめを選びました

## 本人に聞くこと

- 過去 5,000 件の最後のページが 2 秒を超えたときの扱い（SC15）。出荷日と受注日時の組の索引を足すと表の形の番号が変わるので、そのときは計画の Step 39 で止まって聞く
- 作り直しの文が「受注 7 件」になること、最初の状態のあとの受注の番号が `A-0008` から始まること（NFR13.10、RD46）。依頼者の手元のデータのファイルを作り直すかどうかは、最後の承認のときに聞く
- U4 で残った「花材の番号を受け取る記録の書き方にも、同じ確かめを当てるか」は、U5 の範囲の外で、計画に入れていない。最後の承認のときに、もう一度聞く
- 統合先へのまとめと push の時期と宛先（最後の承認のときに聞く）
