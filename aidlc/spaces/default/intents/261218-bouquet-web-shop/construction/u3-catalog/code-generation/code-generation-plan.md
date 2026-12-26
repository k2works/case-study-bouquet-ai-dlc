# コードの計画：U3 花材と花束

## Summary

- Builds: 花材と花束の変更と削除、写真付きの花束（預ける、確かめる、示す）、商品一覧の写真。押さえる順番と締め切り、送り直しの印、表の形の番号 5 から 6 への移し替えを入れる。5 つの段階に分け、確かめは最後の承認でまとめて行う
- Touches: `apps/bouquet/` の `productcatalog`、新しい `catalogremoval`、`inventory` と `ordering` の `application`、`staffui`、`storefrontui`、`gateway`、`shared` の記録、`bootstrap`（形の番号、移し替え、作り直し、架空のデータ）、画面のひな型と `app.js`、`app.css`、`bouquet:perf` の測り、試験。ほかに `docs/operation/bouquet/` の手順書と `docs/log.md`。新しいライブラリはない
- Tests: 自動の試験を約 175 件足す。業務の規則と写真の確かめが約 50、保存先と移し替えが約 30、操作、同時の動き、記録が約 40、入り口、アドレス、画面の受け付けが約 30、Chrome と Edge で動かす画面の試験が約 25。ほかに、速さ、64 MB のメモリー、8 人の同時利用、作り直しの時間の測定

## 進め方

- 試験を先に書き、失敗を確かめてから実装する。失敗したときのコマンドと理由は、あとで `code-summary.md` に残す
- **段階ごとに止まって確かめてもらうことはしない。** 依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、確かめは最後の承認でまとめて行う。段階の終わりには、`bouquet:verify` を通してから次に進む
- ブランチは今の `bolt/u3-catalog` のまま進める。コミットは段階ごとに PC の中だけで行う。統合先（`claude/windows-aidlc-run`）へのまとめと push はしない。どちらも最後に依頼者に聞く
- 構造だけの変更は、動きの変更と別のコミットにする
- 決めた基準（カバレッジ 80% と `domain` の 90%、警告 0、複雑度 10 以下、速さ、64 MB）は緩めない。届かないときは、止まって伝える
- 試験の写真は、すべて試験の中で、標準の部品で色と図形から作る。写真のファイルをリポジトリに置かない（SD22、NFR8.6）
- 質問の答えは [code-generation-decisions.md](code-generation-decisions.md) にある
- 2026-12-23 依頼者の指示で変更：測った値 プログレッシブの JPEG 5,000 万画素 173.5 MB、1,200 万画素 61.4 MB、2,000 万画素 80.5 MB。プログレッシブの JPEG の画素数の上限を 1,200 万画素にした（BR20.1）。Step 13 と Step 37 の項目を合わせて直した。64 MB とほかの基準は変えていない

正本は、[手順](../functional-design/functional-spec.md)、[決まり](../functional-design/rules.md)、[データの形](../functional-design/entities.md)、[受け渡し](../../../inception/contract-design/contract-summary.md)の CT2、CT3、CT4、CT7、非機能の設計（[正確さ](../nfr-design/reliability-design.md)、[安全](../nfr-design/security-design.md)、[速さ](../nfr-design/performance-design.md)、[規模](../nfr-design/scalability-design.md)、[見通し](../nfr-design/observability-design.md)、[部品](../nfr-design/logical-components.md)）、[画面](../../../inception/refined-mockups/mockups.md)の C1、S5、S6、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)です。インフラの設計は、理由を付けて飛ばしました。動かす環境は変わりません。

### 今の動きから変わること

