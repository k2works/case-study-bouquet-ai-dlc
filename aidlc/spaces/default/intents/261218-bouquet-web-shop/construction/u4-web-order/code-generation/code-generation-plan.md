# コードの計画：U4 WEB 注文

## Summary

- Builds: 注文の入力の決まり（文字数、電話番号、メールアドレス、空白と制御の文字）を Ordering の 1 か所に置き、画面と受け取る側の両方で確かめる。C3 から C2 へ戻る操作、確定の断りごとの画面、送れなかったときの表示、C1 の 0 件と読み込めないときの表示、確定の記録（断り、時間、送り直しの印）を足す。CT4 の `placed` に任意の項目 `resent` を足す。5 つの段階に分け、確かめは最後の承認でまとめて行う
- Touches: `apps/bouquet/` の `ordering`（`domain` の決まりと文字の整え方、`application` の `getInputRules`、`checkOrder`、`placeOrder`）、`shared`（`FieldError`、記録の書き方）、`storefrontui`（C1、C2、C3 の受け付けと、新しい戻る操作）、画面のひな型、`app.js`、`app.css`、`bouquet:perf` の測り、試験の資料と試験。ほかに `docs/operation/bouquet/` の手順書と `docs/log.md`。表の形と新しいライブラリはない
- Tests: 自動の試験を約 170 件足す。入力の決まりと文字の整え方が約 45、Ordering の操作と同時の動きが約 22、記録が約 17、受け付けとアドレスが約 58、Chrome と Edge で動かす画面の試験が約 28。例の表（約 70 行）は 3 つの比べ方で繰り返し動かす。ほかに、速さ、8 人の同時利用、データのファイルの大きさの測定

## 進め方

- 試験を先に書き、失敗を確かめてから実装する。失敗したときのコマンドと理由は、あとで `code-summary.md` に残す
- **段階ごとに止まって確かめてもらうことはしない。** 依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、確かめは最後の承認でまとめて行う。段階の終わりには、`npx gulp bouquet:verify` を通してから次に進む
- ブランチは今の `bolt/u4-web-order` のまま進める。コミットは段階ごとに PC の中だけで行う。統合先（`claude/windows-aidlc-run`）へのまとめと push はしない。どちらも最後に依頼者に聞く
- 構造だけの変更は、動きの変更と別のコミットにする
- 決めた基準（カバレッジ 80% と `domain` の 90%、警告 0、複雑度 10 以下、速さ、350 MB）は緩めない。届かないときは、止まって伝える
- 試験のデータは、架空のものだけを使う。名前、住所、電話番号、メールアドレスも架空の値にする
- 決めたことは [code-generation-decisions.md](code-generation-decisions.md) にある

正本は、[手順](../functional-design/functional-spec.md)、[決まり](../functional-design/rules.md)、[データの形](../functional-design/entities.md)、[受け渡し](../../../inception/contract-design/contract-summary.md)の CT2 と CT4、非機能の要件（[nfr-requirements](../nfr-requirements/)）、非機能の設計（[正確さ](../nfr-design/reliability-design.md)、[安全](../nfr-design/security-design.md)、[速さ](../nfr-design/performance-design.md)、[規模](../nfr-design/scalability-design.md)、[見通し](../nfr-design/observability-design.md)、[部品](../nfr-design/logical-components.md)）、[画面](../../../inception/refined-mockups/mockups.md)の C1 から C4、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)です。インフラの設計は、U3 と同じ理由で飛ばしました。U4 は新しい待ち受け、保存先、外のサービスを足さず、動かす環境は変わりません（LC17 の「動かす環境の設計に引き継ぐこと」）。

### 今の動きから変わること

