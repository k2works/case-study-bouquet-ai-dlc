# Unit をまたぐ追跡（最後の網羅の確認）

**Collaborator:** aidlc-quality-agent

`aidlc engine sensor-traceability --stage build-and-test` の出力から作った。入力の成果物は、`code-generation-plan`、`unit-test-instructions`、`code-summary`（各 Unit）。

## Sources

- `aidlc engine sensor-traceability --stage build-and-test`（この段階で実行）。
- 各 Unit の `code-generation/traceability.json`。

## 判定

**不合格（`pass: false`）。** 要求の 232 件のうち 220 件が、作られたものにつながっている。12 件が `uncovered`。12 件は、NFR1 から NFR10、NFR13、NFR14 の「親」の ID で、子の NFR の ID に未達または追跡の行がないものが残っているため。FR の ID と AC の ID に、`uncovered` と `handed_off`（引き継いだまま誰も作っていない）はない。

## Unit ごとの追跡の行

| Unit | 上流の ID | OK | N/A | GAP | 備考 |
|---|---|---|---|---|---|
| U1 `u1-walking-skeleton`（`507e37f`） | 123 | 116 | 7 | 0 | N/A は U2、U5 に引き継いだ AC |
| U2 `u2-catalog-and-staff`（`5e7b334`） | 114 | 110 | 4 | 0 | 引き継ぎ先は U4、U5 |
| U3 `u3-stock-planning`（`bf35954`） | 87 | 85 | 2 | 0 | NFR5.5、NFR6.3 は U1 に引き継いだ |
| U4 `u4-purchasing`（`f76d31b`） | 108 | 104 | 4 | 0 | 引き継ぎ先は U2、U5 |
| U5 `u5-customer-ordering`（`4630030`） | 145 | 125 | 13 | 7 | GAP は性能（NFR1.22、1.24、1.25、1.26、1.27、1.30、4.10） |
| U6 `u6-delivery-change`（`c5589d8`） | 15 | 13 | 0 | 2 | **ID が 15 件だけ**。U6 固有の NFR の ID（31 件）に行がない |
| U7 `u7-bundling-shipping`（`514fba7`） | 75 | 69 | 0 | 6 | GAP は NFR1.38、1.40、1.46、7.35、7.36、7.40 |
| U8 `u8-privacy-and-backup`（`8070b56`） | 115 | 103 | 0 | 12 | GAP は NFR1.48、1.52〜1.59、2.31、2.33、13.10 |

## 要求ごとの網羅（要約）

| 区分 | 件数 | 結果 |
|---|---|---|
| FR の ID | 全件 | すべて、AC の ID を通じて作られている（`covered: true`） |
| AC の ID | 全件 | すべて作られている。`N/A` は、実際に作った Unit に引き継がれている（`handed_off` は 0） |
| NFR の ID（個別） | 296 件（追跡の行があるもの）+ U6 固有 31 件（行なし） | 追跡の行がある 296 件のうち、OK 267、GAP 27（重複を除く）、N/A 2 |
| NFR の親（NFR1 から NFR14） | 12 件 | **未達**: 子の GAP と追跡の欠けが残る |

## 未達の要素（調整役の確認に出す）

親の ID ごとに、`not_built`（作られていない、または GAP）の子を挙げる。

| 親 | 子の ID（Unit） |
|---|---|
| NFR1 | U5: 1.22、1.24、1.25、1.26、1.27、1.30。U6: 1.31〜1.36（追跡に行なし）と 1.37。U7: 1.38、1.40、1.46。U8: 1.48、1.52〜1.59 |
| NFR2 | U6: 2.19〜2.22（追跡に行なし）。U8: 2.31、2.33 |
| NFR3 | U6: 3.31〜3.37（追跡に行なし） |
| NFR4 | U5: 4.10。U6: 4.13（行なし） |
| NFR5 | U6: 5.11（行なし） |
| NFR6 | U6: 6.6（行なし） |
| NFR7 | U6: 7.24〜7.28、7.29、7.30（7.29 は GAP、ほかは行なし）。U7: 7.35、7.36、7.40 |
| NFR8 | U6: 8.8（行なし） |
| NFR9 | U6: 9.12（行なし） |
| NFR10 | U6: 10.24（行なし） |
| NFR13 | U6: 13.8（行なし）。U8: 13.10 |
| NFR14 | U6: 14.9（行なし） |

センサーの出力は、U6 が引き継いだ過去の ID（例 NFR1.1、NFR3.1）も `not_built` に数える。これらは、元の Unit（U1 から U5）の行では OK である。U6 の `traceability.json` に行がないだけで、元の Unit の判定は変わらない。

## 引き継ぎ（`N/A`）の確認

- U3 の NFR5.5、NFR6.3 は、U1 に引き継がれた（`not_applicable`）。U1 の NFR5.1〜5.3、NFR6.1 の行が元になる。
- AC1.3.3、AC2.2.1、AC1.4.1 ほか: U5、U2、U4 の Unit に引き継がれ、引き継ぎ先で作られている。誰も作っていない引き継ぎは見つからなかった。

## 次にすること（提案）

1. U6 の `traceability.json` に、固有の 31 件の NFR の ID の行を足す（製品のコードは変えない）。
2. `GAP` の 27 件を、`performance-test-instructions.md` の手順で測り直す、または設計の定数を直す。人の判断が要る。

## Assumptions & Open Questions

None.