| 今の動き | U3 での動き | 理由 |
| :--- | :--- | :--- |
| 表の形の番号は 5。違えば止まる | 形の番号 6。5 のファイルは、起動のときに控えを作って 6 へ移し替える。4 以前は今のとおり止まる | RD29、NFR13.8 |
| 花材の名前の重なりは、保存の前に探すだけ | `material.name` に重なりを断る制約。移し替えで重なりが見つかれば、ファイルを変えずに止まる | RD26、RD29 |
| `Inventory` は、花材があるかを確かめてから行を押さえる | 先に `lockMaterials` で押さえ、そのあとで確かめる | RD24 |
| `placeOrder` は、番号の行だけを押さえる | 番号の行のあと、花束とその構成の花材を押さえ、今の構成で見積もりを作り直す | RD23、RD24 |
| 作り直しの組み立てに、ひとまとまりの仕組みがない | アプリと同じひとまとまりの仕組みで、架空のデータを 1 件ずつ入れる | RD24、Q8 |
| 作り直しの最後は、形の番号を書くだけ | 「はい」のあとに控えを消し、最後に `SHUTDOWN COMPACT` で詰める | RD29、SC10 |
| アプリを止めても、ファイルを詰めない | Web の受け付けが止まったあと、つなぎを閉じる前に詰める | SC10 |
| 送れる量は、どのアドレスも 100 KB | 写真を預けるアドレスだけ 5,102,400 バイト | SD17 |
| 花材と花束は、登録しかできない | 変更、削除、先の変更の知らせ、保存していない入力の確かめ | US1.1、US1.3 |
| C1 に写真がない | 写真か「写真はありません」を示す | US2.1 |
| 記録の断りの理由は 3 つ | `photoBusy` と `rowBusy` を足す。保存と削除の書き方を 1 つ足す | OD6、OD7 |
| 画面の待ちは、どの操作も 10 秒 | 写真を預けるときだけ 15 秒 | SC7 |

U1、U2、U6 の試験のうち、上の動きを確かめているものだけを書き直します。対象は、形の番号の試験、作り直しの試験、花材と花束の登録の試験、商品一覧の試験、送れる量の試験、記録の試験です。ほかの試験は変えずに通します。

## 段階 1：保存先の形と移し替え（RD24、RD29、SC10）

### 土台

- [x] **Step 1**: 変える前に、`npx gulp bouquet:verify` が通ることを確かめる。U3 の試験の印 `u3` で絞って動かせることを、1 つの試験で確かめ、[試験の動かし方](unit-test-instructions.md)のコマンドを記録する
- [x] **Step 2**（Red、Green）: 最初の試験として、H2 2.2.224 が `SELECT … FOR UPDATE WAIT 0.5` の小数の秒を受け付け、0.5 秒前後で待ちきれない誤りを返すことを、2 つのつなぎで確かめる。受け付けなければ、試験の名前と結果を残し、RD23 のとおり 1 秒単位で割る作り方に決める（コードはまだ書かない）

### 保存先の形

- [x] **Step 3**（Red）: 形の番号 6 の試験を書き、失敗を確かめる
  - 新しいファイルに、`material.changed_at`、`material.name` の重なりを断る制約、`bouquet.changed_at`、`bouquet.submission_key`（重なりを断る制約、空を許す）、`bouquet_photo` 表（`bouquet_id`（花束の表を指す制約）、`format`、`bytes`、`byte_size`、`width`、`height`、`description`）ができる（RD29、entities）
  - 形の番号が 6 になる。同じ名前の花材を 2 件入れると、制約が断る（RD26）
- [x] **Step 4**（Green、Refactor）: `DatabaseSchema` の VERSION を 6 にし、上の列と表と制約を足す
- [x] **Step 5**（Red）: 移し替えの 6 つの試験を書き、失敗を確かめる（RD29）
  - 形の番号 5 のファイルで起動すると、花材、花束、在庫、入荷予定、受注がすべて残り、形の番号が 6 になり、控えが残らない
  - 前後の空白を除いて同じ名前の花材があると、決めた文で止まり、ファイルのバイトが変わらない
  - 形の番号 4 のファイルで止まり、バイトが変わらない
  - 列を足す段の各所で失敗を起こすと、バイトが元と同じになり、控えが残らない
  - 控えが残り、形の番号が 6 のファイルで起動すると、控えを消すだけで、データは戻らない
  - 書きかけ（`*.migrating.part`）だけが残った状態で起動すると、書きかけを消して移し替える
  - 形の番号 5 のファイルは、試験の中で、形の番号 5 の作り方の写しから作る（[Q1](code-generation-decisions.md)）
- [x] **Step 6**（Green、Refactor）: `bootstrap` に移し替えを作る。Hikari を始める前に、1 本だけのつなぎで、RD29 の 1 から 7 の順に行う。控えは書きかけの名前に書き切り、ディスクに渡してから名前を変える。形を調べるときは `ACCESS_MODE_DATA=r` で開き、元のファイルが開かれていないことをファイルの鍵で確かめる。重なりの文は RD29 の 4 のとおりにする
- [x] **Step 7**（Red、Green）: U6 の NFR13.6 の試験（U2 の形のファイルで起動し、在庫推移が開く）に、起動のあとの形の番号が 6 で、花材、花束、在庫、入荷予定、受注が残っていることの確かめを足す

