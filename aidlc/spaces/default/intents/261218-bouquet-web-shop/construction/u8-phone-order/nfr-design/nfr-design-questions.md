# 非機能の設計（U8 電話注文）：質問

[非機能の要件](../nfr-requirements/)（NFR1.25 から NFR14.12）を、どう作るかを決めます。要件で決まったことは尋ねません。

NFR Requirements から引き継いだのは、次の点です。

- submissionKey の作り方と確かめの置き場所（TSD-15）
- 受け付けの 2 秒の内訳の読み方（performance-requirements の「時間の割り当て」）
- 試験のときだけ足す壊せる部品の置き方。本番の jar に試験の口を入れない（U7 と同じ）

今のコード（`bolt/u8-phone-order`）を読んで、次のことを確かめました。

- submissionKey は、StorefrontUI の `SubmissionKeys`（作り方と `isWellFormed`）と `SubmissionKeyCheck`（400 と記録）にある。部品の境目の検査では、StaffUI は StorefrontUI に頼れない。shared はどこからでも使える
- `OrderChannel` は `WEB("web")` だけを持つ。`OrderChannel.of` は保存された値を読む
- 試験の起動の土台 `EntryTestApp` の `Probes` は、`BreakableOrders`（受注の保存先を包む）を入れている。`BreakableOrders` には、保存を壊す `BROKEN`、遅らせる `DELAY`、一覧を壊す `LIST_BROKEN`、1 件を壊す `FIND_BROKEN` がすでにある。どれも `src/test` にあり、本番の jar に入らない
- S2 は `OrdersController`（`/staff/orders`）、保存していない入力の確かめは `data-confirms-leaving="unsaved-dialog"` と `data-input-pane` で動く
- 受注の記録は `OperationLog` の `doneForOrder`、`refusedForBouquet`、`slowForOrder`、`slow`、`malformed`、`fault` が書く（受け付けに `busy` の道はない。Q12）。花材の番号は `done`、`received`、`conflict` がそのまま書く

依頼者は「最終承認まで全部1で進めて。push とマージはしない」（記録の番号 d7787c0d）と指示しています。そのため、どの質問も、おすすめの案を A に置き、A を選びました。新しいライブラリ、有料のサービス、表の形の変更、元に戻せない操作、データの作り直しが要る案は、A に置いていません。基準を緩める案はありません。

## Q1. [アーキテクト] submissionKey の作り方と確かめの置き場所（TSD-15）

A. 作り方と形の確かめ（`create` と `isWellFormed`）を、`storefrontui.SubmissionKeys` から shared（仮に `shared.SubmissionKeys`）に移し、StorefrontUI と StaffUI の両方が使う。400 を返して記録する部品は、それぞれの画面の部品に置く（StorefrontUI の今の `SubmissionKeyCheck` と、StaffUI に足す同じ形の部品）。移すことは構造の変更なので、動きを変えるコミットと分ける。StorefrontUI の今の試験は、名前を挙げて動かす
B. StaffUI に同じ作りを持ち、2 つが同じであることを試験で確かめる。同じコードが 2 か所になる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q2. [アーキテクト] S7 の欄の名前と誤りの文の置き場所（機能の設計の Q1）

A. 機能の設計の Q1 のとおり、StaffUI に S7 の欄の表（欄、画面の id、3 つの文）を持つ。文が C2 と同じであることは、試験の起動の土台で S7 と C2 を開き、欄の属性を比べる画面の試験（NFR7.35）で確かめる。StorefrontUI の `EntryField` は動かさない
B. `EntryField` の文を shared に移す。StorefrontUI の構造の変更が増え、画面の文が業務によらない部品に入る
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q3. [アーキテクト] 受け付けの 2 秒の内訳の読み方（NFR1.26）

A. 受け取る側の 1 秒を、確定（303 の答えまで）0.4 秒と、S2 の一覧と内容（200 の答えまで）0.6 秒に分ける。速さの測りでは、Playwright の要求と答えの時刻（`request.timing()`）で、303 までと S2 の答えまでを分けて記録し、合計の 2 秒とあわせて結果に残す。どちらかが目安を超えたときは、先に S2 の読み方（U5 の PD23 の 3 つの問い合わせと PD25）を見直し、確定の確かめ直し（U4 の BR24.1）は変えない
B. 合計の 2 秒だけを測る
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q4. [テスト] 試験のときだけ足す壊せる部品の置き方

