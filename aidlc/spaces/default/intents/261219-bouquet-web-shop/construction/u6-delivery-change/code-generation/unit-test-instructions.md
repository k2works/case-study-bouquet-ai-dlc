# U6 のテストの手引き

## 道具と準備

- Java と Gradle、テスト用の入れ物（Docker）は、Unit ① から ⑤ と同じものを使う。新しく入れるものはない。
- 本物の PostgreSQL を使うテスト（`integrationTest`、`e2eTest`、`perfTest`）は、Unit ① で入れた入れ物の PostgreSQL を使う。Docker が動いていること。
- ブラウザのテストは Chromium と WebKit を使う（画面ごとに両方で動かす）。担当者の Cookie で S6 を使う。

## 動かす命令（U6 だけ。作業場所の最上位から動かせる）

| 目的 | 命令 |
|---|---|
| U6 の小さなテストだけ | `./gradlew test -Punit=u6` |
| U6 のつないだテスト | `./gradlew integrationTest -Punit=u6` |
| U6 のブラウザのテスト | `./gradlew e2eTest -Punit=u6` |
| U6 の速さの測定 | `./gradlew perfTest -Punit=u6` |
| 計算の部分だけ | `./gradlew test --tests 'bouquet.ordering.calculation.*'` |
| 全部（整形、検査、頼り方、全テスト、行の割合） | `./gradlew verify --rerun-tasks` |
| 入れ物での通し（U5 の版から上げ下げ） | `docker/test/bouquet-test.sh` |

## 何を足すか

| 場所 | 種類 | 足すもの |
|---|---|---|
| `src/test` | 小さなテスト | `DeliveryChangeRules`（範囲、同じ日、状態、近い日の候補）、`SafeLocation` の `newDate`、`changed`、`cancelled`、ArchUnit の規則 |
| `src/integrationTest` | つないだテスト | `SixthMigrationTest`、`DeliveryChangeStore`、`DeliveryChangeReader`、変更と取り消しの取引（正常、各断り、単品の集合の不一致）、同時実行、門と接続、`HealthProbe`、`CheckOrders` |
| `src/e2eTest` | ブラウザのテスト | S6 の変更と取り消し。axe、幅 1,280、1,024、768、キーボードだけ |
| `src/perfTest` | 速さの測定 | 確かめ、近い日、変更、取り消し、履歴、AC6.1.5、読み取りの遅れ、通しの負荷、暦の門と共通の門の追加の測定 |
| `docker/test/bouquet-test.sh` | 入れ物での確かめ | U5 の版（`4630030`）から U6 への上げ、戻し、完全に戻す、上げ直し、`pg_restore`、待ち受けの口。9 手順 |

## 期待する範囲

- 全体の行の通過は 80% 以上。計算の部分はパッケージごとに 95% 以上、さらに `DeliveryChangeRules` のクラス単位の規則（`$*` を含む）が 95% 以上。これらは全体の `./gradlew verify` で Build and Test が確かめる。U6 だけの命令では確かめない。
- `calculationTargetsExist` が、規則の対象のクラスの存在を毎回確かめる。
- 目標は、通すために緩めない。

## 境目と確かめる観点

- 届け日の範囲（今日 + 2 日の前日、当日、今日 + 90 日、その翌日）、日本時間の日付の変わり目、同じ日への変更。
- 同じ版の 2 回目の送信は `changed-by-other`。履歴は増えない。
- 単品の集合が取引の中で変わったら、内部の失敗で全部戻る。
- 近い日の候補は最大 3 つで、現在の届け日を含まない。
- 注文番号、氏名、住所が操作の記録と開発者の記録に出ないこと（取り消しの記録は注文番号だけ）。

## 同時に動かすテストの基準

- 同じ受注への同じ版の 50 件で成功 1、残りは `changed-by-other`。
- 変更、取り消し、U3、U4、U5 の変更を同時に動かして、行き詰まり 0。
- 通常の場合の `lock-timeout` は 0 件。
- 確定の門が埋まっていても、変更と取り消しが共通の門の残りで 5 秒以内に通る。

## 作り物の使い方

- 本物の PostgreSQL を使う。データベースの代わりの作り物は使わない。
- 時計は固定して渡す。外へ送る部品は使わない。
- 取引の途中の失敗は、テストだけが使う差し込みの口で作る。製品のコードには本物の経路だけを置く。
- 規模のデータ（`ScaleData`）は Git に置かず、測定のたびに作る。履歴は約 11,000 行。

## 速さの測定のきまり

- 目標は、確かめ 95% 2 秒、近い日 95% 3 秒、変更と取り消し 95% 2 秒（取引の中の平均 0.1 秒以下、95% 0.5 秒以内）、履歴 95% 2 秒、AC6.1.5 は 4 操作の表示の合計 10 秒以内。
- 測定の手順は、目標を満たしたときだけ `[x]` にする。満たせなければ、未達の値を記録し、直して測り直すか、本人に相談する。基準を変えて通さない。
- `perfTest` は GitHub では動かさない。この PC で単位の終わりに一度動かす。

## 入れ物での確かめ

`docker/test/bouquet-test.sh` は U5 のコミット `4630030` を `git archive` で取り出し、捨てる場所で 9 手順を動かす。この PC で動いている仕組みとデータには触らない。パスワードと Cookie の値を出力に出さない。

## 計画の外のこと

公開前の見直し、U7 と U8 の機能のテストは含めない。
