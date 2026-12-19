# 検査と取り込みの流れ：U1 細く通す

コードを書いてから統合先（`claude/windows-aidlc-run`）に入れ、PC で動かすまでの流れです。検査の中身は [logical-components](../nfr-design/logical-components.md) の LC5、コマンドは [infrastructure-specification.md](infrastructure-specification.md) にあります。

## 流れ

1. Bolt のブランチを、統合先から作る
2. 失敗する試験を先に書き、失敗を確かめ、通す実装を書く。意味のある区切りでコミットする
3. `bouquet:verify` を PC で通す。失敗したら先に進まない
4. 依頼者が、コードと動くものを確かめて承認する
5. 1 つのコミットにまとめて（squash）、統合先に入れる
6. 統合先で `bouquet:verify` をもう一度通し、アプリを起動して、できているところまでの流れを確かめる

GitHub への push は、この流れに入れません。時期と宛先を依頼者に確かめてから行います。

## 検査の段階

`bouquet:verify` は、1 つの Maven のコマンド（`mvn verify`）です。上から順に動き、1 つでも失敗したら止まります。

| 段階 | 検査 | 通る条件 | 満たす要件 |
| :--- | :--- | :--- | :--- |
| 1. 書き方 | Spotless、Checkstyle、`th:utext` と画面に直接書いたスクリプトがないこと | 警告 0 件、分岐の複雑さ 10 以下 | NFR7.2、NFR12.2 |
| 2. 組み立て | Java のコンパイル | 誤りと警告 0 件 | NFR12.4 |
| 3. 業務の規則と境目 | JUnit、ArchUnit | すべて通る | NFR12.3、NFR14 |
| 4. 保存と入り口 | 本物の H2 のファイルを使う試験、ログインなしで断る試験、返事の設定の試験 | すべて通る | NFR3、NFR4、NFR5、NFR7、NFR8、NFR11 |
| 5. 画面 | 組み立てた jar を起動し、Chrome と Edge で主な流れ、axe、幅 375 と 1,280 を確かめる。強制で終わらせる試験も 1 回ずつ行う | すべて通り、axe の違反 0 件 | NFR3.3、NFR9、NFR10 |
| 6. カバレッジ | JaCoCo。3 と 4 の結果で測る | 全体 80% 以上、各部品の `domain` 90% 以上 | NFR12.1 |

- 段階 5 のブラウザーは、PC にある Chrome と Edge を使う。どちらかがなければ、飛ばさずに失敗させる
- ログインの時間の差（NFR5.4）は、ほかの作業の影響で揺れるため `bouquet:perf` で測る。`bouquet:verify` では、登録のない名前でも照らし合わせの計算を呼ぶことだけを確かめる
- U1 の段階 1 で、上の仕組みをすべて小さく作り、道具が Java 25 で動くことを確かめる。通る条件を、あとから緩めない

`bouquet:perf` は、U1 の段階 4 のあとに動かし、結果を依頼者に示します。毎回の取り込みの条件にはしません。

## 環境を進める順番

| 環境 | 入れるもの | 条件 |
| :--- | :--- | :--- |
| 試験用（毎回作って消す） | 作業中のコード | なし |
| ふだん使う環境（PC） | 統合先のコード | `bouquet:verify` と依頼者の承認 |

ステージングと本番はありません。少しずつ切り替える方法や、機能を隠す切り替えの仕組みも使いません。

## 取り消すとき

1. アプリを止める
2. 統合先で `git revert` を行い、変更を打ち消すコミットを作る
3. `bouquet:verify` を通す
4. 表の形が変わっていれば、アプリが起動のときに示すので、`bouquet:reset` で作り直し、`bouquet:staff` でスタッフを登録し直す
5. アプリを起動し、できているところまでの流れを確かめる

## 秘密の値

アプリにも検査にも、秘密の値はありません。試験で使うスタッフのパスワードは、試験のたびに乱数で作ります。git に決まった値を置かないためです。

## GitHub での検査

push したあとに GitHub でも同じ検査を動かす仕組みは、最後の CI Pipeline のステージで作ります。そこで、`mvn verify` をそのまま動かせるように、PC だけにある場所や設定を検査の中に書きません。

それまでは PC の検査だけになります。PC にしかないものに頼っていても気づけないのが残る危険で、CI Pipeline で初めて見つかるかもしれません。

今ある 2 つの仕組み（文書サイトの公開と、開発コンテナの公開）は変えません。この流れの手順書を `docs/operation/bouquet/` に足すので、`main` に入れたときは、文書サイトに手順書も公開されます。`main` に入れるかは、push の前に依頼者に確かめます。

## もとにした文書

[security-design](../nfr-design/security-design.md)、[reliability-design](../nfr-design/reliability-design.md)、[performance-design](../nfr-design/performance-design.md)、[scalability-design](../nfr-design/scalability-design.md)、[observability-design](../nfr-design/observability-design.md)、[components](../../../inception/domain-design/components.md)、[functional-spec](../functional-design/functional-spec.md)、[contract-summary](../../../inception/contract-design/contract-summary.md)
