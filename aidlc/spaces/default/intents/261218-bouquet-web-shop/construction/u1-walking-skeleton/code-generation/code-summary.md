# コードのまとめ：U1 細く通す

段階ごとに書き足しました。4 つの段階がすべて終わっています。

## 段階 4 のあとの直し（2026-12-19、依頼者の指示）

| 直したこと | 場所 | 確かめたこと |
| :--- | :--- | :--- |
| リポジトリのファイルに、鍵の形の文字や、直接書いたパスワードがないことを、毎回の検査で調べる（NFR5.2） | `RepositorySecretsTest` | 見本の秘密 7 種類を見つける。今のファイルには 1 つもない |
| スタッフの操作で、時計を 1 回だけ読む。入り口が読んだ日時を画面に渡す（BR9.3） | `StaffGateFilter`、`staffui` の 3 つの受け付け、`ClockReadingTest` | 直す前は 5 件中 4 件が失敗（2 回読んでいた） |
| 金額に小数を使わない（NFR14.3） | `DatabaseSchemaTest`、`ComponentBoundaryTest` | コードははじめから整数。わざと小数にすると、どちらの試験も失敗する |
| 強制終了で残った jar の写しを、次の起動のときに消す | `ops/scripts/bouquet.js` | 終わったものの写しは消え、動いているものの写しは残る。自動の試験はなく、手で確かめた |
| 在庫推移を SERIALIZABLE で読む理由を、固定した H2 の版で確かめた | `infrastructure-specification.md` | 2.2.224 の REPEATABLE READ は 20 回中 20 回混ざり、SERIALIZABLE は 0 回 |

試験は 16 件増えて、313 件になりました。

## 段階 4：受注と在庫推移（Step 30 から 38）

### 作ったもの

| 場所 | 中身 |
| :--- | :--- |
| `ordering` | 今日以降の受注の一覧と、花材と出荷日ごとの出庫予定の読み取り |
| `inventoryprojection` | 今日から 7 日間の見込みと不足の計算 |
| `staffui`、`templates/staffui` | S2 受注一覧、S3 在庫推移 |
| `ops/scripts/bouquet.js`、`pom.xml` の `perf` | `bouquet:perf` |
| `docs/operation/bouquet/` | アプリケーション開発環境セットアップ手順書 |

`orders` の出荷日に索引を足し、表の形の番号を 4 にしました。在庫推移は、SERIALIZABLE の読み取り専用のひとまとまりで読みます。

### 強制終了で保存が消えた問題

10 回ずつの試験で、終わったと答えた保存が、強制終了のあとに消えることがありました（NFR3.3）。H2 だけの試験でも、2.5.252 は 90 回中 50 回で消え、2.2.224 は 90 回中 0 回でした。設計の対策（保存のたびに書き出す命令）は効かず、依頼者の決定で H2 を 2.2.224 に固定しました。公開の脆弱性データベース（OSV）に、2.2.224 の既知の問題はありませんでした（2026-12-19）。

H2 の中の原因は調べていません。版を上げたときに見つけられるように、H2 だけで強制終了を 12 回繰り返す試験（`DatabasePremiseTest`）を、ふだんの検査に入れました。段階 2 と 3 の 5 回の試験では、この問題を見つけられていませんでした。

### 検査の結果（2026-12-19）

`bouquet:verify` は、`target` がない状態から成功しました。297 件の試験（前の段階を含む）に失敗とスキップはなく、行カバレッジは全体 96.7%、`domain` 99.5% でした。

`bouquet:perf` の結果（花材 100、受注 1,000）：

| 目標 | 結果 |
| :--- | :--- |
| NFR1.1 から 1.3、2.3（20 回中 19 回以上が 2 秒以内） | 13 の画面と操作とも、20 回すべて 2 秒以内。最大 412 ms（ログイン） |
| NFR2.1（8 人の同時利用） | 480 の操作がすべて 2 秒以内。失敗と受注番号の重なりは 0 |
| NFR3.3（強制終了） | 在庫と受注で、10 回ずつすべて残った |
| NFR5.4（ログインの時間の差 20% 以内） | 1.1% |

### 失敗を先に確かめた記録

