# U2 のテストを先に書いた記録

失敗を実際に見た命令と結果、その後に通った結果を、見た順に書く。組み立てが通らないだけの失敗は数えない。1 回の Red に複数の振る舞いをまとめた所は、そのまとまりの数を書く。テストを先に書けなかった所は「先に書けなかったもの」に書く。

始める前に、Unit ① のままの形で `./gradlew test integrationTest` を頼み、`BUILD SUCCESSFUL` を見た。Gradle が「前の成功から何も変わっていない」と判断したため、テストを動かし直してはいない。

## Step 2 店の連絡先に入れられる値（BR10.1、NFR13.4）

- 命令: `./gradlew test -Punit=u2`
- Red: 15 件のうち、断る側の 9 件と受付時間の 1 件が失敗（`Expecting actual: [] to contain exactly: FieldError[field=phoneNumber, message=電話番号は、数字 10桁か 11桁で入れてください。]`）。出力を途中で切って見たため、断る側の 9 件目の表示だけは見ていない。受け付ける側の 5 件は、何も確かめない骨組みの段階から通っていた。
- Green: 15 件中 15 件が成功。`-Punit=u2` の命令が使えることも、これで確かめた。

## Step 3 から 5 番号 2 の表の変更（NFR9.8、NFR3.12、BR10.2、BR12.2）

- 命令: `./gradlew integrationTest -Punit=u2`（`SecondMigrationTest`、11 件。番号 2 のファイルは、説明の行だけで動かした）
- Red: 11 件中 8 件が失敗（`column "updated_by" does not exist`、`relation "product_photo" does not exist`、店の連絡先と写真の決まり 5 件、`expected: "42501" but was: "42P01"`）。操作の記録の変更と削除、担当者の削除を断る 3 件は、Unit ① の権限で、初めから通っていた。
- Green: 11 件が成功。
- 直した Unit ① のテスト: `DatabaseSchemaTest` の 2 件。表が 2 つ増えたため、表の名前の一覧に `product_photo` と `shop_contact` を足した。単品を消せるようにしたため（BR8.7）、消せないことの例を `item` から `staff_member` に替えた。

## Step 6 基本情報の読み書きと、操作の記録の検索（BR8.2、BR8.4、BR8.5、BR8.10、BR8.11、BR12.3、BR12.4、NFR7.5、NFR15.3）

- 命令: `./gradlew integrationTest -Punit=u2 --tests '*StatusStoreTest' --tests '*EntrySearchTest'`（`CatalogStatusStoreTest` 6 件、`EntrySearchTest` 11 件。絞り込みをまだしない骨組みで動かした）
- Red: 17 件中 14 件が失敗（停止中のものが混ざる、押さえる順に `catalog.lockSuppliers` と `catalog.lockItem` がない、`expected: "E4 E1" but was: ""`、`Expected size: 50 but was: 0`）。残りの 3 件は「当てはまるものがない」ことを確かめるもので、何も返さない骨組みの段階から通っていた。
- Green: `bouquet.catalog`、`bouquet.operationlog`、`DatabaseSchemaTest` の 81 件が成功（Step 3 から 5 で直した `DatabaseSchemaTest` を含む）。
- 直した Unit ① のテスト: `CatalogStoreTest` と `CatalogTest`。一覧とページの引数に「停止中も含めるか」が増えたため、呼び出しに `true` か `false` を足した。期待する結果は変えていない。

## Step 7 写真の確かめと縮小（BR9.1、BR9.2、NFR3.10、NFR3.11、NFR4.5）

- 命令: `./gradlew test -Punit=u2 --tests '*PhotoShrinkerTest'`（何も確かめず、受け取ったものをそのまま返す骨組みで動かした）
- Red: 少なくとも 10 件の失敗を見た（`expected: PNG but was: JPEG`、`expected: "写真は 5MBまでです。選んだ写真は 6MBです。" but was: "断られていない"`、画素の上限 4 件、切れたファイル、回数の上限、付いた情報、`Expecting code to raise a throwable.`）。このときの出力は途中で終わり、合計の件数は見ていない。向きと縮小のテストの失敗は、出力で確かめていない。
- Green: `PhotoShrinkerTest` の 37 件が成功。

## Step 8 写真のファイルを置く、読む、片付ける（BR9.3、BR9.5、NFR9.4 から NFR9.7、NFR10.8）