### 作り直しと止めるとき

- [x] **Step 8**（Red）: 作り直しの試験を書き、失敗を確かめる
  - 「作り直しますか？」に「はい」と答えたあとにだけ、控えと書きかけが消える。答える前と「いいえ」では消えない。消せなければ、何も変えずに止まる（RD29）
  - 作り直したあと、形の番号が 6 で、架空のデータ（写真のある花束、写真のない花束、「出さない」の花束、受注のある花束、使われていない花材）が入っている。写真はコードで作られている（RD29、SD22）
  - 架空のデータを入れる途中で失敗させると、形の番号がない（RD24、U1 の RD6）
  - 作り直しの最後に、ファイルが詰められる（写真 50 枚を入れて取り替えたファイルが、作り直しのあとに小さくなる）（SC10）
- [x] **Step 9**（Green、Refactor）: `ResetConfiguration` に `DataSourceTransactionManager` と `@Transactional` を効かせる設定を入れる。`ResetCommand` の「はい」のあと、表を消す前に控えを消す。`SampleData` に U3 のデータと、色と図形から作る写真を足し、アプリと同じ操作を 1 件ずつのひとまとまりで呼ぶ。形の番号を書いたあと `SHUTDOWN COMPACT` で詰める
- [x] **Step 10**（Red、Green）: アプリを止めるとき、Web の受け付けが止まったあと、つなぎを閉じる前に `SHUTDOWN COMPACT` で詰めることを試験にし、作る。処理中の保存が、詰めることで失敗しないことも確かめる（SC10、NFR2.11）
- [x] **Step 11**: `bouquet:verify` を通し、段階 1 をコミットする（PC の中だけ）

## 段階 2：花材と花束の決まりと写真の確かめ（US1.1、US1.2、US1.3）

### 業務の規則

- [x] **Step 12**（Red、Green、Refactor を 1 つずつ）: `productcatalog` の `domain` に、次の順で試験を足して通す
  - 花材名の 50 文字、前後の空白、全角と半角、品質維持日数の整数、誤りをすべて返す（BR18.1 から BR18.4、AC1.1.2、AC1.1.3）
  - 花束名、価格、構成（花材の重なり、本数）、写真の説明（BR19.1 から BR19.3、BR20.3、AC1.2.1 から AC1.2.6）
  - 価格、本数、日数、版の番号を文字の並びとして受け、形に合わなければ欄の誤りにする（SD19）
  - 決まりの順 `notFound`、`invalidInput`、`conflict`（BR19.5）と、写真が中身なしの取り替えで版の番号が違うときだけ `conflict` を先に返すこと（RD27）
- [x] **Step 13**（Red）: 写真の確かめの試験を書き、失敗を確かめる（SD19、PD14、BR20.1、BR20.2、AC1.2.7、AC1.2.8）
  - 先頭の印で形式を決める。名前だけ「.jpg」の PDF は `photoFormat`
  - 5,000,000 バイトちょうどは通り、5,000,001 バイトは断る。5,000 万画素を超えると、読み解かずに断る。プログレッシブの JPEG は、1,200 万画素ちょうどは通り、12,000,001 画素は読み解かずに断る（limit 12,000,000）。プログレッシブでない JPEG は 5,000 万画素でも通る（2026-12-23 依頼者の指示）
  - JPEG：途中で切れたもの、読み解きで警告が出るもの、幅か高さが 0 のものを断る
  - PNG：CRC が合わない、区切りの長さがファイルの終わりを超える、終わりの区切りがないものを断る
  - WebP：RIFF の長さが合わない、区切りが終わりを超える、幅か高さが 0 のものを断る。VP8、VP8L、VP8X のそれぞれで通る写真
  - `screenUnreadable` が真なら `photoUnreadable`
  - 標準の部品の例外と警告は `photoUnreadable` にし、`OutOfMemoryError` だけは受け止めない（OD7）
