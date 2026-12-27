# Team-Level Rules

> This team's affirmed practices and corrections. Loaded after `org.md` as
> strict-additive guidance.
> Populated by the practices-discovery affirmation gate. Edit at the gate,
> not directly.

## Way of Working

- **Integration branch**: pure-aidlc
- **Changes reach main**: by direct push
- 変更は `pure-aidlc` に集め、直接 push する。上の「Changes reach main」は固定の項目名で、ここでは `pure-aidlc` への届け方を指す。`main` には届けない。
- 作業のまとまりごとに 1 つのコミットにする。

## Walking Skeleton

- このプロジェクトでは、最初に必ず、端から端まで動く最小の版を作る。
- 最初の版では、基本情報の一部を登録し、日別の在庫予定を画面で見られるところまでを通す。
- 注文と入荷は確認用のデータで代える。

## Testing Posture

- **Methodology**: tdd
- **Ordering**: 振る舞いごとに、失敗するテストを先に書き、それを通すコードを書いて、最後に整える。
- **Methodology evidence**: 進め方の聞き取りで、本人が TDD を選んだ。
- コードの行の 80% 以上をテストで通す。
- push の前に、手元で全部のテストを通す。push の後に、GitHub でも同じ確認（CI）を動かす。失敗したら、次の作業より先に直す。
- 直接 push するため、`org.md` の既定である「取り込む前に CI を通す」は、上の進め方に置き換える。

## Guard Policy

<!-- Affirmed by the team. Mode: strict, relaxed, or off. Strict here holds for every intent, whatever one person asks in chat; relaxed or off here applies to every intent whose policy came from its scope, unless project.md or the person sets another; changing this line changes it. A section under the retired Change Control heading, written by an earlier release, is still read. -->

## Deployment

- 手元の PC だけで動かす。自動の配置はしない。`org.md` の既定である検証環境への自動の配置と、本番への配置の承認は、このプロジェクトでは使わない。
- 決まった手順で起動し、前の版にも戻せるようにする。

## Code Style

- 使う技術が決まった後、その言語で標準的な整形と検査の道具を選び、自動の確認に入れる。
- 業務の言葉（単品、商品、在庫予定など）は、用語をそろえて使う。
## Forbidden

<!-- Team-specific forbidden patterns -->

## Mandated

<!-- Team-specific mandates -->

## Corrections

<!-- Self-learning loop appends here. -->