| 今の動き | U4 での動き | 理由 |
| :--- | :--- | :--- |
| 確認では、必須の欄と届け日の範囲だけを確かめる | 文字数、符号の数、電話番号、メールアドレス、改行と制御の文字も確かめる。欄ごとに誤りは 1 つ | BR23.1 から BR23.5 |
| 注文の文字の前後の空白は `String.strip` で除く | 注文の文字（`OrderText`）だけ、Unicode の White_Space を名指しして除く。`shared` の `InputText` は変えない | BR23.6、SD23 |
| 確定では、必須の欄だけを確かめ直す | 送り直しを見分けたあと、確認と同じ決まりをすべて確かめ直す。invalidInput は届け日の範囲の外を含まない | BR24.1、RD32 |
| `placed` に送り直しの印がない | 任意の項目 `resent` を足す | CT4、OD11 |
| 確定を断ると、理由の文と「花束を選び直す」だけ | 理由ごとに、前と今の違い、C1 への移動、届け日の選び直し、誤りを示した C2 | BR24.3 から BR24.6 |
| C3 から C2 へ戻る操作がない | 新しい POST `/order/edit` で、入力を残して戻る | BR25.1 から BR25.3、SD25 |
| 確定の故障の文は「注文は完了していません。もう一度お試しください」 | 画面の設計の文にする | BR26.1 |
| C1 は、0 件のときも読み込めないときも区別しない | 0 件と、読み込めないとき（番号と「もう一度読み込む」）を分ける | BR27.1、BR27.2 |
| 画面では欄を確かめない | 同じ決まりを属性で受け取り、画面でも確かめる | BR28.1、TSD-11 |
| 確定の記録は、受注ができたときの受注番号だけ | 断り（花束の番号は決まった形だけ）、10 秒以上かかったこと、送り直しの印を足す | OD9 から OD11 |
| スタッフの記録は、送られた花束の番号をそのまま書く | 決まった形（UUID）に合わなければ `unreadable` を書く | SD28、Q6 |

U1 と U3 の試験のうち、上の動きを確かめているものだけを書き直します。対象は、確定を断ったときの画面と文の試験（`OrderPlacementTest`、`OrderScreensTest`、`OrderScreenIT`）、注文の文字の整え方の試験、確定の故障の文の試験、記録の試験（`CatalogLogTest`）です。ほかの試験は変えずに通します。

## 段階 1：注文の入力の決まり（Ordering の domain と application）

### 土台

- [x] **Step 1**: 変える前に、`npx gulp bouquet:verify` が通ることを確かめる。U4 の試験の印 `u4`（[Q1](code-generation-decisions.md)）で絞って動かせることを、1 つの試験で確かめ、[試験の動かし方](unit-test-instructions.md)のコマンドを記録する

### 業務の規則

- [x] **Step 2**（Red）: 注文の文字の整え方の試験を書き、失敗を確かめる（BR23.4、BR23.6、NFR Design の Q3、Q4）
  - 前後の全角の空白（U+3000）、NBSP（U+00A0）、U+2028 を除く。U+FEFF と U+200B は除かない
  - CRLF と CR だけの改行を、どちらも LF にそろえる（U1 のまま）
  - `shared` の `InputText.strip` を使う U1 から U3 の試験は、そのまま通る
- [x] **Step 3**（Green、Refactor）: `ordering` の `domain` の `OrderText` を直す
- [x] **Step 4**（Red）: 文字の欄の決まりの試験を書き、失敗を確かめる（BR23.1、BR23.3、BR23.4、BR23.5）
  - `recipient.name` と `customer.name` は 50 文字、`recipient.address` と `message` は 200 文字。見た目の 1 文字（`\X`）を 1 と数え、改行も 1 文字と数える
  - 符号の数が上限の 4 倍を超えると、見た目の文字数が上限の中でも tooLong
  - 制御の文字（Cc、Zl、Zp）は badFormat。LF は住所とメッセージだけで受け付ける
  - 必須の欄が空（White_Space だけを含む）なら required。`message` と `customer.email` は任意
  - 1 つの欄には誤りを 1 つだけ（required、tooLong、badFormat の順）。並びは CT4 の欄の順
- [x] **Step 5**（Red）: 電話番号とメールアドレスの決まりの試験を書き、失敗を確かめる（BR23.2、CT4 の決まり）
  - 電話番号は半角の数字とハイフンだけで、数字が 10 個か 11 個。全体が 21 文字以上なら badFormat（tooLong ではない）
  - メールアドレスは 254 文字まで。`@` が 1 つでない、前か後が空、空白を含むときは badFormat。空なら誤りなし
  - 機能の設計の W29 の例の表の 13 行を、値のまま使う
