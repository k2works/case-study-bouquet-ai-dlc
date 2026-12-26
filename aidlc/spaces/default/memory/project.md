# Project-Level Rules

> Project-specific specialisation and corrections. Loaded after `org.md` and
> `team.md` as strict-additive guidance.
> Populated by practices-discovery and the self-learning loop.
>
> Use sparingly: most teams don't need a project layer. Reach for it
> only when this specific project needs stable, durable guidance beyond the
> team practice (for example, package-specific release checks or an additional
> regression suite for a legacy component).

## Way of Working

<!-- Project-specific specialisation. Example: -->
<!-- This monorepo requires package-scoped branch names and a package owner -->
<!-- review in addition to the team's normal merge policy. -->
<!-- A project that merges into another branch than team.md names says so on its own line, read before team.md's: -->
<!-- - **Integration branch**: develop -->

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
<!-- Format: - NEVER [behavior] (affirmed [date]) -->
<!-- Example: - NEVER throw exceptions across service layer boundaries (affirmed 2026-05-17) -->

- NEVER 最初の版のアプリを、開発用の PC の外（AWS などのクラウドを含む）に配置する (affirmed 2026-12-18)

- NEVER 有料のサービスを新しく契約する (affirmed 2026-12-18)

- NEVER 実在の個人情報やカード情報を扱う（データは架空のものだけを使う） (affirmed 2026-12-18)

- NEVER Mac で進めている作業の成果物を取り込む（フェーズの区切りごとに比べるだけにする） (affirmed 2026-12-18)

## Mandated

<!-- Populated by practices-discovery affirmation gate. -->
<!-- Format: - ALWAYS [behavior] (affirmed [date]) -->
<!-- Example: - ALWAYS use Result<T,E> for fallible operations in service layer (affirmed 2026-05-17) -->

## Corrections

<!-- Project-specific corrections from human feedback. -->
<!-- Format: NEVER/ALWAYS [behavior] (learned [date]) -->
- デモ環境に限り、依頼者の指示（2026-12-26）で、Forbidden の「アプリを PC の外に置かない」と「有料のサービスを新しく契約しない」の例外として、架空のデータだけのデモ用アプリを Heroku に配備してよい。Eco の契約と Heroku のログインは依頼者が行い、AI は契約しない。それ以外の配置は引き続き禁止 (learned 2026-12-26) <!-- cid:261218-bouquet-web-shop:ci-pipeline:fc9070ccbae94e99f88e10ce941975b37f1407a77ac8e1fb62dba90044b49469 -->