- [x] **Step 14**（Green）: 形式ごとの確かめを、`domain` に形式ごとに分けて作る。PNG の CRC は `java.util.zip.CRC32` で確かめる。JPEG と PNG は、広げた画像が 400 万画素以下になるように間引いて全体を読み、`ImageIO.setUseCache(false)` にする（SC8、NFR12.10）
- [x] **Step 15**（Refactor）: 確かめの順番（PD14 の 1 から 4）を 1 か所にまとめ、形式ごとの部品の複雑度を 10 以下にする
- [x] **Step 16**: `bouquet:verify` を通し、段階 2 をコミットする（PC の中だけ）

## 段階 3：保存、削除、押さえる順番（RD23 から RD27）

### 保存先の読み書き

- [x] **Step 17**（Red）: 保存先の試験を書き、失敗を確かめる
  - 花材の変更と、版の番号と `changed_at` の書き換え。名前の制約に当たった誤りを `duplicateName` に読み替える（RD26）
  - 花束の変更と、構成と写真の行の書き換え（取り替え、除く、そのまま）。写真の行は一覧では読まず、写真があるかと説明だけを読む（RD27、PD13）
  - `submission_key` を残し、同じ印の花束を読める。印の制約に当たったことを見分けられる（RD27）
  - 花材と花束の行を押さえる読み方。花材は番号の小さい順に 1 行ずつ。締め切りを渡すと、残りの秒を `FOR UPDATE WAIT` に渡し、過ぎると待ちきれない誤りになる（RD23）
- [x] **Step 18**（Green、Refactor）: `JdbcMaterialRepository` と `JdbcBouquetRepository` に、上の読み書きと写真の表を作る

### 操作

- [x] **Step 19**（Red）: `ProductCatalog` の試験を書き、失敗を確かめる
  - `updateMaterial`、`updateBouquet`、`checkPhoto`、`getPhoto`（CT2、CT3）。品質維持日数を直しても、在庫と入荷予定のデータは変わらない（BR18.5）。花束を直しても受注は変わらない（BR19.4、AC1.3.1）。「出さない」は `listListedBouquets` から外れる（BR19.6、AC1.3.2）
  - `lockMaterials` と `lockBouquet` は、ひとまとまりの外で呼ぶと誤りになる。消えた行は空で返す（RD24、NFR3.14）
  - 花束の保存の流れ：ひとまとまりの外で確かめ、始めから 2 秒後を締め切りにして押さえ、過ぎたら何も保存せずに `busy`（RD23、RD27）
  - 送り直しの印：写真ありで、1 回目のあとの押し直しは、写真と欄を確かめずに同じ花束を `saved` で返す。2 つを同時に流すと、印の制約に当たった側が、1 回目を待って読み直し `saved` を返す。1 回目が取り消されていれば、2 回目を保存する。写真を取り替える変更の押し直しは `conflict`（RD27）
  - 写真の確かめ直しは、2 つの席を来た順に渡す `Semaphore` で待つ。預けるときは 5 秒、保存のときは 1.5 秒で `busy`。失敗しても必ず席を返す。写真を取り替えない保存は席を待たない（SC7）
  - 構成と写真の行を書く途中で失敗させると、何も変わらない（RD27）
- [x] **Step 20**（Green、Refactor）: `ProductCatalog` に上の操作を作る。写真の読み解きは、つなぎを持たずに行う（PD16、LC14）
- [x] **Step 21**（Red）: `Inventory` と `Ordering` の試験を書き、失敗を確かめる
  - `replaceStock`、`replaceArrivalPlan`、`receiveArrival`、`clearMaterial` は、始めに `lockMaterials` を呼び、押さえたあとで花材があるかを確かめる。確かめたあとに削除が終わっても、消えた花材の在庫の行ができない（RD24）
  - `placeOrder` は、番号の行、花束、構成の花材の順に押さえ、今の構成で見積もりを作り直す。違えば `quoteChanged`、花束が消えていれば `notOrderable`（RD23、CT4）
  - 3 つが重なる場合（構成から花材を外す保存、外す前を読んだ注文、その花材の削除）の 2 通りの順で、RD23 の表のとおりの答えになる。互いに待ち続けない
- [x] **Step 22**（Green、Refactor）: `Inventory` と `Ordering` の `application` を直す。待つ時間は U1 と U2 のまま
- [x] **Step 23**（Red）: 削除の試験を書き、失敗を確かめる（RD25、BR21.1 から BR21.6、AC1.1.4、AC1.1.5、AC1.1.7、AC1.3.3）
  - 確かめるだけの操作は、行を押さえず何も変えない
  - 使われていない花材、0 本の在庫だけの花材、構成と受注と在庫のある花材、受注のある花束の 4 つの例
  - 窓を開いている間に使われるようになると、消さずに `inUse`
  - 在庫を消したあと、入荷予定を消したあと、花材の行を消す前に失敗させると、何も変わらない
  - 花束を消すと、構成と写真も消える