| Step | 対象 | 失敗 |
| :--- | :--- | :--- |
| 30 | OrderRepositoryTest、OrderingTest、StockRepositoryTest、InventoryTest、DatabaseSchemaTest など | 79 件中 9 |
| 32 | CountedStockTest、InventoryProjectionTest | 13 件中 12 |
| 33 | ProjectionSnapshotTest（途中の保存が混ざらない） | 1 件中 1 |
| 34 | OrderListScreenTest、ProjectionScreenTest | 11 件中 9 |
| 34 | LoginScreenIT、OrderToProjectionScreenIT | 12 件中 6 |
| 36 | DatabasePremiseTest（H2 2.5.252） | 4 件中 1 |
| 36 | StartupIT（終わったアプリのファイルを片付けられる） | 12 件中 1 |

### 計画と設計からのずれ

- H2 の版を、Spring Boot が決めた版から外した（上の節。技術の選定と信頼性の設計も直した）
- `bouquet:perf` の結果は、`var/perf/` ではなく `target/perf/` に残す。依頼者のデータの場所に触れないため。`mvn clean` で消える
- ふだんの検査の強制終了の試験は、設計では 1 回ずつだが、5 回ずつにした
- 在庫推移のボタンは「在庫を入力する」にした。見本の「在庫と入荷予定を入力する」は、入荷予定ができる U2 で直す
- H2 の試験のために、計画にない `PremiseReopener.java` を足した

### まだ確かめていないこと

- 本物の端末での、スタッフの登録、作り直しの「はい」「いいえ」、Ctrl+C
- 人が行う使いやすさの確認（NFR9.2）と、読み上げソフトでの聞こえ方
- 手順書を足した文書サイトの組み立て（MkDocs。PC にイメージがない）
- git の過去の内容に秘密がないこと。自動の検査が調べるのは、今のファイルだけ

### 用語集に足す候補

Demand（出庫予定）、Forecast（見込み）、shortage（不足）、stockEntered（在庫を入力してある。反対は「在庫が未入力」）、InventoryProjection（在庫推移）、OrderScope.UPCOMING（今日以降）

## 段階 3：注文（Step 23 から 29）

### 作ったもの

| 場所 | 中身 |
| :--- | :--- |
| `ordering` | 注文の確かめ、確定、受注番号、保存 |
| `storefrontui`、`templates/storefrontui` | C1 商品一覧、C2 入力、C3 確認、C4 完了 |
| `productcatalog` | 「出す」の花束の一覧と、1 件の読み取り |
| `bootstrap` | 架空の受注 4 件、作り直しの受注の件数、店の連絡先（`BOUQUET_SHOP_CONTACT`）の確かめ |

表は `orders`、`required_material`、`order_number_counter` を足し、表の形の番号を 3 にしました。

### 検査の結果（2026-12-19）

`bouquet:verify` は成功しました。256 件の試験（前の段階を含む）に失敗とスキップはなく、行カバレッジは全体 96.3%、`domain` 99.4% でした。

- 同じ値の同時 2 回の送信を 20 回：毎回、受注は 1 件で、同じ受注番号だった
- 5 人同時の確定を 5 回：番号は重ならず、飛ばなかった
- 確定の直後の強制終了を 5 回：受注が残り、送り直しても同じ番号だった
- 動作の記録とアドレスに、届け先、注文者、メッセージは出なかった

### 失敗を先に確かめた記録

| Step | 対象 | 失敗 |
| :--- | :--- | :--- |
| 23 | OrderNumberTest、OrderRepositoryTest、DatabaseSchemaTest | 19 件中 14 |
| 25 | OrderingTest、OrderPlacementTest、ProductCatalogTest、OrderRepositoryTest | 56 件中 35 |
| 26 | ResetCommandTest（架空の受注） | 11 件中 3 |
| 27 | OrderScreensTest | 15 件中 15 |
| 27 | OrderScreenIT、StartupIT | 20 件中 12 |
| 29 | SavedDataSurvivesIT | なし。保存の仕組みが Step 26 でできていて、初めから通った |

- Step 24 は、待ち切れのときの例外の型を見込み違いした試験が 1 件赤のまま、先にチェックを付けた。Step 25 の実行で試験を直し、通ることを確かめた
- `bouquet:verify` の 1 回目は、試験どうしの干渉で 2 件失敗した。故障を起こす制約が、前の試験の行も調べていたため。今ある行を調べない形に直した

