# U2 のコードのまとめ

## 作ったもの

Unit ① の上に、仕入先・単品・商品の停止、解除、削除、商品の写真、店の連絡先、担当者の管理（管理者だけ）、操作の記録を探して見る画面を足した。

| 場所 | 中身 |
|---|---|
| `src/main/java/bouquet/catalog/` | 停止・解除・削除（`CatalogStatus`、`CatalogChanges`）、写真（`Photo*`、`PhotoShrinker`、`ExifOrientation`、`JpegParts`、`PngParts`）、店の連絡先（`ShopContact*`）、商品の写真（`ProductPhotos`） |
| `src/main/java/bouquet/accounts/` | 担当者の管理（`StaffMembers`、`StaffRules`、`StaffRecord`、`StaffChoice`）、仮のパスワード |
| `src/main/java/bouquet/operationlog/` | 操作の記録の検索（`EntrySearch`、`OperationEntry`） |
| `src/main/java/bouquet/staffweb/` | 画面の入口（停止、写真、店の連絡先、担当者、操作の記録）、大きさの上限（`Uploads`） |
| `src/main/resources/` | 表の変更 `V2__stop_photo_contact_staff.sql`、画面のひな型 6、小窓・写真・店の連絡先の JavaScript |
| `src/test/`、`src/integrationTest/`、`src/e2eTest/`、`src/perfTest/` | 小さなテスト、PostgreSQL とつないだテスト、ブラウザのテスト、速さの測定 |
| `compose.yaml`、`Dockerfile`、`bouquet`、`docker/test/`、`.github/workflows/verify.yml`、`docs/operations.md` | 写真の置き場所とメモリ、上げる・戻す確かめ、手順書 |

もとからあったファイルで変えたのは `.gitignore`（`photos/` を 1 行）だけである。変えたパスは `source-manifest.json` にある。

## 主な決めごと

- 写真は形式を中身で決め、縮めて向きを直し、付いた情報を落としてから置く。置き場所は `photos/`（入れ物の外の保存場所）。
- 写真を受ける入口だけ上限 6 MB。ほかの入口は Unit ① のままである。
- 停止と解除と削除は版の確かめを通し、同時の操作は先の人を優先して後の人に知らせる。
- 仮のパスワードは画面を離れると消え、記録に値を残さない。
- 計画で決めたとおり、`app` のメモリは 1.5 GB、`/tmp` は 64 MB にした。

## テストの結果

2026 年 12 月 23 日に `./gradlew verify --rerun-tasks` を初めからやり直した結果である（14 分 14 秒）。

| 種類 | 件数 | 結果 |
|---|---|---|
| 小さなテスト | 99 | すべて成功 |
| PostgreSQL とつないだテスト | 276 | すべて成功 |
| ブラウザのテスト（Chromium と WebKit） | 123 | すべて成功 |
| `docker/test/bouquet-test.sh`（`verify` の外） | 115 | すべて成功 |

- 飛ばしたテストはない。行の割合は全体 95.7%（4,353 行のうち 4,164 行。下限 80%）。
- 速さの測定（`./gradlew perfTest -Punit=u2`）の 4 件は成功。最も目標に近いのは、1,200 万画素の写真の保存（3 人が同時）の 95% が 1,695 ミリ秒（目標 2,000 ミリ秒）。ほかの操作は 95% が 0.7 秒以内。結果は `docs/operations.md` に残した。この測定は 12 月 20 日に取り、今回の再実行（`verify`）には含まれない。
- テストを先に書いた記録は `tdd-evidence.md` にある。
- 要件の表と照らして足した一部のテスト（NFR11.4 など）は、コードの後に足したため、TDD の順番を守れていない。`tdd-evidence.md` に書いた。

## 動かしていない確かめ

| 確かめ | 理由 |
|---|---|
| `verify.yml` の仕事（GitHub での実行） | まだ push していない |
| Safari と VoiceOver での手の確かめ | 本人と相談して行う |
| 今この PC で動いている Unit ① への `./bouquet upgrade` | 本人が使い始めるときに行う。計画で、この作業ではしないと決めた |
| 戻すときのデータの扱いの手での確かめ | 入れ物のテストが、使い捨ての保存場所で確かめた |

## 計画との違い

- 計画の最後に、要件の表と 1 つずつ照らして足りないテストを足した（NFR11.4、NFR11.5、NFR7.3、NFR7.5、NFR8.3）。
- Unit ① の確かめを、U2 で変わった仕様に合わせて直した（メニューの項目、一覧の列、表の変更の数、メモリの上限、規模のデータ）。目標は変えていない。
- `bouquet` の写しの確認が、途中で読むのをやめて正しい写しを失敗と見る不具合（Unit ① 由来）を直した。再現するテストを足した。