- [x] **Step 24**（Green、Refactor）: 新しい部品 `catalogremoval`（[Q2](code-generation-decisions.md)）に、1 つのひとまとまりで行う削除を作る。部品の境目の検査（ArchUnit）に、この部品を足す。ほかの部品の矢印は変えない（LC12）
- [x] **Step 25**（Red、Green）: 記録の試験を書いて通す。花材と花束の登録、変更、削除で 1 行。`photoBusy`、`rowBusy` で 1 行。入力の誤りなどは書かない。記録の書き方は、名前、説明、ファイルの名前を受け取る引数を持たない（OD6、OD7、SD21）
- [x] **Step 26**: `bouquet:verify` を通し、段階 3 をコミットする（PC の中だけ）

## 段階 4：アドレスと画面（S5、S6、C1）

### 入り口とアドレス

- [x] **Step 27**（Red）: 入り口の試験を書き、失敗を確かめる
  - `RequestSizeFilter`：写真を預けるアドレスだけ 5,102,400 バイト、ほかは 100 KB。長さがない送り方は、どのアドレスも中身を読む前に断る（SD17、BR20.6）
  - 写真を預けるアドレスは、頭の `X-XSRF-TOKEN` で確かめ、合わなければ `csrfMismatch`。multipart は無効のまま（SD18）
  - `X-Photo-Name` は UTF-8 として戻し、戻せなければ「選んだファイル」、255 文字で切る。保存先、記録、アドレスに名前が出ない（SD21、NFR8.5）
  - 4 つのアドレス：ほかのログイン中の状態の預かり、ない、捨てた、形の正しくない番号は、空の 404。得意先用は、商品一覧にある花束の写真だけ。種類は保存した形式から決め、`nosniff`、`no-store`、`img-src 'self'` が付く（SD16、SD20、BR20.7、BR20.8）
  - 得意先用のアドレスの形が `StorefrontAddresses.ALL` に入り、ログインなしで開ける
- [x] **Step 28**（Green、Refactor）: `gateway`、`StaffAddresses`、`StorefrontAddresses` と、写真の 4 つのアドレスを作る
- [x] **Step 29**（Red）: 預かりの入れ物の試験を書き、失敗を確かめる（SC9、RD28、RD31、NFR2.10）
  - 預けると前の 1 枚と入れ替わり、受け取ってから 30 分を過ぎた分が捨てられる。日本時間の時計を決めて、29 分と 31 分を確かめる
  - 保存できたとき、ログアウト、同じスタッフのログインで捨てる。起動し直すと消える
  - 預かりの番号は 128 ビットの乱数から作る
- [x] **Step 30**（Green、Refactor）: `staffui` に、ログイン中の状態を鍵にした入れ物を作る
- [x] **Step 31**（Red）: S5、S6、C1 の受け付けの試験を書き、失敗を確かめる
  - S5 と S6：直す、保存、先の変更（W25 の 3 つの操作）、消せる確かめと消す、花材がないとき、送り直しの印のフォームの隠れた欄、保存のどの結果でも入力と預かった写真が残る（W21 から W26、BR22.1 から BR22.7、AC1.1.1 から AC1.3.5）
  - C1：写真がある花束は写真のアドレスと説明、ない花束は「写真はありません」。一覧の答えに写真の中身がない（W27、PD13、AC2.1.1 から AC2.1.3）
  - アドレスの番号が正しくなければ一覧を示す。故障のときは番号と記録が 1 つ見つかり、記録に名前、説明、ファイルの名前がない（OD7）
- [x] **Step 32**（Green、Refactor）: `MaterialsController`、`BouquetsController`、`BouquetListController` と、画面のひな型を作る。名前、説明、ファイルの名前は `th:text` だけで示す。写真の `img` に幅、高さ、`loading="lazy"` を付ける（SD20、PD13）

### 画面の動き

