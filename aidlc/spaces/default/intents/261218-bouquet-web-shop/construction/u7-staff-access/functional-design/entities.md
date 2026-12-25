# データの設計：U7 スタッフの入り口

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U7 で扱うデータを決めます。もとにしたのは次の文書です。

- [部品の一覧](../../../inception/domain-design/components.md)（components）の StaffAccess
- [受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT9
- [要件](../../../inception/requirements-analysis/requirements.md)（requirements）の FR5.1 から FR5.7、NFR5、NFR6
- [U1 のデータの設計](../../u1-walking-skeleton/functional-design/entities.md)
- [質問の回答](functional-design-questions.md)

値の決まりの詳しい動きは [rules.md](rules.md) にあります。

U7 は、保存する表と項目を足しません。スタッフ（StaffAccount）とログイン中の状態（StaffSession）は、U1 の形のままです。表の形の番号は 6 のままで、移し替えは起きません。ログインの失敗（LoginFailure）は、アプリの中にだけ持ちます（Q1）。

使う技術には依りません。下の一覧が正本です。

## Entities

```yaml
entities:
  - name: StaffAccount
    term: スタッフ
    owned_by: StaffAccess
    stored: true
    description: >
      スタッフ用の画面を使える人。U1 の形のまま。U7 で、active をいいえにする操作（disableStaff）と、
      passwordHash を書き換える操作（resetPassword）を足す
    attributes:
      - {name: loginName, type: 文字, required: true, unique: true, constraints: 前後の空白を除く。大文字と小文字を区別する。変えられない}
      - {name: displayName, type: 文字, required: true, constraints: 前後の空白を除く}
      - {name: passwordHash, type: 文字, required: true, secret: true, constraints: 元に戻せない形にしたパスワード。resetPassword で書き換える（BR36.2）}
      - {name: active, type: はい・いいえ, required: true, default: はい, constraints: disableStaff でいいえにする。はいに戻す操作はない（Q13、BR36.3）}
    constraints:
      - 同じ loginName のスタッフは 1 人だけ。利用を止めた人の名前でも、登録できない（BR36.1）

  - name: StaffSession
    term: ログイン中の状態
    owned_by: StaffAccess
    stored: true
    description: >
      ログインしてから、ログアウト、30 分の時間切れ、利用の停止、パスワードの再設定、起動し直しのどれかで終わるまでの 1 回。
      U1 の形のまま。U7 で、30 分で終わる決まりを足す
    attributes:
      - {name: sessionId, type: 文字, required: true, unique: true, secret: true, constraints: 推測できない値。保存先には変換した値だけを置く（U1 の SD3）}
      - {name: loginName, type: 文字, required: true, references: StaffAccount}
      - {name: lastOperatedAt, type: 日時（日本時間）, required: true, constraints: ログインと、active を返した checkSession のたびに now にする（U1 の BR8.7）}
    derived:
      - {name: expiresAt, type: 日時（日本時間）, constraints: lastOperatedAt + 30 分。保存しない。CT9 の Session で返す（BR34.1）}
    constraints:
      - now が expiresAt 以上なら、もう使えない（BR34.1）
      - 30 分を過ぎた行は、本人の要求が expired を受けるか、24 時間操作がなくほかの人のログインで片付けるまで残る（BR34.1、BR34.7）
      - 利用を止めたスタッフ、見つからないスタッフのものは、もう使えない（BR35.1）

  - name: LoginFailure
    term: ログインの失敗
    owned_by: StaffAccess
    stored: false
    description: >
      同じログイン名で続けた、断ったログインの試みの数。アプリの中にだけ持ち、起動し直すと消える（Q1）。
      登録のない名前でも同じに持つので、持っていることから名前の有無は分からない
    attributes:
      - {name: loginName, type: 文字, required: true, unique: true, constraints: 前後の空白を除いた値。大文字と小文字を区別する。空の名前は持たない（BR33.2）}
      - {name: consecutiveFailures, type: 整数, required: true, min: 1, max: 5, constraints: 5 で止め、それより増やさない（BR33.3）}
      - {name: lastFailedAt, type: 日時（日本時間）, required: true, constraints: 最後に数えた失敗の時刻。今の値と now の遅いほうにし、戻さない（BR33.2）。止めている間の試みでは変えない（BR33.4）}
    derived:
      - {name: suspendedUntil, type: 日時（日本時間）, constraints: consecutiveFailures が 5 のときだけ。lastFailedAt + 15 分。now がこれより前なら止める。下の境目は置かない（BR33.3）}
    constraints:
      - now が lastFailedAt + 15 分以上なら、なかったものとして扱い、捨ててよい（BR33.5）
      - 成功したら捨てる（BR33.5）

  - name: Session
    term: ログイン中の状態の知らせ
    owned_by: StaffAccess
    stored: false
    description: CT9 の Session。login と checkSession の答え。U7 で expiresAt を足す（since U7）
    attributes:
      - {name: sessionId, type: 文字, required: true, secret: true, constraints: login のときだけ、画面のクッキーに渡すために使う}
      - {name: displayName, type: 文字, required: true}
      - {name: loginName, type: 文字, required: true, constraints: U3 で足した項目。画面には出さない}
      - {name: expiresAt, type: 日時（日本時間）, required: true, constraints: 答えを作った時点の lastOperatedAt + 30 分（BR34.1、BR34.3）}

  - name: StaffCommandRequest
    term: 管理用のコマンドの入力
    owned_by: StaffAccess
    stored: false
    description: >
      registerStaff、resetPassword、disableStaff の入力。PC の管理用のコマンドだけが作る（U1 の BR8.4）。
      パスワードは、見せない入力で受け取り、どこにも出さない
    attributes:
      - {name: loginName, type: 文字, required: true, constraints: 前後の空白を除く}
      - {name: displayName, type: 文字, required: false, constraints: registerStaff だけで使う}
      - {name: password, type: 文字, required: false, secret: true, constraints: registerStaff と resetPassword で使う。12 文字以上（U1 の BR8.6）}
      - {name: now, type: 日時, required: false, constraints: registerStaff と resetPassword で使う}

relationships:
  - {from: StaffSession, to: StaffAccount, cardinality: 多対 1, direction: StaffSession の loginName が StaffAccount を指す}
  - {from: LoginFailure, to: StaffAccount, cardinality: 0 か 1 対 0 か 1, direction: 指さない。名前が同じでも結び付けない（登録のない名前にもあるため）}
```

## データのつながり

```mermaid
erDiagram
    STAFF_ACCOUNT ||--o{ STAFF_SESSION : "ログインする"
    STAFF_ACCOUNT {
        string loginName
        string displayName
        string passwordHash
        boolean active
    }
    STAFF_SESSION {
        string sessionId
        string loginName
        datetime lastOperatedAt
    }
    LOGIN_FAILURE {
        string loginName
        int consecutiveFailures
        datetime lastFailedAt
    }
```

文章で表すと、スタッフ 1 人は、0 個以上のログイン中の状態を持ちます。ログインの失敗は、スタッフを指しません。登録のない名前にも同じ形で持つためです。ログインの失敗は保存先に置かず、アプリの中だけに持ちます。

## まとめ

| データ | 保存するか | U7 で決めたこと |
| :--- | :--- | :--- |
| スタッフ（StaffAccount） | する | 形は変えない。利用を止める操作と、パスワードを書き換える操作を足す |
| ログイン中の状態（StaffSession） | する | 形は変えない。30 分で終わる決まりと、終わらせるきっかけを足す |
| ログインの失敗（LoginFailure） | しない（アプリの中） | 数え方、0 に戻るとき、15 分の境目 |
| ログイン中の状態の知らせ（Session） | しない | `expiresAt` を足す（CT9 の since U7） |
| 管理用のコマンドの入力 | しない | 再設定と停止の入力 |

### 部品の一覧との違い

部品の一覧は、StaffAccess が「スタッフ、ログインの失敗、ログイン中の状態」を業務データの保存先に残すとしています。U7 では、ログインの失敗だけを保存先に残さず、アプリの中に持ちます（Q1）。

- 保存先に残すと、表の形の番号が変わり、依頼者のデータのファイルを移し替えることになります
- アプリを起動し直せる人は、PC を使える人だけで、管理用のコマンドも使えます（NFR6、U1 の NFR Requirements の Q8）。起動し直して数が 0 に戻っても、守りは弱くなりません
- 部品の一覧は書き換えません。最後の承認で、依頼者に確かめていただきます

部品どうしの新しい矢印はありません。管理用のコマンドは、今までどおり StaffAccess だけを呼びます。

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | LoginFailure の lastFailedAt と suspendedUntil、StaffSession の制約を、rules.md の直しに合わせた | 見直しの R-01、R-02（Q16、Q17） |
