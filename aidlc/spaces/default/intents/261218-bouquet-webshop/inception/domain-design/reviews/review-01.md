## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-18
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/domain-design/components.md > components Catalog、Inventory、StockProjection の depends_on、Accounts の behaviour。decisions.md > ADR-006、ADR-008 | 許可の判断を各業務の部品の入口で行うとしていますが、入口の部品が操作者をどう確かめるかが決まっていません。Catalog の depends_on は空、Inventory は Catalog だけ、StockProjection に Accounts はありません。一方 ADR-006 は「画面から送られた値は使わず、必ず Accounts が確かめたものを使う」としています。画面が渡す値を信用するなら ADR と矛盾し、各部品が Accounts に確かめるなら、図と依存の一覧にない依存が隠れています。さらに ADR-006 は OperationsTools が操作者の種類を「道具」として渡すとしますが、Accounts が返す操作者は得意先かスタッフだけで、「道具」の種類はどこにもありません。道具が自分で名乗る値になり、「Accounts が確かめたものだけを信用する」という決まりの例外になります。 | 操作者の確かめ方を 1 つに決めて書く。たとえば、各業務の部品が Accounts に確かめる形にして、depends_on、dependents、図、要約の表に Catalog、Inventory、StockProjection から Accounts への依存を足す（Accounts は何も呼ばないので輪にならない）。OperationsTools の扱いも決める（「道具」の操作者を Accounts の戻り値に定義するか、道具は業務の部品を呼ぶときの許可の対象外と明記する）。ADR-006 を、決めた内容に合わせて直す。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/domain-design/components.md > Ordering、Catalog、Inventory、Accounts の behaviour（許可の記述）。decisions.md > ADR-004、ADR-006 | 部品どうしの読み取りに、誰の許可で呼ぶかが書かれていません。ADR-004 と ADR-006 は呼び出しのたびに操作者を渡し、許可がなければ既定で断るとします。すると次の呼び出しは断られます。(1) StockProjection が仕入スタッフの操作者で呼ぶ Ordering の出庫予定（Ordering の許可は受注スタッフだけ）。(2) 受注スタッフが在庫推移を開いたときの Inventory と Catalog の読み取り（AC4.4.6。Inventory の許可は書き込みだけで、読み取りは未記載）。(3) フローリストが花束の構成のために読む単品の一覧（Catalog は単品の読み取り許可を書いていない）。(4) 得意先が確定するときに、Ordering が Catalog から読む販売停止の花束の状態（「誰でも読める」のは販売中だけ。AC2.5.3 は販売停止の理由を示す）。(5) Ordering が Accounts から読む得意先の氏名・電話番号。このままだと、実装する人が許可の表を推測で作ります。 | 各部品の入口ごとに、読み取りと書き込みの許可の表を components.md に足す。部品どうしの内部の読み取り（出庫予定、日数の決まり、得意先の氏名と電話番号、花束の状態）については、誰の操作者で呼ぶか、または呼び出し元の部品を信用するかを決めて書く。FR10.1 の表と US5.2 の機能の表に、この読み取りが対応することも確かめる。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/domain-design/components.md > OperationsTools の behaviour、Assumptions & Open Questions。要件 NFR7 | 個人情報の消去が、NFR7 の「届け先の人の情報も対象に含める」を満たしません。道具が消せるのは、会員とその会員のすべての受注、または会員でない電話注文の人を注文番号で指定した場合だけです。会員が注文した受注の届け先の人が、自分の情報を消すよう求めたときの手段がありません。また、出荷日を過ぎていない「受注済」の受注があると消さない、という決まりは、要件にない補足として入っており、法的な求めへの応じ方に関わるのに、オーナーの判断を経ていません（末尾の未確定の項目には書かれています）。消す順番と、1 回でまとめて行うかも未確定です（NFR8）。 | 注文番号の指定による消去を、電話注文に限らずどの受注にも使えるようにするか、届け先の人の求めへの手段を別に決める。出荷前の受注があるときに消去を止める決まりは、オーナーに確かめてから確定する。それまでは「未確定」の見出しに残し、決まりとして断定する書き方を避ける。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/domain-design/components.md > Ordering の behaviour と Order の submissionKey。refined-mockups/interaction-spec.md（確定の通信が途切れたとき） | 二重の確定と同時の取り消しの扱いが、画面の仕様に届いていません。submissionKey を誰がいつ発行するか（確認画面を開いたときに Ordering が出すのか、画面が作るのか）と、2 回目の確定で最初の注文番号を返すこと（interaction-spec は「2 回目は最初の注文番号が出る」としています）が、Ordering の責務に書かれていません。取り消しも、状態が「受注済」のときだけ成功する条件（S-11 の「ほかの人が先に取り消した」）が書かれておらず、同時に 2 人が取り消すと、取り消した日時とスタッフが後の人で上書きされるおそれがあります。 | submissionKey の発行元と有効の範囲、重複したときの戻り値（最初の受注）を Ordering の behaviour に足す。取り消しは「状態が受注済のときだけ」と書き、すでに取り消されていれば、最初の記録を残して理由を返すと明記する。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/domain-design/components.md > 各部品の external_dependencies、External Dependencies の表 | 4 つの部品が「リレーショナルデータベース」を外部依存として挙げています。製品名は未定としていますが、種類を決めたことになります。冒頭で「使う技術は構築のステージで決める」と書いているのと、要件の制約（言語・動かす環境は後で決める）と、範囲が食い違います。ItemStock の版の番号による更新の見張りも、保存先の選び方に関わります。 | 外部依存の欄は「永続化されたデータの保存（種類は構築で決める）」のように、機能の要求として書き直すか、データベースの種類を決めるのは構築のステージと明記して、この表では種類を断定しない。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/domain-design/components.md > Ordering の responsibilities（出庫予定の集計）、StockProjection の behaviour | 出庫予定の呼び出しの範囲が書かれていません。AC4.4.5 は、最後に数えた日が昨日以前のとき、その日から今日までの出庫予定も引くとしています。つまり Ordering は、今日より前の出荷日の受注も、取り消していないものを返す必要があります。いまは「単品ごと、出荷日ごとの出庫予定を返す」とだけで、日付の範囲、取り消した受注を除くこと、FR2.5 のとおり注文したときの構成から求めることが責務に出ていません。 | Ordering の出庫予定の入口に、単品、開始日、終了日を受け取り、取り消していない受注だけを注文したときの構成から集計することを書く。開始日が今日より前になる場合があることも明記する。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage domain-design | PASS（gaps 0、orphans 0、invalid 0） | US1.1〜US5.4 の 25 件がすべて部品に対応している。ただし対応先の部品に権限の抜けがあるため、実現できることまでは保証しない（上の 2 件の Major） |
| 依存の向きの手作業での確認 | 輪なし | Catalog と Accounts は何も呼ばず、Ordering、Inventory、StockProjection、画面、道具の順に一方向。ただし操作者の確認のための Accounts への依存が、図と一覧にない（上の Major の 1 件目） |

### Summary

部品の分け方、データの持ち主、依存の向き、ADR の理由づけは、要件・ストーリー・オーナーの回答と整合しており、輪もありません。承認の前に考えるべき点は、許可の判断の仕組みです。操作者の確かめ方（隠れた依存と「道具」の扱い）と、部品どうしの読み取りの許可の表が未定で、このまま実装に入ると推測で作ることになります。ほかは個人情報の消去の範囲、二重確定と取り消しの競合、データベースの種類の書き方、出庫予定の範囲といった、軽い補足です。
