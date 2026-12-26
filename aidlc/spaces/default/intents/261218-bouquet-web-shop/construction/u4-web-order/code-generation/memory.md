<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-23T11:00Z — 計画は U3 と同じ形の 5 つの段階、48 の Step にし、決めたことは code-generation-decisions.md に Q1 から Q8 として書いた; code-generation-questions.md はエンジンが計画の承認に使うため
- 2026-12-23T11:00Z — 表の形を変えないので、Assumptions と Adds の行は置かない。BAD_FORMAT と resent は上流（SD23、CT4）が求める値で、保存先の列ではない; 計画の決まりの「上流が求めない要素」に当たらないため

- 2026-12-23T11:30Z — Step 1 の土台：変える前の `npx gulp bouquet:verify` は 605 と 114 の試験が通り（14 分 20 秒）、印 `u4` は `mvn -B -ntp -f apps/bouquet/pom.xml test -Dgroups=u4 -Dtest=OrderTextTest` で 1 つの試験だけを選べた; 試験の動かし方の文書のコマンドのまま動いたため
- 2026-12-23T11:30Z — 書き方の検査（Spotless）は validate で動くので、試験を動かす前に毎回 `mvn -B -ntp -q -f apps/bouquet/pom.xml spotless:apply` で整えた; 手で整えると、赤を確かめる前に検査で止まるため
- 2026-12-23T11:30Z — 例の表の届け日は `{ "daysAhead": N }`、誤りの文の範囲は `{period}` と書き、組み立ては試験の `ordering.OrderInputExamples` 1 つにした。Jackson 3 は web の部品にすでに入っていて、新しいライブラリではない（`mvn dependency:tree` で確かめた）; Q4 の A のとおり、3 つの比べ方が同じ組み立てを使うため
- 2026-12-23T11:30Z — 例の表の serverOnly の行は、選べない届け日（前、あと、読めない）と、1 行の入力欄に入らない改行と、CR だけの改行の 6 行にした; 画面の選択欄と 1 行の入力欄からは送れない値で、理由を note に書いたため

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-23T11:00Z — U3 のスタッフの記録の確かめを、名前の挙がった 2 つに busyForBouquet を足した 3 つの書き方にした（Q6）; busyForBouquet も花束の番号を受け取る同じ形の危険で、確かめを 1 か所に置けば足すのは呼び出しだけのため

- 2026-12-23T11:30Z — 赤の順が崩れた：Step 4 と Step 5 の試験は 1 つのファイルにまとめて書き、一緒に赤を確かめた（65 件中 48 件が失敗、残りは受け付ける例）。W29 の 13 行をそのまま並べた試験は、実装のあとに足したので、最初から通った; 13 行のうち 12 行は先の試験に同じ値で入っていて、まとめた形を足しただけのため
- 2026-12-23T11:30Z — 赤の順が崩れた：Step 10（checkOrder と placeOrder を決まりに替える）は、Step 6 で `OrderRequest.errors` を決まりに替えたときに一緒に入った。そのため Step 9 の例の表の試験（比べ方 (1)）は、書いたときに最初から通った; checkOrder の誤りは `OrderRequest.errors` 1 か所で作っていて、placeOrder の `missingFields` も消したため。表の試験が意味を持つことは、(a) の確かめ（表と答えに badFormat などの組が出る）で見た
- 2026-12-23T11:30Z — Step 13 の同時の試験は、書いたときに最初から通った; U3 の押さえる順番（RD23）で、確定と花束の変更がすでに 1 件ずつ進むため。計画の Step 13 も「Red、Green」とし、作りの変更を求めていない
- 2026-12-23T11:30Z — 新しい決まりで通らなくなる U1 の試験を書き直した。OrderingTest の「前後の空白と改行」（電話番号 "0" と "1"）と「個人情報が出ない」（電話番号とメールアドレスに "目印"）、OrderScreenIT の「キーボードだけで注文できる」（すべての欄に "000"）。電話番号とメールアドレスは正しい形の架空の値にし、個人情報の確かめは電話番号とメールアドレスの値でも行う; U4 の BR23.2 と BR23.3 で、前の値は誤りになるため
- 2026-12-23T11:30Z — `resent` は `PlacementResult.Placed` の最後の項目に足し、U1 の試験の `Placed` の作り方に値を足した; 新しい項目を最後に置くと、今の項目の意味が変わらないため
- 2026-12-23T11:30Z — 試験のファイルの不要な import を 1 か所、シェルの sed で消した; 決まりではファイルの道具で直すべきだったので、以後はファイルの道具だけを使う

