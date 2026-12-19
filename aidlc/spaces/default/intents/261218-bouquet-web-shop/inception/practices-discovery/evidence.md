# 開発の進め方の根拠

調べたのは pipeline-deploy の担当（リード）だけで、ほかの担当の確認は行っていません（Collaborators が off のため）。ファイルと git の履歴は読んだだけで、プログラムは動かしていません。人への質問 7 件には回答があり、まとめも確認されています。「読み取ったこと」は質問の前に調べた内容で、決まったことは「質問の結果」にあります。

## 見たもの

| 種類 | 対象 |
| :--- | :--- |
| ルール | `aidlc/spaces/default/memory/` の `org.md`、`team.md`、`project.md`、`phases/inception.md` |
| 調査結果 | `aidlc/spaces/default/codekb/case-study-bouquet-ai-dlc/` の code-structure、technology-stack、dependencies、code-quality-assessment、architecture、business-overview |
| 人の決定 | `ideation/feasibility/` の `feasibility-questions.md` と `constraint-register.md`、`ideation/scope-definition/` の `scope-definition-questions.md`、`scope-document.md`、`intent-backlog.md` |
| 設定 | `.github/workflows/` の 2 件、`package.json`、`.gitattributes`、`.claude/scopes/aidlc-mvp.md` |
| 規約 | `CLAUDE.md`、`AGENTS.md`、`.claude/skills/git-commit/SKILL.md` |
| ガイド | `knowledge/documents/booster/` のコーディングとテストガイド、テスト戦略ガイド、リリースガイドの関係する節 |
| git | 全ブランチの 15 コミットと、ブランチの一覧（手元にある情報だけ。リモートの最新は取得していない） |

## 読み取ったこと

### 進め方

| 分かったこと | 根拠 | 確かさ |
| :--- | :--- | :--- |
| 今の `team.md` の 4 つの規律を引き継ぐ | `team.md` の Way of Working | 今の基準 |
| 依頼者 1 人と AI で進め、承認とコードの確認は依頼者が行う | `feasibility-questions.md` の Q4、C-05 | 人の決定 |
| Mac の作業とは比べるだけで、合わせない | 同 Q6、C-08 | 人の決定 |
| push は、時期と宛先を人に確認してから行う | `practices-discovery-questions.md` の Q1 の「GitHub への push の時期と宛先は、その前に改めて確認します」と、そのまとめの確認（Looks correct） | 人が確認済み |
| `main` の 10 コミットは 1 本の直線で、マージコミットもプルリクエストの跡もない。すべて 2026-12-18 の約 25 分間に、1 人の名前で作られた | b88f597 から 6ade020 まで | 事実。ただし立ち上げ時だけなので、習慣とは言えない |
| AI-DLC の作業は `main` の 6ade020 から分かれた 2 本のブランチにある。この作業は `claude/windows-aidlc-run`（86f7b47、630b136、リモートの追跡先なし）、もう 1 本は `claude/project-thread-j9jild`（3372024、cad8ea0） | ブランチの一覧と履歴 | 事実 |
| 統合先は `claude/windows-aidlc-run` | このステージの「記録を置くブランチ」の考え方と、記録が今このブランチの作業フォルダにあること | 推定だったが、Q1 の回答で確定 |

### 最初に細く通すか

人の決定で決まっています。`scope-definition-questions.md` の Q6 の回答は A で、3 つの機能を細く通したものを最初に作ります。中身は `intent-backlog.md` の「作る順序の案」の 1 番目です。mvp の設定（`.claude/scopes/aidlc-mvp.md` の `skeleton: on`）とも合います。質問は要りません。

### テスト

| 分かったこと | 根拠 | 確かさ |
| :--- | :--- | :--- |
| テストを先に書く | `team.md`、C-09、`CLAUDE.md`、`AGENTS.md` の「テスト指示」 | 今の基準。4 つとも一致 |
| 行カバレッジ 80% 以上と、マージ前の CI の実行 | `org.md` の mvp の下限。booster のガイドも 80% 以上を必須とする | 組織のルール |
| ドメイン層 90%、アプリケーション層 85%、インフラ層 70% という目標もある | booster のテスト戦略ガイドの「コードカバレッジ目標」 | 参考。Q3 で、業務の規則の 90% だけを採った |
| テスト、Lint、カバレッジの仕組みは 1 つもない。今のワークフローは、プルリクエストでは動かない | code-quality-assessment の Q-01 と Q-02 | 事実 |

### デプロイ

| 分かったこと | 根拠 | 確かさ |
| :--- | :--- | :--- |
| 開発用の PC の中だけで動かし、AWS は使わない | `feasibility-questions.md` の Q7、C-02 | 人の決定 |
| 有料のサービスを新しく契約しない | 同 Q5、C-07 | 人の決定 |
| Operation のステージはすべて行わない。CI のステージ（3.7）は行う | `aidlc-state.md` の Scope Configuration | 計画 |
| `org.md` の「マージしたらステージングに配置する」は、配置先がないため当てはまらない | 上の 3 つ | 推論 |
| `main` への push で文書サイトを公開する。どの名前のタグの push でも、開発コンテナを `latest` 付きで公開する | `mkdocs.yml`、`docker-publish.yml` の `on.push` | 事実 |
| 今のリリースのタスクは使えない | code-quality-assessment の T-01 から T-03 | 調査結果 |

### コードの書き方

