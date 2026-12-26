# U7 の安全の設計

もと: `nfr-requirements/security-requirements.md`、`functional-design/rules.md`（BR40.1 から BR44.3）、U5 と U6 の `nfr-design/security-design.md`、U1 から U6 の実コード（`StaffWebConfiguration`、`StaffGateFilter`、`web.SafeLocation`、`OrderSearchController`、`OrderChangeController`、`Ordering`、`TodayWork`）。

表記について: U5 と U6 の NFR と BR を引くときは、「NFR 3.35」のように空白を入れる（U7 自身の ID と区別し、センサーが上流の引用を孤立 ID と判定しないため。U6 と同じ形式）。

U7 は、新しい入口を、すべて社内の担当者の鎖（`staffSecurity`）の下の `/bundling` に足す。得意先の入口（`/shop/**`）には何も足さない。S2 には、既存の知らせの仕組み（K10）を通して 2 つの読み込みを足す。

## 1 入口の分け方（NFR3.38、NFR3.39）

| 項目 | 設計 |
|---|---|
| 鎖 | `staffSecurity`（`/shop/**` 以外のすべて）。U7 の経路は、すべて `/bundling` の下（下の表）。社内のログインの関門が、ログインのない要求を断る。`customerSecurity`（`/shop/**`）は、U7 の経路を知らない |
| 担当者の確かめ | 画面の入口（コントローラー）は、操作する人（`Actor.staff(staffId)`）をログインの状態から決める。`Ordering` の U7 の入口は、最初に `Accounts.identifyStaff(actor)` を呼び、使える担当者でなければ `Refusal.NOT_LOGGED_IN` で断る（BR44.1）。取引の前に呼ぶ（取引の中で呼ばない）。S2 の読み込み（1 回にまとめた `readShipmentSummary`）は、S2 の表示が担当者の確かめを済ませているので、担当者を持たない読み取りとして呼ぶ（読み込みは、S2 の画面を呼べる人だけに起きる）。確認用の `bundlingGaps()` は `cli` 用で、操作する人を持たない |
| 役割 | 使える担当者なら、管理者かどうかにかかわらず使える（NFR3.38 の仮置き。U5 と U6 と同じ）。役割の判定は、`Ordering` の中の 1 つの関数 `requireStaff(actor)` に集め（U6 と同じ部品を使う）、管理者に限る場合に 1 か所で変えられる作りにする。事業責任者に確かめる未決の問い（`rules.md`） |
| 得意先の入口から呼べない | `customerweb` の部品は、U7 の入口を呼ばない。ArchUnit の規則で守る（logical-components.md の 4）。得意先が読む受注（`getOrder`、`listHistory`）の戻り値 `Order` は、U7 で項目を足さない（NFR3.43。下の 6） |

U7 の経路（すべて `staffSecurity` の下。S7 の画面の入口）:

| 経路 | 方法 | 内容 | 変えるか |
|---|---|---|---|
| `/bundling` | GET | S7。結束指示（出荷日は `shipDate`。省略すると今日）。ページは `page` | 変えない |
| `/bundling/shipping` | GET | 「出荷する」の区切り（出荷日は `shipDate`、`page`）。届け先の氏名、住所、電話番号、メッセージを示す | 変えない |
| `/bundling/bundle` | POST | 結束の確定（`target`（注文番号と版の組。繰り返し）、`shipDate`、`_csrf`） | 変える |
| `/bundling/ship` | POST | 出荷の確定（`target`、`shipDate`、`_csrf`） | 変える |
| `/bundling/could-not-ship/{orderNumber}` | GET | 出荷できずの確かめの画面（注文番号、届け先）。何も変えない | 変えない |
| `/bundling/could-not-ship/{orderNumber}` | POST | 出荷できずの確定（`version`、`_csrf`） | 変える |
| `/bundling/could-not-ship-counts` | GET | 月ごとの件数（`fromMonth`、`toMonth`） | 変えない |
| `/bundling/could-not-ship-counts/{month}` | GET | その月の受注の一覧（`page`） | 変えない |

**確かめの画面は、小窓でなく独立した画面にする**（要件 NFR11.16 の「小窓」からのずれ。observability-design.md の 4）。

