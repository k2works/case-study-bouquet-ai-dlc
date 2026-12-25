# 使う技術：U8 電話注文

U8 で新しく足すライブラリはありません。有料のサービスも使いません。表の形も変えません（形の番号は 6 のまま）。次の技術を、版も含めてそのまま使います。

- [U1 で決めた技術](../../u1-walking-skeleton/nfr-requirements/tech-stack-decisions.md)（TSD-1 から TSD-6）
- [U2 の決定](../../u2-inventory/nfr-requirements/tech-stack-decisions.md)（TSD-7）
- [U6 の決定](../../u6-projection/nfr-requirements/tech-stack-decisions.md)（TSD-8）
- [U3 の決定](../../u3-catalog/nfr-requirements/tech-stack-decisions.md)（TSD-9、TSD-10）
- [U4 の決定](../../u4-web-order/nfr-requirements/tech-stack-decisions.md)（TSD-11、TSD-12）
- [U7 の決定](../../u7-staff-access/nfr-requirements/tech-stack-decisions.md)（TSD-13、TSD-14）

もとにした文書：

- [機能の設計](../functional-design/functional-spec.md)（functional-spec）
- [業務の決まり](../functional-design/rules.md)（rules）
- [要件](../../../inception/requirements-analysis/requirements.md)（requirements）
- [受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）
- [今の技術の一覧](../../../../../codekb/case-study-bouquet-ai-dlc/technology-stack.md)（technology-stack）

今の技術の一覧はアプリを作る前のもので、アプリの技術は U1 の決定が正です。

## U8 で要ることと、使う技術

| 要ること | 使う技術（今の版） | 足りると考えた理由 |
| :--- | :--- | :--- |
| S7 の画面と S2 の目印、知らせ | Thymeleaf と Spring MVC（Spring Boot 4.2.1 が決めた版）。今の `staffui` の画面の作り方 | C2 と S2 と同じ作り方で足りる |
| S7 の欄の決まりと文 | CT4 の `getInputRules`（U4 のまま）と、今の属性の書き出し方（`data-rule-*`、`data-message-*`） | Ordering の決まりを変えず、StaffUI で書き出すだけ（NFR7.35） |
| submissionKey の作り方と形の確かめ | Java 25 の標準（`SecureRandom`、`HexFormat`、`Pattern`）。今の StorefrontUI の `SubmissionKeys` と同じ作り方 | ライブラリは要らない。StaffUI から使える置き場所は NFR Design で決める（TSD-15） |
| 受け付けたあとの S2 への移動 | Spring MVC の移動の答え（303 See Other。今の `staffui` の `SeeOther`） | U2 と U3 の保存のあとの移動と同じ作り方 |
| 知らせの値をアドレスから除くこと | 全画面用の動きのファイル（ライブラリなしの JavaScript。TSD-7）と、ブラウザーにある `history.replaceState` | Chrome と Edge の最新版にあり、新しいライブラリは要らない（NFR3.28） |
| 保存していない入力の確認の窓 | U2 の確認の窓（全画面用の動きのファイル） | S4 と同じ部品を使う（NFR9.24） |
| 記録の行の経路と、花材の番号の確かめ | 今の記録の部品（`shared.operationlog` の `OperationLog` と `LogValues`。SLF4J と Logback は Spring Boot のまま） | 行の文字を足すだけ（NFR11.28、NFR11.31） |
| 速さの測り、同時の利用の測り | 今の `maven verify -Pperf`（`npx gulp bouquet:perf`）、Playwright for Java 1.66.1 | U4 と U5 の測りに、電話の受け付けを足すだけ |
| 使いやすさの検査 | axe（4.14.1）と Playwright（U1 のまま） | S7 と S2 の知らせの状態で検査できる（NFR9.23） |

### 今の版で足りるか

| 技術 | 今の版 | U8 で足りるか |
| :--- | :--- | :--- |
| Spring Boot | 4.2.1 | 足りる |
| Spring Security | 7.2.1 | 足りる。CSRF と入り口の確かめを U7 のまま使う |
| Spring Framework（MVC、JdbcClient） | 7.1 系（Spring Boot が決めた版） | 足りる |
| H2 | 2.2.224（固定。TSD-3） | 足りる。表の形を変えない |
| Thymeleaf | Spring Boot 4.2.1 が決めた版 | 足りる |
| Playwright for Java | 1.66.1 | 足りる。JavaScript を止めた試験、2 つの幅の試験もできる |
| axe | 4.14.1 | 足りる |
| Java | 25 | 足りる |

版の上げ下げはしません。

## 判断の記録

### TSD-15: StaffUI の submissionKey は、StorefrontUI と同じ作り方と確かめを、Java の標準だけで使う

- **Context**：StaffUI は StorefrontUI に頼れない（部品の境目の検査）。S7 にも、C2 と同じ submissionKey の作り方と形の確かめが要る（BR39.2、NFR7.36）。
- **Decision**：作り方（安全な乱数の 16 バイトを 16 進の小文字 32 桁）と確かめ（`[0-9a-f]{32}`、違えば 400、記録には欄の名前だけ）を、Java 25 の標準だけで、StaffUI でも使う。2 つの画面で同じものを使う置き場所（shared に移すか、StaffUI に同じ作りを持つか）は、NFR Design で決める。
- **Consequences**：新しいライブラリは要らない。shared に移すときは、StorefrontUI の今の試験を、名前を挙げて動かす必要がある。同じ作りを 2 か所に持つときは、2 つが同じであることを試験で確かめる必要がある。
- **Alternatives Rejected**：外のライブラリの ID の作り方（UUID のライブラリなど）を使う案は、新しいライブラリが要り、今の C2 の印と形が変わるので選ばない。Ordering に形の確かめを移す案は、CT4 の答えを変えるので選ばない。
- **安全への影響**：推測できない印の作り方と、記録に値を出さない扱いは、C2 と同じに保つ（NFR7.36、NFR8.16）。
