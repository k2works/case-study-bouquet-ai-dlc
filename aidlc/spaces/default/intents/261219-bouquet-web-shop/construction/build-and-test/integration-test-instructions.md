# 統合テストの手引き（Unit をまたぐ境目）

**Collaborator:** aidlc-quality-agent

Test Strategy は Standard。主な境目のテストと、Unit をまたぐ相互作用を確かめる。入力の成果物は、`code-generation-plan`（各 Unit の Testing Contract）、`unit-test-instructions`、`code-summary`。

## Sources

- 各 Unit の `unit-test-instructions.md`、`code-summary.md`。
- `construction/u*/nfr-design/logical-components.md`（共通の門、暦の門、接続の予算）。
- `docker/test/bouquet-test.sh`。

## 道具と準備

- 本物の PostgreSQL を入れ物で動かす（データベースの代わりの作り物は使わない）。Docker が動いていること。
- 画面のテストは Playwright の Chromium と WebKit。担当者の Cookie と、得意先のログインの両方を使う。
- 時計は固定して渡す。外へ送る部品は使わない。取引の途中の失敗は、テストだけが使う差し込みの口で作る。
- 規模のデータ（`ScaleData`、`PrivacyScaleData`）は Git に置かず、測るたびに作る。

## 動かす命令

| 目的 | 命令 |
|---|---|
| つないだテスト（全体） | `./gradlew integrationTest` |
| Unit だけ | `./gradlew integrationTest -Punit=u1` から `-Punit=u8` |
| 画面のテスト（全体） | `./gradlew e2eTest` |
| 全部 | `./gradlew verify`（約 19 分。前に他の重い作業を止める） |
| 入れ物での通し | `docker/test/bouquet-test.sh` |
| 戻す手順の所要時間（手元だけ） | `BOUQUET_TEST_MEASURE=1 docker/test/bouquet-test.sh` |

## 境目の一覧

| 境目 | 関わる Unit | 確かめること | 置き場 |
|---|---|---|---|
| 暦の門（6 席、待ち 3 秒） | U5、U6、U7 | 席が満席のとき、待ちが 3 秒で `lock-timeout`（原因 gate）になる。得意先の暦が守られる | `src/integrationTest`、`src/perfTest` |
| 共通の門（8 席、待ち 5 秒） | U1、U3、U4、U5、U6、U7、U8 | 書き込みの取引が 8 席を共有し、行き詰まり 0。`lock-timeout` は通常の場合 0 件 | `src/integrationTest`、`BundlingLoadPerformance` |
| 単品の押さえの順 | U3、U4、U5、U6、U7 | 同じ単品を使う確定、変更、結束が、決まった順で押さえ、行き詰まらない | `src/integrationTest` |
| 在庫予定と受注 | U3、U5、U6、U7 | 確定、変更、取り消し、結束、出荷で、在庫の増減と使用予定が食い違わない | `src/integrationTest` |
| 発注と入荷 | U4、U3 | 入荷が在庫予定に反映される。停止した単品への発注の拒否 | `src/integrationTest` |
| 個人情報の消去と期限 | U8、U5、U6、U7 | 求め、期限の消去、休止、続き。得意先の表と操作の記録 | `src/integrationTest/java/bouquet/privacy` |
| 控えと戻す | U8、U1 | `pg_dump`、`pg_restore`、控えの一覧、日次の処理、`status` の警告 | `src/integrationTest`、`docker/test` |
| 版の上げ下げ | U4 から U8 | 前の版から上げる、戻す、完全に戻す、上げ直す、待ち受けの口 | `docker/test/bouquet-test.sh` |
| ログインと担当者 | U1、U2、U5 | 得意先と担当者の区別、パスワードの確かめの枠 | `src/integrationTest`、`src/e2eTest` |
| 画面（S1 から S11 ほか） | 全 Unit | キーボードだけ、axe、幅 1,280、1,024、768 | `src/e2eTest` |

## 期待する範囲

- すべて成功。失敗、飛ばしたものは 0。直近の記録は、つないだテスト 840 件、画面 209 件、入れ物 569 件。
- 全体の行の通過 80% 以上。計算のパッケージごとに 95% 以上。
- 同時実行の基準: 同じ受注への同じ版の 50 件で成功 1、残りは `changed-by-other`。変更、取り消し、U3、U4、U5 の変更を同時に動かして、行き詰まり 0。

## テストデータの扱い

- 確認用のデータだけを使い、実在の個人情報を使わない。
- 測定のデータは、測るたびに作る。後に残すものはない。
- 入れ物の PostgreSQL は、テストごとに分ける。順番に頼らない。

## 既知の不安定さ

- `Retention` の同時書き換えの試験は、不安定になりうる。
- e2e の WebKit の Tab 操作が、高負荷（負荷平均 27 から 65）で 1 回失敗した。単独の再実行では通る。

## Assumptions & Open Questions

- [assumption] 境目の一覧は、各 Unit の `unit-test-instructions` と `code-summary` から作った。個々のテスト名は、この段階で全件を読み直していない。