- 命令: `./gradlew test integrationTest --continue -Punit=u2 --tests '*PhotoDirectoryTest' --tests '*PhotoCleanupTest'`
- Red: `PhotoDirectoryTest` 5 件中 5 件、`PhotoCleanupTest` 6 件中 6 件が失敗（`NoSuchFileException`、`Expecting code to raise a throwable.`、`Expecting empty but was: ["aaaa…"]` など）。「31 日たたないものは残す」などの「消さない」側は、同じテストの中で「消す」側と一緒に確かめている。
- Green: 11 件が成功。
- 命令: `./gradlew integrationTest -Punit=u2 --tests '*PhotoMaintenanceTest'`（起動のときの確かめと、片付けの時刻）
- Red: 2 件中 2 件が失敗（場所が作られない、`photo.storage-unavailable` がない）。Green: 2 件が成功。
- 写真の情報の読み書き（`PhotoStore`）は、片付けのテストの準備に要るため、テストより先に書いた。

## Step 9 停止、解除、削除（US1.4、BR8、NFR7.3、NFR7.5、NFR8.2）

- 命令: `./gradlew integrationTest -Punit=u2 --tests '*CatalogStatusTest'`（いつも `not-found` を返す骨組みで動かした。22 件）
- Red: 19 件の失敗を見た（`断られた結果の値を使おうとしました: not-found` など）。「仕入先の停止と単品の登録」「単品の削除と商品の登録」「入れ替えと停止」を同時に行う 3 件は失敗の出力になく、骨組みの段階から通っていた。停止と削除がいつも断られ、もう一方だけが成り立つためである。
- Green: `bouquet.catalog` の 55 件が成功（Unit ① の 19 件を含む）。
- 初めの `PhotoShrinkerTest` は、広げると大きな説明の文を 4 回作り直して遅かったため、1 つを作って 8 回使う形にした。広げた大きさ（4 GB）は変えていない。

## Step 10 商品の保存と写真、店の連絡先（US1.3、US1.6、BR9.3、BR9.4、BR9.6、BR10）

- 命令: `./gradlew integrationTest -Punit=u2 --tests '*ProductPhotosTest' --tests '*ShopContactsTest'`（写真を受け取っても使わず、連絡先は `not-found` を返す骨組みで動かした）
- Red: 14 件中 13 件が失敗（`expected: "赤いバラ" but was: null`、`断られていません。`、`Expecting actual not to be null` など）。通った 1 件は、ない番号の写真を読めないことを確かめるもの。
- Green: `bouquet.catalog` の 69 件が成功。

## Step 11 担当者の管理（US2.3、US2.4、BR11、NFR7.3、NFR7.4、NFR8.3）

- 命令: `./gradlew integrationTest -Punit=u2 --tests '*StaffMembersTest'`（いつも `not-found` を返す骨組みで動かした）
- Red: 18 件中 18 件が失敗（`expected: "admin-only" but was: "not-found"`、`expected: "last-admin" but was: "not-found"` など）。
- Green: `bouquet.accounts` の 35 件が成功（Unit ① の 17 件を含む）。

## Step 12 停止の小窓に示す数（AC1.4.2、BR8.4、K5）

- 命令: `./gradlew integrationTest -Punit=u2 --tests '*ItemCountsTest' --tests '*RecordedOperationsTest'`
- 初めから成功（3 件）。数える処理（K5 の `getItemCounts`）は Unit ① が作ったもので、失敗は見ていない。日付を過ぎたものと、停止した後の数を確かめるテストを足した。

## Step 13 操作の記録を探す処理（US9.1、BR12、NFR4.6、NFR15.3）

- 探す処理と日の境目は、Step 6 の `EntrySearchTest` で作った。U2 のすべての操作の記録は、Step 9 から 11 の中で、操作ごとにテストを先に書いて作った。
- U2 のすべての操作をまとめて確かめる `RecordedOperationsTest` の 1 件は、その後に書いたため、初めから成功した。

## Step 14 整える

- 版の確かめと記録を `CatalogChanges` に、担当者 ID と氏名の決まりを `StaffRules` に、パスワードの計算の上限を `Passwords` に集めた。変更の結果の型（`Change`）は、担当者でも使うため `shared` に移した。

## Step 15・16 管理者の入口、写真の入口、送る大きさ、仮のパスワードの答え（NFR3.7 から NFR3.10、NFR4.7、BR9.6、BR11.1、BR11.8）

