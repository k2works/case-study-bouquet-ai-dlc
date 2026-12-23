# U4 が扱う情報

前提とした文書: `unit-of-work.md`（U4）、`unit-of-work-story-map.md`、`components.md`（情報の持ち主）、`contract-summary.md`（K5、K6、K10）、`requirements.md`（FR5、FR6、FR11、FR4.8）、`functional-design-questions.md`（Q1 から Q5 の回答は、すべて A）、Unit ①、②、③ の `entities.md`。

U4 が新しく持つ保存する情報は、発注（PurchaseOrder）だけである。入荷分（StockLot）と在庫の増減（StockChange）は、Unit ① が作った形のまま、入荷のときに U1 の入口（K5 の receiveLot）を通して作る。入荷予定（PlannedArrival）も Unit ① の形のまま、発注の記録、日付の変更、取り消し、入荷のたびに、置き換えるか外す。

保存しない見え方が 4 つある。発注の初めの値（PurchaseDraft）、発注の前の余りと廃棄の見込み（PurchasePreview、US4.7）、入荷予定日を変えたときの影響（ArrivalChangePreview）、取り消したときの影響（CancelPreview）である。

**仮の値**: 本数の上限 100000 本（BR21.9）は、要件にも Q1 から Q5 の回答にもない、設計者が置いた仮の値である。確認の質問として、事業責任者か仕入担当に確かめる（確かめるまでは仮の値のまま、実装は 1 か所の定数で持つ）。入荷予定日の上限（今日 + 90 日）は、K5 と K6 が 90 日分だけ読むことから決めた（BR21.4）。

## 機械が読む一覧

型の書き方は `contract-summary.md` と同じである。