- [x] **Step 33**（Red）: 画面の試験を書き、失敗を確かめる（Chrome と Edge）
  - 写真を選ぶと、画面で形式、大きさ、読めるか（`createImageBitmap`）を確かめ、前の預かりを手放してから、中身だけを送る。5,000,000 バイトを超えるファイルは先頭の 5,000,001 バイトだけを送る。待つのは 15 秒（W23、SC7）
  - 読めなかった写真は印の頭を付けて送り、保存で `photoUnreadable` になる
  - 「写真を除く」と写真を選ぶことは、後の操作が勝つ（BR20.4）
  - 確認の窓の中だけを Tab が回り、Esc で閉じて「消す」に戻る（RD30）
  - 保存していない入力の確かめ（W26）
  - スクリプトが動かないとき、写真の欄に案内を示し、ほかの登録と変更は使える
  - axe を S5、S6、C1 の要件の状態ごとに行う。幅 1,280 の S5 と S6、幅 375 の写真のある C1 は横に動かさずに見える（NFR9.9 から NFR9.12、NFR10.5）
- [x] **Step 34**（Green、Refactor）: 写真の欄、写真の送り方、確認の窓を、`app.js` と `app.css` に作る。`blob:` と `data:` のアドレスを作らない。U2 の S4 の確認の窓を使い回す
- [x] **Step 35**（Red、Green）: 通しの流れを 1 本の画面の試験にする。写真付きの花束を登録し、C1 に写真が出る。「出さない」にすると C1 と得意先用のアドレスから消え、受注には残る
- [x] **Step 36**: `bouquet:verify` を通し、段階 4 をコミットする（PC の中だけ）

## 段階 5：測定と仕上げ

- [x] **Step 37**: `bouquet:perf` に PD17 の項目を足して動かし、結果を `apps/bouquet/target/perf` に残す。2 秒、5 秒、1 分を超えたら、止まって伝える
  - S5、S6 を開く、保存、「消す」、「はい、消す」、写真の確かめ（5 MB、1,200 万画素、5,000 万画素の JPEG と PNG、1,200 万画素のプログレッシブの JPEG）、C1、写真のアドレス
  - 作り直し（写真 50 枚のデータ、詰める時間を含む）を 3 回
  - 8 人の同時利用に、スタッフ 3 人が写真を選ぶ、花束を保存するを足して 1 分間流す。メモリー不足と行き詰まりの故障が 0 件（SC11、NFR2.8）
- [x] **Step 38**: メモリーを測る（SC8）。確かめだけを行う試験用の別の Java の処理（[Q3](code-generation-decisions.md)）を `-Xmx512m` で起こし、SC8 の 1 から 6 の手順で、形式ごとに 3 回測る。確かめのあいだは毎回、今のワーキングセットを 10 ミリ秒ごとに読む。64 MB を超えた形式があれば、値を添えて止まり、依頼者に聞く
- [x] **Step 39**: 画面の写真を撮り、`apps/bouquet/target/u3-*/` に残す。S5（一覧、直す、先の変更、消せない、確認の窓）、S6（写真あり、写真の誤り、預かりが切れた、混み合っている）、C1（幅 1,280 と 375、写真あり、写真なし）
- [x] **Step 40**: 文書を直す
  - `docs/operation/bouquet/` の手順書：形の番号 6 への移し替えと止まったときの直し方、作り直しで入るデータと控えを消すこと、止めるときに詰めること、写真の扱い。文書の決まり（OKF）の検査も通す
  - `docs/log.md` に 1 行足す
  - 機能の設計と非機能の設計：作る中で文を直したところがあれば、「直したこと」に書く
- [x] **Step 41**: `bouquet:verify` を最初から通し、要件と決まりの対応表を実際のファイルで確かめる。結果を `code-summary.md` にまとめ、最後の承認で依頼者に見てもらう。統合先へのまとめと push は、そのときに聞く

## 修正 1：Build and Test の戻し（NFR2.9、2026-12-25）

Build and Test の `bouquet:perf` で、プログレッシブの JPEG 1,200 万画素（上限）の写真 1 枚で増えたメモリーが 64.8 MB になり、上限の 64 MB を超えました（同じ試験だけの再実行は 55.2 MB）。余裕が 3 MB ほどしかなく、環境のゆらぎで超えます（`code-summary.md` の持ち越しに書いていたとおりです）。依頼者が「Retry with fix」を選んだため、プログレッシブの JPEG の画素数の上限を **1,200 万から 1,000 万に下げて**余裕を作ります。64 MB の基準は動かしません。

