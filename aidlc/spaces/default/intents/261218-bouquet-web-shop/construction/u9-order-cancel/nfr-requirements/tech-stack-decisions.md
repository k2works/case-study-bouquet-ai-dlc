# 使う技術：U9 キャンセル

U9 で新しく足すライブラリはありません。有料のサービスも使いません。表の形も変えません（形の番号は 6 のまま）。次の技術を、版も含めてそのまま使います。

- [U1 で決めた技術](../../u1-walking-skeleton/nfr-requirements/tech-stack-decisions.md)（TSD-1 から TSD-6）
- [U2 の決定](../../u2-inventory/nfr-requirements/tech-stack-decisions.md)（TSD-7）
- [U6 の決定](../../u6-projection/nfr-requirements/tech-stack-decisions.md)（TSD-8）
- [U3 の決定](../../u3-catalog/nfr-requirements/tech-stack-decisions.md)（TSD-9、TSD-10）
- [U4 の決定](../../u4-web-order/nfr-requirements/tech-stack-decisions.md)（TSD-11、TSD-12）
- [U7 の決定](../../u7-staff-access/nfr-requirements/tech-stack-decisions.md)（TSD-13、TSD-14）
- [U8 の決定](../../u8-phone-order/nfr-requirements/tech-stack-decisions.md)（TSD-15）

もとにした文書：

- [機能の設計](../functional-design/functional-spec.md)（functional-spec）
- [業務の決まり](../functional-design/rules.md)（rules）
- [要件](../../../inception/requirements-analysis/requirements.md)（requirements）
- [受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）
- [今の技術の一覧](../../../../../codekb/case-study-bouquet-ai-dlc/technology-stack.md)（technology-stack）

今の技術の一覧はアプリを作る前のもので、アプリの技術は U1 の決定が正です。

## U9 で要ることと、使う技術

| 要ること | 使う技術（今の版） | 足りると考えた理由 |
| :--- | :--- | :--- |
| 取り消しの条件付きの 1 回の書き込み | Spring の JdbcClient の更新（Spring Boot 4.2.1 が決めた版）と、変わった件数。H2 2.2.224 の今の受注の表（`status`、`cancelled_at`） | 1 つの更新の文で、条件と書き込みを同時に行える。表の形を変えずに済む（TSD-16） |
| 取り消せるかの決め方と日本時間の日付 | Java 25 の標準（`java.time`）と、今の `JapanClock` | 日付の比べ方だけで、ライブラリは要らない |
| S2 のボタン、理由、目印、取り消した日時 | Thymeleaf と Spring MVC。今の `staffui` の画面の作り方 | U5 と U8 の S2 と同じ作り方で足りる |
| 確認の窓 | U3 の確認の窓の部品（`confirmDialog`、`data-opens-now`）と、全画面用の動きのファイル（TSD-7） | U3 の「消す」と同じ形で使える（NFR9.26、NFR10.15） |
| 取り消したあとの S2 への移動と、知らせの値を除くこと | Spring MVC の移動の答え（303 See Other。今の `SeeOther`）と、U8 の `data-drop-address-values` | U8 の受け付けのあとの移動と同じ作り方（NFR3.33） |
| 2 つの POST の守り | Spring Security 7.2.1 の CSRF と、U7 の入り口 | 今のスタッフ用の POST と同じ（NFR7.41） |
| 得意先の画面に取り消しがないことの確かめ | ArchUnit 1.5.1（今の部品の境目の検査） | 決まりを 1 つ足すだけ（NFR7.42） |
| 記録の行 | 今の記録の部品（`shared.operationlog` の `OperationLog` と `LogValues`。SLF4J と Logback は Spring Boot のまま） | 行の形を足すだけ（NFR11.32 から NFR11.34） |
| 速さの測り、同時の利用の測り | 今の `npx gulp bouquet:perf`、Playwright for Java 1.66.1 | U5 と U8 の測りに、取り消しを足すだけ |
| 使いやすさの検査 | axe（4.14.1）と Playwright（U1 のまま） | 取り消しの各状態で検査できる（NFR9.25） |

### 今の版で足りるか

| 技術 | 今の版 | U9 で足りるか |
| :--- | :--- | :--- |
| Spring Boot | 4.2.1 | 足りる |
| Spring Security | 7.2.1 | 足りる |
| Spring Framework（MVC、JdbcClient） | 7.1 系（Spring Boot が決めた版） | 足りる |
| H2 | 2.2.224（固定。TSD-3） | 足りる。表の形を変えない |
| Thymeleaf | Spring Boot 4.2.1 が決めた版 | 足りる |
| ArchUnit | 1.5.1 | 足りる |
| Playwright for Java | 1.66.1 | 足りる |
| axe | 4.14.1 | 足りる |
| Java | 25 | 足りる |

版の上げ下げはしません。

## 判断の記録

### TSD-16: 取り消しは、今の受注の表への条件付きの 1 回の更新で行い、版の番号もライブラリも足さない

- **Context**：取り消しは、受け付けた状態で出荷日が今日より後の受注だけを、1 回だけ変える必要がある（BR43.2、NFR3.30）。受注の表には U1 から `status` と `cancelled_at` があり、版の番号の列はない。表の形を変える案は、この依頼では選ばない。
- **Decision**：JdbcClient の 1 つの更新の文に、受注番号、`status` が accepted、出荷日が今日より後の 3 つの条件を入れ、`status` と `cancelled_at` を同時に変える。変わった件数が 1 なら cancelled、0 なら読み直して alreadyCancelled、tooLate、notFound を決める。答えは結果の種類と受注番号だけで、取り消したあとの内容は読まない。0 件のあとの読み直しは、受注 1 件の内容を読む `find` ではなく、その受注の状態と出荷日だけを読む別の読み方で行う。更新の文は 1 つで、すぐに確定する。読み直しはそのあとの読み込みで、更新と同じトランザクションに入れる必要はない（0 件のときは何も変わっていない）。故障を返すのは、更新か読み直しが確定しなかったときだけなので、取り消しが済んだあとに「取り消せませんでした」と示すことはない（Q14）。
- **Consequences**：表の形は 6 のままで、データの作り直しは要らない。同時に頼まれても、データベースの 1 行の更新の順で 1 回だけ変わる。取り消したスタッフと理由は残らない。読み直しの間に状態が変わることはない（取り消しを戻す操作がないため）。
- **Alternatives Rejected**：表に版の番号の列を足して比べる案は、表の形の変更になるので選ばない。行を先に押さえてから読む案（`SELECT … FOR UPDATE`）は、今の作りでも書けるが、1 回の更新より手順が増え、押さえの待ちを考える必要が出るので選ばない。外の排他のライブラリを使う案は、新しいライブラリが要るので選ばない。
- **安全への影響**：変えてよい受注の条件を、受け取る側の 1 つの文に持つので、画面の値に頼らない。受注番号は決まった形のときだけ文に渡し、値は文の部品として渡す（今の JdbcClient の使い方。NFR7.40）。

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | 初めて書いた | U9 の非機能の要件 |
| 2026-12-24 | TSD-16 の Decision に、答えに内容を入れないことと、読み直しの読み方とトランザクションの扱いを足した | 見直し（review-01）の R-01。Q14 |