A. 新しい壊せる部品を作らず、今の `BreakableOrders` の `BROKEN`、`DELAY`、`LIST_BROKEN`、`FIND_BROKEN` と、U4 の壊せる商品の窓口を使う。受け付けたあとの S2 だけを壊すときは、受け付けを押す前に `LIST_BROKEN` か `FIND_BROKEN` を入れる（Q14 で決め直した）。どれも `EntryTestApp` の `Probes` だけに入り、本番の jar には入らない。本番の jar に入らないことは、今のアドレスの一覧の検査と、jar の中身に `Breakable` の名前がないことの確かめで見る
B. 本番のコードに、試験のときだけ働く切り替えを置く
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q5. [アーキテクト] S7 のアドレス

A. スタッフの入り口（`/staff`）の下に置く。開く `GET /staff/phone-orders/new`、確かめる `POST /staff/phone-orders/check`、入力に戻る `POST /staff/phone-orders/edit`、受け付ける `POST /staff/phone-orders/place`。どれも今の入り口の確かめ（ログイン、CSRF、`no-store`）を通る。名前は Code Generation で `StaffAddresses` に足す
B. 受注一覧の下（`/staff/orders/phone`）に置く
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q6. [セキュリティ] S2 の受け付けの知らせの値の読み方（NFR7.37）

A. StaffUI に、知らせの値を読む小さな部品（仮に `PhoneOrderNotice`）を置く。`order` は U5 の受注番号の形（「A-」と 4 桁以上の数字、長さは 20 文字まで）、`phoneOrder` は `placed` か `resent`、`differs` は `yes` だけを受け付け、ほかは無いものとする。部品は、決まった文の種類（受け付けました、先に送った内容、一覧を読めない、内容を読めない）だけを返し、文は画面のひな型が持つ。受注番号は文字として示す
B. `OrdersController` の中で直接読む
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q7. [アーキテクト] 知らせの値をアドレスから除く仕組み（NFR3.28）

A. 全画面用の動きのファイルに、印 `data-drop-address-values` の付いた要素が画面にあれば、その値（空白で区切った名前）をアドレスの値から除き、`history.replaceState` で置き換える手順を足す。画面を開いたとき、画面を入れ替えたとき（`screenshown` の出来事）、一部を入れ替えたときに動く。印のない画面では何もしない。手順は S2 のためだけの名前を持たない
B. S2 のためだけの手順を足す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q8. [アーキテクト] 記録の行の経路と花材の番号

A. `OperationLog` の確定の行を書く方法（`doneForOrder`、`refusedForBouquet`、`slowForOrder`、`slow`、`malformed`、`fault`。`busy` は Q12 のとおり受け付けにない）に、経路を受け取る引数を足し、行の最後に ` channel=web` か ` channel=phone` を書く。確定でない操作（`checkOrder`、戻る操作）からは経路を渡さず、行は今のまま。花材の番号は、`LogValues` に花束の番号と同じ確かめ（UUID の正規の形）の `materialId` を足し、`done`、`received`、`conflict` で使う
B. 経路ごとに別の記録の方法を足す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q9. [アーキテクト] 経路の値

A. `OrderChannel` に `PHONE("phone")` を足す。表の `channel` の列はすでに `phone` を受け付ける（U1 の entities）ので、表の形は変えない。StaffUI の受け付けは `OrderChannel.PHONE` を固定で渡し、送られた本文に `channel` の値があっても読まない
B. 文字の値をそのまま渡す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q10. [テスト] 結果が分からないときの試験（NFR3.26）

A. `BreakableOrders.DELAY` を 11 秒にして受け付けを押し、画面の 10 秒の待ち（U1 のまま）で「結果を確かめられませんでした」が出ることを確かめる。遅らせた保存は終わるので、受注は 1 件できる。`DELAY` を 0 に戻して押し直し、同じ受注番号の知らせ（resent）が出て、受注が 1 件のままであることを確かめる
B. 答えを返さない部品を足す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q11. [アーキテクト] 受け付けの答え（303）を、画面を入れ替える送り方で受け取ったときの示し方（NFR1.26、NFR3.26）

S7 の確認の画面の「この内容で受け付ける」は、C3 と同じく画面を入れ替える送り方（`data-replaces-screen`。10 秒の待ちと「結果が分からない」の知らせ）で送ります。`fetch` は 303 を自分でたどって S2 を受け取りますが、今の全画面用の動きのファイルは、入れ替えたあとにアドレスを S2 に変えません。