### 計画と設計からのずれ

- C1 のボタンの読み上げの名前を「この花束を注文する：◯◯」にした。見本の「◯◯を注文する」は、見える文と合わず、axe の違反になる（NFR9）
- C1 の「花束がない」「読めない」の表示は U4 の分担だが、RD5 と NFR9.1 のため、最小限で作った
- 確定を断ったときの画面は、内容と理由を示し、「花束を選び直す」だけを置いた。入力を引き継いで直す操作は U4 で作る
- 設計にない文を 5 つ書いた：「選んだ届け日は、いまは選べません」「必ず入れる欄が空です」「確認に進めませんでした。もう一度お試しください」「「（任意）」と書いていない欄は、必ず入れてください」「届け日は、12/22 から 1/18 までの日を選んでください」

### まだ確かめていないこと

- 読み上げソフトでの聞こえ方と、本物のスマートフォンでの表示
- JavaScript を切ったブラウザーでの操作（ふつうの送信では確かめた）
- 速さと 8 人同時の利用（段階 4）

### 用語集に足す候補

Order（受注）、OrderNumber（受注番号）、Recipient（届け先）、Customer（注文者）、RequiredMaterial（必要な花材）、Quote（確認で示した内容）、DeliveryPeriod（選べる届け日の範囲）、ShippingDate（出荷日）、OrderChannel（受け付けた道筋）、submissionKey（送り直しを見分ける印）

## 段階 2：登録と在庫（Step 15 から 22）

### 作ったもの

| 場所 | 中身 |
| :--- | :--- |
| `productcatalog` | 花材と花束の登録、一覧、保存 |
| `inventory` | 現在の在庫の入れ替え、同時の変更の確かめ、保存 |
| `staffui`、`templates/staffui` | S5 花材、S6 花束、S4 現在の在庫 |
| `bootstrap` | 作り直しのコマンドと、架空のデータ |
| `shared` | 入力の文字と整数の読み取り |
| `ops/scripts/bouquet.js` | `bouquet:reset` |

表は `material`、`bouquet`、`recipe_line`、`stock`、`lot` を足し、表の形の番号を 2 にしました。

### 検査の結果（2026-12-19）

`bouquet:verify` は成功しました。178 件の試験（段階 1 を含む）に失敗とスキップはなく、行カバレッジは全体 95.6%、`domain` 100% でした。在庫を保存した直後の強制終了は、5 回中 5 回で保存が残りました。

### 失敗を先に確かめた記録

| Step | 対象 | 失敗 |
| :--- | :--- | :--- |
| 15 | CatalogRepositoriesTest、StockRepositoryTest、DatabaseSchemaTest、ComponentBoundaryTest | 28 件中 18 |
| 17 | WholeNumberTest、ProductCatalogTest、InventoryTest、UnitOfSavingTest | 37 件中 27。残りは「読まない」側の試験で、空の実装でも通った |
| 19 | CatalogScreensTest、StockScreenTest、UnitOfSavingTest | 21 件中 18 |
| 19 | CatalogAndStockScreenIT、LoginScreenIT | 14 件中 8 |
| 21 | ResetCommandTest | 10 件中 10 |
| 21 | StartupIT | 8 件中 2 |
| 22 | SavedDataSurvivesIT | なし。保存の仕組みが Step 16 でできていて、初めから通った |

Step 20 で、「保存しました」などの知らせがいつも出る不具合を画面の試験が見つけました。受け付けの試験を厳しくし、失敗を確かめてから直しました。

### 計画と設計からのずれ

- 作り直しの件数と架空のデータに、受注を入れていない。段階 3 で足す
- `recipe_line` に「同じ花束に同じ花材は 1 行」の制約を足した（entities の決まり。列は足していない）
- S4 への入口は、S5 の一覧の「在庫を入力する」にした。在庫推移の画面ができるまでの形
- 設計にない画面の返事の番号：誤り 200、先に変更 409、花材なし 404、形に合わない値 400、故障 500

### まだ確かめていないこと