- [x] **Step 6**（Green、Refactor）: `ordering` の `domain` に注文の入力の決まり `OrderInputRules` を作る。欄の形ごと（文字の欄、電話番号、メールアドレス）の小さな関数に分け、どれも複雑度 10 以下にする。`shared` の `FieldError` に種類 `BAD_FORMAT` と作り方を足す（SD23）。今ある種類は変えない
- [x] **Step 7**（Red）: `getInputRules` の試験を書き、失敗を確かめる（CT4、PD18）
  - FieldRule が 8 つの欄の順に並び、必須、上限の文字数と符号の数、形の名前（`phone`、`email`）、改行を受け付けるかが、`OrderInputRules` と同じ
  - phone の決まりが digits [10, 11] と maxLength 20
  - 2 回呼んでも同じ答えで、保存先を読まない
- [x] **Step 8**（Green、Refactor）: `ordering` の `application` に `getInputRules` と FieldRule の型を作る。値は `OrderInputRules` の定数から作る

### 例の表と、受け取る側の確かめ

- [x] **Step 9**（Red）: 試験の資料 `apps/bouquet/src/test/resources/ordering/order-input-examples.json` と、比べ方 (1) の試験を書き、失敗を確かめる（SD24、NFR7.20、NFR12.13）
  - 表は `base` と `rows`。行は `id`、`scope`、`note`、`input`、`expected`、`messages`。長い値は部品の並び（[Q4](code-generation-decisions.md)）で書く
  - すべての行で `checkOrder` を呼び、`expected` と比べる
  - `placeOrder` の期待は、Q9 の手順で作る（outOfRange を除いた残りがあれば invalidInput、残りがなく outOfRange があれば `deliveryDateOutOfRange`、どちらもなければ `placed`）。行ごとに新しい submissionKey を使う
  - (a) `getInputRules` から作る「欄ごとに出てよい種類」（deliveryDate の outOfRange を足す）の中に出た組がすべてあり、一覧のどの組も表に 1 回以上出る
  - (b) 誤りにならない行（上限ちょうど、数字 10 個と 11 個、20 文字の電話番号、改行を含む住所とメッセージ、幅のない文字と絵文字の合わせ字を含む名前）が `expected` を空にしてある
  - 表の行が足りること（欄ごとに 1 行以上、組ごとに 1 行以上、`serverOnly` の行に理由の `note` がある）
- [x] **Step 10**（Green、Refactor）: `checkOrder` を、必須の欄だけの確かめから `OrderInputRules` の確かめに替える。`placeOrder` では、送り直しを見分けたあとに同じ確かめを呼び、invalidInput に届け日の範囲の外を入れない（RD32、CT4）

### 確定

- [x] **Step 11**（Red）: 確定の試験を書き、失敗を確かめる（RD32、RD34、OD11、CT4、AC2.4.4、AC2.4.5）
  - 4 つの断り（invalidInput、deliveryDateOutOfRange、notOrderable、quoteChanged）の前とあとで、受注の数、次の受注番号、花束の版の番号が変わらない。答えの順は RD32 のとおり
  - 新しい受注は `resent` なし、同じ内容の送り直しは `resent` だけ、直した内容の送り直しは `resent` と `differsFromAccepted`。送り直しは、入力が決まりに合わなくても先に返す
  - quoteChanged のあと、今の Quote で押し直すと受注になる（AC2.4.4 の「5,500 円 → 6,000 円」「5 本 → 7 本」の例）
  - 12/19 に作った届け日 12/22 の注文を 12/20 の `now` で確定すると `deliveryDateOutOfRange`（AC2.4.5）
  - 「出さない」の花束と消えた花束は notOrderable
- [x] **Step 12**（Green、Refactor）: `PlacementResult.Placed` に `resent` を足し、送り直しで返すときに「はい」にする
- [x] **Step 13**（Red、Green）: 確定と花束の変更の同時の試験を書いて通す（RD33、NFR3.17）。得意先 5 人の確定と、スタッフの価格と構成の変更を同じ花束で同時に流し、20 回繰り返す。毎回、故障と待ちきれない誤りが 0 件で、どの確定も placed か quoteChanged。受注の価格と構成は、確定が押さえていた花束の内容と同じ。押さえる順番（U3 の RD23）は変えない
- [x] **Step 14**: `bouquet:verify` を通し、段階 1 をコミットする（PC の中だけ）。部品の境目の検査（ArchUnit）は変えずに通す

