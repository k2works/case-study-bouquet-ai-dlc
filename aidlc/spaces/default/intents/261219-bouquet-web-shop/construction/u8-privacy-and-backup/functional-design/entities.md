# U8 が扱う情報

前提とした文書: `unit-of-work.md`（U8）、`unit-of-work-story-map.md`（US9.2）、`stories.md`（US9.2 の AC9.2.1 から AC9.2.6）、`components.md`（PrivacyProtection、Accounts、Ordering、OperationLog の持つ情報。ErasureRequest、ServiceState）、`contract-summary.md`（K2、K3、K8、K9 と、U5 が足した入口）、`requirements.md`（FR17.1 から FR17.4、FR16.2、NFR3、NFR4、NFR7、NFR9、NFR10、NFR14）、`decisions.md`（ADR-004、ADR-005）、U1 の `entities.md`（OperationEntry）、U5 の `entities.md`、`rules.md`、`functional-spec.md`（Customer、Order、OrderDraft、CustomerSession、注文番号の連番、U8 への引き継ぎ）、U6 の `entities.md`（変更の履歴は個人情報を持たない）、U7 の `entities.md`（shippedOn、couldNotShipOn）。確認の質問はしなかった。決めたことと根拠は `rules.md` の「決めたこと」に書いた。

U8 が新しく持つ保存する情報は、4 つある。仕組み全体の状態（ServiceState）は、業務データの保存場所に表を足す（移行が 1 つ要る）。個人情報を消す求め（ErasureRequest）、戻す途中の印（RestoreMarker）、1 日 1 回の処理の記録（DailyRunRecord）は、**控えとは別の保管場所**（ADR-005）に置き、業務データの表は足さない。控えそのもの（BackupFile）と、控えごとの一覧（BackupManifest）は、ファイルである。

すでにある情報のうち、次の 5 つの値を変える。Customer の氏名、メールアドレス、パスワードの情報、Order の個人情報の 5 つ、OperationEntry の personalContent は、個人を特定できない形（空にして、消した日時を入れる）にする。OrderDraft と CustomerSession は、消す。形は変えない。新しい列を足すのは ServiceState だけである。

保存しない見え方が 4 つある。消す前の確かめ（ErasurePreview）、消した結果（ErasureOutcome）、S9 の止まった求めの行（StalledErasureRow）、個人情報を持つ項目の一覧（PersonalInfoItem。設計の一覧で、実行時には持たない）である。

**持ち主**: ErasureRequest、RestoreMarker、DailyRunRecord、BackupFile、BackupManifest は PrivacyProtection、ServiceState は Accounts（始めることと終えることは PrivacyProtection だけに許す）が持つ。ほかの情報は、これまでの持ち主のまま、消す操作を持ち主が行う（ADR-005）。

**仮の値**: 1 回に消す受注の件数の区切り、1 日 1 回の処理の時刻、控えを取った日の数え方などは、要件にない設計者の仮置きである。`rules.md` の「未決の問い」に残している。

## 機械が読む一覧

型の書き方は `contract-summary.md` と同じである。

