## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/code-generation/code-generation-plan.md > Step 27 | Step 27 は「戻した版の確かめを 1 回動かして見る」を含むのに、チェックが付いている。code-summary.md の「NFR11.22」の節は、戻した版の確かめをしていないと書いている。`-Punit=u1`、`-Punit=u4` と `verifyAll` の成功は、戻した版の確かめの代わりにならない。計画の表と実態が合っていない | Step 27 のチェックを外すか、「戻した版の確かめ」を別の項目に分けて未完了にする。オーナーが代わりの確かめで足りるとするなら、その判断を計画に書く。あるいは確かめを実際に行い、結果を報告に載せる | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-design/security-design.md > 許可の表に足す行の 3 行目、および apps/bouquet/src/test/java/com/bouquet/PermissionTableTest.java | 許可の表の行は 3 行（発行、登録、画面で販売中の花束を選ぶ）の約束だが、足されたのは操作の 2 行とアドレスの 2 行だけ。「販売中の花束を選ぶ」は、すでにある `CatalogScreen.onSaleBouquets`（ANYONE）の行のまま。設計は「受注スタッフだけ」と書いている。ANYONE のままだと、受注スタッフ向けの行が表になく、画面の入口との対応を表で確かめられない。さらに、設計が「コード生成の完了までに直す」とした `components.md` の許可の表（389、391 行）は、「選べる届け日を読む」を電話注文用に残したまま。コードと共有の契約が食い違っている | 3 行目をどう満たすかを決めて記録する（既存の ANYONE の行で足りるとする判断を設計に反映するか、受注スタッフ向けの行を足す）。`components.md` の 391 行を、設計どおり直す | New |
| R-03 | Minor | apps/bouquet/src/main/java/com/bouquet/web/OneTimeNotice.java、apps/bouquet/src/main/java/com/bouquet/staffconsole/StaffNotices.java | S-11 の注意書きを、計画と NFR 設計が決めたフラッシュ属性でなく Cookie で渡している。理由（ログイン状態を HTTP セッションに持たない）は正しく、実装も安全。Cookie は HttpOnly、Secure（設定による。dev と test 以外は false にできない）、SameSite=Lax、有効期限 60 秒、送る範囲は `/staff/orders`。値は `already-placed:<注文番号>` だけで個人情報はない。`take` は、いま開く注文の値と一致したときだけ消して true を返すので、再読み込みと新しい注文には出ない。他の注文の番号に書き換えても、その注文に出る「登録済み」の文が出るだけで、情報は漏れない。ただし、計画と NFR 設計（reliability-design.md の「渡し方」）の記述が実装と違ったまま | オーナーの承認を得て、reliability-design.md の「渡し方」と計画の「ライブラリ」の行を Cookie に合わせて直す | New |
| R-04 | Minor | apps/bouquet/src/main/java/com/bouquet/shared/EventLog.java > emptyWindow | 範囲が空の通知ログが `reason=TOO_EARLY` のまま。画面と共有の確かめは `NO_WINDOW` に変わったので、ログを理由で探す人が見分けられない。nfr-design は、このログの理由の名前を決めていないので、設計違反ではない | `reason=NO_WINDOW` に直し、既存のテストの期待値を合わせる。あるいは、直さない理由を観測の設計に書く | New |
| R-05 | Minor | apps/bouquet/src/test/java/com/bouquet/shared/DeliveryWindowTest.java、apps/bouquet/src/test/java/com/bouquet/ordering/OrderRulesTest.java | 今あるテストの期待値の変更は、計画が認めた範囲（範囲が空の断り、許可の表の行の追加）に収まっている。ただし `DeliveryWindowTest` の変更は、計画の「U4 のテスト」の記述に入っていない。期待値は「早すぎる＋最短の日」から `NO_WINDOW` に変わっただけで、弱めてはいない。`OrderRulesTest` の `checkInput` の行も同じ | 計画の「今あるテストの直し」に、`DeliveryWindowTest` を足して記録する | New |
| R-06 | Minor | apps/bouquet/src/test/java/com/bouquet/ScreenExpiryTest.java | S-12 だけ書き込み回数の期待値を 1 から 3 にした。理由（延長、古い番号の整理、番号の発行）は設計どおりで、他の画面の期待値は変えていない。ただし 3 という数が実装の内訳に結びついている | 3 の内訳を、定数の説明に書き足す（いまは文で説明している）。直さなくてもよい | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/code-generation/code-summary.md > 決めたこと、計画からのずれ | Step 14〜21 のテストに独立した Red がなく、実装と同時に通ったと報告している。TDD の三原則からのずれだが、報告に明記されている。また、`python3` と `sed -i` で `apps/` と計画を書いたと報告している | 次のユニットでは、共有の処理が先にある場合でも、断りや順番のテストを先に落として確かめる。オーナーはずれを承知のうえで判断する | New |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/code-generation/code-summary.md > 検査の結果 | 私はテストを実行していない。他のテスト実行の Docker コンテナが動いており、重なると互いに妨げるため。`verifyAll` 成功（1,156 件と 102 件）、`-Punit=u1`、`-Punit=u4` の成功、カバレッジ 96.98%、速さの 95 番目は、報告の数字をそのまま受け取っている | オーナーが、報告の数字を再確認したいときは、`apps/bouquet/gradlew -p apps/bouquet test -Punit=u8` で動かす | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| コードの読み合わせ（`OrderPlacement`、`PhoneIntake`、`WebIntake`、`OrderReads.isOwn`、`OrderWrites.place`） | 7 通りの取り違えは、設計どおりの結果になる読み筋 | 発行先と操作者の種類・番号が合わなければ、`issuedTo` が「発行していない番号」と同じ形で断る。電話の受注の 2 回目は `PhoneIntake.mayReplay` だけが受注スタッフに返し、`isOwn` は WEB の受注と得意先だけで変わっていない。同時送信は `on conflict (submission_key) do nothing` で受注 1 件、2 回目は `created=false` |
| 断りの保存 | 断りは `OrderWrites.place` の前で止まる | 書き込みは 1 回の保存だけで、断りは何も保存しない。順番は WEB と同じ共有の `place` |
| 個人情報 | `PhoneOrderEntry`、`OrderEntry`、`FormInput`、`Checked`、`Orderer` の `toString` が中身を出さない。S-12 は POST で、アドレスに入力を入れない | ログに氏名、電話、住所、メッセージ、確定用の番号が出る経路は、読み合わせでは見つからない（テストは `PhoneLogTest` が確かめると報告） |
| データベースとライブラリ | `apps/bouquet` の `src/main/resources/db` と `build.gradle.kts` に差分なし | V8 もライブラリの追加もない |
| 再送ログ | 電話だけ `channel=PHONE` を足し、WEB の行は変えていない | NFR10.30 の「受付方法で見分けられる」を電話の行で満たす。読み方として妥当 |
| テストの実行 | 実行していない | 上の Minor の最後の行のとおり |

### Summary

電話注文の中心の設計（取り違え 7 通り、再送の分岐、NO_WINDOW、同時送信、断りが何も保存しないこと、ログの個人情報）は、読み合わせでは設計どおりに実装されています。Critical はなく、Major は 2 件（Step 27 のチェックが実態と合わないこと、許可の表の 3 行目と `components.md` の食い違い）で、READY の範囲です。READY にするには、この 2 件をオーナーが確認し、計画か設計を実態に合わせる必要があります。
