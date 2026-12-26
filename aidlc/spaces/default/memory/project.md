# Project-Level Rules

> Project-specific specialisation and corrections. Loaded after `org.md` and
> `team.md` as strict-additive guidance; contradictions with broader policy
> are rejected. Populated by practices-discovery and the self-learning loop.
>
> Use sparingly: most teams don't need a project layer. Reach for it
> only when this specific project needs stable, durable guidance beyond the
> team practice (for example, package-specific release checks or an additional
> regression suite for a legacy component).

## Way of Working

<!-- Project-specific specialisation. Example: -->
<!-- This monorepo requires package-scoped branch names and a package owner -->
<!-- review in addition to the team's normal merge policy. -->

## Walking Skeleton

<!-- Project-specific specialisation. Example: -->
<!-- The walking skeleton must exercise the legacy service adapter as well -->
<!-- as the new service boundary. -->

## Testing Posture

<!-- Project-specific specialisation. -->

## Guard Policy

<!-- Project-specific. Mode: strict, relaxed, or off. Strict here holds for every intent, whatever one person asks in chat; relaxed or off here applies to every intent whose policy came from its scope, unless the person sets another; changing this line changes it. A section under the retired Change Control heading, written by an earlier release, is still read. -->

## Deployment

<!-- Project-specific specialisation. -->

## Code Style

<!-- Project-specific specialisation. -->

## Tech Stack

<!-- Technology choices locked for this project. -->

## Decided

<!-- Decisions made in earlier stages that should not be re-asked. -->
<!-- Format: DECIDED: [decision] (Stage [slug], [date]) -->

## Scope Overrides

<!-- Custom scope rules for this project. -->

## Forbidden

<!-- Populated by practices-discovery affirmation gate. -->
<!-- Format: NEVER [behavior] (affirmed [date]) -->
<!-- Example: NEVER throw exceptions across service layer boundaries (affirmed 2026-05-17) -->

- NEVER 構造の変更と動作の変更を同じコミットに含める (affirmed 2026-12-18)

- NEVER テストが失敗している状態でコミットする (affirmed 2026-12-18)

- NEVER 手順書にある環境操作のために、独自の一時スクリプトを書く (affirmed 2026-12-18)

- NEVER `ops/scripts/` などの運用スクリプトの置き場に一時ファイルを置く (affirmed 2026-12-18)

## Mandated

<!-- Populated by practices-discovery affirmation gate. -->
<!-- Format: ALWAYS [behavior] (affirmed [date]) -->
<!-- Example: ALWAYS use Result<T,E> for fallible operations in service layer (affirmed 2026-05-17) -->

- ALWAYS 作業の前にチェックボックス付きの計画を書き、オーナーの承認を得てから 1 ステップずつ実行する (affirmed 2026-12-18)

- ALWAYS 情報が足りないときは、仮定で埋めずにオーナーに質問する (affirmed 2026-12-18)

- ALWAYS 新規ファイルの作成は、実行前にオーナーの承認を得る。承認済みのステップ計画に載っているファイルは、承認済みとみなす (affirmed 2026-12-18)

- ALWAYS 重要ファイルの削除、構造変更、新しい API や外部ライブラリの導入、認証・認可の実装、データベースのスキーマ変更、本番環境の設定変更は、実行前にオーナーの承認を得る (affirmed 2026-12-18)

- ALWAYS `main` への変更は Pull Request で入れ、テストと lint の合格をマージの条件にする (affirmed 2026-12-18)

- ALWAYS 最初の Bolt にウォーキングスケルトンを入れる (affirmed 2026-12-18)

- ALWAYS テストを先に書き、失敗を確認してから最小限を実装する (affirmed 2026-12-18)

- ALWAYS 全体の行カバレッジを 80% 以上に保つ (affirmed 2026-12-18)

- ALWAYS リンターとコンパイラーの警告を 0 件に、循環的複雑度を 10 以下に保つ (affirmed 2026-12-18)

- ALWAYS コミットメッセージは Conventional Commits の形式で、日本語で書く (affirmed 2026-12-18)

- ALWAYS ステージングと本番への操作は、先に `docs/operation/` の運用手順書を読み、定義済みのタスクを使う (affirmed 2026-12-18)

- ALWAYS 手順書に無い操作が必要で既存のタスクも無いときは、正式なタスクとして追加し、手順書にも記載する (affirmed 2026-12-18)

## Corrections

<!-- Project-specific corrections from human feedback. -->
<!-- Format: NEVER/ALWAYS [behavior] (learned [date]) -->
- デモ環境に限り、依頼者の指示（2026-12-26）で、「最初の版は開発用の PC だけで動かす」の例外として、架空のデータだけのデモ用アプリを Heroku（Eco と Heroku Postgres Essential）に配備してよい。契約と請求の確認、Heroku の API キーの登録は依頼者が行い、AI は鍵の値を扱わない。それ以外の配置は引き続き行わない (learned 2026-12-26)
