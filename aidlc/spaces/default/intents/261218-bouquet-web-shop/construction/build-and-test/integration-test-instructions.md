# 結合の試験の手順：mvp（U1〜U9）

試験の戦略は Standard です。Unit ごとの試験は各 Unit の `unit-test-instructions.md` にあり、ここでは Unit の境目と、Unit をまたぐ流れを確かめる試験をまとめます。新しい試験は足していません。どれも `npx gulp bouquet:verify` の中で動きます。

## 1. 道具と設定

- JUnit 6、AssertJ、Spring Boot の試験の部品、本物の H2 のファイル
- Playwright の Java 版 1.66.1（`com.example.bouquet.screen.Browsers` が `chrome` と `msedge` の channel で起動する。本物のブラウザーのエンジン）と axe 4.14.1
- ArchUnit 1.5.1（部品の境目）
- surefire が `*Test`、failsafe が `*IT` を動かす。`*Perf` は `-Pperf` のときだけ動く

## 2. 動かすコマンド

リポジトリの最上位で動かします。

```bash
npx gulp bouquet:verify
```

1 つの Unit の印の試験だけ（結合の試験を含む）を動かすときは、その Unit の `unit-test-instructions.md` の `verify -Dgroups=uN` を使います。カバレッジの下限は、すべての試験を動かす上のコマンドだけで判定します。

## 3. 境目の試験

| 境目 | 試験 | どこで動くか | 確かめること |
| :--- | :--- | :--- | :--- |
| 部品の境目（全 Unit） | `ComponentBoundaryTest` | JVM（ArchUnit がクラスを読む） | 部品の一覧にない向きの呼び出しが 0 件（NFR12.3）。在庫推移の計算と画面に得意先の個人情報を渡さない（NFR8.4）。得意先の画面から取り消しを呼ばない（U9） |
| 受け取る側の入り口 | `EntryTest`、`EntryRulesTest`、`SessionGateTest` | 試験の中で起動したアプリと HTTP | 一覧にないアドレスを断る、操作の確かめの値、100 KB の上限、ログインの要否 |
| 保存のひとまとまり | `UnitOfSavingTest`、`OrderCancelSavingTest`、`ReceiveArrivalSavingTest`、`CatalogLockingTest` | 本物の H2 のファイル、2 つのスレッド | 同時の保存で通るのは 1 件だけ、版の番号、出庫予定と件数 |
| 組み立てた jar | `PackagedJarIT`、`StartupIT` | 組み立てた `bouquet.jar` を別の処理で起動 | 起動、PC の中からだけの待ち受け、表の形の番号 |
| 強制終了 | `SavedDataSurvivesIT` | jar を起動し、処理を強制で終わらせる | 「保存しました」と受注番号を示した内容が残る（ふだんは少ない回数、`-Pperf` で 10 回ずつ） |

## 4. Unit をまたぐ流れ

| 流れ | 試験 | 通る Unit | どこで動くか |
| :--- | :--- | :--- | :--- |
| 花材と花束の登録 → 注文 → 受注の一覧 → 在庫推移 | `OrderToProjectionScreenIT`、`OrderScreenIT`、`CatalogAndStockScreenIT` | U1、U3、U4、U5、U6 | Chrome と Edge（Playwright） |
| 入荷予定 → 「入荷した」 → 在庫推移 | `ArrivalPlanScreenIT`、`ReceiveArrivalScreenIT`、`ProjectionScreenIT` | U2、U6 | Chrome と Edge |
| 電話の注文 → 受注一覧の「電話」の目印 | `PhoneOrderFlowIT`、`PhoneOrderScreenIT`、`PhoneOrderHistoryIT` | U8、U5、U7 | Chrome と Edge（`PhoneOrderFlowIT` は Chrome） |
| 受注の取り消し → 一覧の「取り消し」の目印 → 在庫推移の出庫予定 | `OrderCancelFlowIT`、`OrderCancelScreenIT`、`PhoneOrderCancelledHistoryIT` | U9、U5、U6、U8 | Chrome と Edge（`OrderCancelFlowIT` は Chrome） |
| ログインと 30 分の時間切れ → 各スタッフの画面 | `SessionTimeoutScreenIT`、`LoginScreenIT` | U7、U1〜U6 | Chrome と Edge |
| 使いやすさ（キーボード、操作の場所、axe） | `OrderDeskUsabilityIT`、`PhoneOrderUsabilityIT`、各 `*ScreenIT` の axe | U4、U5、U8、U9 | Chrome と Edge。幅 1,280 と 768 ピクセル |

ブラウザーの動きは、どれも本物のブラウザーのエンジン（Chrome と Edge）で確かめます。jsdom などの DOM の真似は使っていません。読み上げソフトでの聞こえ方、確認の表による人の確かめ、200% の拡大での見え方は、自動の試験では確かめられないので、人が確かめます（`build-and-test-summary.md` の Unverified の行）。

## 5. 期待するカバレッジ

- 全体の行カバレッジ 80% 以上（JaCoCo の BUNDLE、`*Test` の結果で測る）
- 各部品の `domain`（`com.example.bouquet.*.domain`）の行カバレッジ 90% 以上
- `*IT` と `*Perf` は、カバレッジに数えない（`pom.xml` の設定のまま）
- 画面の JavaScript（`app.js`）は対象の外。画面の試験で動きを確かめる

## 6. 試験のデータと環境

- データは架空のものだけを使う。パスワードは試験のたびに `TestPasswords.random` で作り、ファイルに書かない
- 試験ごとに新しい一時のフォルダーに H2 のファイルを作り、終わったら消す。`apps/bouquet/var/` には触れない
- 待ち受ける番号は空いているものを使う
- Chrome と Edge のどちらかが入っていなければ、飛ばさずに失敗にする