```yaml
entities:
  - name: ErasureRequest
    owner: PrivacyProtection
    description: 得意先から求められた、個人情報を消す処理 1 件。控えとは別の保管場所に、得意先の番号、日付、進み具合だけを残す。氏名、メールアドレス、注文番号は残さない。進み具合は書き足していき、最後に書いたものが今の進み具合である
    attributes:
      - { name: erasureRequestId, type: text, required: true, unique: true, constraints: 重ならない長い無作為の番号。連番にしない }
      - { name: customerId, type: text, required: true, references: Customer, constraints: 重ならない長い無作為の番号（Accounts が決める）。控えから戻した後に、別の人の番号と重ならない }
      - { name: requestedOn, type: date, required: true, constraints: 求めを記録した日（日本時間） }
      - { name: progress, type: "enum(checking | declined | executing | completed)", required: true, constraints: "checking は確かめ中、declined は行わなかった、executing は実行する、completed は完了。移れる先は checking から declined か executing、executing から completed だけ。declined と completed は終わり" }
      - { name: progressAt, type: datetime, required: true, constraints: 最後に進み具合を書いた日時 }
      - { name: finishedAt, type: datetime, required: false, constraints: progress が declined か completed のときだけ値がある。控えとは別の保管場所から消す日の数え始め }
    constraints:
      - 同じ customerId で、終わっていない求め（checking か executing）は 1 件だけ
      - 進み具合は、書き足すだけで、書き換えない（途中で書き損じても、前の行が残る）
      - 次の進み具合は、前の進み具合の書き込みが、保管場所に確かに残ってから、次の作業に進む（BR47.2）
      - 氏名、メールアドレス、住所、電話番号、注文番号、担当者の名前を持たない
      - declined と completed は、終えてから 31 日で消す。ただし、その日より前に取った控えが残っている間は消さない（BR47.4）
      - 業務データの表には持たない。控えに入らない

  - name: ServiceState
    owner: Accounts
    description: 仕組み全体の状態。休止中は、得意先も担当者も、ログインと、ログイン済みの人の操作をすべて断る。1 行だけ持つ。業務データの表に足す（U8 の移行）
    attributes:
      - { name: serviceStateId, type: text, required: true, unique: true, constraints: 1 行だけ。値は固定 }
      - { name: isSuspended, type: boolean, required: true, default: false }
      - { name: reason, type: "enum(restore-redo)", required: false, constraints: isSuspended が「はい」のときだけ値がある。今は戻した後の消し直しだけ }
      - { name: changedAt, type: datetime, required: true }
    constraints:
      - 休止を始めることと終えることは、PrivacyProtection だけが呼べる
      - 休止の間も、休止中であることを示す画面と、動いているかの確かめの入口は使える
      - 控えから戻すと、この表も控えの時点に戻る。そのため、戻した後に休止が始まっている必要があるときは、控えの外の印（RestoreMarker）を先に見る（BR48.2）

  - name: RestoreMarker
    owner: PrivacyProtection
    description: 控えから戻している途中であることを示す印。控えとは別の保管場所に、0 件か 1 件だけ置く。戻す手順の最初に作り、戻した後の消し直しがすべて成功してから消す。印がある間は、仕組みを起動しても、休止を終えない
    attributes:
      - { name: backupName, type: text, required: true, constraints: 戻す控えの名前 }
      - { name: startedAt, type: datetime, required: true }
      - { name: stage, type: "enum(restoring | redoing)", required: true, constraints: restoring は控えを取り込む前か途中、redoing は取り込みが終わり、消し直しの途中 }
      - { name: orderNumberFloor, type: integer, required: false, min: 0, constraints: 戻す前の注文番号の連番の値。読めたときだけ。戻した後の連番を、これより小さくしない（BR49.5） }
      - { name: safetyCopyName, type: text, required: false, constraints: 戻す前の状態を取った控えの名前。取れなかったときは空 }
      - { name: ledgerMissingAccepted, type: boolean, required: true, default: false, constraints: 求めの記録がないことを、動かす人が明示して認めたとき「はい」 }
    constraints:
      - 同時に 1 件だけ
      - 氏名、注文番号を持たない
      - stage ごとの起動のときの動きは、BR48.2 のとおり（restoring は休止の表示だけ、redoing は消し直しを行う）

  - name: DailyRunRecord
    owner: PrivacyProtection
    description: 1 日 1 回の処理の、最後に始めた日時と、段ごとの結果。控えとは別の保管場所に置く。控えから戻しても、直前の値が残る
    attributes:
      - { name: lastStartedAt, type: datetime, required: false }
      - { name: lastFinishedAt, type: datetime, required: false, constraints: すべての段が終わった日時。失敗した段があっても、終わった日時は入る }
      - { name: lastSucceededOn, type: date, required: false, constraints: すべての段が成功した最後の日（日本時間）。status と見守りの表示に使う（追い付きの判定は lastStartedAt の日で行う。BR50.1） }
      - { name: stepResults, type: "list of { step, outcome, count, reason }", required: true, constraints: "step は resume-requests、retention、purge、backup、backup-cleanup、ledger-cleanup の 6 つ（この順に行う）。outcome は succeeded、failed、skipped。count は処理した件数。reason は失敗の手がかり（個人情報を含めない）" }
      - { name: lastBackupAt, type: datetime, required: false, constraints: 最後に控えを作れた日時。status に示す }
    constraints:
      - 同時に 1 件だけ（上書きする）
      - 氏名、注文番号を持たない

  - name: BackupFile
    owner: PrivacyProtection
    description: 業務データの控え 1 つ。ファイルで、`backups/` に置く。個人情報を含む。この PC の持ち主だけが読み書きできる。1 日 1 回の処理、版を上げる前の写し、手で取った写し、戻す前の写しの 4 種類があり、30 日の決まりはどれにも同じに当てはまる
    attributes:
      - { name: backupName, type: text, required: true, unique: true, constraints: "bouquet-<日付>-<時刻>.dump。日付と時刻は日本時間" }
      - { name: kind, type: "enum(daily | upgrade | manual | before-restore)", required: true, constraints: 名前だけでは分からないので、BackupManifest に書く }
      - { name: createdAt, type: datetime, required: true }
      - { name: checksum, type: text, required: true, constraints: 作った直後に数え、戻すときに確かめる }
    constraints:
      - 作った日から 30 日たったものは消す（BR49.2）。消せなかったものは残し、知らせる
      - 読めることを確かめてから、成功とする（BR49.1）
      - 業務データだけを入れる。写真、求めの記録、印を入れない
      - この PC の外へ写したものは、仕組みは消せない。写した人が、30 日で消す（BR49.2）

  - name: BackupManifest
    owner: PrivacyProtection
    description: 控え 1 つにつき 1 つの小さなファイル。控えと同じ場所に置き、控えと同じ時点の件数と本数を持つ。戻した後に、元と一致するかを確かめる元になる（NFR9）。個人情報を持たない
    attributes:
      - { name: backupName, type: text, required: true, references: BackupFile }
      - { name: kind, type: "enum(daily | upgrade | manual | before-restore)", required: true }
      - { name: createdAt, type: datetime, required: true }
      - { name: appVersion, type: text, required: true, constraints: 作ったときの版の名前 }
      - { name: schemaVersion, type: integer, required: true, min: 1, constraints: 作ったときの表の変更の番号。今の版より新しい控えは、戻さない（BR49.3） }
      - { name: orderCount, type: integer, required: true, min: 0, constraints: 受注の件数（確認用の受注を含む） }
      - { name: stockLotCount, type: integer, required: true, min: 0, constraints: 入荷分の件数 }
      - { name: stockRemainingTotal, type: integer, required: true, min: 0, constraints: 入荷分の残りの本数の合計 }
      - { name: purchaseOrderCount, type: integer, required: true, min: 0, constraints: 発注の件数 }
      - { name: purchaseQuantityTotal, type: integer, required: true, min: 0, constraints: 発注した本数の合計 }
      - { name: checksum, type: text, required: true, references: BackupFile }
    constraints:
      - 件数と本数は、控えを取ったのと同じ一時点の値で数える。後から数え直して書かない（取っている間の変更が混ざらないようにする）
      - 控えと一緒に消す

  - name: Customer
    owner: Accounts
    description: U5 の得意先。U8 は、求めを受けたとき、停止し、個人を特定できない形にする。形は変えない
    attributes:
      - { name: isActive, type: boolean, required: true, constraints: 求めの確かめの間は「いいえ」。行わなかったときは「はい」に戻す。消した後は「いいえ」のまま }
      - { name: name, type: text, required: false, constraints: 消した後はない }
      - { name: email, type: text, required: false, constraints: 消した後はない。その後、同じメールアドレスで別の得意先が新しく登録できる }
      - { name: passwordInfo, type: text, required: false, constraints: 消した後はない。ログインできない }
      - { name: anonymizedAt, type: datetime, required: false, constraints: 消した日時。何度消しても最初の日時のまま }
      - { name: version, type: integer, required: true, constraints: 停止、停止の解除、消去のたびに 1 進める（U5 の BR 29.7 のとおり） }
    constraints:
      - 消した得意先を、使える状態に戻す操作はない（求めの取り消しも、消した後の復元も作らない）
      - customerId は消さない（受注と操作の記録が、番号だけで指している）

  - name: Order
    owner: Ordering
    description: U5 の受注。U8 は、個人情報の 5 つだけを個人を特定できない形にする。ほかの項目と、版は変えない
    attributes:
      - { name: recipientName, type: text, required: false, constraints: 消した後はない }
      - { name: recipientAddress, type: text, required: false, constraints: 消した後はない }
      - { name: recipientPhone, type: text, required: false, constraints: 消した後はない }
      - { name: senderName, type: text, required: false, constraints: 消した後はない }
      - { name: message, type: text, required: false, constraints: 消した後はない }
      - { name: anonymizedAt, type: datetime, required: false, constraints: 消した日時。何度消しても最初の日時のまま }
    constraints:
      - 消すのは、期限が過ぎたもの（BR45.1）か、求めを受けた得意先のもの（BR46.3）だけ
      - 消した後も、注文番号、得意先の番号、商品の写し、価格、材料の写し、届け日、出荷日、状態、出荷済みにした日、出荷できずにした日、版は残る（FR17.3）
      - 状態も版も変えない。U8 は状態を移さない
      - 消した後に、同じ受注の個人情報を入れる操作はない

  - name: OperationEntry
    owner: OperationLog
    description: U1 の操作の記録。U8 は、personalContent だけを消す。足す、見るの外の操作は、個人情報を消すことのほかに作らない
    attributes:
      - { name: personalContent, type: text, required: false, constraints: 消した後はない }
      - { name: anonymizedAt, type: datetime, required: false, constraints: personalContent を消した日時。何度消しても最初の日時のまま。personalContent がもともと空の記録には入れない }
    constraints:
      - 消す対象は、orderNumber が選ばれた受注の番号に当たる記録と、customerId が求めを受けた得意先に当たる記録（BR46.3、BR45.2）
      - content、日時、担当者、種類、対象は変えない（個人情報を入れない決めのため）
      - 消した記録は、S11 で「個人情報は消されています。」と示す（U2 の決め）

  - name: OrderDraft
    owner: Ordering
    description: U5 の注文の入力の途中の内容。個人情報を含む。U8 は、求めを受けた得意先の分を消し、期限切れの分を 1 日 1 回消す
    constraints:
      - 入口 deleteDraftOfCustomer と purgeExpiredDrafts は U5 が作る。U8 は呼ぶだけ
      - 求めを受けた得意先の分は、Customer を消す取引と同じ取引の中で消す（BR46.3）

  - name: CustomerSession
    owner: Accounts
    description: U5 の得意先のログインの状態。U8 は、停止のとき、その得意先の分をすべて終える。戻した後は、すべての得意先と担当者の分を終える
    constraints:
      - 停止と消去で、その得意先の状態はすべて終わる（U5 の決め）
      - 控えから戻したときは、控えの時点の状態が戻るので、すべて終えてから使い始める（BR48.3）

  - name: ErasurePreview
    owner: PrivacyProtection
    description: 保存しない。S9 の「個人情報を消す」の小窓の中身。読み取りだけで、何も変えない。確定の判断には使わない（確定は、実行の中で、確かめをやり直す）
    attributes:
      - { name: customerId, type: text, required: true }
      - { name: orderCount, type: integer, required: true, min: 0, constraints: 個人情報を消す対象の、過去の受注の件数（状態を問わない） }
      - { name: unshippedOrderNumbers, type: "list of { orderNumber, status }", required: true, constraints: 出荷前（受付済みと結束済み）の受注。1 件でもあれば、小窓は実行を出さない }
      - { name: inProgress, type: "enum(none | checking | executing)", required: true, constraints: 終わっていない求めがあるか }
      - { name: alreadyErased, type: boolean, required: true, constraints: すでに消してあるか }

  - name: ErasureOutcome
    owner: PrivacyProtection
    description: 保存しない。消す操作の結果。画面に示す
    attributes:
      - { name: result, type: "enum(completed | declined | already-erased | in-progress | interrupted)", required: true, constraints: "completed は消した、declined は出荷前の受注があるため行わなかった、already-erased はすでに消してあった、in-progress は別の人の求めが進んでいる、interrupted は途中で止まった（求めは残り、得意先は終わるまでログインできない）" }
      - { name: unshippedOrderNumbers, type: "list of { orderNumber, status }", required: false, constraints: declined のときだけ }
      - { name: erasedOrderCount, type: integer, required: false, min: 0, constraints: completed のときだけ }

  - name: StalledErasureRow
    owner: PrivacyProtection
    description: 保存しない。S9 の上に示す、途中で止まっている求めの 1 行
    attributes:
      - { name: customerId, type: text, required: true }
      - { name: requestedOn, type: date, required: true }
      - { name: progress, type: "enum(checking | executing)", required: true }
    constraints:
      - 氏名を示さない（得意先の番号と、求めた日だけ。氏名は、この得意先を開いたときに、まだ消えていなければ示す）

  - name: PersonalInfoItem
    owner: PrivacyProtection
    description: 設計の一覧。個人情報を持つ項目と、消す持ち主、消す契機を並べる。実行時には持たない。この一覧のすべての項目が、期限と求めのそれぞれで消えることを、自動のテストで確かめる（ADR-005 の手当て。BR52.1）
```

