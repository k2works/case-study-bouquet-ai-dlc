# 使う技術：U4 WEB 注文

U4 で新しく足すライブラリはありません。次の技術を、版も含めてそのまま使います。

- [U1 で決めた技術](../../u1-walking-skeleton/nfr-requirements/tech-stack-decisions.md)（TSD-1 から TSD-6）
- [U2 の決定](../../u2-inventory/nfr-requirements/tech-stack-decisions.md)（TSD-7）
- [U6 の決定](../../u6-projection/nfr-requirements/tech-stack-decisions.md)（TSD-8）
- [U3 の決定](../../u3-catalog/nfr-requirements/tech-stack-decisions.md)（TSD-9、TSD-10）

もとにした文書：

- [機能の設計](../functional-design/functional-spec.md)（functional-spec）
- [業務の決まり](../functional-design/rules.md)（rules）
- [要件](../../../inception/requirements-analysis/requirements.md)（requirements）
- [受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）
- [今の技術の一覧](../../../../../codekb/case-study-bouquet-ai-dlc/technology-stack.md)（technology-stack）

今の技術の一覧はアプリを作る前のもので、アプリの技術は U1 の決定が正です。

## U4 で要ることと、使う技術

| 要ること | 使う技術 | 足りると考えた理由 |
| :--- | :--- | :--- |
| 見た目の 1 文字の数え方（受け取る側） | Java の標準の正規表現の `\X`（拡張書記素クラスター） | U3 の `InputRules` の花材名と同じ数え方で、部品を足さずに使える |
| 見た目の 1 文字の数え方（画面） | ブラウザーがもともと持つ `Intl.Segmenter`（granularity は grapheme） | Chrome と Edge の最新版にある（NFR10）。取り寄せるものがない |
| 空白と制御の文字の範囲 | Java の `\p{IsWhite_Space}`、`\p{Cc}`、`\p{Zl}`、`\p{Zp}` と、JavaScript の `u` の付いた正規表現の `\p{White_Space}`、`\p{Cc}`、`\p{Zl}`、`\p{Zp}` | Unicode の性質を名指しするので、両方の言語で同じ範囲になる（BR23.6、BR23.4）。`strip`、`trim`、`\s` は使わない |
| 画面での確かめ | 全画面用の動きのファイル（ライブラリなしの JavaScript） | TSD-7 のまま。決まりの値は属性で受け取り、手順だけを書く（TSD-11） |
| 入力の例の表 | 試験用の資料のファイル（JSON）を、Ordering の試験（JUnit）と画面の試験（Playwright for Java）の両方で読む | 読むのは Spring Boot に入っている JSON の部品で足りる。画面の試験も Java なので、同じ読み方を使える（NFR7.20） |
| 画面とアクセシビリティの試験 | Playwright for Java と axe（U1 のまま） | Chrome と Edge の両方を動かせる。JavaScript を止めた試験もできる（NFR10.7） |
| 同時の確定と花束の変更 | H2 の行の押さえと、Spring のひとまとまりの仕組み（U1、U3 のまま） | 押さえる順番は U3 の RD23 で決まっている（NFR3.17） |

## 判断の記録

### TSD-11: 画面での確かめは、決まりの値を受け取り、手順だけを持つ

- **Context**: TSD-7 は、業務の決まりを受け取る側に置き、JavaScript は見せ方だけを受け持つとした。U4 では、画面でも入力を確かめる（NFR7、Q7 と Q9 の機能の設計）。そのまま JavaScript に決まりを書くと、決まりが 2 か所になる
- **Decision**: 決まりの値（必須、上限の文字数と符号の数、形の名前、改行を受け付けるか、電話番号の数字の数）と誤りの文は、Ordering の `getInputRules` から StorefrontUI が C2 の欄の属性に書き出す。JavaScript が持つのは、形の名前ごとの確かめの手順と、文字の数え方だけにする。正しいかを決めるのは、受け取る側だけのままにする。画面と受け取る側が同じであることは、入力の例の表で確かめる（NFR7.20）
- **Consequences**: 上限や数字を直すときは、Ordering だけを直せばよい。形の名前を足すときは、両方の手順と例の表を一緒に直す。JavaScript は少し大きくなる
- **安全への影響**: 画面の確かめは、使いやすさのためだけにあり、守りにはならない。受け取る側でいつも確かめ直す（NFR7.19）。属性に入力の値を入れない（NFR7.24）
- **見直す条件**: 形の名前が増えて、手順の食い違いが例の表で何度も見つかったとき
- **Alternatives Rejected**: 決まりを JavaScript にも書く（2 か所になり、ずれる）、正規表現を属性で渡す（Java と JavaScript で意味が違う）、画面では確かめない（欄を離れたときの確かめ直しができず、操作の決まりと合わない）

### TSD-12: 文字の数え方の Unicode の版の違いは、例の表で見つける

- **Context**: Java の `\X` と、ブラウザーの `Intl.Segmenter` は、それぞれが持つ Unicode の版で見た目の 1 文字を決める。新しい絵文字の合わせ字で、数え方が分かれることがある
- **Decision**: 部品を足して版をそろえることはしない。例の表に、絵文字の合わせ字、国旗、結合する記号を重ねた文字を入れ、Chrome、Edge、Java で同じ結果になることを試験で確かめる（NFR7.20）。分かれたときは、受け取る側の結果を正とし、画面は受け取る側の誤りを示す
- **Consequences**: ブラウザーか JDK を新しくしたときに分かれれば、試験で気づける。上限ちょうどの、新しい合わせ字だけの入力では、画面で通って受け取る側で断られることがありうる。その場合も、受け取る側の誤りの文が出るので、得意先は直せる
- **安全への影響**: なし。受け取る側が正のまま
- **見直す条件**: 例の表の試験が、ブラウザーか JDK の更新で落ちたとき
- **Alternatives Rejected**: 文字の数え方のライブラリを画面と受け取る側の両方に足す（新しいライブラリになるため、依頼者の確認が要る）、符号の数だけで数える（見た目の 1 文字を 1 と数える要件の決まりと合わない）