- 命令: `./gradlew integrationTest -Punit=u2 --tests '*AdminEntryTest' --tests '*PhotoEntryTest'`（入口をまだ作らずに動かした）
- Red: 21 件中 19 件が失敗（`expected: 403 but was: 404`、`expected: 409 but was: 404`、`[仮のパスワードが示されている]`、`expected: 422 but was: 303`、`SocketTimeoutException: Read timed out`（本体を待ってしまう）、`expected: 303 but was: 413` など）。通った 2 件は、ファイルを含む形の合言葉（① の仕組みが先に断る）と、写真の情報を返さないことの 1 件。
- 命令: `./gradlew integrationTest -Punit=u2 --tests '*OperationLogEntryTest'`
- Red: 7 件中 7 件が失敗（`expected: 422 but was: 404`、`Expected size: 50 but was: 0` など）。

## Step 17 入口を通す

- Green: 上の 28 件が成功。その後、`bouquet.staffweb` のつないだテスト 63 件が成功（Unit ① の入口のテストを含む）。
- 入口のテストを通すために、担当者と操作の記録の画面と、商品のフォームの写真の欄も、ここで作った。画面のテスト（Step 20）は、その後に書く。
- `ArchitectureTest`: Unit ① のテストのうち、操作の記録を使ってよい層に「画面」を足した。操作の記録を見る画面（S11）が加わったためである。代わりに、画面は探すことだけに使うこと、担当者の管理は管理者だけの入口からだけ使うことの 2 件を足した。この 2 件は、コードの後に書いたため、初めから成功した。

## Step 18 動作の記録（NFR10.7 から NFR10.9、NFR4.7）

- 命令: `./gradlew integrationTest --tests '*PhotoAndAdminLogTest'`
- Red: 3 件中 1 件が失敗（`expected: "WARN" but was: "INFO"`）。写真の出来事は Step 8 と 10 で作っていたため、写真と秘密の値の 2 件は初めから成功した。
- Green: `OperationalLogTest` とあわせて 9 件が成功。

## Step 19・20・21 画面（S8、S10、S11、小窓、NFR1.9、NFR11.3 から NFR11.5、NFR12.3）

どれも Chromium と WebKit で動かす。下の件数は、両方を合わせた数。

- 命令: `./gradlew e2eTest --tests '*StopAndDeleteScreenTest' --tests '*PhotoAndContactScreenTest'`
- Red: 30 件中 30 件が失敗（`Expected: "状態", "使用中", "使用中"` の行がない、`Expected: "店の連絡先がまだ登録されていません。"` に対し `element(s) not found`、`expected: ["選んでください", "花の市場"] but was: ["選んでください", "やめた市場", "花の市場"]`、「停止する」がないための時間切れなど）。
- 命令: `./gradlew e2eTest --tests '*DialogScreenTest'`
- Red: 12 件中 12 件が失敗（停止の入口と、一覧の写真がないための時間切れ）。
- 命令: `./gradlew e2eTest --tests '*StaffAndLogScreenTest'`
- 初めの実行は 12 件すべてが失敗したが、テストの SQL の誤り（ない列の名前）が理由で、正しい Red ではない。直した後は 12 件中 10 件が、初めから成功した。画面を Step 17 で作っていたためである。残る 2 件は、戻る操作をブラウザが断ることをテストが失敗とみなしていたため、テストを直した。
- 離れるときに仮のパスワードを消すテスト（BR11.8）を足し、その 2 件の失敗（`Expecting actual ... not to contain` 仮のパスワード）を見た。

## Step 22 画面を作る

- Green: 上の 4 つのクラスの 56 件が成功。写真 50 枚の一覧で受け取る量は、Chromium で 361,908 バイト、WebKit で 361,928 バイト。
- その後に全部を動かした（`./gradlew e2eTest test integrationTest --continue`）。小さなテスト 99 件と、ブラウザを動かすテスト 119 件は成功。つないだテストは 274 件中 1 件が失敗し、下のとおり直した。
- 直した Unit ① のテスト:
  - `SharedScreenTest` の本文へ飛ぶリンク: メニューに「担当者」「操作の記録」が増えたため、名前の並びを直した。
  - `BasicInfoScreenTest` の一覧の列: 「状態」の列が増えたため、「使用中」を足した。
  - `BasicInfoScreenTest` の矢印キーでの切り替え: 「店の連絡先」が増えたため、最後のタブを替えた。
  - `CommandLineTest` の表を作る命令（上の失敗）: 表の変更が 2 つになったため、残りの数と行った数を 1 から 2 に直した。直した後、`CommandLineTest` の 9 件が成功。

