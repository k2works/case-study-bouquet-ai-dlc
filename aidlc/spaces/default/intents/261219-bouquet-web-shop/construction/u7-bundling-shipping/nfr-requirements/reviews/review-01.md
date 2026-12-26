## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-requirements/performance-requirements.md > NFR1.39、NFR1.40、NFR1.41 と「未測定の見積もり」の表 | 結束の取引の時間の目標が、自分の見積もりと食い違っている。(1) NFR1.40 は 200 件で「95% が 2 秒以内、取引は 95% が 1.5 秒以内」を合否の基準にしながら、同じ行で「1 件 0.01〜0.03 秒なら 200 件は 2〜6 秒になりうる」「満たせない見込みを持つ」と書く。取引 1.5 秒を満たすには 1 件 0.0075 秒以下が要るが、見積もりの下限 0.01 秒でも超える。(2) NFR1.39 の 20 件は、見積もりの根拠が「0.25〜0.65 秒」なのに、基準は平均 0.3 秒以内。見積もりの上側で平均を超える。(3) 1 回の結束は、選んだ件数に関係なく、出荷日が今日の全受注の割り当て直しと単品最大 100 種の押さえを含む（BR40.4）。見積もりは 1 件あたりの更新だけで、この固定の費用がない。(4) NFR1.41 は、結束が単品の押さえを最大 1.5 秒持つ間も、U5 の確定と U6 の変更が 95% で 2 秒以内とする。確定は押さえの待ち（最大 1.5 秒）に自分の処理（NFR1.25 は平均が小さい）が足されるので、この 2 つの数字から導けない。さらに、上限 200 件は、出荷日が今日の受付済みに限る結束では、規模の目安（1 日 100 件）の 2 倍で、実際には届きにくい。測るデータの前提と合っていない | 目標を、見積もりから導ける形に直す。固定の費用（全受注の割り当て直し、単品の押さえ 10〜100 種、索引の追加で増える書き込み）を見積もりに足す。NFR1.39 は平均の数を見積もりの上限と合わせる。NFR1.40 は「満たせない見込み」を合否の基準にせず、測って決めるまでの仮の上限を先に置く（例: 100 件）。NFR1.41 は、結束の取引の長さの上限（NFR1.39）から、確定と変更の遅れの上限を式で出して書く。200 件の測りは、1 日 100 件の規模でも作れるデータにする | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-requirements/reliability-requirements.md > NFR7.36、performance-requirements.md > NFR1.38、NFR1.46 | 接続予算の「U7 の追加は 0 本、最悪 17 本のまま、3 本が残る」が、導かれていない断言になっている。(1) 結束指示の表示は、NFR1.38 では「門の席を使わず」と書きながら、同じセルで「暦の門（6 席、待ち 3 秒）を共有する」と書く。どちらかが曖昧。共有するなら、得意先 50 人の暦の読み取りと席を取り合い、100 件の受注と入荷分を読む重い読み取りが暦の席を長く持ちうる。得意先の暦が NFR1.30 の目標を保つ基準が、U7 側に置かれていない。(2) 出荷の区切り、月ごとの件数、S2 の読み込みは、門を通らず 1 本ずつ接続を持つ。社内 10 人が同時に使えば、書き込みの 8 本（確定 6 席と共通の 2 席の数え方）、暦 6 本に、門を通らない社内の読み取りが最大 8 本足され、20 本を超えうる（U5 の 17 本の内訳は U7 の成果物に書かれていない）。接続の待ちが 5 秒で収まる、という基準しかない。(3) 暦の門が満席のとき、社内の指示の表示に何を返すか（待つ、断る）が書かれていない | U5 の 17 本の内訳（書き込み、暦、読み取り）を U7 の成果物に写し、U7 の社内の読み取りが最大何本足されるかを、同時 10 人の前提で数えて書く。指示の表示が暦の門を使うのか使わないのかを 1 つに決める。使うなら、得意先の暦の目標（NFR1.30）を保つ基準と、満席時の応答（待ち 3 秒の後の扱い）を足す。足りないなら、社内の読み取り用の上限を NFR Design で置く、と書く | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-requirements/reliability-requirements.md > NFR7.35、NFR7.40 | 共通の門の「残り 2 席」の取り合いに、数の見積もりがない。1 日の結束は数十回、取引は 0.3〜1.5 秒、U3、U4、U6 の変更は数十件、という文章だけで、到着の頻度と席を持つ時間から待ちの長さを出していない。基準は「`lock-timeout` が 0 件」で、操作の頻度（5 分間に何回）も未定。また、確定専用の門を 6 席使うとき共通の門の 8 席のうち 6 席を確定が占めるのか、別の枠なのか、U7 側からは読み取れない | 5 分の測りに操作の頻度（結束、出荷できず、U3、U4、U6 の変更の回数）を書く。「残り 2 席」が、共通の門の 8 席のうち確定専用の門が使う 6 席を引いた数であることを、U5 の定義を引いて 1 行で書く | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-requirements/performance-requirements.md、reliability-requirements.md、security-requirements.md、scalability-requirements.md、observability-requirements.md > U5 と U6 の NFR を引く箇所（約 25 か所。`NFR 1.25`、`NFR 7.18`、`NFR 3.22`、`NFR 2.15`、`NFR 9.11` など） | U5 と U6 の成果物の ID は空白なし（`NFR1.25`、`NFR7.18`）で定義されているのに、U7 は空白入り（`NFR 1.25`）で引いている。U7 自身の ID（`NFR1.38` など）は空白なし。機械で ID を突き合わせると、上流の引用が 1 件も解決しない | 引用をすべて空白なしの形（`NFR1.25`）にそろえる。U1〜U6 の範囲を示す「NFR 1.1 から NFR 1.37」も同様 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-requirements/traceability.json > rule_links | 規則との対応が、本文の根拠と一部ずれている。NFR1.43 は BR42.1 に結ばれるが、本文の「もと」は BR42.2 だけ。NFR3.41（要求の項目名の扱い）が BR40.2（入荷分の割り当て）と BR42.3 に結ばれるが、本文は BR40.3、BR40.4、BR42.2 を使う項目を扱う。`rules_without_nfr` は空で、BR40.1〜BR44.3 の 15 規則はすべて何かに結ばれており、この点は正しい | NFR3.41 の対応を BR40.4、BR41.1、BR42.2、BR42.3 などに直し、NFR1.43 の「もと」に BR42.1 を足すか、対応から外す | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-requirements/scalability-requirements.md > NFR2.25、reliability-requirements.md > NFR14.10 | 在庫の増減の表（結束のたびに 1 受注 10 行ほど書く表）に部分索引を足す費用が、NFR1.39 の書き込みの見積もりに入っていない。また、約 365,000 行の表への索引の作成が、上げる変更の間、書き込みを止めうる（ローカル 1 台の想定なら許容できるが、書かれていない）。戻しの確かめに、索引を落とした後の `check-orders` の速さ（NFR7.37）は含まれない | 索引の書き込み費用を NFR1.39 の見積もりの仮定に 1 行足す。上げる変更の間は書き込みを止めてよい、と運用の前提に書く | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-requirements/security-requirements.md > NFR3.38、NFR4.14 | 出荷の区切りは、最大 100 件の届け先の氏名、住所、電話番号を社内の担当者の誰にでも一覧で示すが、誰がいつ見たかの記録（読み取りの操作の記録）がなく、役割の制限もない（仮置きとして書かれている）。個人情報を記録に出さない点（NFR4.14）と、ブラウザに残さない点（NFR3.42）は十分。公開の条件の見直しにも「印刷や書き出し」だけで、閲覧の記録は挙がっていない | 公開の前に見直すことに、個人情報の閲覧の記録を足す（最初の版は作らなくてよい） | New |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/nfr-requirements/reliability-requirements.md > NFR7.31、NFR9.13 | 「全部かゼロ」の確かめが、段ごとの失敗の差し込み方（どの仕組みで失敗させるか）を書いていない。5 つの状態（入荷分、在庫の増減、使用予定、受注の状態、記録）の「変更の前と同じ」も、比べ方（取引の前後の全行の比較か）が未定。コミットの直前の失敗と接続切れの場合も含むかが読み取れない | 失敗の差し込み点（取引の中のフック、制約違反、接続の切断）と、前後の比べ方（行の一致）を 1 行で書く | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 手作業の突き合わせ（番号の続き） | PASS | NFR1.38、2.23、3.38、4.14、5.12、6.7、7.31、8.9、9.13、10.29、11.15、12.8、13.9、14.10、15.8 は、U6 の最後の番号（1.37、2.22、7.30 など）の続きで、重複なし |
| 手作業の突き合わせ（traceability.json） | PASS（軽微なずれあり） | NFR1〜NFR15 の 15 群すべてが対応先を持ち、BR40.1〜BR44.3 の 15 規則はすべて何かに結ばれる。NFR3.41 と NFR1.43 の対応の根拠が本文とずれる（Minor） |
| 手作業の突き合わせ（上流 NFR の引用） | FAIL（Minor） | U5 と U6 の ID は空白なしで定義され、U7 は空白入りで引くため、機械では解決しない |

### Summary

結束の取引の時間（NFR1.39 から NFR1.41）と接続予算の「追加 0 本」（NFR7.36）が、自分の見積もりや内訳から導けておらず、この 2 点が Major だが、どちらも数字の整え方の問題で設計の方向は崩れていない。Major は 2 件以内で、Critical はないため READY とするが、Code Generation の前に Major の 2 件と上流の引用の表記を直すこと。