```yaml
entities:
  - name: PurchaseOrder
    owner: Purchasing
    description: 発注 1 件。単品ごとに 1 件。記録しても仕入先には送らない（人が連絡する）。入荷は 1 回だけで、分けて入荷しない
    attributes:
      - { name: purchaseNumber, type: text, required: true, unique: true, constraints: 仕組みが決める。「P」と 6 桁の連番。取り消しても、ほかの発注には使わない }
      - { name: itemCode, type: code, required: true, references: Item, constraints: 記録した後は変えられない }
      - { name: supplierId, type: text, required: true, references: Supplier, constraints: 記録したときの単品の仕入先 }
      - { name: supplierName, type: text, required: true, constraints: 記録したときの仕入先の名前の控え。後から基本情報が変わっても変えない（Q5 の A） }
      - { name: supplierContact, type: text, required: true, constraints: 記録したときの仕入先の連絡先の控え。同じく変えない（Q5 の A） }
      - { name: purchaseUnit, type: integer, required: true, min: 1, constraints: 記録したときの購入単位数の控え。同じく変えない（Q5 の A） }
      - { name: requiredQuantity, type: integer, required: true, min: 1, max: 100000, constraints: 人が入れた必要な本数。上限 100000 は仮の値（BR21.9）。さらに、purchaseUnit の倍数のうち 100000 以下で最大のものを超えられない }
      - { name: orderedQuantity, type: integer, required: true, min: 1, max: 100000, constraints: purchaseUnit の倍数で、requiredQuantity 以上でいちばん小さい倍数以上。上限 100000 は仮の値（BR21.9） }
      - { name: orderedDate, type: date, required: true, constraints: 記録した日（日本時間）。選べない }
      - { name: expectedArrivalDate, type: date, required: true, constraints: 記録のときは、今日 + 単品の発注リードタイム以降、今日 + 90 日以内（BR21.4）。変えるときも、同じ上限（BR25.1） }
      - { name: status, type: enum(pending | received | cancelled), required: true, default: pending, constraints: 画面では、入荷待ち、入荷済み、取り消し。「未入荷」は保存せず、pending で expectedArrivalDate が今日より前のときに、読むたびに決める }
      - { name: receivedDate, type: date, required: false, constraints: 入荷したときだけ入る。orderedDate 以降、今日以前（Q2 の A） }
      - { name: receivedQuantity, type: integer, required: false, min: 1, max: 100000, constraints: 入荷したときだけ入る。orderedQuantity と違ってよく、多くてもよい（Q1 の A）。上限 100000 は仮の値（BR21.9）で、入荷にも同じ上限を使う }
      - { name: submissionKey, type: text, required: false, max: 100, constraints: 発注の記録の送信ごとの番号。画面が開くたびに決める。空でないものだけ一意。同じ番号の 2 回目は 1 回目の内容を返す（BR21.10） }
      - { name: receiveSubmissionKey, type: text, required: false, max: 100, constraints: 入荷の記録の送信ごとの番号。入荷したときだけ入る。空でないものだけ一意（BR24.3） }
      - { name: lotId, type: text, required: false, references: StockLot, constraints: 入荷したときだけ入る。入荷分への印 }
      - { name: version, type: integer, required: true, default: 1, min: 1 }
      - { name: createdBy, type: text, required: true, constraints: 記録した担当者の ID }
      - { name: updatedBy, type: text, required: true }
      - { name: updatedAt, type: datetime, required: true }
    constraints:
      - status が received のときだけ、receivedDate、receivedQuantity、lotId が入る
      - received と cancelled からは、ほかの状態に変わらない
      - 入荷は 1 回だけ。入荷した発注の本数と日付は、後から直さない（Q3 の A）
      - 入荷予定（PlannedArrival）を持つのは、status が pending の発注だけで、expectedArrivalDate と orderedQuantity が、その予定の日と本数になる
    relationships:
      - { to: Item, cardinality: 多 対 1, direction: PurchaseOrder が Item を指す }
      - { to: Supplier, cardinality: 多 対 1, direction: PurchaseOrder が Supplier を指す }
      - { to: StockLot, cardinality: 1 対 0 または 1, direction: PurchaseOrder が StockLot を指す。入荷したときだけ }

  - name: PurchaseDraft
    owner: Purchasing
    description: 保存しない。発注の画面を開いたときの初めの値。不足から始めたときは、不足から決める
    attributes:
      - { name: itemCode, type: code, required: true }
      - { name: requiredQuantity, type: integer, required: true, min: 1, constraints: 不足から始めたときは不足の本数 }
      - { name: expectedArrivalDate, type: date, required: true, constraints: 不足から始めたときは不足の日。ただし最短の日より前なら最短の日 }
      - { name: earliestArrivalDate, type: date, required: true, constraints: 今日 + 単品の発注リードタイム }
      - { name: inTime, type: boolean, required: true, constraints: 不足の日が最短の日以降なら「はい」。不足から始めないときは「はい」 }
      - { name: sameItemOpenOrders, type: "list of text", required: true, constraints: 同じ単品の入荷待ちと未入荷の発注番号。発注番号の順 }

  - name: PurchasePreview
    owner: Purchasing
    description: 保存しない。発注を記録する前に示す、余りと廃棄の見込み（US4.7）。K6 の simulate の結果から決める
    attributes:
      - { name: itemCode, type: code, required: true }
      - { name: requiredQuantity, type: integer, required: true, min: 1 }
      - { name: orderedQuantity, type: integer, required: true, min: 1, constraints: 発注する本数。人が変えた本数を含む }
      - { name: surplus, type: integer, required: true, min: 0, constraints: orderedQuantity − requiredQuantity。AC4.7.1 }
      - { name: wasteIncrease, type: integer, required: true, constraints: この発注を足したときの廃棄の見込みの増減。増えれば正、減れば負、変わらなければ 0。AC4.7.2 }
      - { name: wasteDates, type: "list of { date, quantity }", required: true, constraints: 増える廃棄の日付と本数。増えないときは空 }

  - name: CancelPreview
    owner: Purchasing
    description: 保存しない。発注を取り消す確かめの画面に示す影響。K6 の simulate（removeArrivals）の結果から決める
    attributes:
      - { name: purchaseNumber, type: text, required: true }
      - { name: newShortages, type: "list of Shortage", required: true, constraints: 取り消すと、新しく生じる不足と、増える不足。日付と本数 }
      - { name: supplierName, type: text, required: true, constraints: 控え }
      - { name: supplierContact, type: text, required: true, constraints: 控え。仕入先へは人が連絡する }

  - name: ArrivalChangePreview
    owner: Purchasing
    description: 保存しない。入荷予定日を変える前に示す影響。K6 の simulate の結果から決める
    attributes:
      - { name: purchaseNumber, type: text, required: true }
      - { name: newExpectedArrivalDate, type: date, required: true }
      - { name: newShortages, type: "list of Shortage", required: true, constraints: 変えたために新しく生じる不足と、増える不足。日付と本数 }
      - { name: wasteChange, type: integer, required: true, constraints: 廃棄の見込み本数の増減。増えれば正 }
```

## 見方

| 情報 | 持ち主 | 保存 | U4 の役割 |
|---|---|---|---|
| PurchaseOrder（発注） | Purchasing | する（U4 の表） | 記録、取り消し、入荷、入荷予定日の変更で変える |
| StockLot（入荷分） | StockPlanning | する（Unit ① の表） | 入荷のとき、origin が purchase の入荷分を作る |
| StockChange（在庫の増減） | StockPlanning | する（Unit ① の表） | 入荷のとき、kind が received の増減を 1 件作る |
| PlannedArrival（入荷予定） | StockPlanning | する（Unit ① の表） | 発注の記録、日付の変更、取り消し、入荷で、置き換えるか外す |
| PurchaseDraft（発注の初めの値） | Purchasing | しない | 発注の画面に示す |
| PurchasePreview（余りと廃棄の見込み） | Purchasing | しない | 発注を記録する前に示す（US4.7。delivery-planning の Q5 で「作る」と決まっている） |
| ArrivalChangePreview（日付変更の影響） | Purchasing | しない | 入荷予定日を変える確定の前に示す |
| CancelPreview（取り消しの影響） | Purchasing | しない | 取り消しの確かめの画面に示す |
