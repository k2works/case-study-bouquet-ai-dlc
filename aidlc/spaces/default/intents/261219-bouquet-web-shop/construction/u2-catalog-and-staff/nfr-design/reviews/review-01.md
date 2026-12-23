## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-20T01:07:12Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/nfr-design/logical-components.md > 失敗の広がり（写真の処理のメモリ）、次の段階で決めること / security-design.md > 写真を受け取る（広げる量） | メモリの収支が閉じていない。入れ物は `mem_limit: 1g`、Dockerfile は `-XX:MaxRAMPercentage=60`（Java の領域は約 614 MB まで）、`-XX:+ExitOnOutOfMemoryError` である。設計は「Java の中で 100 MB、外で 300 MB」を写真 1 枚に見込み、足りなければ「仕組みが終わる」としたうえで、入れ物の上限は次の段階に先送りしている。Java の領域の上限と外の 300 MB は別枠で数えられ、合計が 1 GB を超えうる。超えると入れ物ごと止められ、細工した写真 1 枚で全画面が止まる。これは NFR3.11 の「その間もほかの画面が使える」と合わない。また、自動の再起動の設計もない | 平常時の使用量（Spring など）、写真 1 枚分の Java の中と外の最大、スレッドなどを足した合計を表にして、入れ物の上限と `MaxRAMPercentage` を決める（または次の段階の担当と数値の下限を明記する）。広げる前に、縦、横、間引きの数から広げる量を計算し、見込みを超えるものは「読み込めませんでした」で断る。入れ物が止まったときの戻し方（再起動の方針）も書く | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/nfr-design/security-design.md > 写真を受け取る（付いた情報を読むこと） | 「画像の読み手には付いた情報を読ませない」は、JPEG では作れるが、PNG では標準の読み手が画像を読む前に、付いた情報の塊（zTXt、iTXt）を自分で読んで広げる作りだと考えられる。そのため、小さく圧縮した大きな説明の文を広げさせない、という狙いが PNG で守られる根拠が書かれていない（この環境では JDK のソースを確認できなかったため、動きは未確認） | PNG については、読み手に渡す前に自前で塊の並びを走査し、付いた情報の塊の長さに上限を付ける、または画素の塊（IHDR と IDAT など）だけを取り出して読み手に渡す、と設計に書く。圧縮した説明の文を付けた PNG で、広げる量が上限に収まるテストを NFR3.11 の確かめに足す | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/nfr-design/security-design.md > 写真を受け取る（フロー図と「合言葉」の行） | 合言葉が multipart のフォームの欄にあるため、確かめるには本体を解析する必要があり、図の「合言葉、ログイン」の順だと、ログインしていない相手が送った最大 6 MB の本体を、確かめる前に受け取る形になりうる。受け取る場所（メモリ、`/tmp` の tmpfs の大きさ）も決まっていない | 未ログインの相手の本体は解析前に断る、または解析の置き場所と大きさの上限（tmpfs を含む）を決めて書く | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/nfr-design/performance-design.md > 写真を付けた保存の時間の配分 | 配分の合計は 1.9 秒で、「前の 2 人を待つ」が 1.0 秒を占めるが、これは写真の処理が 1 枚 0.5 秒という見込みの積み上げで、待つ時間の上限（10 秒）との関係が書かれていない。なお見込みは測って確かめるとあるため、重くはない | 測ったあとの数を、この表と NFR1.7 の判定に戻す手順を 1 行書く | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage nfr-design | pass: true、gaps 0、orphans 0、invalid_entries 0 | 要件との対応に抜けや孤立はない |

### Summary

要件との対応は欠けなく、順番の押さえ方、管理者の鍵、写真の置き方と片付け、権限の分け方は、作る人が迷わず実装できる水準である。残る懸念は、写真の処理のメモリが入れ物の上限に収まる根拠が閉じていないことと、PNG で付いた情報を読ませない手段の根拠であり、いずれも次の段階か実装の前に直せる範囲なので、Major 2 件（許容の範囲内）で READY とする。