## 2 読み取りは GET、変更は合言葉つきの POST（NFR3.39）

| 項目 | 設計 |
|---|---|
| 読み取り | 結束指示、出荷の区切り、出荷できずの確かめの画面、月ごとの件数と一覧は、GET。何も変えない。副作用は、動作の記録の出来事だけ（`order.bundling-instruction-read` ほか。observability-design.md の 1）。同じ要求を繰り返しても同じ結果で、二重に何も起きない。合言葉は要らない（U6 の設計と同じ考え。Spring Security の既定も GET を守らない） |
| 変更 | 結束、出荷、出荷できずの確定は、POST で、社内の鎖の合言葉（`CookieCsrfTokenRepository`。隠しの項目 `_csrf`）がなければ断る（U1 の NFR 3.3 と同じ。何も新しく作らない）。違う合言葉も断る。Thymeleaf の `th:action` が隠しの項目を自動で入れる |
| 二重の送信 | 確定の POST は、成功したらリダイレクト（PRG）で、再読み込みで再送信されない。失敗の画面（版が違う、混み合っている）は、リダイレクトせずに同じ応答で返す。その画面の再読み込み（再送信）は、受注の版の確かめが防ぐ（結束と出荷は、すでに済んだ受注に対して `changed-by-other` または `transition-not-allowed`。在庫は 1 回分だけ減る。NFR8.9） |
| 結果と拒みの区別 | 結束指示の表示は、結果（足りる受注と足りない受注）を、状態番号 200 の画面で返す。確定の入口の拒み（`transition-not-allowed`、`materials-not-available`、`changed-by-other`、`lock-timeout`、`invalid-input`、`not-found`）は、拒みとして返す。状態番号は、既存の社内の失敗の画面の対応（`Failure`）に合わせ、U6 と同じ（`changed-by-other` と `transition-not-allowed` は 409、`lock-timeout` は 503、`not-found` は 404、`invalid-input` は 400）。`materials-not-available` は 409 とし、足りない受注と単品を画面に出す |

## 3 入力の確かめ（NFR3.40）

確かめは、`ordering/calculation` の純粋な部品（`BundlingRules`。保存、画面、時計を知らない）に 1 つにまとめ、画面の確かめと受け付ける側が同じ部品を使う（U5 の NFR 3.24 と同じ作り。logical-components.md の 2）。

| 入力 | 確かめ | 違うとき |
|---|---|---|
| 出荷日（`shipDate`） | `YYYY-MM-DD` の形で、実在する日付。範囲の制限は置かない（過去の日付も、出荷の記録がない受注を探すために開ける） | `invalid-input`（日付の形） |
| 対象（`target`） | 1 件の値は `O` と 6 桁の数字、`:`、版（1 から 9 桁の整数。1 以上）の形。件数は 1 件以上、上限（1 か所の定数。測るまで 100）以下。同じ注文番号の重複は不可 | 0 件、上限超え、重複、形の違いは `invalid-input`。何も変えない |
| 月（`fromMonth`、`toMonth`、`month`） | `YYYY-MM` の形で、実在する月。`fromMonth` が `toMonth` 以前で、範囲が 36 か月以内。省略したときは、直近 12 か月 | `invalid-input` |
| 出荷できずの版（`version`） | 1 以上の整数 | `invalid-input` |
| 注文番号（経路） | `O` と 6 桁の数字。形が違う、または存在しない番号は、同じ答え（`not-found`。「見つかりません」の画面）で、時間の差を作らない | `not-found` |

出荷日が今日でないこと、状態が受付済みであること、版は、**取引の中で確かめる**（画面の確かめに頼らない。reliability-design.md の 2.2）。画面を通らない送信（`curl` など）でも、同じ確かめを通る。

## 4 要求の場所に残す名前（NFR3.41。`SafeLocation` への足し方）

実コードの `web.SafeLocation` は、許可した名前と値の形の一覧（`KEPT`）に合うものだけを残し、一覧にない名前は捨てる（既定は残さない）。`@RequestParam` の名前を機械で洗い出すテストは、「残す」にも「残さない」（`DROPPED`）にもない名前が出たら落ちる（U5 の NFR 3.27、U6 の NFR 3.35 と同じ）。U7 が足す名前と扱い:

