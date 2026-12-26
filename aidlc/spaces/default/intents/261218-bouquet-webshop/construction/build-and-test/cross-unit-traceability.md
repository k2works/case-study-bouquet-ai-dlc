# 横断の対応 - U1〜U9

`aidlc engine sensor-traceability --stage build-and-test` の出力（190 項目：AC 116、FR 63、NFR 11）から書いています。

## 判定：不合格（未達 3 項目）

| ID | 判定 | 担当の Unit | 内容 |
| :--- | :--- | :--- | :--- |
| `AC5.3.1` | 未達（作られていない） | U7 operations-tools | 手順書の確かめを、書いた人とは別の人（オーナー）が行うこと。`code-summary.md` に「未」と書かれている。手順書の「確かめの記録」の欄に、日付、結果、誰が確かめたかを書く |
| `FR10.4` | 未達 | U7 | `AC5.3.1` に支えられている要求。`AC5.3.2`〜`AC5.3.5` は対応できているが、`AC5.3.1` が作られていないため、全体が未達になる |
| `NFR8` | 未達（検査の読み違い） | U6 | 検査は `u6-stock-projection: NFR8.56` を「対象のファイルがない」と報告した。対象の文字は `apps/bouquet/src/test/java/com/bouquet/projection/ProjectionAddressTest.java（専用の文章と…）` で、ファイルは存在する（確かめた）。検査が、ファイル名のあとの説明文までを名前と読んだためと考えられる。ただし `NFR8.56` の「10 秒以内」は測っていない（`build-and-test-summary.md` の Unverified） |

- 引き継ぎ（`handed_off`）で、どの Unit も作っていないものは、0 件でした。
- `NFR1`（性能）は、U4、U5、U6、U8、U9 が「Build and Test で行う」と引き継いだ 20 人の負荷（NFR1.20、1.27、1.33、1.41、1.46）を、この段階の `LoadTest` が受けました。`not_applicable` に挙がった理由は「負荷テストは Build and Test で行う」です。対応できています。
- `NFR8.57` と `NFR8.64`（V8 を作らない決まり）は、`db/migration` に V1〜V7 しかないことで確かめました。

## 対応できている項目

| 種類 | 件数 | 状況 |
| :--- | :--- | :--- |
| AC | 116 | `AC5.3.1` を除く 115 件が対応できている |
| FR | 63 | `FR10.4` を除く 62 件が対応できている |
| NFR | 11 | `NFR8` を除く 10 件が対応できている |

どの Unit が、どのテストで対応したかは、各 Unit の `code-generation/traceability.json` にあります。Unit のあいだの境目の確かめは `integration-test-instructions.md` の 2 に並べました。ブラウザーで確かめる項目は、実際の Chromium（Playwright の `e2eTest`）で動かしたものです。
