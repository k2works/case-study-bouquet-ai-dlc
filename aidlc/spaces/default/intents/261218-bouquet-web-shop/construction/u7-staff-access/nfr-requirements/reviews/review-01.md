## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/nfr-requirements/security-requirements.md > NFR5.7（と performance-requirements.md > NFR1.21、「U1 から U6 の速さの試験を流して確かめます」） | 5 回で止める決まりが入ると、この測り方は成り立ちません。同じ名前で 20 回測ると、6 回目から `suspended` になり、`rejected` の時間は取れません。今の `ConcurrentUsePerf.hidesWhetherLoginNameExists`（U1 の NFR5.4）は、`hanako` と `nobody` でそれぞれ 5 回の数えない回と 20 回を送り、毎回「ログイン名かパスワードが違います」を確かめるので、U7 のあとは失敗します。U1 の NFR1.2（合わないときも含めて 20 回）も同じです。起動した jar では、時刻を進めて戻すこともできません | 1 つの名前で数えるのは 5 回までになる前提で、測り方を決めてください。例：登録のない名前は回ごとに変え、登録のある名前と利用を止めた人は、必要な数のスタッフを先に登録して順に使う。U1 の NFR5.4 と NFR1.2 の試験も、同じ形に直すと書いてください | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/nfr-requirements/tech-stack-decisions.md > TSD-14（と reliability-requirements.md > 時刻を進める試験） | 画面の試験（`*IT`）は、`RunningApp` が本番と同じ jar を別のプロセスとして `java -jar` で起動します。試験のコードから、その中の `JapanClock` のもとの時計は差し替えられません。「進める入り口は試験のときだけ組み込み、ふだんのアプリには入れない」をどう作るかがないと、NFR1.23、NFR1.24、NFR8.13 の確かめを書けません。作る人が jar に時刻を進める口を足すおそれもあります | 方法を 1 つ決めてください。例：時刻を進める画面の試験は、`EntryTestApp` と同じようにアプリを試験の中で起動し（`@SpringBootTest` で `JapanClock` を差し替え）、そこに Playwright をつなぐ。速さを測る NFR1.23 と NFR1.24 を、その起動の形で測ってよいかも書いてください | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/nfr-requirements/scalability-requirements.md > NFR2.20（と nfr-requirements-questions.md > Q2、tech-stack-decisions.md > TSD-13） | 「上限に届くほど試せる人は PC を使える人だけなので、守りは弱くならない」は理由になりません。アプリは PC の中からしか受け付けないので、ログインを試す人は、もともと全員が PC を使える人です。上限を超えると、止めている名前（いちばん古いもの）も捨てられ、15 分たつ前にまた試せます | 上限に届いたときは、止めている名前（数が 5）を捨てない順にするか、この抜け道を受け入れる理由を書き直してください | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/nfr-requirements/security-requirements.md > NFR8.13 | 終わる時刻の確かめに答えがないとき（アプリを止めたあと、故障、通信の待ちすぎ）の基準がありません。機能の設計の BR34.8 も、この場合を決めていません。決めないと、得意先の連絡先がだれもいない画面に残ります | 答えがないときの動き（画面の内容を消して文を示す、など）を決めて、確かめ方を足してください | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/nfr-requirements/reliability-requirements.md > 使いやすさ | BR34.5（Q18）と「続けて使う」の延長を確かめる要件がありません。画面の入れ替えや写真の受け取りのあとに画面の時計が数え直すこと、「続けて使う」のあとに受け取る側の終わる時刻が実際に延びることが、どの NFR にもありません | 一部の入れ替え、画面の入れ替え、写真の受け取り、「続けて使う」のそれぞれで、もとの終わる時刻を過ぎても窓が出ず、使い続けられることを確かめる要件を足してください | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/nfr-requirements/observability-requirements.md > NFR11.25 と NFR11.26 | `checkExpiry` の `ended` には、利用を止めた人の状態を消した場合も含まれます（Q23）。そのため `op=checkExpiry kind=ended` の行が残り、NFR11.26 の「利用を止めた人の要求のあとに、記録の行が増えていない」と食い違います | 利用を止めた人の場合は `checkExpiry` でも行を残さないか、残してよい理由を書いて NFR11.26 の確かめ方を直してください | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage nfr-requirements` | pass: true、findings_count 0 | NFR1 から NFR14 の対応に抜けはありません。NFR4 と NFR6 の N/A の理由も、機能の設計と合っています |

### Summary

目標はおおむね数値で決まっていて、BR33 と BR34 の主な決まりを受けています。秒で比べても、境目の形（終わりを含まない）は崩れません。ただし、切り捨てにより、実際の 15 分と 30 分は最大 1 秒近く短くなります。Critical はなく Major は 2 件なので READY です。この 2 件（5 回で止める決まりと時間の測り方の食い違い、起動した jar の時刻の進め方）は、コードの計画の前に決めることをおすすめします。