A. S2 の答えのうち、受け付けの知らせの値があるもの（読めないときの 500 を含む）の `main` に、答えの画面の印（`data-answer-screen`）と「戻る」で前の画面に戻す印（`data-adds-history`）を付ける。全画面用の動きのファイルは、`data-adds-history` の画面を示すときに、答えがたどった先のアドレス（`response.url`）があれば、それを `history.pushState` のアドレスにする。S2 を 2 回読まない。「戻る」で、覚えておいた確認の画面に戻り、もう一度押すと同じ印で送り、同じ受注番号が返る（BR39.2）。知らせの値は、そのあとに Q7 の手順で除く。JavaScript が動かないときは、ブラウザーがふつうに 303 をたどる
B. 答えがたどった先へ `location.assign` で移り直す。S2 を 2 回読むので、受け付けの時間が延びる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## 見直し（review-01）で足した質問

見直しの指摘 R-01、R-02、R-05 で、新しく決めることが出たので足しました。R-03、R-04、R-06 は、今のコードと決まりに合わせて書き足すだけなので、質問にしていません（変えたことは、各ファイルの末尾の「変更の記録」にあります）。

## Q12. [アーキテクト] 受注番号の行の押さえを待ちすぎたときの扱い（R-01）

今の受け付けの道（`OrderPlacementController`）には、混み合って断る道（`busy`）がありません。押さえの待ちすぎを含むすべての例外を、故障（`op=placeOrder kind=fault`、500 の「保存できなかった」の画面）にしています。U4 の決まり（BR26.1）と機能の設計の受け付けの結果にも、`busy` はありません。

A. 今のコードの動きにそろえる。新しい道を作らず、WEB と電話で同じ扱いにする。待ちすぎは故障として「保存できなかった」の画面（機能の設計の BR39.6）を示し、入力は確認の画面に残り、同じ印で押し直せる。記録は故障の行に経路を足すだけで、`busy` の行はない。NFR Requirements の NFR11.28 の `busy` と「4 つの断り」（今のコードは 3 つ。入力の誤りは行を残さない）を、追加の形で直す
B. 受け付けに `busy` の道を足し、待ちすぎを見分けて、新しい画面と文と HTTP の状態で返す。機能の設計と U4 の決まりを広げることになる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q13. [セキュリティ] S2 の `order` の形を確かめる方法（R-05）

StaffUI は Ordering の `domain` の `OrderNumber` に頼れません（部品の境目の検査）。

A. Ordering の `application` に、文字が受注番号の形かを答える方法（仮に `OrderNumbers.isWellFormed`）を置き、中身は `OrderNumber.parse` に任せる。CT5 の操作と答えは変えない（値の形を答えるだけで、保存先を読まない）。StaffUI の `PhoneOrderNotice` はこれを使う
B. StaffUI に同じ正規表現と書き直しの確かめを写し、試験で同じであることを確かめる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## Q14. [テスト] 受け付けたあとの S2 を壊す切り替えの時点（R-02。Q4 を決め直す）

`fetch` は 303 をすぐにたどるので、303 を見てから切り替えると、S2 が先に読まれることがあります。

A. 「この内容で受け付ける」を押す前に `LIST_BROKEN` か `FIND_BROKEN` を入れ、S2 の答えを受け取ったら戻す。`placeOrder` は一覧の 3 つの問い合わせも `find` も使わず、送り直しの見分けは `findBySubmissionKey` なので、先に入れても受け付けは壊れない。試験では、受注が 1 件できていることもあわせて確かめる
B. 303 を見てから切り替え、S2 の読み込みを遅らせる部品を足す
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d：最終承認まで全部 1 で進める）により A で決めた

## あいまいさの確かめ

- Q1 の shared への移動と Q2 の StaffUI に表を持つことは矛盾しない。Q1 は業務によらない印の作り方、Q2 は画面の文
- Q3 の 0.4 秒と 0.6 秒は目安で、合格の基準は要件の 2 秒（20 回のうち 19 回以上）のまま。基準は変えていない
- Q4 の切り替えの時点は、Q14 で「押す前」に決め直した
- Q10 の 11 秒は、画面の 10 秒の待ちより長くするため
- Q11 で S2 のアドレスに `phoneOrder` が付いたまま履歴に入るが、示したあとすぐに Q7 で除く（`replaceState`）ので、履歴に残るのは `order` だけ

## 本人に聞くこと

ありません。どれも、最後の承認でまとめて確かめていただきます。

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | Q12 から Q14 を足し、Q4 と Q8 の文を Q12 と Q14 に合わせた | 見直し（review-01）の R-01、R-02、R-05 |
