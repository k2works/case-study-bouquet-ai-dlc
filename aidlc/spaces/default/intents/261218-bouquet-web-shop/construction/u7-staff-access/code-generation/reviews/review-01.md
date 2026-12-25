## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | apps/bouquet/src/main/resources/assets/app.js > checkSessionClock、closeScreen、openWarning | 答えがなくて画面を閉じる closeScreen は知らせの窓を含むすべての窓を DOM から取り除きますが、checkSessionClock は sessionClosed を見ません。閉じたあとに別のタブが終わる時刻を延ばすと、storage の出来事から時計が仕掛け直され、2 分前に取り除いた窓の showModal() を呼んで例外になります（タブが表に出たときの visibilitychange も同じ道を通ります）。画面の内容は漏れず、見た目の影響もありませんが、閉じた画面で時計が動き続けます | checkSessionClock（または scheduleSession）の先頭で、sessionClosed なら何もしないようにし、閉じたあとの storage の出来事で例外が出ないことを確かめる | New |
| R-02 | Minor | apps/bouquet/src/main/java/com/example/bouquet/staffaccess/application/StaffAccess.java > registerStaff の Javadoc（213 行） | 「同じログイン名があれば、何も変えずに例外にする（BR8.4）」のままですが、今の動きは例外ではなく AlreadyExists を返します（BR36.1）。呼ぶ側を作る人が誤った扱いを書くおそれがあります | 「何も変えずに AlreadyExists を返す（BR36.1）」に直す | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/code-generation/memory.md > Deviations | チームの進め方から外れた点が残っています。(1) 段階 2 は先の段階まで進めた作業ツリーで verify を 1 回通してから 4 つのコミットに分けたため、途中のコミットが 1 つずつビルドを通るかは確かめていません。(2) 画面の一部の試験（Step 36 の延びる 4 件など）は、実装を先に書いたために失敗を確かめられていません。Step 9 と Step 24 の一部の試験も実装のあとです。できあがりの動きは試験で確かめられていますが、「失敗を確かめてから実装する」「ビルドが通る状態でコミットする」という決まりの根拠はこの部分にありません | 最後の承認でこの 2 点を人に示し、受け入れるかを決めてもらう。統合先へは 1 つのコミットにまとめて入れるため、まとめたコミットで bouquet:verify を通すことを確かめる | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability（code-generation） | PASS（findings_count 0） | 対応表に抜けと宙ぶらりんはありません |
| mvn -f apps/bouquet/pom.xml verify -Dgroups=u7 -Djacoco.skip=true | BUILD SUCCESS。単体と結合 117 件、画面の試験 36 件、失敗 0、エラー 0 | U7 の印の付いた試験は、今の HEAD で通ります。測り（perf）は動かしていません |
| mvn -f apps/bouquet/pom.xml test -Dgroups=u7 | 失敗なし | 上と同じです |
| 全体の npx gulp bouquet:verify | このレビューでは動かしていません（作る担当の報告で約 21 分。1 回の実行の上限 10 分を超えるため） | 報告の 1,165 件と 191 件は確かめていません。行カバレッジは、残っていた apps/bouquet/target/site/jacoco/jacoco.csv から全体 96.2%、staffaccess.domain 100%、ほかの domain 96.5% 以上と読め、報告と一致します |
| source-manifest.json と git diff 8cbe4b7..HEAD の突き合わせ | apps/bouquet/src、ops、docs/log.md で抜けなし | 一覧は変更と合っています |

### Summary

止める処理、名前ごとの区切り（取った鍵が今の鍵かの確かめ直しと、持ったままの remove(key, lock)）、30 分の時間切れ（checkExpiry は最後の操作の日時を書き換えない）、公開の例外が GET /staff/session/expiry の 1 つだけであること、cookie と CSRF の新しい値、起動のたびの乱数で作りメモリーにだけ持つ HMAC の鍵に、直すべき欠陥は見つかりませんでした。本番のソースに時刻を進める口はありません。書き直した試験 2 件は expiresAt を足しただけで、偽の部品から外した「元の文字が残らない」の確かめは、本物の変換の道具を使う StaffCommandsTest.neverShowsPassword に残っています。コミットは構造と動きと試験の土台が分かれています。

作る担当の残りの質問は、どちらも欠陥とは判断しません。閉じた画面に残るのは上のメニュー、名前、ログアウトだけで、本文と窓は消えており、設計の範囲です。止めている名前への答えが速い（約 90 ms）ことは、画面の文がすでに「止めている」と示し、NFR5.7 が比べる登録のある名前とない名前の間に差がないため、情報を漏らしません。
