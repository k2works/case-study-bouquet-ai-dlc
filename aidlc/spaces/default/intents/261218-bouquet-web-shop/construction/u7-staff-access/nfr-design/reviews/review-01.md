## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/nfr-design/security-design.md > SD39「U1 から変えないもの」 | 印のクッキーを `SameSite=Lax` と書いていますが、今の `StaffCookies` と U1 の安全の設計は `SameSite=Strict` です。BR34.10、NFR8.14、SD42 の「ほかのサイトから開いた画面には印が届かない」は Strict が前提です。このとおりに直すと、ほかのサイトのリンクでも印が送られます | `SameSite=Strict` に直してください | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/nfr-design/reliability-design.md > RD48（と RD50、security-design.md > SD40） | 再設定と停止のコマンドは `CommandConfiguration` で組み立てます。そこには `@EnableTransactionManagement` も `DataSourceTransactionManager` もありません（`ResetConfiguration` には両方あります）。`StaffAccess` に `@Transactional` を付けるだけでは何も起きず、書き換えとログイン中の状態の削除は別々に確定するので、NFR3.21 を満たしません。アプリ全体の組み立てで試験すると、この誤りは見つかりません。RD50 の「片付けと作成を 1 つのひとまとまり」も作り方がありません。`login` 全体に `@Transactional` を付けると、パスワードの計算の間も保存先とのつなぎを持ち、U1 の SD2 に反します | `CommandConfiguration` に保存のひとまとまりの仕組みを足すと書き、NFR3.21 の試験はコマンドと同じ組み立てで行うと書いてください。`login` は区切りの中の書き込みだけをひとまとまりにする方法（`TransactionTemplate` など）を決めてください | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/nfr-design/scalability-design.md > SC16、SC17 | SC17 は「読み書きは名前の区切りの中だけ」としながら、15 分を過ぎたものの片付けと上限のときの追い出しは、ほかの名前の区切りの外から消します（LC23 とも食い違います）。鍵を捨てるときに、持ったまま入れ物から消すのかも書いていません。放してから消すと、同じ名前に鍵が 2 つできることがあります | 失敗の数は書き換えない値にして `remove(key, 読んだ値)` のように消すこと、鍵は `tryLock` で取り、持ったまま `locks.remove(key, lock)` してから放すことを書いてください | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/nfr-design/reliability-design.md > RD47 の表（と security-design.md > SD39） | S1（`GET /staff/login`）が `expired` を受けたときの片付け（BR34.8、W44 の 3。クッキーと預かった写真）が、どの表にもありません | `LoginController` を、クッキーを消して写真を捨てる部品として足してください | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u7-staff-access/nfr-design/security-design.md > SD37「受け付けない形」 | 公開のアドレスは入り口を素通りしますが、そのあとの `CsrfFilter` が確かめの値のない POST を断るので、答えは 405 ではなく 403 になります | 期待する状態を、実際の順（CSRF の確かめが先）に合わせてください | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage nfr-design` | pass: true、findings_count 0 | 要件の ID の対応に抜けはありません |

### Summary

公開アドレスの例外（`/staff/session/expiry`）は、状態と残り時間しか返さず、使える状態を変えないので、認証の抜け道にはなりません。「続けて使う」の GET も、Strict の印が保たれていれば、ほかのサイトから悪用できません。時計を進める仕組みは試験のコードだけにあり、本番の jar に入る道はありません。Critical はなく Major は 2 件（`SameSite` の誤記、管理用のコマンドでひとまとまりが効かないこと）なので READY ですが、この 2 件はコードを書く前に直してください。
