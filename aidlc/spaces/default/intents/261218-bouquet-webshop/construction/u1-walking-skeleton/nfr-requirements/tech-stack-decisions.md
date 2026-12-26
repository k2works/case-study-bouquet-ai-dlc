# 技術の選択 - 最初のバージョン全体

オーナーが 2026-12-19 に承認した選択です。U1 で使い始め、U2 以降も同じものを使います。版は同じ日に配布元で確かめました。小さな版の番号は、コードを書く前のステップ計画で決めます。

## 選んだもの

| 分野 | 選んだもの | 版 | 理由 |
| :--- | :--- | :--- | :--- |
| 言語 | Java | 25 | オーナーの選択。長期サポート版 |
| 骨組み | Spring Boot | 4.2 系 | サーバー、設定、保存のまとまり、テストの仕組みがそろう。4.2 系の無償の保守は 2027 年 12 月まで |
| ビルド | Gradle（Wrapper を含める） | 9 系（Java 25 で動く 9.1 以上） | Spring Boot 4.2 が対応。1 つの操作でビルドと検査とテストができる |
| 画面 | Thymeleaf と、少しの JavaScript | Spring Boot に合わせる | オーナーの選択。言語がほぼ 1 つで済む |
| データベース | PostgreSQL | 18 系 | 同時の保存と制約に強い。19 は出たばかりなので使わない |
| 読み書き | Spring Data JDBC | Spring Boot に合わせる | 保存する時点がコードから分かる。受注と構成の行を 1 つのまとまりとして扱える |
| 表の変更 | Flyway | Spring Boot に合わせる | 番号の付いた SQL で、空から同じ形を作れる |
| 安全 | Spring Security、Bouncy Castle | Spring Boot に合わせる。Bouncy Castle は 1.8x | CSRF、応答の見出し、Argon2id。Bouncy Castle は、Argon2id の計算に要る |
| 部品の境目 | Spring Modulith | 2.2 系 | 部品どうしの決まりに反する呼び出しを、テストで失敗させる |
| テスト | JUnit、AssertJ、Testcontainers、JaCoCo | JUnit と AssertJ と Testcontainers は Spring Boot に合わせる。JaCoCo は 0.8 系（Java 25 で動く 0.8.14 以上） | 本物の PostgreSQL で確かめる。カバレッジを測る |
| 通しのテスト | Playwright と axe（どちらも Java 版） | 1.66 系、4.14 系 | 画面から通して確かめる。使いやすさを自動で検査する |
| Java の検査 | Checkstyle、Spotless と google-java-format、コンパイラーの警告を失敗にする設定 | Checkstyle 14 系、Spotless 8 系、google-java-format は Java 25 で動く版 | 循環的複雑度 10 以下、形、警告 0 件 |
| JavaScript の検査 | ESLint、Prettier | 10 系、3 系 | 少しの JavaScript にも、同じ決まりを当てはめる |

「Spring Boot に合わせる」ものは、Spring Boot が組み合わせを確かめた版を使います。個別に変えません。

## 選ばなかったもの

| 分野 | 候補 | 選ばなかった理由 |
| :--- | :--- | :--- |
| 言語 | TypeScript と Node.js | 最初の案。オーナーが Java を選んだ |
| 画面 | TypeScript と React | 動きの多い画面に向くが、言語が 2 つになり、画面とのやり取りの部分も作ることになる。オーナーが Thymeleaf を選んだ |
| データベース | SQLite、MySQL | SQLite は同時の書き込みが苦手。MySQL は、このリポジトリのガイドの例と違う |
| 読み書き | JPA（Hibernate） | 例は多いが、いつ保存されるかが見えにくい |
| ログインの持ち方 | 署名付きの情報（JWT） | ログアウトや停止が、すぐに効かない |
| 在庫推移の図 | 外部の図のライブラリ | U1 では要らない。U6 で決める |

## 受け入れること

- 画面が変わるたびにページを読み直します。在庫推移（U6）のように動きの多い画面では、JavaScript が増えるかもしれません。
- `interaction-spec.md` の「読み込んでいます…」は出さず、ブラウザーの表示に任せます。
- 開発には Java 25 と Docker が要ります。Java の版は Gradle の設定で 25 に決め、パソコンごとの違いをなくします。

## 保守の条件

| ID | 条件 | 確かめ方 |
| :--- | :--- | :--- |
| NFR11.1 | 全体の行カバレッジ 80% 以上。下回るとビルドを失敗にする。業務の決まりの部分は 90% を目標とし、値を記録する | JaCoCo |
| NFR11.2 | Java と JavaScript の警告 0 件、循環的複雑度 10 以下 | コンパイラー、Checkstyle、ESLint |
| NFR11.3 | 部品どうしの依存が `components.md` のとおりで、輪がない。ほかの部品の表を直接読まない | Spring Modulith の検査と、コードの確認 |
| NFR11.4 | ビルド、検査、すべてのテストを、1 つの操作で動かせる。CI も同じ操作を使う | CI |
| NFR11.5 | 使うライブラリの版を固定し、同じ版で組み立て直せる | Gradle の固定ファイルと `package-lock.json` の確認 |

コードは `apps/bouquet/` に置きます。リポジトリの今の技術（`technology-stack.md`）のうち、Node.js は文書の道具と JavaScript の検査だけに使い、プログラムの実行には使いません。

## Sources

- `nfr-requirements-questions.md`（Q1〜Q4、Q7）、`codekb/case-study-bouquet-ai-dlc/technology-stack.md`
- `inception/requirements-analysis/requirements.md`、`inception/contract-design/contract-summary.md`、`inception/domain-design/components.md`
- `functional-design/functional-spec.md`、`functional-design/rules.md`
