# コードの報告 - U6 在庫推移

計画の 22 ステップのうち、Step 21 を除く 21 ステップを終えました。コミットは手元の作業ブランチだけです（push、Pull Request、マージはしていません）。

## 作ったもの、変えたもの

| まとまり | 内容 |
| :--- | :--- |
| projection（新規） | `internal`：計算（`StockCalculation`。標準のクラスだけを使う）、計算の入力と結果（`ProjectionInput`、`ProjectionDay`、`Projection`）、入口（`ProjectionScreenService`。操作者の確認だけを 1 つの段にし、C3、C6、C5 の読み取りは取引の外）、表示用（`ProjectionViews`）。`screen`：S-07 の形（`ProjectionPage`、`ProjectionView`、`ItemChoice`、`ProjectionScreen`） |
| inventory | `InventoryPartsService`：C6 の読み取りを新しい取引（読み取り専用、`repeatable read`）で始める形に直した。U5 の指摘への対応（NFR8.47、NFR8.53）。別のコミット |
| staffconsole | `ProjectionController`（`GET /staff/projection` だけ）、`StaffMenu`（仕入スタッフと受注スタッフ。順序 56）、許可の表 |
| web | `DisplayText.tableDate`（「12/25（金）」の形） |
| 画面 | `templates/staff/projection.html`、`app.js`（選ぶだけで切り替える）、`app.css` |
| 手順書 | `docs/operation/bouquet/` に、S-07 の測り方を足した。表の変更の節は変えていない |
| データベース | 変更なし。V8 は作っていない |

## コミット（手元）

| ハッシュ | 件名 |
| :--- | :--- |
| 2a7ad3a | refactor：在庫推移のまとまりの宣言を足し、境目の検査に登録する |
| c9b9419 | fix：在庫と入荷予定の読み取りを、外側の取引の中からも同じ時点で読む |
| d769516 | feat：在庫推移の計算を足す |
| 95b1451 | feat：在庫推移を開く入口と、案内の状態を足す |
| acce341 | feat：在庫推移の画面（S-07）を足す |
| a92c76d | test：在庫推移の速さを測るテストを足す |
| 8e8fa01 | docs：速さを測る手順に在庫推移の測定を足す |
| 7219de3 | feat：在庫推移が読めないときに、専用の文章を出す（レビュー 1 回目の対応） |
| 7d7921a | test：花束の構成を変えても、受け付け済みの受注の出庫予定が変わらないことを確かめる |
| b30fc4c | fix：使える最後の日が欠けた入荷日を、原因の分かる故障にする |

## 決めたこと

- C6 の直し：外側の取引（`read committed`）の中から呼ぶと、入荷予定が別の時点の内容で返る失敗を、先にテストで確かめてから、新しい取引で始める形に直した。
- S-07 の入口は取引の外で読むので、1 回の操作が握る接続は 1 本まで。20 並列でも接続待ちのタイムアウトは出ない。
- 同じ日に不足と廃棄が両方あるときは、行を赤にして、文章を両方出す。

## 計画からのずれ

| ずれ | 理由 |
| :--- | :--- |
| 失敗の文章は、最初は共通の失敗の画面だった | レビュー（1 回目）で直した（7219de3）。S-07 の専用の文章「在庫推移を表示できませんでした。もう一度お試しください。」を、`Pages.failure(String)` で出す。interaction-spec にも足した |
| 単品の選択は入口が行う（itemId が空なら先頭） | 単品の一覧を 2 回読まないため |
| メニューの順序は 56（最後） | ログイン直後の最初の画面（BR6.2）を変えないため |
| `ProjectionScenes`（テスト補助）を public にした | e2e からも使うため |
| Step 21 は未実施 | 作業ツリーを切り替えられないため。V8 も表の追加もないので、スキーマは U5 と同じ。「動いた」とは言えない |

## テスト

- 追加：およそ 70 件。`StockCalculationTest` 23、`ProjectionOpenTest` 18、`ProjectionAddressTest` 10、`ProjectionBothMarksTest` 1、`ProjectionScreenTest` 10（画面からの通し）、`InventoryPartsTest` ほか。
- レビュー後の追加：`ProjectionAddressTest` に失敗の 3 件（C3、C6、C5 のそれぞれが読めない）、`ProjectionOpenTest` に花束の構成の変更（AC4.4.3）、`ProjectionInputTest` 1 件。`-Punit=u6` の test 59 件、e2eTest 10 件、失敗 0。`Pages` を変えたので、U6 以外のテストは、Unit の確認の「すべて確かめる」で確かめる。`ProjectionInputTest` は実装の後に書いたので Red を取っていない。
- 「すべて確かめる」（開発者の最初の実行。レビュー後の追加の前）：`clean verifyAll` が成功、750 秒（12 分 29 秒）。単体と結合 991 件、画面からの通し 96 件、失敗 0。全体の行カバレッジ 97.06%。計算は 100%。警告 0。複雑度 10 以下。
- 速さ（`measureSpeed` 全体、37 分 36 秒で成功）：

| 測定 | 95 番目（ms） | 目標 |
| :--- | ---: | :--- |
| S-07 を開く（受注 9,000 件、単品 200 件） | 758 | 1 秒以内（NFR1.31） |
| 単品を切り替える（受注 9,000 件） | 86 | 同上 |
| 数えた日が 1 年前（受注 36,500 件） | 212 | 2 秒以内（NFR1.32）。索引は足していない |
| 計算だけ（14 日前、1 年前、2 年前） | 0.78、1.58、5.90 | 0.1 秒以内（NFR1.35） |
| C6 を外側の取引の中から 4 並列で読む | 40 | |

- 「S-07 を開く」の 95 番目 758 ms は、切り替え（86 ms）より大きい。最初に開いたときの温まりと思われるが、原因は調べていない。
- 受入条件、決まり、条件と、コードやテストの対応は `traceability.json`。

## 実行しなかったテスト

| テスト | 理由 |
| :--- | :--- |
| 20 人、90 日分の負荷テスト、Safari と Edge での確認 | Build and Test の範囲 |
| Step 21（U5 の版を今のデータベースで動かす確かめ） | 上のとおり |

## 気をつける点

- `aidlc/` に、U3 から U6 の、コミットされていない変更が残っている。
- 入荷予定の修正と削除が件ごとの命令になっている件（U5 の Minor）は、S-06 の保存の速さの再測定をしていない（S-07 の測定だけを足した）。Build and Test で確かめる。

- `inception/refined-mockups/interaction-spec.md`（S-07 の失敗の文章）は未コミット。
- Step 21 は、Build and Test の前に、オーナーが実施するか見送るかを決める。

## Sources

- `code-generation-plan.md`、`unit-test-instructions.md`、`functional-design/`、`nfr-design/`、`infrastructure-design/`