- 2026-12-23T11:35Z — U1 の OrderPlacementTest の「同じ値を同時に 2 回送る」は、2 つの答えが等しいことを見ていたので、受注番号が同じで、あとの 1 つだけに resent が付くことを見る形に直した; U4 の CT4 で、あとから着いたほうは送り直しとして返すため
- 2026-12-23T11:35Z — 段階 1 のコミット 04ef62c の時点では、C2 の受け付け（OrderEntryController）は、メッセージとメールアドレスの誤りと、tooLong と badFormat の文をまだ持たない。その誤りが返ると、画面は確認の故障の文を示す; 文と属性は計画どおり段階 3（Step 23、Step 24）で作るため。統合先に入れる前に直る
- 2026-12-23T11:35Z — 段階 1 の verify：単体 759、画面 114、失敗 0、行のカバレッジ 96.3%、domain 98.4%、13 分 42 秒

- 2026-12-23T11:50Z — 確定の記録の行は、今の書き方に合わせて `op=placeOrder kind=refused reason=quoteChanged bouquet=…`、`op=placeOrder kind=slow elapsedMillis=… result=…`、`op=placeOrder kind=done order=… resent=true differs=true` にした。設計の OD9 の例（`placeOrder refused kind=quoteChanged`）とは語の並びが違う; U3 の busyForBouquet と同じ `kind=refused reason=` の形にすると、記録を読む側が 1 つの形で読めるため
- 2026-12-23T11:50Z — 時間がかかった行は、受注ができたとき（slowForOrder、受注番号を添える）と、できなかったとき（slow、結果の種類）の 2 つの書き方に分けた; 受注番号を空にできる引数を作ると、欄の値を受け取らない決まり（SD28）を引数の型で確かめにくくなるため
- 2026-12-23T11:50Z — `doneForOrder` は、引数 2 つの形を 4 つの形（受注番号、resent、differs）に替えた。呼ぶのは確定の受け付けだけ; 使わない形を残さないため

- 2026-12-23T12:40Z — 段階 2 の最初の verify で、U3 の画面の試験（CatalogEditScreenIT.choosesPhoto）が 1 回落ちた。預かった写真の大きさを、読み終える前に 1 回だけ読んでいた。U4 の変更とは関わりがないが、verify を通すために、待つ確かめ（hasJSProperty）に替え、別のコミット（e5faf7e）にした; 計画にない試験の直しだが、確かめる中身は変えていないため
- 2026-12-23T12:40Z — Step 20 の壊せる部品は、初めに final にしたため、Spring が包めずに試験の組み立てが壊れた。final を外した; 本物の保存先と窓口は、組み立ての仕組みが包むため
- 2026-12-23T12:40Z — 段階 2 のコミット 60d12a4 と Step 20 のコミット e3fe43b は、同じ 1 回の verify（単体 784、画面 114、失敗 0、カバレッジの下限を満たす、14 分 21 秒）で確かめた。Step 20 は試験のコードだけなので、段階 2 の動きに関わらない; 20 分の verify を 2 回に分けないため

