# 速さの設計：U4 WEB 注文

[速さの要件](../nfr-requirements/performance-requirements.md)（performance-requirements）をどう満たすかを決めます。

- 技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）にあります。
- 受け渡しは[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT4 にあります。
- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。
- [U1 の PD1 から PD4](../../u1-walking-skeleton/nfr-design/performance-design.md) から [U3 の PD13 から PD17](../../u3-catalog/nfr-design/performance-design.md) までは、そのまま続きます。番号はその続きです。

## PD18 決まりは起動のときに 1 回だけ作る（NFR1.13）

- `getInputRules` の答え（FieldRule の一覧と phone の決まり）は、時刻にもデータにも左右されないので、注文の入力の決まり（LC15 の `OrderInputRules`）の定数として、起動のときに 1 回だけ作ります。保存先は読みません
- StorefrontUI は、C2 を作るたびに、この定数を属性に書き出すだけです。誤りの文（`data-message-*`）も、StorefrontUI の文の表（定数）から書き出します
- 属性は 8 つの欄で合わせて 2 KB に届かないので、C2 の答えの大きさは、ほとんど変わりません

## PD19 画面での確かめは、1 回の操作で欄を 1 回ずつ見る（NFR1.16）

- 全画面用の動きのファイルは、見た目の 1 文字を数える `Intl.Segmenter` を、画面を開いたときに 1 つだけ作って使い回します
- 「内容を確認する」を押したときは、8 つの欄を 1 回ずつ確かめます。欄を離れたときは、その欄だけを確かめます
- 1 つの欄では、前後の空白を除く、改行をそろえる、文字を数える、形を確かめる、の順に、値を先頭から 1 回ずつ見るだけにします。いちばん長い欄（符号の数 1,016）でも、数ミリ秒で終わる見込みです
- 受け取る側には問い合わせません

## PD20 確定の確かめ直しは、押さえる前に行う（NFR1.14）

- 確定のときの入力の値の確かめ直し（BR24.1）は、保存先を読まない計算だけです。受注番号の行を押さえて、送り直しを見分けたあとに行い、花束と花材を押さえる前に終えます。断るときは、花束と花材を押さえません
- 花束の今の内容を作るときに読む花材の名前（`listMaterials`）は、U1 のまま、1 回の確定で 1 回だけ読みます

## PD21 戻る操作は、花束を 1 回読むだけにする（NFR1.15）

- 戻る操作（POST `/order/edit`）は、見えない欄の入力を C2 の欄に戻し、花束が「出す」かを `getBouquet` で 1 回だけ確かめ、`getDeliveryRange` を 1 回読みます。保存先には書きません
- 確定の断りから C2 を返すとき（invalidInput）も、同じく `getDeliveryRange` を 1 回だけ読みます（BR24.6）

## PD22 測る項目（NFR1.13 から NFR1.16）

U3 の PD17 の測りに、注文の項目を足します（名前は Code Generation で決める。仮に `OrderSpeedPerf`）。

| 項目 | 測るところ | 回数 |
| :--- | :--- | :--- |
| C1（花束 50 種類、0 件、読み込めない） | 開く操作から一覧が操作できるまで | 20 回ずつ |
| C2 を開く、確認（ok、8 つの欄の誤り、notOrderable、故障） | 押してから次の画面が操作できるまで | 20 回ずつ |
| 確定（6 つの結果） | 押してから結果が見えるまで | 20 回ずつ |
| 戻る操作（C2、開けなかった） | 押してから次の画面が操作できるまで | 20 回ずつ |
| 画面での確かめ（押したとき、欄を離れたとき） | 押すか離れてから、文が見えるか消えるまで | Chrome と Edge で 20 回ずつ |

- データは、U3 の測りのデータ（花材 100 種類、写真付きの花束 50 種類）に、上限いっぱいの受注 1,000 件を足して作ります。上限いっぱいの値は、performance-requirements の「上限いっぱいの入力」の表のとおり、試験の中で文字を組み立てて作ります
- 故障は、試験のときだけ入れる壊せる部品で起こします（Q6、[reliability-design.md](reliability-design.md) の RD36）
- 画面での確かめの時間は、ページの中の時刻（`performance.now`）で、押すか離れた直後から、誤りの文の要素が変わるまでを測ります
- 結果は、U3 と同じく `apps/bouquet/target/perf` に残し、測った日の PC の CPU、メモリー、ブラウザーの版を添えます