## 個人情報を持つ項目の一覧

ADR-005 の手当てとして、機能の設計で作る一覧である。ここにない場所に個人情報が入ったときは、先にこの一覧に足して、消すことと、消えることのテストを足す。

| # | 項目 | 持ち主 | 期限（出荷から 1 年と 1 日など）で消す | 求めで消す | 消す入口 |
|---|---|---|---|---|---|
| 1 | Customer の name、email、passwordInfo | Accounts | 消さない（期限の対象は受注と操作の記録。得意先の登録は、本人が求めたときだけ消す） | 消す | K9 の anonymizeCustomer |
| 2 | Order の recipientName、recipientAddress、recipientPhone、senderName、message | Ordering | 消す | 消す | K8 の anonymizeOrders |
| 3 | OperationEntry の personalContent | OperationLog | 消す（#2 で返った注文番号で選ぶ） | 消す（注文番号と得意先の番号で選ぶ） | K3 の anonymizeEntries |
| 4 | OrderDraft の recipientName、recipientAddress、recipientPhone、senderName、message | Ordering | 24 時間で消える。1 日 1 回も消す | 消す | U5 の deleteDraftOfCustomer、purgeExpiredDrafts |
| 5 | CustomerSession（誰のログインか） | Accounts | 60 分で切れる。1 日 1 回も消す | 終える | K9 の suspendCustomer、U5 の purgeExpiredSessions |
| 6 | 控え（業務データの写し）の中のすべて | PrivacyProtection | 30 日で消す。戻したときに、#2 と #3 をもう一度消す | 30 日で消す。戻したときに、#1 から #4 をもう一度消す | 控えを消す命令、戻した後の消し直し |
| 7 | 動作の記録（アプリのログ）、要求の記録 | （各部品） | 個人情報を出さない（NFR4）。消す対象ではない | 同じ | 自動のテスト（PrivacyLogTest） |
| 8 | 求めの記録 | PrivacyProtection | 持たない（氏名を残さない） | 持たない | なし |

