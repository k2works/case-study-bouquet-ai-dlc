## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-18T08:12:24Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/user-stories/stories.md > 一覧の「先に要るもの」、US5.1、US5.3、US1.1 | US5.1 は US5.3 を先に要るとし、US5.3 の AC5.3.1 は「その人がログインでき」と US5.1 の動作を前提にしています。US5.3 の列は「なし」で、依存が循環しています。また、US1.1 から US4.x までのスタッフ向けストーリーは「ログインしている」を前提にしますが、US5.1、US5.2、US5.3 を先に要るものに挙げていません。冒頭の注記は「データはテストで用意できる」と言いますが、ログインと役割はデータではありません。team-practices のウォーキングスケルトン（商品登録、注文、受注確認）は、US5.x の一部なしには動きません。 | 依存を直す。スタッフのログインと役割の最小限をどのストーリーで先に作るかを決め、US1.1、US1.3、US3.1 などの「先に要るもの」に書く。US5.1 と US5.3 の循環を解く。ウォーキングスケルトンに入るストーリーの集合を明記する。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/user-stories/stories.md > US5.4 の AC5.4.2 と US3.4 | Must の US5.4 に、電話注文の人の個人情報を消す AC5.4.2 があります。その前提の電話注文は Should の US3.4 でしか作れません。US3.4 を後に回すと（Q4 の約束どおり）、AC5.4.2 は確かめられません。US5.4 の「先に要るもの」は US2.5 だけです。 | AC5.4.2 を US3.4 側へ移すか、US5.4 に「US3.4 を作るときだけ有効」と書く。US5.4 の依存と、Should を後に回したときの影響を直す。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/user-stories/stories.md > US1.4（AC1.4.3）、US1.3、US3.4、FR10.1 の「花束の一覧を見る」 | AC1.4.3 は「販売停止の花束がある、When 販売中に戻す」ですが、得意先向けの商品一覧は停止中の花束を出さないため（AC2.1.1）、戻す操作をする画面がどこにもありません。FR10.1 のスタッフ向けの「花束の一覧」（フローリストと受注スタッフが使う）を実現するストーリーも受入条件もありません。US3.4 も、花束をどの画面で選ぶのかを示していません。 | スタッフ向けの花束一覧（停止中も含む）を US1.3 か US1.4 に加え、AC を付ける。受注スタッフが代行登録で花束を選べることを AC3.4.x に加える。 | New |
| R-04 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/user-stories/stories.md > US4.2、US4.1（AC4.1.2） | 入荷予定は「入れる」ことしかできず、入力ミスの修正も削除も、入荷が済んだ分の扱いもありません。在庫の数え直しは在庫だけを置き換え（FR8.7）、数えた日より前の入荷予定を計算から外すだけです。数えた日以降の誤入力は、直す手段がないまま在庫推移に残り、不足と廃棄の判断を誤らせます。これは requirements.md にも書かれていない抜けで、角の場面が黙ったままです。 | 入荷予定の修正と削除を、US4.2 の受入条件に加えるか、対象外と理由を明記する。そのうえで、要件側にも反映する。 | New |
| R-05 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/user-stories/stories.md > US5.3、US5.4（「手順書がある」「手順どおりに」）と「店の担当者」 | US5.3 と US5.4 の AC は、手順書があることを前提にしますが、手順書を作る作業はどのストーリー、どの成果物にも入っていません。手順書の中身（本人確認の方法、消す対象の範囲）が決まっていないため、QA は「手順どおり」を合否にできません。担当する「店の担当者」も未定のままで、「消した」ことの確かめ方（データベースに残らない）の手段も書かれていません。 | 手順書の作成を成果物として計画に加え、AC に手順書の完成を前提条件として書く。担当者の決定時期を決める。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/user-stories/traceability.json > FR5.2、FR7.2、FR4.2、FR3.1、FR2.5、NFR4、FR10.4 | traceability.json が OK とする一部の要件に、振る舞いを確かめる受入条件がありません。FR5.2 は届け日と状態の絞り込みがなく、AC3.1.2 は出荷日だけです。FR7.2 は FR4.10 の確定時の再確認と 90 日の最長が、AC3.4.2 にありません。FR4.2 は届け日・氏名・電話番号の必須が、AC2.4.4 にありません（住所だけ）。FR3.1 の必須項目の欠け、FR2.5 の花束名も同じです。NFR4 の「元に戻せない形で保存」を確かめる AC がありません。FR10.4 のスタッフのパスワード再設定も、AC5.3.3 では得意先だけです。 | OK の根拠を見直し、足りない受入条件を加えるか、カバーしないと明記する。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/user-stories/stories.md > US5.2（AC5.2.3） | AC5.2.3 は「FR10.1 の表の各機能を使う」と要件の表を参照しており、このファイルだけでは合否が決まりません。3 役割と複数機能の組み合わせを 1 つの AC にまとめているため、失敗した箇所も特定しにくくなっています。 | 役割と機能の組み合わせを、ストーリー内の表か、役割ごとの AC に展開する。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/user-stories/stories.md > US4.4〜US4.7（利用者の欄） | 在庫推移は FR9 と FR10.1 で受注スタッフも見られる機能ですが、US4.x の利用者は仕入スタッフだけです。受注スタッフが在庫推移を見るストーリーも、受入条件（AC5.2.3 は一般形のみ）もありません。 | 受注スタッフが見られることを、US4.4 の AC か利用者欄に加える。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/user-stories/stories.md > 大きさの合計 | 計算は合っています（Must 23 個で約 43 人日、Should 2 個で約 4 人日、合計 47 人日）。ただし要件の目安 25〜50 人日に対し、Must だけで 43 人日で、2 名で約 21 日、5 週間のほぼ全てを使います。NFR1、NFR2、NFR3、NFR6、NFR8〜NFR11 が全部 Deferred で、見積もりに入っていません（開発環境と CI、負荷テスト、設計を含めないと記載）。Must を削る基準が書かれていません。 | 1 名の場合に収まらないことを、承認の判断材料として明示する。NFR の作業量を見積もりに加える時期を決める。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/user-stories/stories.md > AC2.3.3、AC5.1（ロックアウト） | 続けて 5 回の失敗後 15 分の受け付け停止は、得意先の AC だけにあります。スタッフのログイン（US5.1）には、NFR4 を出典にしながらロックアウトと 12 文字の AC がありません。失敗の数え方（成功でのリセット、ロック中の入力が回数に入るか）も決まっていません。 | スタッフ側の AC を加えるか、同じ決まりを適用すると書く。失敗回数の数え方を定める。 | New |
| R-11 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/user-stories/stories.md > AC4.1.4、AC4.2 | 在庫の数量 0 は FR8.3 では有効ですが、AC がありません。入荷予定の日付の制限（過去の日、数えた日以前）も、FR8.2 に決まりがなく、AC もありません。入荷予定を数えた日の当日に入れる決まり（在庫に含めず、入荷予定に入れる）も、確かめる AC がありません。 | 境界の値の AC を加える。入荷予定の日付の決まりを、要件側で決める。 | New |