| 名前 | 使う場所 | 値の形 | 扱い |
|---|---|---|---|
| `shipDate` | S7 の指示と出荷の区切りの GET。確定の POST の隠しの項目 | `YYYY-MM-DD`（実在する日付だけ。`isKept` の厳格な読み取り） | **残す**。日付は個人情報でない。再読み込みと、失敗の画面の戻り先で、同じ日で開き直せる |
| `fromMonth`、`toMonth`、`month` | 月ごとの件数と一覧の GET | `[0-9]{4}-[0-9]{2}`（月が 01 から 12 であることは、読み取りのときに確かめる） | **残す**。月は個人情報でない |
| `bundledCount`、`shippedCount` | 結束、出荷の後のリダイレクト先（完了の案内「n 件を結束済みにしました」） | 数字（既存の `NUMBER`。1 から 6 桁） | **残す** |
| `couldNotShipped` | 出荷できずの後のリダイレクト先 | `true` か `false`（`FLAG`） | **残す** |
| `target` | 結束と出荷の POST の本文（注文番号と版の組。繰り返し） | `O[0-9]{6}:[0-9]{1,9}` | **残さない**（`DROPPED` に足す）。POST の本文だけで送り、問い合わせの文字に出さない。要求の場所に残らない（注文番号の並びは長くなりうるので、URL にしない） |
| `page`、`version`、`status` | 既存 | 既存のまま | 変えない。`version` は POST の隠しの項目だけ。GET の問い合わせには載せない |
| 注文番号 | 経路の中（`/bundling/could-not-ship/{orderNumber}`）。問い合わせではない | — | `SafeLocation` が扱うのは問い合わせだけ。経路の中の注文番号は、U5 の BR 34.4 の経路と同じ扱い（要求の記録は、経路の決まった名前だけを残し、実際の番号を残さない） |

- 決めた名前は、U5 と U6 の「`@RequestParam` の名前を機械で洗い出すテスト」に足す。U7 が足す要求の名前は、`shipDate`、`fromMonth`、`toMonth`、`month`（経路の `{month}` は含めない）、`bundledCount`、`shippedCount`、`couldNotShipped`、`target`。それ以外の名前を足したら、そのテストが落ちる。
- 失敗の画面が入力を戻す（`FailureController.inputsOf`）のは、社内の画面にだけ。`target` の値は、画面の本文（隠しの項目）にだけ戻し、URL に出さない。
- 氏名、住所、電話番号、メッセージは、U7 の要求の名前に一切出てこない（出荷の区切りは表示するだけ。入力として受けない）。

## 5 確定の送信と画面の流れ（NFR3.39、NFR3.42）

| 画面 | 経路 | 中身 |
|---|---|---|
| S7 結束指示 | `GET /bundling?shipDate=…` | 商品ごとの作る数、単品ごとの合計、今日のとき入荷分の割り当て、足りる受注と足りない受注。受注の選択と、「n 件をまとめて結束済みにする」（足りる受注だけ。ボタンに件数と商品名を書く）。出荷日を過ぎた受付済みの受注に、「出荷できずにする」と S6 へのリンク |
| 結束の確定 | `POST /bundling/bundle` | 成功したら `/bundling?shipDate=…&bundledCount=n` へ。失敗は同じ画面で返す |
| 出荷の区切り | `GET /bundling/shipping?shipDate=…` | 結束済みの受注と、届け先の氏名、住所、電話番号、メッセージ。受注の選択と「選んだ n 件を出荷済みにする」 |
| 出荷の確定 | `POST /bundling/ship` | 成功したら `/bundling/shipping?shipDate=…&shippedCount=n` へ |
| 出荷できずの確かめ | `GET /bundling/could-not-ship/{orderNumber}` | 注文番号と届け先、確定のボタン。何も変えない |
| 出荷できずの確定 | `POST /bundling/could-not-ship/{orderNumber}` | 成功したら `/bundling?couldNotShipped=true` へ。連絡の案内（「得意先への連絡が必要です」）は、完了の画面に出す（案内だけで、送信しない。BR42.2） |
| 月ごとの件数 | `GET /bundling/could-not-ship-counts` | 月、件数（0 件の月を含む）。月のリンクが、その月の一覧へ |

