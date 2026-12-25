## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-requirements/scalability-requirements.md > NFR2.9（tech-stack-decisions.md の TSD-10） | 「読み解く前後のメモリーの増え方が 64 MB 以下」は、読み解いている間の一番多いときを測りません。終わったあとに解放されれば合格します。また、段階的に表示する形式（プログレッシブ）の JPEG は、JDK の JPEG の部品が、間引いて読んでも画像全体の分の作業用メモリーを Java の管理の外に取ると考えられます（この見直しでは実行して確かめていません）。その分は `-Xmx512m` でも抑えられず、5,000 万画素なら 64 MB を大きく超えるおそれがあります。測る写真にプログレッシブの JPEG はありません | 合格の基準を「読み解いている間の最大の増え方」にし、何で測るか（Java の中のメモリーか、プロセス全体か）を書いてください。測る写真に 5,000 万画素のプログレッシブの JPEG を足してください。超えた場合の扱い（断る、画素数の上限を下げる）は、本人に聞くことに加えてください | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-requirements/scalability-requirements.md > NFR2.9（observability-requirements.md の NFR11.16） | 同時に読み解く数を待ちきれなかったときの答えが、受け渡し（CT3）にありません。checkPhoto の答えは ok と invalidInput だけで、registerBouquet と updateBouquet にもこの答えはありません。NFR2.9 の中でも、「受け取れませんでしたを示し、故障にはしない」と「写真の誤りとして断られる」が食い違います。花束の保存でも確かめ直すのに、保存で待ちきれなかったときの画面と、同時 2 件の数に入るかが決まっていません | 待ちきれないときの答えを、写真を預けるときと花束を保存するときのそれぞれで決めて、1 つの言い方にそろえてください。受け渡しへの追加（新しい答えの種類）として書くか、どの誤りに含めるかを明記し、保存では何も保存せず入力と預かりを残すことも書いてください | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-requirements/security-requirements.md > 写真の試験の一覧「中の区切りの壊れた PNG」の行 | JDK 25.0.1 で実行すると、IDAT や IHDR の確かめの値（CRC）を壊した PNG は、例外も警告もなく読めました。標準の読み解きだけでは、この行は photoUnreadable になりません。同じ実行で、終わりの区切りのない PNG は誤りになり、終わりの印のない JPEG は警告が出ました | PNG の区切りを順にたどって CRC を確かめるコードを自分で書く（`java.util.zip.CRC32` で足り、新しいライブラリは要りません）と TSD-9 と BR20.1 に書くか、この行を外して、保証しない範囲として本人に聞くことに加えてください | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-requirements/performance-requirements.md > NFR1.9、NFR1.11 | 5 秒の目標は、全体の方針 NFR1（画面を表示する時間）を下げてはいません。ただし、理由の「写真の読み込みは含めない」は画面の表示の話で、受け取る側の確かめを外す根拠にはなりません。上限の写真は 1 回測るだけで、NFR1.9 の保存に使う 5 MB の写真の画素数も決まっていません | 理由を「NFR1 は画面の表示の目標で、写真の確かめには目標がなかったので Q1 で足した」に直してください。上限の写真も回数と合格の数を決め、保存で使う写真の画素数（例：1,200 万画素）を書いてください | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-requirements/reliability-requirements.md > NFR9.9 から NFR9.11 | 要件の NFR9 は、全画面の自動の検査と、人の確認（キーボード、操作中の場所の見え方、読み上げ、200% の拡大、誤りの示し方）を求めています。写真を足す C1 が自動の検査の対象になく、S5、S6、C1 の人の確認の表もありません | 写真ありと写真なしの C1 を axe の対象に足し、S5、S6、C1 を確認の表で人が確かめて不合格 0 件、という要件を足してください | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-requirements/scalability-requirements.md > NFR2.10、NFR2.11 | 期限切れの預かりは次に預けるまで残るので、「ログイン中の状態の数を超えない」は常には成り立ちません。300 MB は作り直した直後にだけ測るので、写真を何度も取り替えたときのファイルの増え方は分かりません | NFR2.10 は「次に預けたあとに成り立つ」と書いてください。NFR2.11 は、写真を取り替える操作を繰り返したあと（起動し直しを含む）のファイルの大きさも測ってください | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability（nfr-requirements） | PASS（gaps 0、orphans 0、invalid_targets 0） | NFR1 から NFR14 の対応は揃っています |
| jshell（JDK 25.0.1、画像を作って壊し、4 分の 1 に間引いて読む） | CRC を壊した PNG は読めて警告なし。IEND のない PNG は誤り。EOI のない JPEG と半分の JPEG は読めて警告あり | 途中で切れた写真の試験は、警告を見れば成り立ちます。CRC の行は標準の部品だけでは成り立ちません |

### Summary

番号は U1、U2、U6 と重ならず（U6 の番号のファイルを確かめ、続きになっています）、NFR5 と NFR6 の N/A は妥当で、全体の方針の速さの基準は下げていません。残る大きな点は、64 MB の基準の測り方と、読み解きの順番待ちが切れたときの答えの 2 件で、基準により READY です。NFR Design に進む前に直すことを勧めます。