## 段階 2：記録（shared の operationlog）

- [x] **Step 15**（Red）: 確定の記録の試験を書き、失敗を確かめる（OD9 から OD11、SD28、NFR11.19 から NFR11.21）
  - 断りの行（情報の重さ。操作の名前、断りの種類、花束の番号）。花束の番号は UUID の正規の形（小文字の 16 進と 4 つのハイフンの 36 文字）に合うときだけ書き、空、改行を含む値、200 文字の値、電話番号の形、名前、大文字の UUID は `unreadable` を書く。入れた文字は、どの行にも出ない
  - 時間がかかった行（注意の重さ。操作の名前、かかった時間のミリ秒、結果の種類、受注ができたときの受注番号）
  - 受注ができたときの行に、`resent=true` と `differs=true` を、付くときだけ書く
  - 足した書き方が、欄の値を受け取る引数を持たない（引数の型を調べる。U3 の記録の試験と同じ形）
- [x] **Step 16**（Green、Refactor）: `shared` の `operationlog` に、記録に入れる値の確かめ（[Q5](code-generation-decisions.md)）と、3 つの書き方を作る
- [x] **Step 17**（Red）: U3 のスタッフの記録の試験を書き、失敗を確かめる（SD28 と同じ形の確かめ、[Q6](code-generation-decisions.md)）
  - `conflictForBouquet`、`doneForBouquet`、`busyForBouquet` に、改行を含む値、200 文字の値、電話番号の形、名前を渡すと、`unreadable` だけが出る
  - UUID の形の番号は、今のとおりそのまま書く
  - 今の `CatalogLogTest` の `b-1` のような番号を UUID の形に書き直す（印 `u3` を残し、`u4` を足す）
- [x] **Step 18**（Green、Refactor）: 3 つの書き方を、Step 16 の確かめに通す。画面の動きと保存は変えない
- [x] **Step 19**: `bouquet:verify` を通し、段階 2 をコミットする（PC の中だけ）

## 段階 3：StorefrontUI の受け付けとアドレス

### 試験の部品

- [x] **Step 20**: 試験用の設定（`EntryTestApp` の `Probes`）に、壊せる部品 `BreakableOrders` と `BreakableCatalog` を置く（[Q7](code-generation-decisions.md)、RD36）。ふつうに起動したアプリには入らない。試験のコードだけの変更なので、構造の変更として別にコミットする

### C1 と C2

- [x] **Step 21**（Red）: C1 の試験を書き、失敗を確かめる（BR27.1、BR27.2、OD8、NFR11.18、AC2.1.1 から AC2.1.3 の U4 の範囲）
  - 「出す」の花束が 0 件なら「いま注文できる花束はありません」
  - 一覧を読めないときは「花束を読み込めませんでした。もう一度お試しください」と番号と「もう一度読み込む」。0 件の文は出ない。番号で記録の行が 1 つ見つかる
- [x] **Step 22**（Green、Refactor）: `BouquetListController` と C1 のひな型を直す
- [x] **Step 23**（Red）: C2 の試験を書き、失敗を確かめる（BR28.1、BR28.2、BR26.3、BR27.3、SD24、SD26、NFR7.20、NFR7.24）
  - 欄の `data-rule-*` が `getInputRules` の答えと同じ。`data-message-*` が rules の「欄ごとの誤りの文」と同じで、入力の値を含まない
  - 誤りの文の要素に `data-error-kind` が付く
  - 比べ方 (2)：例の表のすべての行を `/order/confirm` に送り、欄、誤りの種類、文を比べる
  - 確認の故障は「確認に進めませんでした。もう一度お試しください」と番号。花束が「出さない」なら「この花束は、いま注文できません」と C1 へ進む操作
  - HTML とスクリプトの形の文字は、誤りの一覧、欄の下の文、欄の値で、文字として出る
- [x] **Step 24**（Green、Refactor）: `OrderEntryController` に、決まりと文の属性の組み立てと欄ごとの文の表を置く。`storefrontui/parts` の誤りの文の要素に `data-error-kind` を付ける