## Step 23 画面を見て整える

- 13 の画面を、幅 1,280 と 360 で写真に撮って見た。撮るための一時のテストと写真は、見た後に消した。
- 直したもの: 操作の記録の日時と見出しが途中で折り返していた。日付の欄と選ぶ欄の高さがずれていた。見出しと表、店の連絡先の見出しと説明の間が詰まっていた。見た目だけの直しのため、新しいテストは足していない。

## Step 24・25 動かす場所と、入れ物のテスト（NFR3.11、NFR9.4、NFR9.8、NFR14.4、NFR14.5）

- 命令: `docker/test/bouquet-test.sh`（テストを先に足し、`compose.yaml`、`Dockerfile`、`bouquet`、`.gitignore` は Unit ① のままで動かした）
- Red: 115 件中 10 件が失敗（`photos/` がない 2 件、Git に入る、メモリの上限、`/tmp` の上限、写真の保存が 2 件とも 503、一覧に写真がない、写真が 404、ファイルがない）。Unit ① の版から上げる、戻す、もう一度上げることの確かめは、初めから成功した。表の変更を Step 4 で作っていたためである。
- Green: 115 件中 115 件が成功（21 分 35 秒。ほかの仕事も動き、処理装置の待ちが多い状態）。5,000 万画素の JPEG の保存はおよそ 4 秒、PNG はおよそ 1 秒。使ったメモリの最大は、許した 1,536 MB のうち 564 MB。
- 直した Unit ① の確かめ: 「メモリは 1 GB まで」を、画面の仕組みは 1.5 GB、保存場所は 1 GB に分けた。上限を変えることは、承認された計画（Step 24）による。

## Step 27 速さ（NFR1.6 から NFR1.8、NFR2.4、NFR2.5）

- 命令: `./gradlew perfTest -Punit=u2`
- 4 件が初めから成功した。遅さを直すための変更はしていない。測った値は `build/reports/performance/u2.md` と `docs/operations.md` にある。
- 直した Unit ① の測定: 規模のデータに停止中のもの 1 割と写真を足した。商品の構成に選ぶ単品を、停止していない 90 種から選ぶようにした（停止中の単品は新しく加えられないため。BR8.6）。目標と回数は変えていない。
- `./gradlew perfTest` で Unit ① の 5 件と合わせた 9 件がすべて成功した（5 分 13 秒）。目標に最も近いのは、1,200 万画素の写真の保存で、95% が 1,695 ミリ秒（目標 2,000 ミリ秒）。

## Step 28 の前の見直し

要件の表と 1 つずつ照らし、足りないテストを足した。コードの後に足したテストであり、TDD の順番は守れていない。

- NFR11.4（キーボードだけで U2 の流れを終える）: `DialogScreenTest` に 2 件。初めの失敗は、仕入先の番号の形と記録の件数というテストの誤りで、直すとコードを変えずに成功した。Tab で進む道具は `WalkthroughTest` から `ScreenTest` へ移し、両方で使う。
- NFR11.5（写真の代わりの文）: Red は `./gradlew e2eTest --tests '*PhotoAndContactScreenTest.attaches*'`。2 つのブラウザで `Expected: "赤いバラの花束" / Received: "今の写真"`。フォームの写真の代わりの文を、説明か商品の名称に直し、`PhotoAndContactScreenTest` の 12 件が成功。
- NFR7.3、NFR7.5、NFR8.3: 停止の解除、担当者の変更と解除、店の連絡先での記録の失敗、単品の削除と在庫の登録が同時のとき（50 回）、版が進んだ後の仮のパスワードの確かめを足した。47 件すべてが初めから成功した。
- 写しの確かめ（Unit ① からの不具合）: 最後の `docker/test/bouquet-test.sh` で、Unit ① の版から上げる所が「写しを取れませんでした。表は変えていません。」となり、続く確かめと合わせて 115 件中 12 件が失敗した。`bouquet` の `pg_restore --list … | grep -q` が途中で読むのをやめ、書く側が切られて（番号 141）、正しい写しを失敗と見ていた。使い捨ての保存場所で 60 回中 2 回再現した。一覧の終わりを遅らせて毎回起こすテストを `bouquet-test.sh` に足し、「表の変更がある版に上げる」が同じ文で失敗するのを見た。その後、最後まで読む形に直した。
- `DialogScreenTest` の名前にある NFR11.3 と NFR11.4 の番号が要件と逆だったため、直した。