- 2026-12-23T13:40Z — Step 24 の C2 の組み立て（決まりと文の属性、欄ごとの文の表）は、計画の `OrderEntryController` の中ではなく、`storefrontui` の部品 `EntryScreen`（と、欄の表 `EntryField`、属性の `ScreenRule`）に置いた; 確認、確定の invalidInput、戻る操作の 3 つの受け付けが同じ組み立てを使うので、受け付けどうしが呼び合わないようにするため
- 2026-12-23T13:40Z — C1 の故障の記録の操作の名前を `showBouquets` から OD8 の `listBouquets` に替え、U1 の試験（OrderScreensTest.explainsUnreadableBouquets）の期待も替えた。U1 の showsMissingFields は、誤りの文が欄の属性（data-message-required）にも出るようになったので、「文がない」ではなく「一覧の項目と欄の下の文がない」で確かめるように書き直した
- 2026-12-23T13:40Z — Step 26 の戻る操作の試験を通すため、Step 37 に置いていた 2 つのもの（`storefrontui/parts` の、移すかを引数で受け取る誤りの一覧と、C3 の「入力に戻って直す」のフォーム）を、この段階で作った。送るまとまり（data-sending-group）と pageshow の戻しは Step 37 のまま; 届け日の欄にだけ印を付けることは、戻る操作の受け付けの答えで確かめる決まりのため
- 2026-12-23T13:40Z — Thymeleaf の部品の中で、地図を `rules[id]` と引くと、SpEL は "id" という文字の鍵で引いて null になった。`rules.get(id)` で引く; 試験の画面の誤りが、故障の画面として出て分かった
- 2026-12-23T14:20Z — 確定の断りの C3 は、`RefusalScreen`（storefrontui）で作る。置く操作は `actions`（place、chooseDate、bouquets）の 1 つの値でひな型に渡す。C2 を返す 3 つの受け付けは `EntryScreen.returning` で、届け日がいまの範囲の外なら選び直してもらう; 確定と戻る操作で、同じ確かめを 2 か所に書かないため
- 2026-12-23T14:20Z — U1 の試験 `OrderScreensTest.refusesChangedOrder` と `keepsConfirmationOnFault` の期待を、U4 の答えごとの画面（BR24.3 から BR24.6、BR26.1）に合わせて直した。置く操作の確かめは `PlacementAnswersTest` に移した
- 2026-12-23T14:20Z — Step 29 の Red は、試験だけの `SteppedMonotonicClock` が、まだない `MonotonicClock` を継ぐためのコンパイルの失敗で確かめた（動きの失敗では確かめていない）
- 2026-12-23T14:20Z — Step 31 と Step 32 の試験は、書いてすぐに通った。戻る操作と日付の確かめは Step 26 と Step 28 で、作り直しの花束は今の架空のデータで、すでに満たしていたため。日付の境目の試験のため、試験の時計 `countedClock` に、決まった時刻を返す間の操作（`at`）を足した
- 2026-12-23T14:45Z — 段階 3 の verify（verify-stage3.log）：単体と受け付けの試験 854 件、画面の試験 114 件、失敗 0、行のカバレッジ全体 96.4%、domain 98.4%、14:11。bb2bfdb でコミットした
- 2026-12-23T14:45Z — 段階 3 は、`EntryScreen` などへの切り出し（構造）と新しい動き（動作）を 1 つのコミットにした。切り出しは Step 24 の Green と同時に、新しい動きを通すために行ったので、分けられなかった; 構造と動作を分ける規律から外れた
- 2026-12-23T15:40Z — Step 34 の Red：誤りのある行がすべて受け取る側へ送られ（送信 1 回）、直した欄の文が消えないことで失敗を確かめた。Step 35 で `app.js` に確かめを足して通した。U1 の OrderScreenIT もそのまま通る
- 2026-12-23T15:40Z — 送るまとまりを作ったとき、送信の知らせの中でボタンを押せなくすると、押したボタンの名前と値（purpose）が送られず、「届け日を選び直す」が「入力に戻って直す」として届いた。送る中身が決まってから押せなくする（`setTimeout`）; Step 36 の試験の失敗で分かった
- 2026-12-23T15:40Z — Step 36 の「ブラウザーの戻るで C3 に戻る」は、C3 を保存させない（no-store）ため、Chrome と Edge ではページを作り直そうとして ERR_CACHE_MISS になり、試験できなかった。ページを残すブラウザーで戻ったときの `pageshow` を起こして、押せる状態に戻ることを確かめる形に変えた; 設計からのずれ。no-store は SD のとおり残す
- 2026-12-23T15:40Z — Step 36 で試験に入れなかったもの：届け日のほかに 2 つの欄の誤りがある「届け日を選び直す」の C2（戻る操作は確かめをしないので、この形の画面は作れない）、キーボードだけの戻る操作と届け日の選び直し、axe の 9 つの状態のうち C4 と送れなかった C3（U1 と U3 の画面の試験で確かめている）; 範囲を狭めた
- 2026-12-23T15:40Z — Step 38 と Step 39 の試験は、書いてすぐに通った。Step 39 は、保存を遅らせる部品が試験のアプリにしかないので、`RunningApp` ではなく、試験のアプリ（`EntryTestApp`）の上で Playwright を動かす `gateway/SlowPlacementScreenIT` にした; 設計からのずれ
- 2026-12-23T16:20Z — 段階 4 の最初の verify（verify-stage4.log）は、U1 の LoginScreenIT.disablesButtonWhileSending で 2 件失敗した。押した直後にボタンが押せないことを求める試験で、先の `setTimeout` の直し方では満たせなかった。押したボタンの名前と値を見えない欄に写してから、すぐに押せなくする形に直した（戻ったときの pageshow で写しを除く）; 前の直し方は、ほかの画面の決まりを崩していた

