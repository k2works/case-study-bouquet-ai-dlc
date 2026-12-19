# 速さの要件：U2 在庫と入荷予定

[要件](../../../inception/requirements-analysis/requirements.md)（requirements）の NFR1 を、U2 で測れる形にします。対象の手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）、決まりは [rules.md](../functional-design/rules.md)、依頼者が確かめた要約は[質問のファイル](nfr-requirements-questions.md)にあります。番号は [U1](../../u1-walking-skeleton/nfr-requirements/performance-requirements.md) の続きです。

## 目標

| ID | 要件 | 合格の基準 | 確かめ方 |
| :--- | :--- | :--- | :--- |
| NFR1.4 | S4 を、在庫と入荷予定の両方が入った花材で開いたとき、主な内容がすべて見えて操作できるまでを 2 秒以内にする | 20 回開き、19 回以上が 2 秒以内 | 花材 100 種類、受注 1,000 件、入荷予定 500 行を入れ、PC の Chrome で測る |
| NFR1.5 | 入荷予定の保存と「入荷した」は、押してから結果が見えるまで 2 秒以内にする | 操作ごとに 20 回行い、19 回以上が 2 秒以内 | 同じデータで測る |

入荷の窓と確認の窓は、受け取る側に聞かずに開くので、測る対象にしません。U1 で測った画面も、U2 の最後にもう一度測り、遅くなっていないことを確かめます。

## 時間の割り当て

U1 と同じで、受け取る側に 1 秒、ブラウザーに 1 秒を目安にします。合わせて 2 秒以内なら合格です。

## いつ測るか

U2 のコードがそろったあとに、`npx gulp bouquet:perf` で 1 回測ります。ふだんの検査のコマンドには入れません。測った日の PC の CPU、メモリー、ブラウザーの版を、結果と一緒に残します。