- すべて、社内の鎖の下（`staffweb`）。得意先の画面（`customerweb`）に足すものはない。
- 画面は `th:text` だけを使い、`th:utext` と画面への直接の JavaScript を書かない（NFR3.42）。`ArchitectureTest.keepsTemplatesSafe` が `templates` の下のすべての画面を調べるので、U7 の画面も自動で対象になる。氏名、住所、電話番号、メッセージ、足りない単品の名前は、すべて `th:text` を通す。入力の例（`<script>`、`'`）を通すテストを、出荷の区切りに足す。
- 個人情報を持つ画面（出荷の区切り、出荷できずの確かめの画面、完了の画面）は、`Cache-Control: no-store`（社内の鎖の応答に `EntryFilter` がすでに付けている。U6 の設計のまま）。`Referrer-Policy: no-referrer` も、社内の鎖の応答にすでに付いている。ログアウトの後の「戻る」で、届け先とメッセージが再び表示されないことを、ブラウザのテストで確かめる。外の場所へのリンクを、これらの画面に置かない。

## 6 得意先に漏らさない（NFR3.43）

| 項目 | 設計 |
|---|---|
| `Order` の型 | 得意先も受け取る `Order` に、結束した日、出荷や結束をした担当者、在庫の増減の項目を持たせない。U7 は `Order` に項目を足さない（機能設計「新しい列も表もない」）。得意先の応答は、今の状態（結束済み、出荷済み、出荷できず）と既存の日付だけ |
| 読み取りの分離 | 得意先向けの読み取り（`getOrder`、`searchOrders` の `customerId` つき、`listHistory`）は、在庫の増減（`stock_change`）と操作の記録（`operation_entry`）を読まない。型の作りで守る（これらの読み取りは受注の表と材料の表だけを読む。ArchUnit の規則で、得意先向けの部品が `StockPlanning` の結束の入口を呼ばないことを守る） |
| ArchUnit | `customerweb` のクラスは、U7 の入口（`getBundlingInstruction`、`bundleOrders`、`shipOrders`、`markCouldNotShip`、`countCouldNotShipByMonth`、`listBundledOrders`、`readShipmentSummary`、`bundlingGaps`）と、K5 の `planLotAllocation`、`consumeLotsForBundling` を呼ばない（logical-components.md の 4） |
| テスト | 結束と出荷をした受注を、得意先の入口で開き、応答の本文、隠れた値、動作の記録に、担当者の氏名、結束した日が出ないこと。出荷済みが履歴に「出荷済み」と出ること（AC5.3.2。BR41.2） |

## 7 記録に出さないもの（NFR4.14）

| 項目 | 設計 |
|---|---|
| 操作の記録（K3） | 種類 `order.bundled`、`order.shipped`、`order.could-not-ship`。内容は、結果の言葉（「結束済みにした」「出荷済みにした」「出荷できずにした」）だけで、注文番号と得意先の番号は専用の項目に入る。`appendEntry` の `personalContent` は使わない。担当者と日時は K3 の項目に入る。1 受注に 1 件ずつ（結束と出荷は選んだ件数だけ）。失敗して戻った取引は、1 件も残さない |
| 動作の記録 | 出来事ごとの許す項目の一覧だけ（observability-design.md の 1）。注文番号、担当者の ID、件数、時間、結果の種類だけ。届け先の氏名、住所、電話番号、メッセージ、贈り主の氏名、得意先の氏名を入れない |
| 要求の記録（`RequestLog`） | 経路の決まった名前、方法、状態、時間、担当者の ID、断りの理由だけ。問い合わせの文字を残さない（U5 の設計のまま）。POST の本文（`target`）は読まない |
| 出荷の画面の個人情報 | 画面の表示だけ。ブラウザの保存、URL、記録、`Referer` に出さない（5）。保存しない（元は受注の表の個人情報の 5 つ） |
| 確認用の命令 | `check-orders` の出力（ずれの一覧）に、注文番号と種類だけ。氏名などを入れない |