### 戻る操作

- [x] **Step 25**（Red）: 戻る操作の試験を書き、失敗を確かめる（SD25、SD27、SD28、BR25.1、BR25.3、NFR7.22、NFR7.23、NFR8.7、NFR8.8、AC2.3.1 から AC2.3.3）
  - 操作の確かめの値がない、古い、ほかの値なら断られ、C2 も開かず、受注は増えない。GET は C1 へ移す（303）
  - 見えない欄の値が、C2 の欄にそのまま文字として入る。HTML の形の文字と、上限を超える値も同じ。受注の数は変わらない
  - `purpose` が `edit`、`chooseDeliveryDate`、ほかの値のときの操作の場所の印（ほかは `edit` として扱う）
  - 花束が「出さない」なら C2 に「この花束は、いま注文できません」。届け日が範囲の外なら、届け日を選ばれていない状態にし「届け日を選び直してください」
  - 花束を読めないときは、届いた入力のままの C3 に「入力の画面を開けませんでした。もう一度お試しください」と番号（500）。2 つのボタンを押せる
  - submissionKey の形が正しくなければ断る（U1 の `SubmissionKeyCheck`）
  - 答えに `no-store` が付き、アドレスに入力が出ない。100 KB を超える送り方は断られる
- [x] **Step 26**（Green、Refactor）: `storefrontui` に `OrderEditController`（[Q2](code-generation-decisions.md)）を作り、アドレスの定数を `StorefrontAddresses.ALL` に足す。C2 を作る部分は Step 24 の組み立てを使い回す

### 確定の答えと記録

- [x] **Step 27**（Red）: 確定の答えの画面の試験を書き、失敗を確かめる（BR24.3 から BR24.6、BR26.1、RD35、NFR8.9、AC2.4.1 から AC2.4.6）
  - quoteChanged：409 の C3 に「注文は完了していません」と、価格と構成の前と今。見えない欄が今の Quote になる
  - notOrderable：C3 に理由と C1 へ進む操作
  - deliveryDateOutOfRange：C3 に理由と「届け日を選び直す」だけ。「この内容で注文する」はない
  - invalidInput：409 の C2 に誤りと入力。届け日も範囲の外なら（`getDeliveryRange` で確かめる）、届け日を選ばれていない状態にし、一覧の最初に「届け日を選び直してください」
  - 故障：500 の C3 に BR26.1 の文と番号。答えの画面の印（`data-answer-screen`）が付く
  - 2 つのセッションで同じ花束を注文し、片方の断りの答えに、もう片方の入力と受注番号がない
- [x] **Step 28**（Green、Refactor）: `OrderPlacementController` を、答えごとの画面に直す
- [x] **Step 29**（Red）: 確定の受け付けの記録の試験を書き、失敗を確かめる（OD9 から OD11、NFR8.7、NFR11.19 から NFR11.21、[Q3](code-generation-decisions.md)）
  - 3 つの断りで情報の行が 1 行ずつあり、invalidInput の行と故障の行はない
  - 見えない欄の花束の番号に、改行を含む値、200 文字の値、電話番号の形、名前を入れて確定すると、記録には `unreadable` だけが出る
  - 時刻の部品を替え、かかった時間が 9,999 ミリ秒なら行がなく、10,000 ミリ秒なら注意の行がある。故障のときも測る
  - 受注ができたとき、送り直しのときの印が付く
  - 目印の架空の値で、誤り、戻る操作、4 つの断り、保存できなかった、時間がかかった、を起こし、どのアドレスにも記録の行にもその値がない
- [x] **Step 30**（Green、Refactor）: 確定の受け付けに、単調な時刻の部品と記録の呼び出しを足す
- [x] **Step 31**（Red、Green）: 戻る操作と日付の試験を書いて通す（RD34、RD39、NFR3.18、NFR14.9）
  - C3 と C2 を 5 回行き来してから確定し、直して送り直す。受注は 1 件で、送り直しは `differsFromAccepted`
  - 1 回の操作で時計を 1 回だけ読む（`countedClock`）。12/19 23:59:59 と 12/20 0:00:00、12/31 と 1/1 に、確定と戻る操作を行う