- 2026-12-23T16:50Z — 段階 4 の verify（verify-stage4b.log）は、単体 857 件、画面 129 件、失敗 0、行のカバレッジ全体 96.4%、domain 98.4%、BUILD SUCCESS、16:10。PC の中だけで 353b048 にコミットした。単体の 857 件には、段階 5 の FullInputsTest（3 件）が作業の木にあったため含まれる（段階 5 のファイルはコミットに入れていない）
- 2026-12-23T16:55Z — Step 41 は、FullInputs（上限いっぱいの値）を先に書き、FullInputsTest をあとから書いた。TDD の順と違う。測りのデータを組み立てる試験の道具で、プロダクションのコードではないため
- 2026-12-23T16:55Z — Step 43 は、新しい試験を足さず、PerfSeed の受注を上限いっぱいの入力に替えたことで、今の ScreenSpeedPerf（C1 から C4、S2、S3）が上限いっぱいの受注 1,000 件で測るようにした。報告の注記を直した
- 2026-12-23T16:55Z — Step 44 の確定の断りは、スタッフが価格を直す代わりに、得意先が確認のときと違う価格を送って起こした。スタッフが価格を直すと、ほかの得意先の確定も断られ、答えの番号で失敗を数えられなくなるため。サーバーから見ると、確認のときと今の価格が違うという同じ道を通る。アプリは `JAVA_TOOL_OPTIONS=-Xmx512m` で起こす
- 2026-12-23T16:55Z — Step 45 の「止めて詰め、起動し直してもう一度止める」は、画面のアプリの代わりに、作り直しと同じ部品の組（ResetConfiguration）を 2 回開き、DatabaseCompaction で詰めてから閉じる形にした（DataFileSizePerf）。RunningApp は強制終了で止めるため、止めるときに詰める動きを起こせない

