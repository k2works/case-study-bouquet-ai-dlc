# Construction から Operation へ進む前の確認

**結果: 通過とは言えない（未達が残る）。**

Construction の 8 つの Unit は、すべて作られ、テストされた。しかし、Build and Test が失敗の判定で、目標の `Not Met` が 17 件、`Unverified` が 15 件残っている。CI の品質ゲートは、Build and Test の記録した命令を守るが、GitHub 上では、まだ動かして確かめていない。この文書は、移行を自分で止めも、通しもしない。人の判断として引き継ぐ。

## Sources

- `construction/build-and-test/cross-unit-traceability.md`（`aidlc engine sensor-traceability --stage build-and-test` の出力）。
- `construction/build-and-test/build-and-test-summary.md`（`code-summary` と `build-test-results` の `test-results.md` を含む）。
- `construction/ci-pipeline/ci-config.md`、`construction/ci-pipeline/quality-gates.md`。
- `.github/workflows/verify.yml`（読んだだけ）。
- 8 Unit 分の `code-summary`（Unit のコミット U1 `507e37f` から U8 `8070b56`）。

## 確認項目

| 項目 | 結果 | 根拠 |
|---|---|---|
| 全 Unit が作られた | 満たす | U1 から U8 のコミットがある。FR の ID と AC の ID に、`uncovered` と `handed_off` はない |
| 全 Unit がテストされた | 満たす | `./gradlew verify`: 単体 369、統合 840、画面 209、失敗 0、行の通過 92.5%（目標 80% 以上）。入れ物での通し 569、失敗 0。いずれも直近の記録（この段階では再実行していない） |
| code-generation の表に未解決の発見がない | **満たさない** | U5 に GAP 7 件、U6 に GAP 2 件、U7 に GAP 6 件、U8 に GAP 12 件。これらは、性能と規模の目標の `Not Met` と `Unverified` |
| Unit をまたぐ FR、NFR、AC の確認 | **満たさない** | `cross-unit-traceability.md` は `pass: false`。要求 232 件のうち 220 件が OK、12 件（NFR1 から NFR10、NFR13、NFR14 の親の ID）が `uncovered` |
| CI の品質ゲートが、Build and Test の記録した命令を守る | 満たす（ただし未実行） | `./gradlew verify` と `docker/test/bouquet-test.sh` を、`quality-gates.md` の表が `verify.yml` のジョブと一致させている。**GitHub 上では、まだ動かしていない**（`BT-05` は、CI の実行の後でないと `Met` にできない） |
| 性能の目標を CI が守る | 守らない | `perfTest` は `verify` に入っておらず、CI にも入れていない（Q3 A）。性能の `Not Met` は、CI が通っても残る |

## 目標の内訳（`build-and-test-summary.md`）

| Verdict | 行 | 備考 |
|---|---|---|
| Met | 34 | 267 件の NFR の ID と、`BT-01`、`BT-02`、`BT-03`、`BT-04`、`BT-06`、`BT-07` |
| Not Met | 17 | 性能と同時実行の目標。U5 の暦、登録、ログイン、確定の取引。U6 の通しの負荷、暦の門の待ち。U7 の結束の上限、暦の門の 503。U8 の接続の最大 19 本と書き込み 1 回 |
| Unverified | 15 | `GAP-` の 10 行、U6 の追跡の欠け 4 行（31 件の ID）、`BT-08` |
| N/A | 3 | `BT-05`（CI Pipeline が持つ）、`G-U3-NA` |

目標は緩めていない。`Not Met` を `Met` にもしていない。

## 引き継ぐ判断（人の判断が要る）

1. **性能の `Not Met` 17 件と `Unverified` 15 件。** 測定は、負荷平均 4 から 65 の PC で行った。静かな PC で `./gradlew perfTest -Punit=<u>` を測り直し、届かない値は、目標か設計の定数を、人が決める。
2. **事業責任者の確認待ちの暫定値。** 毎日の控えと 1 日 1 回の処理の実行時刻（日本時間の 2:00）、期限の消去の遅れ（最大で約 26 時間）、`ErasureLimits.MAX_ORDERS`（1,000 件）、`docs/operations.md` の暫定の値、暦の門の席の数。
3. **PGDG の鍵の指紋。** 公開前の見直しで確認する。
4. **CI は push の後でないと動かない。** `pure-aidlc` に push した後で、3 つのジョブ（`verify`、`container`、`security`）の結果と、`verify` の所要時間（直近 約 19 分、制限時間 20 分）を確かめる。確かめるまで、`BT-05` と `GAP-NFR13.10` は `Met` にしない。
5. **U6 の追跡の欠け。** `traceability.json` に、固有の 31 件の NFR の ID の行を足す（製品のコードは変えない）。
6. **TDD の赤の記録（`BT-08`）。** U6 は自己申告で、赤を観測していない手順がある。ほかの Unit は、この段階で全件を読み直していない。
7. **不安定さ。** 同時書き換えの `Retention` のテストと、e2e の WebKit の Tab 操作。

## 次の判断

Operation へ進めるかどうかは、上の 1 から 4 を見て、人が決める。`Not Met` を受け入れて進める場合は、受け入れる件を、人が記録する。未達の目標が残ったまま、自動で通すことはしない。

## Assumptions & Open Questions

- [assumption] 件数と判定は、`build-and-test-summary.md` と `cross-unit-traceability.md` の記録による。この段階では、`verify`、入れ物の通し、`perfTest` を再実行していない。
- [assumption] CI の品質ゲートの確認は、ファイルの照合だけで、GitHub 上の実行は含まない。
- 未解決: 上の「引き継ぐ判断」の 1 から 7。