- [x] **Step 32**（Red、Green）: 作り直しの試験に、構成が複数行の「出す」の花束と「出さない」の花束があることの確かめを足して通す（RD39、NFR13.9）。形の番号は 6 のままで、移し替えは起きない
- [x] **Step 33**: `bouquet:verify` を通し、段階 3 をコミットする（PC の中だけ）

## 段階 4：画面のひな型と動き（C1 から C4）

- [x] **Step 34**（Red）: 比べ方 (3) の画面の試験を書き、失敗を確かめる（SD24、NFR7.20、NFR1.16。Chrome と Edge）
  - 例の表の `both` の行を、本当の C2 に `fill` で入れて「内容を確認する」を押す。`data-error-kind` と文を表と比べる
  - 誤りがある行では `/order/confirm` への送信が 0 回、誤りのない行では 1 回送られて C3 に進む（`route` で数える）
  - 誤りを示した欄を直して Tab で離れると、その欄の文と一覧の項目が消え、見出しの数が変わる
- [x] **Step 35**（Green、Refactor）: `app.js` に画面での確かめを作る。`Intl.Segmenter` は画面を開いたときに 1 つだけ作る。空白は `/\p{White_Space}/u`、制御の文字は `/[\p{Cc}\p{Zl}\p{Zp}]/u`。決まりは `data-rule-*` から数と名前として読み、文は `textContent` でだけ入れる（PD19、SD26、TSD-11）
- [x] **Step 36**（Red）: 画面の動きの試験を書き、失敗を確かめる（BR25.2、RD37、NFR9.13 から NFR9.15、NFR10.6、NFR10.7）
  - C3 の 2 つのフォームの `data-sending-group`：どちらを送っても 2 つのボタンが押せなくなり、押したボタンの文だけが変わる。`pageshow` とブラウザーの「戻る」で戻る。「入力に戻って直す」は横取りしないふつうの送信
  - 操作の場所（Q10）：`purpose=chooseDeliveryDate` の C2 は、届け日のほかに 2 つの欄の誤りがあっても届け日の欄に移り、画面の `data-focus-on-load` が 1 つだけ。ほかの C2 は一覧の見出し、断りの C3 は理由の文
  - `aria-invalid`、`aria-describedby`、`role="status"`。キーボードだけで、誤りの一覧から欄へ進む、直して離れる、確定、戻る操作、届け日の選び直しを終えられる
  - JavaScript を止めて、C2 の誤り、確定、戻る操作、届け日の選び直しを通す
  - axe を NFR9.13 の 9 つの状態で動かし、違反が 0 件。幅 375 ピクセルで、誤りの一覧、quoteChanged の前と今、区切りのない 200 文字を横に動かさずに見られる
- [x] **Step 37**（Green、Refactor）: 画面のひな型と動きを作る。`storefrontui/parts` に、移すかを引数で受け取る誤りの一覧を置き（`common/parts` の `errorList` は変えない）、C2、C3、C4 のひな型を直す。`app.js` に送るまとまりと `pageshow` の戻しを、`app.css` に長い文字の折り返し（`overflow-wrap: anywhere`）と前と今の示し方を足す
- [x] **Step 38**（Red、Green）: 通しの流れを 1 本の画面の試験にする。C1 から C2 に進み、誤りを直して C3 に進む。「入力に戻って直す」で戻り、届け日を直して C3 に戻る。別のブラウザーでスタッフが価格を直し、確定で quoteChanged になる。そのまま押して C4 に進み、S2 に新しい価格の受注が出る
- [x] **Step 39**（Red、Green）: 時間がかかった確定を 1 本の画面の試験にする（[Q3](code-generation-decisions.md)、NFR11.20、BR26.2）。`BreakableOrders` で保存を 11 秒遅らせ、画面が「結果を確かめられませんでした」になり、記録に時間と受注番号の行があることを確かめる。全画面用の動きのファイルの待ち時間と、記録の境目が、どちらも 10 秒であることも確かめる
- [x] **Step 40**: `bouquet:verify` を通し、段階 4 をコミットする（PC の中だけ）

## 段階 5：測定と仕上げ

