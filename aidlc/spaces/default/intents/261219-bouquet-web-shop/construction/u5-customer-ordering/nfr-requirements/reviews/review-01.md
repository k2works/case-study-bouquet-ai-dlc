## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24T00:14:20Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/nfr-requirements/reliability-requirements.md > NFR7.17, NFR7.19 と performance-requirements.md > NFR1.25 | 別の得意先 50 人が同じ最後の 1 個分の単品へ同時に確定すると、単品の押さえで 1 件ずつの順番になる。取引の中の時間の上限は 95% で 0.5 秒（NFR1.25）なので、最悪は 50 × 0.5 秒 = 25 秒になる。一方、ロックの待ちと門の待ちは 5 秒で、超えると `lock-timeout` になる。NFR7.17 は「順に行ったときと同じ件数だけが受けられる」ことを求め、NFR7.19 は `lock-timeout` が 0 件であることを求めるが、同じ単品に集中する場合にこの 2 つが満たせる時間の根拠がない。待っている確定が、門の席 8 つも占めるので、同じ時間 U3 と U4 の変更も待たされる | 同じ単品に 50 件が集中する場合を、NFR7.19 の測定の場合として分ける。その場合の取引の中の平均時間の上限（50 件が 5 秒に収まる値。目安は 0.1 秒以下）と、`lock-timeout` が出てよい件数（または 0 件を求めるならその条件）を決めて書く。門の席を、押さえを待つ確定が占めることの影響（U3、U4 の待ち）を、基準か未測定の見積もりとして明記する | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/nfr-requirements/performance-requirements.md > NFR1.27、security-requirements.md > NFR4.10、NFR5.9 | パスワードの確かめは、わざと時間をかける方法で、1 回が 1 秒前後と見積もる（未測定）。NFR1.27 は 50 人が同時にログインする場合も 95% が 2 秒以内を求めるが、1 回が CPU を 1 秒使うなら、同時 50 件は CPU の数で割った時間（例: 8 コアで約 6 秒）かかり、2 秒に収まらない。NFR5.9 の「同時に 10 回試して 5 回まで」の確かめと、確かめが接続（20 本）や門を占めないことも、同時の数との関係が書かれていない。未測定の見積もりの表は「余地が 1 秒前後」とだけ書き、同時の場合を扱っていない | 強さの設定を、1 回の確かめ時間と、同時 50 件の登録とログインの 95% が 2 秒以内に収まる条件の両方から決める、と基準に書く（例: 1 回 0.25 秒以下、または確かめを同時に行う数の上限と待ちの扱い）。確かめの間、データベースの接続と門を持たないことを、基準に足す | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/nfr-requirements/reliability-requirements.md > NFR7.18、tech-stack-decisions.md > 押さえる順 | NFR7.18 は K4 に `lockProduct` を足すことに頼るが、`contract-summary.md` の K4 にはなく、持ち主の U2 は完了している。「U5 の Code Generation が足す」とだけある | 契約の変更として、持ち主（U2）と、U2 の既存の内部の押さえ（更新だけ）との関係を、NFR の中か引き継ぎに明記する。Code Generation の前に契約を直す手順を書く | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/nfr-requirements/security-requirements.md > NFR5.10 | 「発行でログインの状態を終える」ことを、K9 に書かれていない場合は Code Generation で確かめる、としている。K9 の `issueTemporaryPassword` には「前のパスワードをすぐ使えなくする」とあるが、ログインの状態を終えることは書かれていない。確かめる相手が事業責任者とされているが、技術の確認である | 確かめる相手を、U2 の契約とコードを読む作業に直す。K9 に足す内容（`accountKind=customer` のログインの状態の終了）を、契約の変更として書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/nfr-requirements/security-requirements.md > NFR5.8、NFR3.23、NFR3.28 | Cookie の SameSite の値（Lax か Strict）、Path が書かれていない。ログイン前の画面（登録、ログイン）の合言葉の保管の仕方が書かれていない。ログアウトで、サーバー側のログインの状態を消すことと、入力に失敗して画面を出し直すときにパスワードの欄を戻さないことも、基準にない | SameSite の値と Path を決める。ログイン前の合言葉の保管（例: 別の Cookie に署名する）を書く。ログアウトでログインの状態を消すことと、失敗の画面にパスワードを入れ直さないことを、基準とテストに足す | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/nfr-requirements/security-requirements.md > NFR4.11、NFR5.9 | NFR4.11 で、操作の記録の個人情報の欄（personalContent）に入れる個人情報があり得るとしつつ、得意先の注文は操作の記録に残さない（FR16.2）とあり、何を入れるのかが読み取れない。NFR5.9 は登録のないメールアドレスの回数の数え方（締め出しが探り当ての手がかりにならないか）を書いていない | personalContent に入れるものを具体的に書くか、入れないと書く。登録のないメールアドレスも同じ回数で止める（または止めない理由）を書く | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/nfr-requirements/performance-requirements.md > NFR1.26 | 「近い日の 3 つの表示は、断りの答えから 95% が 3 秒以内」が、断りの答えを受けた後の追加の時間か、要求の始めからの合計かが分からない（合計なら 2 秒 + 3 秒の 5 秒になり得る） | 測り始めを「確定の要求を受けた時」か「断りの答えを返した時」のどちらかに決めて書く | New |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/nfr-requirements/traceability.json > rule_links | `rule_links` に出ない NFR が多い（NFR1.30、NFR2.14、NFR3.23、NFR3.25、NFR3.29、NFR3.30、NFR5.8、NFR10.18、NFR10.22、NFR11.11、NFR11.12、NFR12.6、NFR13.7、NFR14.8）。機能設計の BR30.5、BR31.6、BR31.7、BR33.4、BR34.2、BR34.4 を、リンクしている NFR もない。NFR3.20 から NFR3.22 などのリンクの BR には、BR29.6 や BR29.7 の漏れもある | 全 NFR 行に、根拠の BR か FR を 1 つ以上つなぐ。つながない BR は、NFR を要しないと分かる形で記録する | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 検証用の道具 | 実行していない（この段の定義に、実行する道具がない） | 文書とコードの読み合わせで確かめた。`ConcurrencyLimit` の存在と、K9、K4 の契約を確かめた |

### Summary

測り方と数のある基準が揃い、未測定の見積もりも明記され、押さえる順、連番、門、個人情報の扱いは機能設計と整合する。ただし、同じ単品への同時の確定の待ち時間（NFR7.17 と NFR7.19）と、パスワードの確かめの同時の負荷（NFR1.27）の 2 点は、基準が満たせる根拠を欠くので、直してほしい。直さなくても READY の条件（Major 2 件以下）には収まる。
