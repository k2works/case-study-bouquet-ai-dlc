# U3 のテストの動かし方

## 道具と準備

Unit ①、② と同じ道具を使う（JUnit、AssertJ、Testcontainers の PostgreSQL 18、ArchUnit、Playwright、axe、JaCoCo）。手で入れるものは Java 25 と Docker だけで、新しく取り込む部品はない。Docker が動いていなければ、つないだテストは理由を示して失敗する。飛ばさない。

| 場所 | 種類 | U3 で足すもの |
|---|---|---|
| `src/test/java` | 小さなテスト | 保存を知らない計算（不足、発注の最終日、廃棄の見込み、廃棄率）、入力の決まり |
| `src/integrationTest/java` | 保存、同時の操作、入口 | 番号 3 の表の変更、廃棄、修正、使い始めの登録、送信の印、今日の作業の読み込みと打ち切り、実行の計画 |
| `src/e2eTest/java` | ブラウザを動かすテスト | S2、S3、S3-1、S3-2、S3-3、S3-4、確かめの小窓 |
| `src/perfTest/java` | 速さの測定 | S3、S2、廃棄と修正、集計、不足の一覧と試算 |

## U3 のテストを動かす命令

どれも、プロジェクトの一番上で動かす。U3 のテストはすべて、`u3` の印（`@Tag("u3")`）を付ける。次の命令は U3 の分だけを動かす。

小さなテスト:

```bash
./gradlew test -Punit=u3
```

つないだテスト:

```bash
./gradlew integrationTest -Punit=u3
```

ブラウザを動かすテスト:

```bash
./gradlew e2eTest -Punit=u3
```

速さの測定:

```bash
./gradlew perfTest -Punit=u3
```

1 つの部品だけを動かす例:

```bash
./gradlew test -Punit=u3 --tests 'bouquet.stockplanning.calculation.*'
```

## 期待する範囲

- 全体の行の通過 80% 以上は、`./gradlew verify` が全部のテストで見る（Build and Test が全体で確かめる）。単位だけの命令は、この床で失敗にしない。
- 保存を知らない計算の部分（`stockplanning/calculation`）の行の通過 95% 以上は、`./gradlew verify` の中で見る。
- 部品ごとに 5 から 8 件（Standard）。境目（0 本、期限の当日、リードタイムちょうど、日本時間の 23 時 59 分と 0 時 0 分）を含める。

## 作り物の使い方と、データ

- 計算の部分のテストは、作り物を使わず、値だけで確かめる。
- つないだテストは、本物の PostgreSQL（Testcontainers）を使い、作り物の保存を使わない。
- 時計は固定して確かめる。
- 規模のデータ（`ScaleData`）は、テストの中で作り、Git に置かない。