テスト: 印を付けた氏名と届け先で、結束、出荷、出荷できず、確かめの画面、月ごとの件数を通し、すべての記録（要求の記録、動作の記録、操作の記録、失敗の記録）に、値がないこと（U5 の記録の通しテストに足す）。

## 8 セッションの期限（NFR5.12）

担当者のログインの状態は、U1 のとおり（60 分の無操作で終わる）。確定の POST が期限切れで来たら、社内の関門がログインの画面へ進め、何も変えない。U7 は、確定の入力を、ログイン後に戻す機能（`next`）を使わない（`SafeReturn` を通る登録済みの経路は GET の画面だけ。POST の経路には戻らない）。ログインし直した後、S7 は、選んだ受注の選択を残さない（下書きを持たない）。指示と一覧を読み直し、受注の版は、読み直した値を使う（BR40.4、BR41.1）。送信ごとの番号は、U7 では持たない。二重の処理は、受注の版の確かめで防ぐ（2）。

## 9 外へつながない（NFR6.7）

U7 は、外へ送るもの（メール、通知、外のサービスの呼び出し）を持たない。出荷できずの後の「得意先への連絡が必要です」は、画面の案内の文字だけで、送信しない（BR42.2）。待ち受けは U1 と同じ 1 つで、この PC の中だけ。外へのつなぎがないことの確かめは、U5 の NFR 6.5 と同じ（依存の一覧と、`docker/test` の確かめ）。

## 10 インターネットに公開する前に見直すこと

U5 と U6 の見直しの一覧を、そのまま引き継ぐ。U7 の社内の入口には、次を足す。いずれも最初の版では作らず、公開の条件として残す。

| 項目 | 内容 |
|---|---|
| 担当者ごとの役割 | 結束・出荷担当だけが結束と出荷を使えるようにするかを、事業責任者と決める（`requireStaff` の 1 か所で変えられる） |
| 個人情報の閲覧の記録（R-07） | 出荷の区切りが、最大 100 件の届け先の氏名、住所、電話番号を、どの担当者が、いつ見たかの記録。最初の版は、閲覧を操作の記録（K3）にも動作の記録にも残さない。公開の前に、記録の要否と保存期間を決める |
| 印刷と書き出し | 出荷の区切りの個人情報の表示を、印刷や書き出しに使うことの見直し |
| 調べる GET の確かめ | U6 の見直しと同じ（`Sec-Fetch-Site` による GET の確かめ） |
| 連絡の通知 | 出荷できずの後の得意先への通知は、案内の文字だけ（Q2 の A）。通知を足すと、外へ送るものが生まれる |

## 11 脅威と守り

| 脅威 | 守り |
|---|---|
| ログインしていない人が結束、出荷、出荷できずを呼ぶ | 社内の関門が断る。さらに `Ordering` の入口が `identifyStaff` を呼ぶ（2 重） |
| 得意先が社内の経路を呼ぶ | 得意先のログインの値は、`/bundling/**` で知らない値として拒まれる（U5 の取り違えのテストに、U7 の入口を足す） |
| 別の場所のページから、確定を送らせる | 合言葉。違うものを拒む |
| 1 回に大量の受注を指定して、門と押さえを長く占める | 件数の上限（1 か所の定数。測るまで 100）。上限は取引の長さの上限としても働く。結束の列（1 席）で、待つ結束が門の席を持たない |
| 範囲外の日付、形の違う注文番号、重複、画面を通らない送信 | `BundlingRules`（受け付ける側で同じ確かめ） |
| 出荷の区切りの届け先とメッセージが、ブラウザ、記録、`Referer` から漏れる | `no-store`、`no-referrer`、記録に出さない、`th:text` |
| 得意先に、結束した日や担当者が漏れる | `Order` に項目を足さない、ArchUnit、得意先の応答のテスト |
| 結束と出荷を 2 回送る | 受注の版と状態の確かめ。在庫は 1 回分（NFR7.32） |
| 入力への命令の埋め込み | `th:text`（文字として表示）。`ArchitectureTest.keepsTemplatesSafe` |
| 同じ受注を 2 人が同時に結束し、在庫が二重に減る | 結束の列、単品と受注の押さえ、版の確かめ |