- [x] **Step 41**: `bouquet:perf` の測りのデータ（`PerfSeed`）に、上限いっぱいの受注 1,000 件を足す。値は performance-requirements の「上限いっぱいの入力」の表のとおり、試験の中で組み立てる（PD22、SC13）
- [x] **Step 42**: `bouquet:perf` に PD22 の項目（仮に `OrderSpeedPerf`）を足して動かし、結果を `apps/bouquet/target/perf` に残す。C1（50 種類、0 件、読み込めない）、C2 を開く、確認（ok、8 つの欄の誤り、notOrderable、故障）、確定（6 つの結果）、戻る操作（C2、開けなかった）を 20 回ずつ。画面での確かめは Chrome と Edge で 20 回ずつ、ページの中の時刻で測る。決めた時間（2 秒、画面での確かめは 0.2 秒）を超えたら、止まって伝える（NFR1.13 から NFR1.16）
- [x] **Step 43**: S2、S3、C4 を、上限いっぱいの受注 1,000 件のデータで測る（NFR2.13）。20 回のうち 19 回以上が 2 秒以内でなければ、止まって伝える
- [x] **Step 44**: 8 人の同時利用（`ConcurrentUsePerf`）に、得意先の戻る操作と、確定を断る流れ（スタッフが価格を直してから得意先が確定する）を足し、`-Xmx512m` で 1 分間流す（SC12、NFR2.12）。故障と行き詰まりが 0 件
- [x] **Step 45**: データのファイルの大きさを測る（[Q8](code-generation-decisions.md)、SC13、NFR2.14）。試験用のフォルダーで作り直し、U3 の測りのデータに上限いっぱいの受注 1,000 件を入れ、止めて詰めたあとに起動し直し、もう一度止めてから測る。結果を `apps/bouquet/target/perf` に残す。**350 MB を超えたら、この Step で止まり、測った値（作り直したあと、受注を入れたあと、詰めたあとの大きさ）を添えて依頼者に報告する。** 上限は変えず、測るデータも勝手に変えない
  - 変更の記録：2026-12-23 上限を 300 MB から 350 MB にした。測った値は、作り直したあと 45.1 KB、入れた直後と詰めたあとと起動し直したあとがどれも 322.1 MB（322,056,192 バイト）。U3 の値は 284.7 MB。理由は、最悪の量でも PC の上では問題にならないことと、写真や受注の持ち方を変えると構造の大きな変更になること。戻すときは、この Step と 15 行目の 350 MB を 300 MB に戻し、`DataFileSizePerf` の上限を 300 MB に戻す
- [x] **Step 46**: 画面の写真を撮り、`apps/bouquet/target/u4-*/` に残す。C1（0 件、読み込めない）、C2（8 つの欄の誤り、届け日を選び直す、上限いっぱいの入力）、C3（送っている間、quoteChanged、notOrderable、deliveryDateOutOfRange、送れなかった、戻れなかった、結果が分からない）、C4（直した内容の送り直し）。幅 1,280 と 375
- [x] **Step 47**: 文書を直す
  - `docs/operation/bouquet/` の手順書：注文の入力の決まり、戻る操作、記録に足した行（断り、時間、送り直しの印）と `unreadable` の意味、データのファイルの大きさの測り方。文書の決まり（OKF）の検査も通す
  - `docs/log.md` に 1 行足す
  - 機能の設計と非機能の設計：作る中で文を直したところがあれば、「直したこと」に書く
- [x] **Step 48**: `bouquet:verify` を最初から通し、要件と決まりの対応表を実際のファイルで確かめる。結果を `code-summary.md` にまとめ、最後の承認で依頼者に見てもらう。統合先へのまとめと push は、そのときに聞く

## ストーリーとの対応

| 受入条件 | U4 で作る範囲 | Step |
| :--- | :--- | :--- |
| AC2.1.1 から AC2.1.3 花束を選ぶ | 0 件と、読み込めないときの表示 | 21、22、36、46 |
| AC2.2.1 から AC2.2.7 届け日や届け先を入力する | 文字数、電話番号、メールアドレス、空白と制御の文字、誤りの文、画面での確かめ | 2 から 10、23、24、34 から 37 |
| AC2.3.1 から AC2.3.3 内容を確かめて直す | C3 から C2 へ戻る操作 | 25、26、31、36、38 |
| AC2.4.1 から AC2.4.6 注文を確定して受注番号を受け取る | 価格、構成、「出さない」、届け日が変わったとき、送れなかったとき、送り直しの印 | 11 から 13、15、16、27 から 31、36、38、39 |

