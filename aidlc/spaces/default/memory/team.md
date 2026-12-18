# Team-Level Rules

> This team's affirmed practices and corrections. Loaded after `org.md` as
> strict-additive guidance; contradictions with broader policy are rejected.
> Populated by the practices-discovery affirmation gate. Edit at the gate,
> not directly.

## Way of Working

- **Integration branch**: main
- **Changes reach main**: by pull request
- 私たちはオーナー 1 名が判断と承認を持ち、AI エージェントが計画・実装・検証の作業をします。
- Pull Request は、テストと lint の合格をマージの条件にします。承認者の人数は必須にしません。
- 短い作業ブランチで作業し、Bolt（構築の 1 回）ごとに `main` へ入れます。`develop` やリリースブランチのような長く残るブランチは作りません。
- 個々のコミットを残し、マージコミットで `main` に入れます。AI-DLC の既定であるスカッシュは使わず、マージ方式は `merge` を指定します。
- AI は作業の前にチェックボックス付きの計画を書き、オーナーの承認を得てから 1 ステップずつ進めます。Unit ごとのステップ計画は、コードを書く前に承認を得ます。
- 承認済みのステップ計画に載っている新規ファイルは、承認済みとみなします。計画にないファイルを作るときは、あらためて承認を得ます。
- コミットメッセージは Conventional Commits の形式で、日本語で書きます。構造の変更と動作の変更は、別のコミットに分けます。
- AI が作ったコミットには `Co-Authored-By` 行を付けます。
- 設計などの成果物は `aidlc/` の記録を正とし、確定した設計と ADR を `docs/` に反映します。両者が食い違うときは `aidlc/` に合わせます。

## Walking Skeleton

- 最初の Bolt で、画面からデータベースまで通して動く最小の版（ウォーキングスケルトン）を作り、部品どうしがつながることを確かめます。
- 範囲は「商品を 1 件登録し、注文し、受注として確認する」までです。在庫推移の表示は含めません。
- オーナーが動作を確認して承認するまで、次の Unit の構築に進みません。
- 承認の直後に、残りを自動で続けるか、区切りごとに確認するかをオーナーが 1 回だけ選びます。どちらでも、ステップ計画の承認と失敗時の判断はオーナーが行います。

## Testing Posture

- **Methodology**: tdd
- **Ordering**: 失敗するテストを 1 つ書いて失敗を確認し、そのテストを通す最小限の実装を書き、テストが通る状態でリファクタリングする。
- **Methodology evidence**: `CLAUDE.md` の TDD の三原則と、開発体制についてのオーナーの回答に基づきます。
- テストの量は Standard を下限にします。本番で使う機能は、これより減らしません。
- 全体の行カバレッジは 80% 以上を必須にします。在庫推移などの業務ルールの部分は 90% を目標にします。目標に届かなくても、マージは止めません。
- E2E テスト（画面から通しで動かすテスト）は、Bolt ごとに主要な流れを 1〜数本作ります。すべての受入条件を E2E で確かめることはしません。
- `main` に入れる前に、CI でビルド、lint、すべてのテストを実行します。1 つでも失敗したら入れません。
- テストフレームワークは、技術スタック選定で決めます。

## Guard Policy

<!-- Affirmed by the team. Mode: strict, relaxed, or off. Strict here holds for every intent, whatever one person asks in chat; relaxed or off here applies to every intent whose policy came from its scope, unless project.md or the person sets another; changing this line changes it. A section under the retired Change Control heading, written by an earlier release, is still read. -->

## Deployment

- 最初のバージョンは、開発者のパソコンと CI で動くところまで届けます。環境の構築とデプロイは、今の計画に含めません。
- 動かす環境は、技術スタック選定とインフラ設計で決めます。
- ステージング環境への自動デプロイは、環境ができてから始めます。そのときは、`main` に入った変更を自動でデプロイします。
- 本番へのデプロイは、オーナーの手動の承認を必ず通します。デプロイ後の動作確認と、元に戻す手順を用意してから行います。
- リリースは Semantic Versioning の `vX.Y.Z` タグで示します。
- ステージングと本番への操作は、`docs/operation/` の運用手順書に従い、定義済みのタスクを使います。

## Code Style

- フォーマッターとリンターは、言語を決めたときに、その言語の標準のツールを推奨設定で採用します。
- リンターとコンパイラーの警告 0 件と、循環的複雑度（1 つの関数の中の分岐の多さ）10 以下を必須にします。違反があれば `main` に入れません。
- 命名は言語の慣習に従います。業務の言葉は、要件定義の用語に合わせます。
- アプリケーションのコードは `apps/bouquet/` に置きます。
- 文書は日本語のですます調で書き、句読点は「。」「、」を使います。日本語と半角英数字の間には半角スペースを入れます。
## Forbidden

<!-- Team-specific forbidden patterns -->

## Mandated

<!-- Team-specific mandates -->

## Corrections

<!-- Self-learning loop appends here. -->