- 本物の端末で `bouquet:reset` に「はい」「いいえ」と打つこと。端末の代わりを使う試験では確かめた

### 用語集に足す候補

Material（花材）、shelfLifeDays（品質維持日数）、Bouquet（花束）、RecipeLine（構成の行）、listed（商品一覧に出す）、Stock（現在の在庫）、Lot（入荷分）、arrivedOn（入荷日）、countedAt（最後の入力）、conflict（先に変更があった）

## 段階 1：ログインと入り口（Step 1 から 14）

### 作ったもの

| 場所 | 中身 |
| :--- | :--- |
| `apps/bouquet/pom.xml`、`checkstyle.xml`、`.mvn/`、`.gitattributes` | 組み立てと検査の設定 |
| `bootstrap` | 起動、表の作成、スタッフの登録のコマンド |
| `gateway` | 入り口（既定は断る）、100 KB の上限、返事の設定、誤りの画面 |
| `shared` | 日本時間の時計、動作の記録、見せない文字 |
| `staffaccess` | スタッフの登録、ログイン、ログアウト |
| `staffui`、`templates`、`assets` | S1 と画面の共通の部分、仮の受注一覧 |
| `ops/scripts/bouquet.js`、`gulpfile.js` | `bouquet:start`、`bouquet:staff`、`bouquet:verify` |

`.gitignore` に 4 行足し、`apps/bouquet/.gitkeep` を消しました。

### 検査の結果（2026-12-19）

`bouquet:verify` は成功しました。88 件の試験に失敗とスキップはなく、行カバレッジは全体 93.6%、`domain` 100% でした。Chrome 159 と Edge 159 で動かしました。

### 失敗を先に確かめた記録

コマンドの共通部分は `mvn -B -ntp -f apps/bouquet/pom.xml` です。

| Step | コマンドの続き | 失敗したもの |
| :--- | :--- | :--- |
| 2 | 違反の見本を入れて実行 | Spotless、Checkstyle、ArchUnit の 6 つの決まり、JaCoCo、コンパイルの警告。見本は消した |
| 3 | `test -Dgroups=u1 -Dtest=DatabasePremiseTest` | REPEATABLE READ で、期待 `[30, 0, 30]`、実際 `[30, 1, 30]` |
| 4 | `test -Dgroups=u1 -Dtest=DatabaseSchemaTest,StaffRepositoriesTest` | 11 件中 11 件 |
| 6 | `test -Dgroups=u1 -Dtest=StaffAccessTest,StaffSecretsTest` | 18 件中 14 件。残り 4 件は、実装の前から通った |
| 8 | `test -Dgroups=u1 -Dtest=EntryTest,JapanClockTest` | 16 件中 16 件 |
| 10 | `verify -Dgroups=u1 -Dtest=RegisterStaffCommandTest,StartupMessagesTest -Dit.test=StartupIT` | 9 件中 9 件と、`StartupIT` の 6 件 |
| 11 | `verify -Dgroups=u1 -Dtest=AssetTest -Dit.test=LoginScreenIT,CommonPartsIT` | `AssetTest` 3 件中 2 件、画面 14 件中 14 件 |

### 計画からのずれ

- 在庫推移の読み取りの水準を SERIALIZABLE に変えた（依頼者の決定）
- Java の一時ファイルの置き場所（`jdk.net.unixdomain.tmpdir`）を、起動のコマンドと試験で指定した。ないと、この環境では起動しなかった。原因は分かっていない
- 計画にないファイル：`.gitattributes`、`.mvn/maven.config`、`assets/icon.svg`
- 受注一覧は、案内の文だけの仮の画面。段階 4 で中身を作る

### まだ確かめていないこと

- 依頼者のふだんの端末での、パスワードの入力と Ctrl+C
- 組み立ての途中で Ctrl+C を押したときの動き
- 電源が切れたときの保存の残り（強制終了だけを確かめた）
- 読み上げ、200% の拡大、白黒での見え方
- 速さ、同時利用、ログインの時間の差（Step 36）

### 用語集に足す候補

StaffAccount（スタッフ）、StaffSession（ログイン中の状態）、StaffRegistration（スタッフの登録の内容）、FieldError（入力の誤り）、OperationLog（動作の記録）、inquiryNumber（問い合わせの番号）
