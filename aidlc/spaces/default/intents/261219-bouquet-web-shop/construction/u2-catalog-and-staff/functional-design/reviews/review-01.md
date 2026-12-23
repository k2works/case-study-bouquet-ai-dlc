## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-20T00:56:44Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/functional-design/functional-spec.md > 取り決めに足す項目（K3、K9、K11 の表）と「取り決めとの対応」 | U2 は K3 `searchEntries` の `actorKind`、K9 `issueTemporaryPassword` の `version` と断り 2 種、K11 `registerOperationKind` を足すと決め、U5 には「version を渡す」と指示し、後の単位には「種類と名前を足す」と求めている。しかし `contract-summary.md` には、この 3 つのどれも入っていない（`searchEntries` の入力は `staffId` と `operationKind` まで、K9 に `version` なし、K11 に `registerOperationKind` なし）。U3 から U8 は共有の取り決めだけを見て設計するため、U2 の文書にしかない約束には気づけない。 | `contract-summary.md` の K3、K9、K11 に、この 3 つの追加を `added_by: U2` として書く。U5 が `version` を渡すことと、後の単位が `registerOperationKind` で自分の種類を足すことも、そこに書く。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/functional-design/entities.md > StaffMember.version の constraints、および functional-spec.md > 「U1 が作った呼び出しのうち、U2 で動きが変わるもの」の表 | `version` は「仮のパスワード」と「本人がパスワードを決めること」で 1 増えると定めている。ところが U1 の文書には、担当者の `version` を増やす決まりがない（U1 の BR1.5 は仕入先、単品、商品の分だけで、F2 の手順 3 と `changePassword` にも `version` の記述がない）。変更の表に並ぶのは、F1 と F2 の `updatedBy`、`updatedAt` だけである。このままだと、U1 の F2（この PC の命令による出し直し）や本人のパスワード決定が `version` を進めず、BR11.7 の「2 回届いた送信を断る」と BR11.3 の競合検知が、その経路で働かない。U1 のコードに入る変更も、U1 のテストを通したままにする対象にも挙がらない。 | 変更の表に、U1 の F1、F2、`changePassword` が担当者の `version` を 1 増やすことを足す。F1 は作成時の初期値のままでよいことも書く。あわせて U1 のテストを通したままにする範囲に含める。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/functional-design/functional-spec.md > F21、S11 の担当者の選択肢と「担当者の今の氏名」（rules.md BR12.4） | `searchEntries` は `staffId` と新しい `actorKind` を両方受けるが、同時に指定したときの意味が書かれていない。また「担当者の今の氏名」を示す元は Accounts だが、OperationLog の出力にはそれがなく、どの部品が結び付けるかが書かれていない。 | `actorKind` と `staffId` の組み合わせ（排他にするか）を決める。氏名の結び付けは StaffWeb が Accounts から読んで行う、と書く。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/functional-design/rules.md > BR8.1 | 「version が同じで、すでにその状態である THEN 何も変えない」は成り立たない。状態が変われば version も増えるため、version が同じなら状態も同じではない。version が違うときは、すでに停止済みでも changed-by-other になり、利用者には余計な知らせになる。 | 「すでにその状態」の分岐を消すか、version が違っても目的の状態になっていれば成功として返す、のどちらかに決める。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/functional-design/rules.md > BR9.5 対象 2 | 「情報がなく、置いてから 31 日以上たった中身」は、置いた時刻を保管場所が返せることが前提だが、保管場所の形は基盤の設計に回されている。情報のない中身は時刻をほかに持たない。 | 基盤の設計に渡す条件として、「保管場所が中身ごとに置いた時刻を返せること」を決めていないことの表に書く。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/functional-design/rules.md > BR12.2 | 「保存する場所でも、この仕組みが記録を変える許しを持たない」は、後の単位の K3 `anonymizeEntries`（personalContent の消去）と読み分けがつかない。「この仕組み」が何を指すか曖昧である。 | 「U2 の探して見る入口の接続は読み取りだけを持つ」と、範囲を言い直す。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage functional-design --output-path .../u2-catalog-and-staff/functional-design/traceability.json | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | 25 の AC が、すべて OK か N/A（受け持ちの単位つき）で対応している。AC1.6.3 の「未登録の知らせ」は、`unit-of-work.md` の U5 の分（S2 への知らせ）と一致する。 |

### Summary

U2 の設計は、部品の向き（Catalog は StockPlanning を呼ばない）、停止と削除の競合、最後の管理者、写真の置く順と掃除、仮のパスワードの 1 回表示まで、実装者が迷わず作れる形になっている。物語と受け入れ条件の対応も途切れていない。大きな指摘は 2 つで、共有の取り決めへの追加が U2 の文書にしかなく他の単位に伝わらないこと、担当者の `version` を増やす U1 側の変更が変更の表から漏れていることである。どちらも文書の追記で直り、設計の作り直しは要らないため、READY とする。
