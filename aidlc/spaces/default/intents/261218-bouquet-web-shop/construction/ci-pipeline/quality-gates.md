# 品質の門：mvp（U1〜U9）

統合先に入れる前と、push のあとに通す門です。どれも `npx gulp bouquet:verify` 1 つの中で確かめ、1 つでも通らなければ失敗にします。基準は Build and Test で記録した値（`build-and-test-summary.md`、`test-results.md`）から下げていません。

## 門の一覧

| 門 | 基準 | どこで確かめるか | Build and Test での値 |
| :--- | :--- | :--- | :--- |
| 書き方 | Spotless の検査が通る | `mvn verify` の `spotless:check` | 通過 |
| 書き方の検査 | Checkstyle の警告が 0 件。関数ごとの循環的複雑度 10 以下 | `apps/bouquet/checkstyle.xml` | 0 件 |
| 組み立て | コンパイルの警告を失敗にする（`-Xlint:all -Werror`） | `pom.xml` の compiler の設定 | 通過 |
| 部品の試験 | `*Test` の失敗、エラーが 0 | surefire | 1,443 件、失敗 0 |
| 境目と流れの試験 | `*IT` の失敗、エラーが 0。Chrome と Edge の両方で動かし、ブラウザーがなければ失敗にする | failsafe、Playwright | 246 件、失敗 0 |
| 部品の境目 | ArchUnit の規則（`ComponentBoundaryTest`）が通る | surefire | 通過 |
| カバレッジ（全体） | 行 80% 以上 | JaCoCo の `check` | 96.37% |
| カバレッジ（業務の規則） | `com.example.bouquet.*.domain` の行 90% 以上 | JaCoCo の `check` | 96.49%〜100% |
| 速さ（参考） | 2 秒以内の操作が 20 回のうち 19 回以上 など、各 Unit の NFR のとおり | `bouquet:perf`。PC で測った値を正とし、GitHub では手で動かしたときだけ参考として残す | 24 件、失敗 0 |

## 門を通す場所

| 場所 | いつ | 通らなかったとき |
| :--- | :--- | :--- |
| PC | 統合先に入れる前（チームのルール。これを組織のルールの「マージ前の CI の実行」とみなす） | 入れない |
| GitHub Actions（`.github/workflows/bouquet-ci.yml`） | `claude/windows-aidlc-run` と `take-2` への push のあと | PC で同じコミットを確かめ、直すか `git revert` で戻す |

## 門で確かめないもの

人が確かめる 13 件（アクセシビリティの確認の表 9 件、スクリーンリーダーでの読み上げ 3 件、PC での最小の流れ 1 件）は、自動の門では確かめられません。Build and Test の `test-results.md` の手順で、人が確かめて記録します。

## 基準を変えるとき

基準を下げて通すことはしません。変えるときは、依頼者の承認を得て、この文書と `pom.xml`、`checkstyle.xml` を同じコミットで変えます。
