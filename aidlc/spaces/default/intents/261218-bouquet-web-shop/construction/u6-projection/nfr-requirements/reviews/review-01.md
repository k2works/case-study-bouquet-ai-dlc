## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-20T05:04:19Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/nfr-requirements/security-requirements.md > NFR8.4 の確かめ方 | 確かめ方は「目印になる架空の値で注文してから開き、返事、アドレス、記録に、その値も受注番号もない」としている。しかし U1 の見通しの要件（observability-requirements.md の「記録するもの」）は、業務の操作として「受注ができた（受注番号だけ）」を記録に残すと決めている。注文した時点で記録に受注番号が入るため、この確かめ方は、U6 が何も漏らしていなくても合格できない。逆に、記録の検査を外すと、在庫推移が受注番号を記録に出さないことを確かめる手段がなくなる | 記録の検査を「在庫推移を開いている間に増えた行」に限る（NFR11.11 の「行が増えていない」と同じ形）。注文時に残る受注番号の行と区別できるよう、開く前後の記録の差で比べると書く | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/nfr-requirements/reliability-requirements.md > NFR3.10、および tech-stack-decisions.md > 「同じ時点の内容を読む」の行 | NFR3.10 の確かめ方は「表示と「入荷した」を同時に流す試験を 20 回」だけで、読み取りの途中に保存を差し込む手段がない。短い読み取りでは、時点がそろっていない実装でも 20 回とも当たらずに通りうる。U1 の code-summary.md では、H2 の REPEATABLE READ は、あとから初めて読む表に途中の変更が混ざり（20 回中 20 回は、読みの間に保存を差し込む試験で再現）、SERIALIZABLE の読み取り専用に変えて解決している。U6 は、まさにその「あとから初めて読む表」として入荷予定を足す。tech-stack-decisions.md は「ひとまとまり」とだけ書き、分離の水準を要件にしていない | 読み取りの途中（在庫を読んだあと、入荷予定を読む前）に「入荷した」を差し込んで、結果が前か後のどちらかと一致することを確かめる決まった順の試験を、NFR3.10 の確かめ方に加える。20 回の同時の試験は補助にする。あわせて、在庫推移の読み取りを U1 と同じ水準（読み取り専用の SERIALIZABLE）で行うことを、要件か技術の決定に書く | New |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/nfr-requirements/security-requirements.md > NFR7.10、NFR7.11 の確かめ方と、functional-design/rules.md > BR16.2 | NFR7.10 は「期間、絞り込み、花材のどの選び方のアドレスでも」を対象にし、NFR7.11 は「アドレスに正しくない値を入れても、誤りの画面にせず、決まった表示にする」とする。ところが確かめ方に並ぶのは期間と花材の値だけで、絞り込み（onlyProblems）の正しくない値（文字、空、2 回の指定）の期待する表示がない。BR16.2 にも違反時の動きがなく、BR16.4 の「7 日間にする」に当たる定めが絞り込みにない。boolean の型で受け取る実装は、文字が来ると、既定で 400 の誤りの画面になり、NFR7.11 に反する | 絞り込みの正しくない値の表示（たとえば「絞り込みなし」）を NFR7.11 に書き、確かめ方の値の一覧に絞り込みを足す。BR16.2 に違反時の動きがなければ、functional-design 側にも足す | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/nfr-requirements/reliability-requirements.md > NFR3.11 の 4 つの式 | 4 つの式は、rules.md の決まりと例 3 から例 5 で手計算して成り立つ（例 4 は 55 ＝ 出庫 15 ＋ 廃棄 25 ＋ 期限切れ 0 ＋ 廃棄 15 ＋ 見込み 0、例 5 は 4 ＋ 10 ＝ 7 ＋ 7、式 3 は例 5 で 0 − 3 ＝ 0 − 0 ＋ 0 − 1 − 2）。ただし式 1 の「出庫予定の合計」は、DayFigure が今日以降しか返さない（BR14.1）ため、返す値からは作れない。在庫の入力日より前の受注を除くこと、在庫の入力日から今日の前日までの出庫予定を合計に含むこと、入荷日が今日より前の入荷予定を除くことが、式に書かれていない。1,000 通りの作り方（出荷日の分布、境目の入荷日、0 本の在庫、確認待ち）も決まっていない | 式 1 の各項を、計算への入力の値で定義する（在庫の入力日から最後の日までの出庫予定、足した入荷予定は今日以降のもの）。1,000 通りに、境目と確認待ち、0 本の在庫、入力日より前の受注を含めることを書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/nfr-requirements/reliability-requirements.md > NFR12.7 | 90% の下限を実際に強制しているのは、apps/bouquet/pom.xml の JaCoCo の規則（com.example.bouquet.*.domain のパッケージごと）だけである。NFR12.7 は「計算のコードは、その部分だけで 90% 以上」「割合を結果に書く」とするだけで、計算のコードを置く場所を決めていない。application 側に置くと、下限は検査のコマンドで強制されない。NFR12.8（画面も保存先もなしで試験できる）とも、domain に置くことで整合する | 計算のコードを inventoryprojection.domain に置くと書く。または、下限を強制する範囲を要件に書く | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/nfr-requirements/performance-requirements.md > NFR1.8、NFR1.7 | NFR1.8 は「1 回開き、2 秒以内」で、時間の測定を 1 回で判定する。要件の NFR1 の合格（20 回中 19 回以上）より弱く、1 回の遅れで偶然に落ちることも、偶然に通ることもある。NFR1.7 は、操作に期間の切り替え（W18 の 7 日間から 30 日間）を含めていない | NFR1.8 を NFR1 と同じ 20 回中 19 回にするか、1 回の判定にする理由を書く。NFR1.7 に期間の切り替えを足す | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage nfr-requirements（書き込みなし） | pass: true、gaps 0、orphans 0、missing_from_table 0、invalid_entries 0、invalid_targets 0 | NFR1 から NFR14 の対応は抜けも余りもない。NFR4 から NFR6 の N/A の理由も受け入れられる |
| NFR3.11 の 4 つの式の手計算（例 3、例 4、例 5、廃棄の境目の 3 つ） | 式 1、式 3 は成り立つ。式 2 は BR14.5 で自明、式 4 は計算の起点が同じなので成り立つ | 式そのものは健全。指摘は、項の定義と 1,000 通りの作り方（上の Minor） |
| 今のコード（apps/bouquet/src と pom.xml）の読み取り | InventoryProjection は SERIALIZABLE の読み取り専用。JaCoCo の 90% は *.domain のパッケージだけ | 上の Major 2 つ目と Minor 2 つ目の根拠 |

### Summary

NFR の番号と上流の対応は完全で、NFR3.11 の式も手計算で成り立ちます。ただし、NFR8.4 の確かめ方は U1 の記録の決まりと両立せず合格できません。NFR3.10 は、途中に保存が入る場合を決まった順で確かめません。NFR7.11 は絞り込みの正しくない値の表示を定めていません。この 3 つの Major を直してください。