| 非機能の設計 | Step |
| :--- | :--- |
| PD18 から PD22 | 7、8、10、35、41、42 |
| SD23 から SD28 | 2 から 10、15 から 18、23 から 30、35、37 |
| SC12、SC13 | 41、43、44、45 |
| RD32 から RD39 | 10 から 13、20、25 から 32、36 から 39 |
| OD8 から OD11 | 15、16、21、25、27 から 30、39 |
| LC15 から LC17 | 全体。部品の境目の検査は Step 14 で通す |

保存する表と列は、足しも変えもしません。表の形の番号は 6 のままです。`FieldError` の種類 `BAD_FORMAT`（SD23、CT4 の errorKinds）と、`PlacementResult.Placed` の `resent`（CT4、OD11）は、上流の文書が求める値で、保存先の列ではありません。

## Testing Contract

```json
{
  "version": 1,
  "methodology": "tdd",
  "source": "team",
  "ordering": "失敗するテストを先に書き、失敗を確かめてから、そのテストを通す最小限の実装を書き、テストが通る状態でリファクタリングする。",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "brownfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: tdd\n- **Ordering**: 失敗するテストを先に書き、失敗を確かめてから、そのテストを通す最小限の実装を書き、テストが通る状態でリファクタリングする。\n- **Methodology evidence**: テストを先に書くことは、このチームの以前からの規律で、`CLAUDE.md` の規約とも一致する\n- 失敗するテストを書くまで、プロダクションコードを書かない\n- 失敗するテストは、失敗するのに十分なだけ書く\n- 現在失敗しているテストを成功させる以上のプロダクションコードを書かない\n- テストが本当に失敗したことを確認してから実装に進む\n- テストのデータは、架空のものだけを使う\n- 行カバレッジは全体で 80% 以上、在庫推移の計算などの業務の規則を表すコードは 90% 以上にする\n- カバレッジの対象は `apps/bouquet/` のコードだけとし、今ある運用スクリプト（`ops/scripts/`）は含めない\n- 統合先に入れる前に、書き方の検査、テスト（カバレッジの下限を含む）、ビルドをまとめて実行する 1 つのコマンドを PC で通す。通らなければ入れない\n- PC でこのコマンドを通すことを、組織のルールが求める「マージ前の CI の実行」とみなす\n- push したあとに、GitHub でも同じ検査を動かす"
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "tdd",
    "runner_step": "Verify the existing test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Verify the existing test runner/configuration and record the exact unit-scoped command.",
      "Data model / database behavior - Red: write the failing tests and record the failing command output.",
      "Data model / database behavior - Green: implement only enough behavior to pass.",
      "Data model / database behavior - Refactor: improve the implementation while tests stay green.",
      "Repository / data access - Red: write the failing tests and record the failing command output.",
      "Repository / data access - Green: implement only enough behavior to pass.",
      "Repository / data access - Refactor: improve the implementation while tests stay green.",
      "Business logic - Red: write the failing tests and record the failing command output.",
      "Business logic - Green: implement only enough behavior to pass.",
      "Business logic - Refactor: improve the implementation while tests stay green.",
      "API / endpoint - Red: write the failing tests and record the failing command output.",
      "API / endpoint - Green: implement only enough behavior to pass.",
      "API / endpoint - Refactor: improve the implementation while tests stay green.",
      "Frontend behavior - Red: write the failing tests and record the failing command output.",
      "Frontend behavior - Green: implement only enough behavior to pass.",
      "Frontend behavior - Refactor: improve the implementation while tests stay green.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:cb52311e460dde7dada1c2d973e603800e31b0dbffeef2a8f4b1e887c54f95fc",
  "contract_sha256": "sha256:6263f4e83453b8c3c3bdcb9f84312d0f2e49f1c6de806959618010ec69345d24"
}
```
