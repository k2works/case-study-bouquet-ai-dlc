<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-24T23:40:00Z — 品質の目標の一覧は、U1〜U9 の nfr-requirements の表にある NFR の細目（286 件）を正とした。nfr-design の PD・SC・RD・OD・SD は、どれも NFR の細目を満たす方法で、別の数字の目標を足していないため、行を分けずに NFR の行の根拠として扱う
- 2026-12-24T23:40:00Z — 各細目を確かめる試験は、Unit ごとの code-generation/traceability.json の target を使う。traceability.json にない観測の細目 15 件（NFR11.1〜11.4、11.7〜11.11、11.23、11.25〜11.27、11.32、11.34）は、試験のコードと設計（OD1、OD2、OD13〜OD15）から試験を探して当てた
- 2026-12-24T23:40:00Z — 確かめ方に「人が確認の表で見る」「実際の読み上げは人が確かめる」を含む NFR9 の細目は、自動の部分が通っても、人の確かめが記録されていないので Unverified とする
- 2026-12-24T23:40:00Z — Unit ごとの `test -Dgroups=uN` は、同じ Unit の `verify -Dgroups=uN` の test の段に含まれるので、verify の方だけを動かす。1 つの試験だけを動かすコマンドと構造の変更の確かめのコマンドは、Red と Green のための作業用で、全体の検査に含まれるため動かさない

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-24T23:31:00Z — 最初の verify を、出力を一時ファイルに書き出す形で始めてしまったため、すぐに止め（自分で起動した Maven と試験の処理だけを止めた）、出力をファイルに書き出さない形で始め直した。依頼者のデータと他のプロジェクトの処理には触れていない
- 2026-12-25T00:10:00Z — 手順書の最小の流れに要る `bouquet:reset`（「はい」の答え）と `bouquet:staff`（パスワード）は、アプリが本物の端末（`System.console()`）からだけ受け付ける。AI の道具からは答えを打てないため、試験用の場所のデータとスタッフを作れない。独自のスクリプトや依頼者のデータで代わりにすることはせず、最小の流れは人の確かめとして返す
- 2026-12-25T04:58:49Z — 2026-12-25 の通しの `bouquet:verify` は成功（1,689 件、失敗 0、カバレッジ 96.37%）。前の中断した実行の古い報告ファイルが surefire-reports に残り、集計に混ざったため、更新時刻が今回の実行以降のものだけを数えた
- 2026-12-25T04:58:49Z — `bouquet:perf` で `PhotoMemoryPerf` が 64.8 MB で失敗。同じ試験だけの再実行は 55.2 MB で通過。基準は動かさず、Not Met として記録し、停止して尋ねる段に進んだ
- 2026-12-25T04:58:49Z — 品質目標の対応のうち、traceability.json にない 7 件（NFR11.1〜11.4、11.23、11.25、11.26）は、試験の中身と設計（OD13〜OD15）から私が当てた。人の見直しを求める
- 2026-12-25T05:01:37Z — 人が「Retry with fix」を選んだ（メモリー 64.8 MB の失敗）。U3 の画素数の上限を 1,200 万から 1,000 万に下げる戻し（Loop-back 1）を始める。基準の 64 MB は動かさない

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-25T04:31:00Z — PC のセッションが止まって perf の 1 回目が途中で終わったため、verify と perf を流し直した。2 回目の verify の結果を正とし、1 回目の verify と Unit ごとの verify は、同じ数で通ったことの裏付けとして残した
- 2026-12-25T04:31:00Z — 設定のファイルが根拠の NFR12 の細目は、別の試験を足さずに、verify が通ったこと、Checkstyle の違反 0、JaCoCo の値で Met にした。目標を緩めずに確かめられ、検査のコマンドが下限を下回ると失敗するため
- 2026-12-25T04:31:00Z — perf のあいだに、自分が起動していない `gulp bouquet:verify`（12:55〜13:31 JST）が同じ target で動いていた。止めずに、perf の結果と、そのあとの failsafe と JaCoCo の値が 2 回目の verify と同じことを確かめて、結果を有効とした

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-25T04:31:00Z — 人の確かめ 13 件（NFR9 の 12 件と、PC での最小の流れ）を、承認の前に依頼者が行うか、記録を残したうえで次へ進めるかを、承認の場で決めてもらう
- 2026-12-25T04:31:00Z — U1、U6、U7 の traceability.json に NFR11 の観測の細目 15 件の対応が載っていない。記録を足すか、このまま受け入れるかを決めてもらう
- 2026-12-25T04:31:00Z — 12:55〜13:31 JST に同じ target で動いていた `gulp bouquet:verify` は誰が起動したものか。同時に動くと target を書き換え合うため、次からは重ならないようにしたい
- 2026-12-25T04:58:49Z — NFR2.9 の余裕は U3 の記録で 3 MB ほど。JDK（25.0.5.1）と負荷でゆらぐ。上限を戻すか下げるかは U3 の決定（案 A）に関わるので、人が決める