- 2026-12-23T22:47+09:00 — Step 45 の DataFileSizePerf で、データのファイルが上限を超えた。入れた直後 322.1 MB、止めて詰めたあと 322.1 MB、起動し直して止めたあと 322.1 MB（322,056,192 バイト、上限 300 MB）。作り直したあとは 45.1 KB（reset.md）、U3 の測りのデータ（写真 50 枚、短い受注 1,000 件）は 284.7 MB だったので、上限いっぱいの受注 1,000 件で約 38 MB 増えた。計画のとおり、ここで止まり依頼者に報告する。上限も測るデータも変えていない
- 2026-12-23T22:47+09:00 — 同じ回の OrderSpeedPerf は、試験の作りの誤りで、1 回目の「確定 placed」が 409 になって止まった（速さの判定の前）。直していない。Step 41 から 45 には印を付けず、段階 5 はコミットしていない
- 2026-12-23T23:00+09:00 — 依頼者の決定（統括からの知らせ）で、NFR2.14 の上限を 350 MB にした。U3 の NFR2.11（写真だけで 300 MB）は残す。NFR2.14、SC13、計画の 15 行目と Step 45、試験の動かし方、Q8 に、変更の記録を 1 行ずつ足し、`DataFileSizePerf` の上限も 350 MB にした。測り直しは 322.1 MB で合格。計画のファイルは印を付けるだけという決まりがあるが、統括の指示で 2 か所の文を直した
- 2026-12-23T23:00+09:00 — OrderSpeedPerf の 409 は、試験の組み立ての誤りだった。C3 の見えない欄を名前ごとの地図に読んでいたので、構成の 10 行のうち最後の 1 行だけが送られ、quoteChanged になった。C3 のフォームの HTML をそのまま送り、替える値だけを書き換える形に直した。結果の画面の文を、違う答えのときの失敗の文に添えるようにした
- 2026-12-23T23:00+09:00 — Step 46 の写真は、使い捨ての試験 `U4Screenshots`（試験のアプリの上で Chrome を動かす）で 28 枚撮り、撮ったあとにファイルを消した。「送っている間」は確定の送信を止めて、「直した内容の送り直し」は 1 回目の確定の答えを捨ててから名前を直して送り直して、「quoteChanged」は保存先の価格を 6,000 円にして起こした; コミットしない道具のため
- 2026-12-23T23:00+09:00 — bouquet:perf（perf-u4b.log）はすべて合格、11:55。OrderSpeedPerf はどの答えも 20 回中 20 回が 2 秒以内（最大 11 ms）、画面での確かめは最大 34.1 ms。S2 は最大 247 ms、S3 は最大 155 ms、C4 は最大 79 ms。8 人の同時利用は -Xmx512m で失敗 0、受注番号の重なり 0
- 2026-12-23T23:50+09:00 — 最後の verify（verify-final.log）は、単体 857 件、画面 129 件、失敗 0、行のカバレッジ全体 96.4%、ordering の domain 99.2%、15:51。段階 5 を 4c1dfc4（測り）と 1822678（手順書）に分けてコミットした。traceability.json は --write-upstream で作り、埋めたあと、なしで通した（pass、findings 0）。NFR9.16 は人の確かめなので N/A にし、写真を添えた
- 2026-12-24T00:30+09:00 — レビュー 1 回目（review-01.md）の指摘を直した。R-03（Minor 1）は、`EntryFlowScreenIT.checksReplacedEntry` を先に書き、Chrome と Edge で失敗することを確かめた（欄を離れても `#recipientName-error` が残る、303 行目）。そのあと `app.js` の C2 の確かめを、読み込んだときのフォームではなく document で受ける形に直して通した
- 2026-12-24T00:30+09:00 — R-01 と R-02（Major）のために足した試験は、どれも書いた時点で通った。今の動きを確かめる試験で、プロダクションのコードは変えていない。足したもの：`finishesWithKeyboardOnly`（NFR9.14）、`choosesDateAgainWithoutScripts`（NFR10.7。JavaScript を止めているので、確定の届け日は page.route で送る内容を書き換えて過ぎた日にした）、`movesFocusToAnswer` を 8 つの欄の誤りに広げた、`EntryFaultScreenIT`（読み込めない C1、送っている間、送れなかった C3、戻れなかった C3、notOrderable の axe）
- 2026-12-24T00:30+09:00 — NFR9.14 の (1)「届け日を選び直す」で開いた C2 に、ほかの 2 つの欄の誤りがある場合は、画面の試験で作れなかった。戻る操作（OrderEditController）は届け日の範囲だけを確かめ、ほかの欄の誤りを返さないため。届け日の欄に操作の場所が移ることは確かめた; 作れない状態のため、依頼者に見てほしいことに書く
- 2026-12-24T00:55+09:00 — 直しのあとの verify（verify-review1.log）は終了コード 0、単体 857 件、画面 137 件、失敗 0、行のカバレッジ全体 96.4%、ordering の domain 99.2%、16:25。fe10184 と db53f54 にコミットした。両方の traceability.json（code-generation に NFR11.18 から NFR11.21 を足した。nfr-design の NFR2.14 は 350 MB と実際の測り方に直し、変更の記録を添えた）は --write-upstream なしで通した（pass、findings 0）。R-06 は直さず、最後の承認で聞く

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-23T11:00Z — 10 秒の境目は、受け付けの試験で時刻の部品を替えて確かめ、本当に 11 秒待つのは画面の試験の 1 本だけにした（Q3）; 境目を速く確かめられるが、時刻の部品を受け付けに渡す分だけ作りが増える

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-23T22:47+09:00 — データのファイルが 322.1 MB で、NFR2.14 の 300 MB を超えた。上限を変えるか、写真や受注の持ち方を変えるか、測るデータを見直すかは依頼者が決める → 23:00 に上限を 350 MB にすると決まった。最後の承認で依頼者がまとめて確かめる
- 2026-12-23T11:00Z — 花材の番号を受け取る記録の書き方（conflict、done、received など）にも同じ確かめを当てるかは、依頼の範囲の外なので最後の承認で聞く; 同じ形の危険かもしれないが、U4 にも依頼にもないため
- 2026-12-23T11:00Z — データのファイルが 300 MB を超えたら、Step 45 で止まって測った値を報告する; 上限を変えるのは依頼者の判断のため

- 2026-12-25 Build and Test の戻し（loop-back 1）で全 Unit を開き直した。原因は U3 のプログレッシブの JPEG の画素数の上限（1,200 万 → 1,000 万画素、NFR2.9）で、U4 は影響を受けないため「保つ」と決めた。開き直しで外れた計画の完了の印は付け直した。code-summary の試験の件数（857 件と 137 件）は、U4 を作った時点の値で、全体の最新は 1,443 件と 246 件（失敗 0）。
