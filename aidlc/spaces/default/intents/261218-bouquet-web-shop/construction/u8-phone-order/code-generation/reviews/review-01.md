## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/code-generation/traceability.json > NFR1.25、NFR1.26、NFR1.28 | 受け付けと S2 の知らせの速さは HTTP の呼び出しだけで測っています（Q27）。NFR1.26 の「知らせが見え、操作の場所が知らせに移るまで」、NFR1.28 の「文が見え、操作の場所が移るまで」、NFR1.25 の「PC の Chrome で測る」「押してから見えて操作できるまで」は、どの測りもブラウザーで測っていません。それでも traceability は OK です。PD34、PD36、計画の Step 42、unit-test-instructions.md は `request.timing()` で測ると書いたままです。HTTP の値は最大 43 ms で基準の 2 秒に十分な余裕があるため、超える恐れは小さいと見ます | `PhoneOrderSpeedPerf` に、Chrome で「この内容で受け付ける」を押してから知らせが見えて操作の場所が移るまでを測る項目を足します（placed と、一覧か内容を読めない場合。S7 を開く項目も同じ形にします）。測らないと決める場合は、要件の測り方と PD34、PD36、unit-test-instructions.md を、HTTP で測る形に直して承認を受けます | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/code-generation/memory.md > Deviations（Step 9、10、PhoneOrderMidnightTest、Step 31、32、35、36） | team.md の「失敗するテストを書くまで、プロダクションコードを書かない」「失敗を確認してから実装に進む」から外れた Step があります。記録の経路（Step 9 から 11）と全画面用の動き（Step 31、32）は、実装を先に書いたか、Red を動かしていません。0 時の区切り、使いやすさ、通しの流れの試験は、一度も失敗を見ていません。これらの試験が実装の誤りを検出できることは、「失敗する状態だったはず」という説明にしか支えがありません | 該当する試験について、実装の該当箇所を一時的に外すか比べる値を変えて、失敗することを確かめ、結果を memory.md に残します（確かめたあとは元に戻します）。順の外れは承認のときに人へ伝えます | New |
| R-03 | Minor | apps/bouquet/src/main/java/com/example/bouquet/staffui/PhoneOrderController.java > checkOrder の InvalidInput と NotOrderable の分かれ | `catalog.listListedBouquets()` を守らずに呼んでいます（選び分けの `default` も同じ）。ここで読み込みに失敗すると、BR39.6 の「入力を残して示す」にならず、共通の故障の画面に出て入力が失われます。同じ部品の受け付けと確認の故障の道は `listedOrNone` で守っています | 同じ `listedOrNone(CHECK)` を使うか、故障の道に入れて、入力を残した画面を返します。`BreakableCatalog.LIST_BROKEN` で、誤りのある確認を送る試験を足します | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/code-generation/traceability.json > NFR1.26、NFR1.27、NFR1.28、NFR7.35、NFR7.37、NFR7.38、NFR8.15、NFR11.30、NFR12.17、NFR14.12 | OK の行のうち、この 10 件は対象のファイルに要件の番号がありません。sensor はファイルがあることしか見ないため通ります。どの試験が要件を確かめるのかを、後から番号で探せません | 対象の試験の表示名か説明に番号を足します（`NFR12.17` は pom.xml の下限の設定の近くに注記するか、理由を付けて N/A にします） | New |
| R-05 | Minor | apps/bouquet/src/test/java/com/example/bouquet/bootstrap/ResetCommandTest.java > 作り直しのあとの電話の受注（NFR13.12、Q26） | NFR13.12 は「作り直したあとに、S7 で電話の注文を受け付けられ、S2 に「電話」の目印付きで載る」です。試験は画面を通さず `Ordering` で受け付けているため、作り直したあとの S7 と S2 は確かめていません | 画面を持つ土台で、作り直したあとに S7 の受け付けと S2 の目印を確かめるか、手順書の手での確かめに入れて、結果を残します | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage code-generation` | pass（gaps 0、orphans 0、invalid_targets 0） | 表は閉じています。番号のない対象は sensor では見えないため、上の Minor に書きました |
| `mvn -B -ntp -q -f apps/bouquet/pom.xml verify -Dgroups=u8 -Djacoco.skip=true "-Djacoco.argLine="`（このレビューで実行） | 終了コード 0。surefire 168 件、failsafe 32 件、失敗 0、エラー 0、飛ばし 0 | U8 の印の試験は、書き方の検査を含めて通ります。出力に残る ERROR の行は、故障を起こす試験の記録です |
| `npx gulp bouquet:verify`（このレビューでは実行していない。約 34 分かかるため、作る担当が実行した結果の XML と jacoco.csv を読んだ） | 16 時以降の surefire の XML は 1,318 件で失敗 0。jacoco.csv の行カバレッジは全体 96.21%、domain 98.41%、`PhoneOrder*` 95.25% | 報告の数と合います。下限（80%、90%）を満たします |
| `apps/bouquet/target/perf/phone-order.md`、`concurrent.md`（読んだ） | S7 の全項目が 20 回中 20 回 2 秒以内（最大 43 ms）。画面での確かめは最大 16.5 ms。同時利用は失敗 0 件、重なった受注番号 0 件 | HTTP で測った範囲では基準内です |

### Summary

構造と振る舞いに、実装を止める欠陥は見つかりませんでした。承認の前に人が見るべきものは 2 つで、受け付けから知らせが見えるまでをブラウザーで測っていないことと、TDD の順の外れ（失敗を見ていない試験がある）です。

**確かめて問題がなかったこと**

- 2 つの refactor（`SubmissionKeys`、`MonotonicClock` を shared に移す）は構造の変更だけです。時計を読む `System::nanoTime` は bootstrap から渡していて、部品の境界の試験に反しません
- submissionKey は 7 つの値と 3 つの操作で 400 になり、受注は増えません。送り直しと同時の送りでも受注は 1 件です
- channel は受け取る側が決めていて、送った値は読みません。記録の経路と花材の番号は、記録の側で形を確かめています
- S7 と C2 の欄の属性は、届け日と 7 つの入力の欄のすべてで比べています
- S2 の知らせの受注番号は `OrderNumber.parse` にそろっています。値は 1 つだけのときに読みます
- `pushState` と `replaceState` は `history.state` を保ちます。Q28 の直しは、送りが止められたときに確認を戻すだけです
- `PackagedJarIT` は、本番の jar に Breakable と Probe がないことを、読めていることの確かめ付きで見ています
- 書き直した試験は、`channel` を足して比べる中身が増えています。`LoginScreenIT` は期待の 1 つが置き換わっただけで、強さは落ちていません
- `PhoneOrderSpeedPerf` の直し（Q30）は試験の誤りの直しで、基準は変わりません