- 見積もり：測った値は 1,200 万画素で 55〜65 MB、2,000 万画素で 80.5 MB でした。画素数に比例すると、1,000 万画素は 46〜54 MB で、余裕は 10 MB 以上になります。実際の値は Step 46 で測って確かめます
- 変わること：1,000 万画素を超えるプログレッシブの JPEG は断ります（今は 1,200 万まで受け付けています）。ふつうの（プログレッシブでない）JPEG、PNG、WebP の上限（5,000 万画素）と 5 MB の上限は変えません
- 変えないこと：BR20.1 の「5 MB」と「5,000 万画素」、写真の保存の形、画面の動き。文言は、数字だけが変わります

- [x] **Step 42**（Red）: 試験の期待を先に直し、失敗を確かめる。`PhotoCheckTest`（1,000 万画素ちょうどは受け付け、1,000 万 + 1 は `photoTooLarge(10_000_000)`（実際は、JPEG の幅と高さの制約で 10,000,001 を作れないため、最小の 10,000,002 画素 = 282 × 35,461 にした））、`CatalogMessagesTest`（文の数字が 1,000 万）、`PerfPhotos`（上限ちょうどの写真を 1,000 万画素にする）。失敗のコマンドと出力を `code-summary.md` に残す
- [x] **Step 43**（Green）: `PhotoCheck.MAX_PROGRESSIVE_JPEG_PIXELS` と `CatalogMessages` の上限と文を 1,000 万にする。必要最小限の変更だけを行う
- [x] **Step 44**（Refactor）: 上限が 2 か所（`PhotoCheck` と `CatalogMessages`）にある重複を見直す。ただし、画面の文と業務の規則の層の境目（`ComponentBoundaryTest`）を壊すなら、重複のまま残して理由を書く
- [x] **Step 45**: 文書を直す。上限を書いた U3 の文書（functional-design の BR20.1、BR22.7、entities、W23、rules、functional-spec、質問の記録。nfr-requirements の NFR1.11、NFR2.9、安全と速さと規模の要件。nfr-design の SC8、PD14、PD17、SD19、LC12、CT3。contract-summary）と、`docs/operation/bouquet/` の手順書と `docs/log.md` の数字を 1,000 万にする。どの文書にも「変更の記録」の行を付け、元の決定（案 A、1,200 万）とこの修正の理由を残す。過去の記録（監査の記録、レビューの記録、Build and Test の結果）は書き換えない
- [ ] **Step 46**（`bouquet:verify` と `bouquet:perf` は通過。余裕 10 MB 以上は未達の 7 MB で、依頼者の判断待ち）: `npx gulp bouquet:verify` を最初から通し、続けて `npx gulp bouquet:perf` を通す。`PhotoMemoryPerf` の最大が 64 MB の手前に 10 MB 以上の余裕を持つこと、`ConcurrentUsePerf` と `CatalogSpeedPerf` が通ることを確かめる。64 MB を超えたら、基準も試験も動かさず、止まって伝える
- [x] **Step 47**: `code-summary.md` の余裕の記録、`traceability.json`（NFR2.9、NFR1.11）、`unit-test-instructions.md` の数字を直す。コミットは、統合先へのまとめ（Bolt）の規律に従い、承認のあとに行う

## ストーリーとの対応

| 受入条件 | U3 で作る範囲 | Step |
| :--- | :--- | :--- |
| AC1.1.1 から AC1.1.3 花材の登録と検査 | 50 文字、重なり、日数 | 3、4、12、17、31 |
| AC1.1.4、AC1.1.5、AC1.1.7 花材の削除 | すべて | 23、24、31、33 |
| AC1.1.6 先の変更 | 花材と花束 | 12、17、19、31 |
| AC1.2.1 から AC1.2.6 写真付きの花束 | 写真、説明、検査、花材がないとき | 12、13、14、19、27、31、33 |
| AC1.2.7、AC1.2.8 使えない写真 | すべて | 13、14、33 |
| AC1.3.1 から AC1.3.5 花束を直す、出さない、消す | すべて | 19、23、31、35 |
| AC2.1.1 から AC2.1.3 商品一覧の写真 | 写真と「写真はありません」 | 27、31、35 |

保存する列と表は、RD29 で決めたものだけを足します（Step 3）。上流で求められていない列と表はありません。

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
