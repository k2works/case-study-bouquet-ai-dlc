## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/functional-design/rules.md > BR39.4 | 受け付けたことを伝える知らせは、S2 が受注を読めて channel が phone のときだけ出ます。「見つからない」と「web」は決めていますが、S2 が一覧か内容を読めなかったときは決めていません。今の S2（OrdersController）は、一覧を読めないと受注の内容を読まずに故障の画面を返すので（U5 の BR32.1）、受注はできているのに受注番号も「受け付けました」もどこにも出ません。電話を受けたスタッフが受け付けられなかったと考えて入力し直すと、新しい submissionKey になるため、同じ注文が 2 件できます（AC6.1.1 の「受注番号が示され」も満たせません） | S2 の一覧か内容を読めなかったときの表示を決める。たとえば、アドレスの受注番号の形を確かめたうえで「電話の注文 A-0014 は受け付けています。一覧を読めないため内容を示せません。入力し直さないでください」を示す。functional-spec の W47 と、entities の PhoneOrderOutcome の制約にも反映する | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/functional-design/rules.md > BR39.4、entities.md > PhoneOrderOutcome の制約 | 知らせは「開き直すか、範囲や絞り込みを変えると消える」としていますが、知らせの値はアドレスに入れます（Q5）。同じアドレスを読み直すと、サーバーはもう一度同じ知らせを作ります。「開き直すと消える」を満たす仕組みが書かれていません | 知らせを示したあとに画面側でアドレスから値を除くのか、読み直しでは再び示してよいのかを決め、文を合わせる | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/functional-design/rules.md > BR39.2、BR39.3 | submissionKey の形の確かめがありません。Ordering の placeOrder は印の中身を確かめず、C2 側は StorefrontUI の SubmissionKeyCheck（32 桁の 16 進でなければ 400、欄の名前だけを記録）が断っています。StaffUI はこれを呼べないため、決まりがないと、欠けた値（空文字）がそのまま保存され、次の欠けた送りが前の受注の「送り直し」とみなされて、新しい注文ができなくなります | StaffUI も、決まった形でない submissionKey を checkOrder と placeOrder の前に断る（C2 と同じ扱い）と BR39.2 に書く。NFR Design に引き継ぐ作り方（乱数の 16 バイトを 16 進）にも、形の確かめを含める | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/functional-design/rules.md > BR38.1、BR38.5 | 「同じになること」の確かめは、例の表を受け付けに通すことだけです。欄に書き出す data-rule-* と data-message-* は、S7 と C2 で比べません。画面ではこの属性の文が先に出るため、StaffUI に写した文や決まりがずれても試験に通ります。C2 には、この属性を確かめる試験（EntryRulesTest.writesRulesOnFields）がすでにあります | S7 の欄の data-rule-* と data-message-* が、getInputRules の答えと欄ごとの誤りの文（C2 と同じ）に一致することも確かめる、と BR38.1 に足す | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/functional-design/functional-spec.md > W47 の手順 1 と 2 | 花束を選んでいないときの順序が手順に書かれていません。checkOrder は、ほかの欄に誤りがなく花束が空だと notOrderable を返します。そのまま扱うと「花束を選んでください」ではなく「この花束は、いま注文できません」になります（BR38.2 の 2 つの条件が重なります） | W47 に、StaffUI は先に花束が選ばれているか（UUID の形か）を見て、選ばれていなければ checkOrder の notOrderable より「花束を選んでください」を優先し、ほかの欄の誤りを続けて示す、と書く | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u8-phone-order/functional-design/functional-spec.md > 承認済みの文書に合わせて直したこと | 「登録」を残している承認済みの文書のうち、unit-of-work.md の U8（S2 の「電話の注文を登録する」のボタン）と、mockups.md の S2 の見本の同じボタンが、違いの表にありません | 違いの表にこの 2 か所を足す | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability（functional-design） | PASS（findings_count 0） | AC6.1.1 から AC6.1.4 の対応に抜けはありません |

### Summary

構成は実装できる形です。表の形は 6 のままで足ります（channel の列は DatabaseSchema と JdbcOrderRepository に今もあります）。StaffUI は Ordering と ProductCatalog だけを使うので、部品の境目の検査に反しません。「電話」の色は design-system-mapping の「知らせ」と一致し、必要な花材は channel を見ずに作られるため在庫推移に入ります。花材の番号を書く記録の行（done、received、conflict）は BR42.2 が覆っています。「受け付ける」への言い替え（Q2）と支払いの案内の文（Q3）に、設計上の問題はありません。主な心配は、受け付けたあとに S2 を読めないと受注ができたことが伝わらず、入力し直しで二重になることです。
