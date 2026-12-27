# 安全のテストの手引き

**Collaborator:** aidlc-quality-agent

NFR に安全の要件（NFR3 から NFR8）があるため作った。入力の成果物は、`code-generation-plan`、`unit-test-instructions`、`code-summary`。判定は `build-and-test-summary.md` の `G-U*-C` の行にある。

## Sources

- 各 Unit の `nfr-requirements/security-requirements.md` と `nfr-design/security-design.md`。
- 各 Unit の `code-generation/traceability.json`（NFR3 から NFR8 の行）。
- `construction.md` の安全の規則（資格情報をコードに書かない、入力の検証、認証の迂回の禁止）。

## 道具

| 確かめること | 道具、命令 |
|---|---|
| 認証、認可、入力の検証、個人情報の扱い | つないだテストと画面のテスト（`./gradlew integrationTest`、`./gradlew e2eTest`） |
| 層の規則（`privacy` から `catalog` への依存など） | ArchUnit（`src/test`。`./gradlew test`） |
| 依存の脆弱性、固定 | `gradle.lockfile`、`buildscript-gradle.lockfile`（変更がないこと） |
| 外向きの通信の遮断、待ち受けの口（127.0.0.1 だけ） | `docker/test/bouquet-test.sh` |
| 画面のアクセシビリティ（axe） | `./gradlew e2eTest` |
| 資格情報の混入 | `git diff` と `git grep` で、鍵、パスワード、トークンの形を探す |

## 確かめる観点

- パスワードの確かめの枠（U5）。得意先の登録とログインで 503 が出ること自体が、枠の大きさの課題（性能の目標 NFR1.27 の `Not Met`）。
- 担当者の Cookie と得意先の Cookie の分離、ログインの終わり（U1 の NFR5.x）。
- 注文番号、氏名、住所が、操作の記録と開発者の記録に出ない（U6 以降）。
- 個人情報の消去の求めと、期限の消去（U8）。求めの記録の `ledger/` が、入れ物の停止の後も残る。
- 控えは、読むだけの使い手で取る。戻す手順は、休止の印で画面を止める。
- 画面は 127.0.0.1 だけで待ち、保存場所を公開しない。

## 期待

- `verify` で成功。入れ物の通しの待ち受けの口と、外向きの通信の遮断が成功（直近の記録: 成功 569、失敗 0）。
- `gradle.lockfile` の変更がない。資格情報の混入がない。

## この段階でしていないこと（Unverified の候補）

- 動的な検査（DAST）と、外部の静的解析（SAST）の道具の実行。この計画には、道具が指定されていない。
- PGDG の鍵の指紋 `B97B0AFCAA1A47F044F244A07FCC7D46ACCC4CF8` は、公式の案内から写した値で、公開前の見直しで確認が要る（人の判断）。

## Assumptions & Open Questions

- [assumption] NFR3 から NFR8 の `Met` は、各 Unit の追跡の行と `verify` の成功による。SAST と DAST の道具は、この計画に入っていない。
