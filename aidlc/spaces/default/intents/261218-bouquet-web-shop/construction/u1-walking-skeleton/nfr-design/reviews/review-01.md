## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T03:31:09Z
**Iteration:** 1

### New findings

| Severity | Location | Finding | Required action |
| :--- | :--- | :--- | :--- |
| Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u1-walking-skeleton/nfr-design/performance-design.md > PD2 在庫推移の計算（3 つの読み取りを同じ時点のひとまとまりで行う）。あわせて reliability-design.md > RD1、RD2、RD3 | PD2 は、花材、在庫、出庫予定の 3 つの読み取りを「同じ時点」で行うとしているが、H2 の分離の水準をどこにも決めていない。H2 の既定は READ COMMITTED で、文ごとに最新を読むため、このままでは途中で在庫が変わると前後の値が混ざる。一方 RD2 の「番号の行を待ったあとに送り直しの確かめを読む」と RD3 の「同じ版だけ書き換える」は、READ COMMITTED で最新を読み直すことを前提にしている。また RD1 は、ひとまとまりを決めるのは「データを持つ部品」の手順の層だとしている。3 つの読み取りは Ordering、Inventory、ProductCatalog にまたがり、InventoryProjection には保存の層がない。そのため、この読み取り全体の外側のひとまとまりを誰が始めるかが決まっていない | 操作ごとの分離の水準を表にして決める。たとえば、確定と在庫の保存は READ COMMITTED、在庫推移の読み取りは読み取り専用の REPEATABLE READ とし、H2 2.5 で動くことを段階 1 で確かめる。あわせて、InventoryProjection の手順の層が読み取り専用のひとまとまりを始める例外を RD1 に書き、呼ばれる側はそこに加わると明記する。時点が混ざらないことを確かめる試験も足す |
| Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u1-walking-skeleton/nfr-design/logical-components.md > LC2 の ArchUnit 5 と reliability-design.md > RD7 | 時計を読めるのは「画面の部品と bootstrap だけ」としているが、SD1 の入り口（gateway）は CT9 の checkSession に now を渡す必要があり、BR8.7 では最後に操作した日時を now にする。このままでは gateway が時計を読めず、ArchUnit の検査に落ちる。LC1 の矢印にも gateway から StaffAccess の線がない（本文では例外としている） | ArchUnit 5 と RD7 に gateway を時計を読める場所として加える。LC1 の図にも gateway から StaffAccess への線を足す |
| Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u1-walking-skeleton/nfr-design/security-design.md > SD1 入り口の確かめ、SD5 | 一覧にないアドレスは、すべてログインを求める。Spring Boot の誤りの画面（/error への転送）も同じ入り口を通るため、得意先の画面で量の超過や故障が起きると、誤りの画面が出ずに S1 へ移されるおそれがある。SD5 は「誤りの画面を含む、すべての画面」に設定を付けると言っているが、誤りの画面の扱いを SD1 の一覧に書いていない | 誤りの画面の転送先を、ログインなしで開ける一覧に入れる。あるいは入り口が誤りの転送を確かめの対象にしないと書く。得意先の画面で 413 と 500 を起こす試験も足す |

### Summary

要件の NFR1 から NFR14 は、7 つの設計文書で一通り満たされており、技術の選択（Spring Boot 4.2、Spring Security 7.2、Thymeleaf、H2 のファイル、JdbcClient）で成り立ちます。契約（CT9）との食い違いもありません。主な懸念は、H2 の分離の水準と、在庫推移の読み取りを「同じ時点」にする担い手が決まっていないことです。指摘は Major 1 件と Minor 2 件で、READY の条件の範囲内です。実装前に、分離の水準の表を足してください。

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| - | - | - | No findings | No action required | Resolved |