担当者（StaffMember）の氏名は、社内の人の情報であり、FR17 の対象（得意先と届け先）に含まれない。店の連絡先は、個人の情報ではない。したがって、一覧に入れない。変更の履歴（DeliveryDateChange）は、日と担当者と日時だけで、個人情報を持たないので、消さない（U6 の決め）。

## 見方

| 情報 | 持ち主 | 保存 | U8 の役割 |
|---|---|---|---|
| ErasureRequest（個人情報を消す求め） | PrivacyProtection | する（控えとは別の保管場所） | 作る。進み具合を書き足す。31 日で消す |
| ServiceState（仕組み全体の状態） | Accounts | する（業務データの新しい表。移行 1 つ） | 休止を始める、終える |
| RestoreMarker（戻す途中の印） | PrivacyProtection | する（控えとは別の保管場所） | 戻す手順が作り、消し直しが成功したら消す |
| DailyRunRecord（1 日 1 回の処理の記録） | PrivacyProtection | する（控えとは別の保管場所） | 段ごとの結果を残す |
| BackupFile、BackupManifest（控え、控えの一覧） | PrivacyProtection | する（ファイル） | 作る、30 日で消す、戻す |
| Customer（得意先） | Accounts | する（U5 の表） | 停止、停止の解除、個人を特定できない形にする |
| Order（受注） | Ordering | する（U5 の表） | 個人情報の 5 つを個人を特定できない形にする |
| OperationEntry（操作の記録） | OperationLog | する（U1 の表） | personalContent を個人を特定できない形にする。U8 自身の記録を足す |
| OrderDraft、CustomerSession | Ordering、Accounts | する（U5 の表） | 消す、終える |
| ErasurePreview、ErasureOutcome、StalledErasureRow、PersonalInfoItem | PrivacyProtection | しない | S9 の表示、設計の一覧 |

## 情報の関係

```mermaid
erDiagram
    Customer ||--o{ Order : "得意先の番号だけで指す"
    Customer ||--o| OrderDraft : "入力の途中（消す）"
    Customer ||--o{ CustomerSession : "ログインの状態（終える）"
    Customer ||--o{ ErasureRequest : "番号だけで指す（別の保管場所）"
    Order ||--o{ OperationEntry : "注文番号で指す"
    Customer ||--o{ OperationEntry : "得意先の番号で指す"
    BackupFile ||--|| BackupManifest : "控え 1 つに 1 つ"
    RestoreMarker ||--o| BackupFile : "戻している控え"
```
<!-- Text fallback: 得意先は、受注、入力の途中の下書き、ログインの状態、操作の記録を、得意先の番号で指される。個人情報を消す求めは、別の保管場所に、得意先の番号だけで指す。受注は注文番号で操作の記録に指される。控えは 1 つにつき一覧が 1 つあり、戻している途中の印は、戻している控えを指す。 -->