| 分かったこと | 根拠 | 確かさ |
| :--- | :--- | :--- |
| Conventional Commits の形で書く | `team.md`。人と AI の 14 コミットがすべてこの形（`gh-pages` の自動の 1 件を除く） | 今の基準。履歴とも一致 |
| 説明は日本語で書く | 同じ 14 コミット、`AGENTS.md`、`git-commit` スキル | 規約。履歴とも一致 |
| 構造の変更と動作の変更を分ける | `AGENTS.md`、`git-commit` スキル | 規約。`team.md` にはなかったため足した |
| アプリは `apps/bouquet/` に置く | code-structure の「これから作るアプリの置き場」 | 規約 |
| 既存の運用スクリプトは、英語の名前と日本語の JSDoc が基本 | code-structure の「コードの書き方」 | 事実。アプリの名前の言語は Q5 で決定 |
| 技術は未定で、フォーマッターと Linter の設定もない | `feasibility-questions.md` の Q3、technology-stack、code-quality-assessment | 事実 |
| 警告 0 個と、循環的複雑度 10 以下を必須とする基準がある | booster のコーディングとテストガイドの「品質基準」 | 参考。Q6 で両方を採った |

dependencies と architecture からは、進め方を決める新しい材料は出ませんでした。business-overview は、業務の機能がまだ 1 つもないことの確認に使いました。

## 強い制約の根拠

| 載せたルール | 人の回答 |
| :--- | :--- |
| 開発用の PC の外に配置しない | `feasibility-questions.md` の Q7：A |
| 有料のサービスを新しく契約しない | 同 Q5：A |
| 実在の個人情報とカード情報を扱わない | 同 Q2：A |
| Mac の成果物を取り込まない | 同 Q6：B |

この 4 件は、`practices-discovery-questions.md` のまとめの「決してしないこと」でも確認されています（Looks correct）。

テストを先に書くことと、push の前に人に確認することは、進め方の文書に書き、強い制約には入れていません。まとめで「決してしないこと」として確認されたのが、上の 4 件だけのためです。

## 質問の結果

`practices-discovery-questions.md` の 7 件の回答です。まとめも「Looks correct」で確認されています。

| 質問 | 回答 | 決まったこと |
| :--- | :--- | :--- |
| Q1 できたものを集めるブランチ | A | `claude/windows-aidlc-run` に、プルリクエストなしで直接入れる。push の時期と宛先は、その前に改めて確認する |
| Q2 自動の検査を動かす場所 | A | PC で 1 つのコマンドを通してから入れる。push したあとに GitHub でも同じ検査を動かす |
| Q3 カバレッジ | A | 全体は 80% 以上、業務の規則は 90% 以上。対象は `apps/bouquet/` だけ |
| Q4 動くことの確かめ方 | A | 変更を集めるたびに PC で起動し、最小の流れを確かめる。問題が出たら変更を取り消し、データは架空のものから作り直す。版のタグは付けない |
| Q5 コードの中の名前 | A | 英語にし、業務用語との対応を用語集に書く。コメントとテストの説明は日本語 |
| Q6 書き方の検査の厳しさ | A | 警告が 1 つでもあれば入れない。分岐の複雑さは関数ごとに 10 以下 |
| Q7 AI が関わったコミットの印 | A | `Co-Authored-By` の行を付ける |

## 解決した点

| 下書きで未解決だったこと | 解決 |
| :--- | :--- |
| 統合先のブランチと、変更の入れ方 | Q1 で決定。`org.md` の既定（`main`、プルリクエスト）は使わない |
| 検査をいつ、どこで動かすか | Q2 で決定。質問文で「A は、PC での実行をその検査とみなすことになる」と示したうえでの回答のため、PC での実行を `org.md` の「マージ前の CI」とみなす |
| カバレッジを 80% より厳しくするか | Q3 で決定 |
| 動かして確かめる時期と、戻し方 | Q4 で決定 |
| コードの中の名前の言語 | Q5 で決定 |
| `Co-Authored-By` の扱いの食い違い | Q7 で決定。`git-commit` スキルの「付けない」より優先する |
| push を人の判断とすることの出典 | Q1 の質問文と、まとめの確認 |

## 人に直接は尋ねていない点

進め方の文書には、回答そのものではなく、ルールや回答から補った行があります。承認のときに確かめてください。

| 補ったこと | 元にしたもの |
| :--- | :--- |
| Bolt のブランチを統合先から作り、1 つのコミットにまとめて戻す | `org.md` の既定のまとめ方（squash）。元と戻し先だけを Q1 の回答に合わせた |
| 取り消しに `git revert` を使う | Q4 の「変更を取り消し」を、履歴を残す方法で具体化した |
| 最小の流れがそろうまでは、できているところまでを確かめる | Q4 の「最小の流れを確かめる」を、作る途中にも当てはまるようにした |
| `main` やタグの push が外への公開になることを、push の前の確認で伝える | 今のワークフローの動きと、Q1 の push の確認 |

## 残る点

| # | 内容 | 影響 |
| :--- | :--- | :--- |
| 1 | PC で通す 1 つのコマンドも、push のあとに GitHub で動かす検査も、まだない | 技術を選んだあと、Construction で作る。それまでは検査を通す決まりを守れない |
| 2 | push のあとの GitHub の検査が失敗したときの扱いは、尋ねていない | CI のステージ（3.7）で決める |
| 3 | 「業務の規則を表すコード」の範囲が、まだコードの場所として決まっていない | 90% の下限を測れない。設計のステージで決める |
| 4 | 規約の古い記述。`AGENTS.md` は、存在しない `src/` と `tests/` を示す | AI がアプリを違う場所に作るおそれがある。今回は直していない |
| 5 | `git-commit` スキルの「付けない」という記述が残っている | Q7 の決定と食い違ったままになる。今回は直していない |
