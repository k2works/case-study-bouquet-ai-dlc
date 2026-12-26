## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-18T07:53:42Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/requirements-analysis/requirements.md > FR8.1〜FR8.3、FR9.2 | 在庫の再入力の決まりが書かれていません。毎朝数え直すとき、前回の「現在の在庫」を丸ごと置き換えるのか、足すのかが不明です。過ぎた日の入荷予定が、新しい在庫に取り込まれたと見なされるのか、残るのかも不明です。入荷予定を入れたまま数え直すと二重に数える恐れがあります。品質維持日数を超えて残る在庫を入れたときの扱いも書かれていません。実装者が推測で決めることになり、在庫推移（FR9）の数字がずれます。 | 数え直しの動作（置き換えか追記か）、数えた日以前の入荷予定の扱い、すでに使える最後の日を過ぎた入荷日の入力を受け付けるかを、FR8 に追記します。受入条件も 1〜2 件足します。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/requirements-analysis/requirements.md > Intent analysis「成功の判定」、Open questions #2 | 最初のバージョンの成功判定は「受注処理時間」だけです。しかし測り方・現状値・目標値のどれも決まっておらず、受注処理時間を記録・測る要件もありません。QA はこの要件から合否を判定できません。 | 最低限、何を測るか（どこからどこまでか）を決めるか、計測に必要な記録（受付日時など）を要件に入れます。目標値を後で決めるなら、決める時期と決める人を明記します。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/requirements-analysis/requirements.md > FR2.3、FR2.4、FR6.3、FR8.6、FR9.6、NFR2、NFR3、NFR4（および「補足」と付いた各項目） | プロダクトマネージャー役が補った要件が多数あります（写真、販売停止、同時更新の検知、ログインの連続失敗による受付停止、WCAG 2.1 AA、3 種類のブラウザーなど）。出典は「補足」と明示されていますが、オーナーが確認したのは Q1〜Q12 だけです。開発者 1〜2 名・5 週間の制約（Constraints）に対し、写真の保存、AA 準拠、負荷テストなどはどれも小さくありません。ラフの花束登録（S-05）には写真の欄もありません（Open questions #4）。 | 工数の大きい補足（写真、AA 準拠と自動検査、連続失敗の制限、同時更新の検知、負荷テスト）を、オーナーが承認の場で個別に確認できる形で一覧にします。確認できなかったものは、後ろ倒しにするかを決めます。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/requirements-analysis/requirements.md > FR1、FR2.5、FR4.3、FR8.4 | 単品の品質維持日数やリードタイムを後から変えたとき、すでに入っている在庫の「使える最後の日」、選べる最短の届け日、取り込み済みの受注の出庫予定がどうなるかが書かれていません。花束の構成は FR2.5 で受注に固定していますが、受注が単品のデータを固定する範囲が曖昧です。 | 単品の修正が既存の在庫・受注に及ぶのかを一文で決め、FR9.3 が受注時点の花束構成を使うことも明記します。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/requirements-analysis/requirements.md > FR4.5、FR9.1、FR4.3 | 注文は 90 日先まで受け付けますが、在庫推移は 14 日分しか見えません。15 日目以降の不足は、仕入スタッフが気づく手段がありません。Q7 で決まった範囲ですが、この見えない範囲の存在は、要件側で認識しておく必要があります。 | 「15 日目以降の不足は最初のバージョンでは見えない」ことを制約か未確定事項に書き、承認の場でオーナーに知らせます。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/requirements-analysis/requirements.md > FR10.1、FR7 | 電話注文の代行登録では、受注スタッフが花束の一覧を見て選びます。しかし表では受注スタッフは花束の機能を「使えない」としていて、一覧の閲覧が許されるのかが読み取れません。在庫推移の閲覧にある「単品を見る」権限も同様です。 | 閲覧と編集を分けて表に書き、花束の一覧の閲覧は受注スタッフにも許すことを明記します。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/requirements-analysis/requirements.md > FR3、NFR4、NFR7 | ログアウトの機能、ログインの有効期間、メールアドレスの形式の確認が、要件にありません。受入条件の「ログアウトしている」だけが前提になっています。また、会員登録をしない電話注文の得意先の個人情報（FR7.1）が、消去の手順（NFR7）の対象に入るかが書かれていません。 | ログアウトとセッションの期限、メールアドレスの形式の検証を FR3 に加えます。NFR7 の対象に、代行登録で記録した氏名・電話番号を含めると明記します。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/requirements-analysis/requirements.md > FR6.3、FR2.4、FR10.4 | 取り消した日時と操作したスタッフの記録、販売停止の切り替え、受付済みの注文への影響など、いくつかの要件に受入条件がありません。「取消の記録が残る」ことを QA が確かめる基準がありません。 | FR6.3 の記録、FR2.4 の販売停止の動作に、Given/When/Then の受入条件を 1 件ずつ足します。 | New |

### Summary

要件は Q1〜Q12 の回答に忠実で、受入条件の数値（在庫推移の 20・35・20・−6、廃棄 7、不足 6、翌日 4、出荷日 12 月 24 日）の計算は正しく、traceability.json も requirements.md の ID と一致しています。一方で、在庫の再入力の決まりが決まっておらず、成功判定が測れず、オーナー未確認の「補足」が 5 週間の制約に対して多いので、このまま実装に入ると手戻りになります。承認の前に、上の 3 点を人が判断してください。
