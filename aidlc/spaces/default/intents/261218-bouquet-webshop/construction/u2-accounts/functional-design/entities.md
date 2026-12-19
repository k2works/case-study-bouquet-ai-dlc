# データの形（Entities）- U2 アカウントと役割

U2 で変えるデータは 3 つです。新しく作るものが 1 つ、項目を足すものが 1 つ、使い方を足すものが 1 つあります。ここにないデータは、U1 の `entities.md` のままです。

型の書き方は U1 と同じです。`dateTime` は日時です（契約 C0）。

```yaml
entities:
  - name: LoginFailure
    owner: Accounts
    change: 新しく作る
    description: ログインの失敗の記録。アカウントがあるかどうかに関係なく、入れられたメールアドレスごとに 1 件持つ
    identifier: [accountKind, emailKey]
    attributes:
      - { name: accountKind, type: enum, required: true, allowed: [customer, staff], constraints: どちらのログインの画面で失敗したか }
      - { name: emailKey, type: text, required: true, constraints: 前後の空白を除いて小文字にそろえたメールアドレスを、秘密の鍵を混ぜて、元の文字に戻しにくい値に変えたもの。元の文字は保存しない }
      - { name: failedCount, type: integer, required: true, min: 1, max: 5, constraints: 続けて失敗した回数 }
      - { name: lastFailedAt, type: dateTime, required: true, constraints: 最後に数えた失敗の日時 }
      - { name: lockedUntil, type: dateTime, required: false, constraints: failedCount が 5 のときだけ持つ。lastFailedAt の 15 分後 }
    constraints:
      - accountKind と emailKey の組は 1 つだけ

  - name: StaffMember
    owner: Accounts
    change: 項目を足す
    description: スタッフのアカウント
    attributes:
      - { name: active, type: boolean, required: true, default: true, constraints: いいえ なら停止。今いるスタッフは「はい」にする。「いいえ」に変える操作は U7 }

  - name: LoginSession
    owner: Accounts
    change: 項目は変えず、使い方を足す
    description: ログインの状態
    attributes:
      - { name: lastActivityAt, type: dateTime, required: true, constraints: 操作のたびに、その日時へ更新する。前の日時へは戻さない }
    derived:
      - { name: expiresAt, type: dateTime, logic: lastActivityAt の 2 時間後。保存しない }
      - { name: warnAt, type: dateTime, logic: expiresAt の 5 分前。保存しない }

relationships:
  - { from: LoginFailure, to: Customer または StaffMember, cardinality: つながりを持たない, meaning: 登録のないメールアドレスでも作るので、アカウントを指さない }
```

## まとめ

| データ | 日本語 | U2 での変更 |
| :--- | :--- | :--- |
| LoginFailure | ログインの失敗の記録 | 新しく作る（Q1） |
| StaffMember | スタッフ | 有効かどうかを足す |
| LoginSession | ログインの状態 | 最後の操作の日時を、操作のたびに更新する |
| Customer | 得意先 | 変えない |

- U1 の設計では、失敗の回数と停止の期限を Customer と StaffMember に足す予定でした。どちらにも足しません。登録のないアドレスも同じように数えるため、LoginFailure に置きます（Q1）。`components.md` も、この形に直しました。
- LoginFailure の値から、誰のアドレスかは読めません。秘密の鍵を混ぜるので、記録だけが漏れても、アドレスの候補を順に試して当てることはできません。鍵は環境の設定に置き、記録と一緒に保存しません。

## Sources

- `construction/u1-walking-skeleton/functional-design/entities.md`
- `inception/domain-design/components.md`、`inception/contract-design/contract-summary.md`（C1、C2、C8）
- `inception/requirements-analysis/requirements.md`（FR3、FR10、NFR4〜NFR6）
- `functional-design-questions.md`（Q1、Q2、Q4）
