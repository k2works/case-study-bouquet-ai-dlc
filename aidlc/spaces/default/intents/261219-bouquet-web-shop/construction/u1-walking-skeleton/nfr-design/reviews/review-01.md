## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T08:54:51Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/nfr-design/logical-components.md > 失敗の広がり、共に使うもの。および performance-design.md > 保存場所へのつなぎ、security-design.md > まとめての確定と、順番 | 「1 つの単品を長く押さえる」と、影響しないものは「見ること、ほかの単品」と書かれている。しかし同じ単品を待つ処理は、待つ間（`lock_timeout` 5 秒）ずっとつなぎ 1 本を握る。つなぎは 10 本で、空きを待つ時間も 5 秒である。同じ単品を待つ処理が 10 件たまると、つなぎがすべて塞がり、ほかの単品の更新、読み取り、`/health/ready`（2 秒で打ち切り）も 5 秒待って失敗する。保存場所は生きているのに「保存場所につながらない」の 503 になり、動いているかの確かめも DOWN になって、原因を取り違える。ログインでは Argon2id の確かめの間（100 から 500 ミリ秒）も行を押さえたままつなぎを握る。10 人の同時のログインでも同じ状態になる。NFR7.2 の試験（同じ単品に 20 件を同時）は、つなぎ 10 本より多い | 待ち合いの間につなぎが尽きないようにする。たとえば、書き込みの同時数をつなぎの本数より小さく制限する。単品の行の待ちに入る前の同時数に上限を置く。動いているかの確かめ専用に別のつなぎを持つ。待つ時間と、つなぎの本数の関係を決める。そのうえで「影響しないもの」の表を実際の動きに合わせて直す。20 件同時の試験が、つなぎ 10 本のもとでも通ることも示す | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/nfr-design/security-design.md > 要求を受けてからの順番（宛先の名前）。および traceability.json > NFR6.1 | NFR6.1 の合否は、仕組みと保存場所の両方が、この PC の中からの接続だけを受け付けることである。traceability.json は NFR6.1 を「この PC の中だけの待ち受け」として OK にしている。しかし 5 つの設計の文書には、仕組みの待ち受けを 127.0.0.1 に限る設計も、PostgreSQL の Docker の公開を 127.0.0.1 に限る設計もない。あるのは、要求の宛先の名前（`localhost` か `127.0.0.1`）の確かめと、`app.started` に待ち受けの場所を記録することだけである。宛先の名前の確かめは、名前を使った攻撃を防ぐだけで、ほかの機器からの接続は防げない。仕組みを入れ物で動かす（reliability-design.md）ため、入れ物の中の待ち受けと、外への公開の組み合わせも決まっていない。`[::1]` を許すかも書かれていない。「次の段階で決めること」には動かし方があるが、安全の要件として必要な決定が、対応表では済んだことになっている | 仕組みの待ち受けと、PostgreSQL の公開を、この PC の中だけに限る設計を security-design.md に書く（入れ物の中と外の両方）。`[::1]` の扱いを決める。待ち受けの場所を確かめるテストを書く。または traceability.json の NFR6.1 を、次の段階に残す項目として正直に直す | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/nfr-design/reliability-design.md > 失敗への備え | reliability-requirements.md の「失敗したときの動き」の 4 行のうち、「保存場所につながらない: 起動のときは 60 秒まで待つ」と「起動の設定が足りない: 起動をやめ、足りない設定の名前を示す（秘密の値は示さない）」が設計にない。保存場所の入れ物と同時に起動すると、準備ができる前に仕組みが落ちる。どれも NFR9 の対応として OK になっている | 起動のときの待ち（60 秒）と、設定が足りないときの動きを失敗の表に足す | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/nfr-design/security-design.md > 秘密の値と、保存場所の権限。および reliability-design.md > 失敗への備え | 表を変える Flyway は、表の形を変える権限の人が必要である。ふだん使う人は表の形を変えられない。起動のときにどちらの人でつなぐか、データの取り込み口を 2 つ持つのか、つなぎの 10 本にどう数えるのかが書かれていない。命令も同じ入れ物で動く。`/health/ready` が書く「確かめ専用の 1 行」にも、ふだん使う人への権限が要るが触れていない | 起動のときの移行用の接続と、通常用の接続を分けて書く。確かめ専用の表と、その権限も示す | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/nfr-design/performance-design.md > 読む時点、および security-design.md > まとめての確定 | `getForecast` は REPEATABLE READ の読み取り専用のまとまりで 4 回読むとある。一方、`runInOneTransaction` は始まっているまとまりに加わる。U5 などが大きなまとまりの中から呼ぶと、分離の水準が上がらず、F9（同じ時点の内容を見る）が破れる | 加わった場合に、分離の水準を満たせなければ断る、または今の水準で動くことを明記する | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/nfr-design/security-design.md > パスワード（強さ）、および performance-design.md > パスワードの確かめ | Argon2id を 1 回 500 ミリ秒に近づけると、4 コアで 10 人の同時のログインは 3 巡かかり、約 1.5 秒になる。NFR1.4 の 2 秒以内に余裕がない。Spring の Argon2 の実装に必要な BouncyCastle が、技術の一覧にも版の固定にも出てこない | 強さの目標を 10 人の同時のログインから逆算して決める（例 100 から 200 ミリ秒）。BouncyCastle を技術の一覧と版の固定に足す | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/nfr-design/performance-design.md > 測り方 | NFR1.5（初めの表示に受け取る全部のファイルが、圧縮後 300 KB 以下）を測る方法が測り方の表にない。対応表では OK になっている | 画面のテストで、受け取る量の合計を測ると書く | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage nfr-design | pass: true、gaps と orphans と invalid は空 | 要件 ID の対応は構造としてそろっている。ただし NFR6.1 は、対応先の文が設計の文書にない（上の Major） |

### Summary

文書同士の矛盾は、動作の記録に担当者 ID を出すことと、計算の時間の配分について、設計の中で解かれている。2 つの Major（待ち合いでつなぎが尽きる点、NFR6.1 の待ち受けの設計がない点）は、READY の基準（Major が 2 件以下）の範囲内だが、実装の前に直すべき。ほかは Minor である。
