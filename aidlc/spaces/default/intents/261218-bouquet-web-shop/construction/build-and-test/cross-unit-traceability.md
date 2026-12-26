# Unit をまたぐ最後の対応の確認：mvp（U1〜U9）

上流は各 Unit の code-generation-plan、unit-test-instructions、code-summary と `traceability.json` です。`aidlc engine sensor-traceability --stage build-and-test` の出力から作りました。

## 判定：不合格（未達 1 件）

| 項目 | 件数 |
| :--- | ---: |
| 確かめた要件（FR・NFR など） | 170 |
| 達成 | 169 |
| 未達 | 1 |

## 未達の要素

- **NFR9（使いやすさ：WCAG 2.1 AA、キーボードだけの操作）**：自動の検査は通っていますが、人が確認の表で確かめる細目が 2 件、人の確かめが済んでいないため、未達です。
  - U5 の NFR9.20：`not_built`（U5 の code-summary では `Deferred`。画面の写真 26 枚を残す試験は作ってあり、人の確かめが残っているという意味）。画面の写真 26 枚は `apps/bouquet/target/u5-screens/` にあり、人の確かめ待ちです
  - U4 の NFR9.16：`not_applicable`（人が最後の承認で確かめる）。写真 28 枚が `apps/bouquet/target/u4-stage5/` にあります
  - ほかにも、確認の表で人が確かめる細目（NFR9.2、9.4、9.5、9.7、9.8、9.11、9.12、9.21、9.24、9.26）が、確かめの記録なしです
- `handed_off`（ある Unit が別の Unit に渡して、どの Unit も作っていないもの）：ありません

この未達は、コードの欠けではなく、人の確かめが記録されていないことです。承認ゲートで、確かめるか、確かめないまま進めるかを人が決めます。

## 要件ごとの対応

| 要件 ID | 判定 | 通る Unit と細目 |
| :--- | :--- | :--- |
| FR1.1 | 達成 | AC1.1.1、AC1.1.2、AC1.1.3、AC1.1.4、AC1.1.5、AC1.1.6… |
| FR1.2 | 達成 | AC1.1.1、AC1.1.2、AC1.1.3、AC1.1.4、AC1.1.5、AC1.1.6… |
| FR1.3 | 達成 | AC1.2.1、AC1.2.2、AC1.2.3、AC1.2.4、AC1.2.5、AC1.2.6… |
| FR1.4 | 達成 | AC1.2.1、AC1.2.2、AC1.2.3、AC1.2.4、AC1.2.5、AC1.2.6… |
| FR1.5 | 達成 | AC1.2.1、AC1.2.2、AC1.2.3、AC1.2.4、AC1.2.5、AC1.2.6… |
| FR1.6 | 達成 | AC1.1.1、AC1.1.2、AC1.1.3、AC1.1.4、AC1.1.5、AC1.1.6… |
| FR1.7 | 達成 | AC1.3.1、AC1.3.2、AC1.3.3、AC1.3.4、AC1.3.5、AC3.3.1… |
| FR1.8 | 達成 | AC4.5.1、AC4.5.2、AC4.5.3、AC4.5.4、AC4.5.5 |
| FR2.1 | 達成 | AC2.1.1、AC2.1.2、AC2.1.3 |
| FR2.2 | 達成 | AC2.2.1、AC2.2.2、AC2.2.3、AC2.2.4、AC2.2.5、AC2.2.6… |
| FR2.3 | 達成 | AC2.2.1、AC2.2.2、AC2.2.3、AC2.2.4、AC2.2.5、AC2.2.6… |
| FR2.4 | 達成 | AC2.2.1、AC2.2.2、AC2.2.3、AC2.2.4、AC2.2.5、AC2.2.6… |
| FR2.5 | 達成 | AC2.3.1、AC2.3.2、AC2.3.3 |
| FR2.6 | 達成 | AC2.4.1、AC2.4.2、AC2.4.3、AC2.4.4、AC2.4.5、AC2.4.6 |
| FR2.7 | 達成 | AC2.2.1、AC2.2.2、AC2.2.3、AC2.2.4、AC2.2.5、AC2.2.6… |
| FR2.8 | 達成 | AC2.4.1、AC2.4.2、AC2.4.3、AC2.4.4、AC2.4.5、AC2.4.6 |
| FR2.9 | 達成 | AC2.4.1、AC2.4.2、AC2.4.3、AC2.4.4、AC2.4.5、AC2.4.6 |
| FR2.10 | 達成 | AC2.4.1、AC2.4.2、AC2.4.3、AC2.4.4、AC2.4.5、AC2.4.6 |
| FR2.11 | 達成 | AC2.2.1、AC2.2.2、AC2.2.3、AC2.2.4、AC2.2.5、AC2.2.6… |
| FR2.12 | 達成 | AC2.2.1、AC2.2.2、AC2.2.3、AC2.2.4、AC2.2.5、AC2.2.6… |
| FR3.1 | 達成 | AC3.1.1、AC3.1.2、AC3.1.3、AC3.1.4 |
| FR3.2 | 達成 | AC3.1.1、AC3.1.2、AC3.1.3、AC3.1.4 |
| FR3.3 | 達成 | AC3.2.1、AC3.2.2、AC3.2.3 |
| FR3.4 | 達成 | AC3.3.1、AC3.3.2、AC3.3.3 |
| FR4.1 | 達成 | AC4.1.1、AC4.1.2、AC4.1.3、AC4.1.4、AC4.1.5、AC4.1.6 |
| FR4.2 | 達成 | AC4.2.1、AC4.2.2、AC4.2.3、AC4.2.4 |
| FR4.3 | 達成 | AC4.3.1、AC4.3.2、AC4.3.3、AC4.3.4、AC4.3.5、AC4.3.6 |
| FR4.4 | 達成 | AC4.3.1、AC4.3.2、AC4.3.3、AC4.3.4、AC4.3.5、AC4.3.6 |
| FR4.5 | 達成 | AC4.3.1、AC4.3.2、AC4.3.3、AC4.3.4、AC4.3.5、AC4.3.6 |
| FR4.6 | 達成 | AC4.4.1、AC4.4.2、AC4.4.3、AC4.4.4、AC4.4.5、AC4.4.6 |
| FR4.7 | 達成 | AC4.5.1、AC4.5.2、AC4.5.3、AC4.5.4、AC4.5.5 |
| FR4.8 | 達成 | AC4.5.1、AC4.5.2、AC4.5.3、AC4.5.4、AC4.5.5 |
| FR4.9 | 達成 | AC4.4.1、AC4.4.2、AC4.4.3、AC4.4.4、AC4.4.5、AC4.4.6 |
| FR4.10 | 達成 | AC4.4.1、AC4.4.2、AC4.4.3、AC4.4.4、AC4.4.5、AC4.4.6 |
| FR4.11 | 達成 | AC4.4.1、AC4.4.2、AC4.4.3、AC4.4.4、AC4.4.5、AC4.4.6… |
| FR4.12 | 達成 | AC4.6.1、AC4.6.2、AC4.6.3 |
| FR4.13 | 達成 | AC4.4.1、AC4.4.2、AC4.4.3、AC4.4.4、AC4.4.5、AC4.4.6 |
| FR4.14 | 達成 | AC4.4.1、AC4.4.2、AC4.4.3、AC4.4.4、AC4.4.5、AC4.4.6 |
| FR4.15 | 達成 | AC4.5.1、AC4.5.2、AC4.5.3、AC4.5.4、AC4.5.5 |
| FR4.16 | 達成 | AC4.1.1、AC4.1.2、AC4.1.3、AC4.1.4、AC4.1.5、AC4.1.6… |
| FR4.17 | 達成 | AC4.4.1、AC4.4.2、AC4.4.3、AC4.4.4、AC4.4.5、AC4.4.6 |
| FR4.18 | 達成 | AC4.1.1、AC4.1.2、AC4.1.3、AC4.1.4、AC4.1.5、AC4.1.6 |
| FR5.1 | 達成 | AC5.1.1、AC5.1.2、AC5.1.3、AC5.1.4、AC5.1.5、AC5.1.6… |
| FR5.2 | 達成 | AC5.1.1、AC5.1.2、AC5.1.3、AC5.1.4、AC5.1.5、AC5.1.6… |
| FR5.3 | 達成 | AC5.1.1、AC5.1.2、AC5.1.3、AC5.1.4、AC5.1.5、AC5.1.6… |
| FR5.4 | 達成 | AC5.1.1、AC5.1.2、AC5.1.3、AC5.1.4、AC5.1.5、AC5.1.6… |
| FR5.5 | 達成 | AC5.1.1、AC5.1.2、AC5.1.3、AC5.1.4、AC5.1.5、AC5.1.6… |
| FR5.6 | 達成 | AC5.2.1、AC5.2.2、AC5.2.3、AC5.2.4、AC5.2.5 |
| FR5.7 | 達成 | AC5.1.1、AC5.1.2、AC5.1.3、AC5.1.4、AC5.1.5、AC5.1.6… |
| FR6.1 | 達成 | AC6.1.1、AC6.1.2、AC6.1.3、AC6.1.4 |
| FR6.2 | 達成 | AC6.1.1、AC6.1.2、AC6.1.3、AC6.1.4 |
| FR7.1 | 達成 | AC7.1.1、AC7.1.2、AC7.1.3、AC7.1.4、AC7.1.5 |
| FR7.2 | 達成 | AC7.1.1、AC7.1.2、AC7.1.3、AC7.1.4、AC7.1.5 |
| FR7.3 | 達成 | AC7.1.1、AC7.1.2、AC7.1.3、AC7.1.4、AC7.1.5 |
| FR7.4 | 達成 | AC7.1.1、AC7.1.2、AC7.1.3、AC7.1.4、AC7.1.5 |
| NFR1 | 達成 | u1-walking-skeleton: NFR1.1、u1-walking-skeleton: NFR1.2、u1-walking-skeleton: NFR1.3、u2-inventory: NFR1.4、u2-inventory: NFR1.5、u3-catalog: NFR1.11… |
| NFR2 | 達成 | u1-walking-skeleton: NFR2.1、u1-walking-skeleton: NFR2.2、u1-walking-skeleton: NFR2.3、u2-inventory: NFR2.4、u2-inventory: NFR2.1、u2-inventory: NFR2.5… |
| NFR3 | 達成 | u1-walking-skeleton: NFR3.1、u1-walking-skeleton: NFR3.2、u1-walking-skeleton: NFR3.3、u1-walking-skeleton: NFR3.4、u2-inventory: NFR3.7、u2-inventory: NFR3.5… |
| NFR4 | 達成 | u1-walking-skeleton: NFR4.1、u2-inventory: NFR4.2、u2-inventory: NFR4.3、u2-inventory: NFR4.4、u2-inventory: NFR4.5、u3-catalog: NFR4.6… |
| NFR5 | 達成 | u1-walking-skeleton: NFR5.1、u1-walking-skeleton: NFR5.2、u1-walking-skeleton: NFR5.3、u1-walking-skeleton: NFR5.4、u7-staff-access: NFR5.1、u7-staff-access: NFR5.4… |
| NFR6 | 達成 | u1-walking-skeleton: NFR6.1、u1-walking-skeleton: NFR6.2、u7-staff-access: NFR6.1、u7-staff-access: NFR6.2、u8-phone-order: NFR6.1、u9-order-cancel: NFR6.1 |
| NFR7 | 達成 | u1-walking-skeleton: NFR7.5、u1-walking-skeleton: NFR7.1、u1-walking-skeleton: NFR7.2、u1-walking-skeleton: NFR7.3、u1-walking-skeleton: NFR7.4、u2-inventory: NFR7.6… |
| NFR8 | 達成 | u1-walking-skeleton: NFR8.1、u1-walking-skeleton: NFR8.2、u1-walking-skeleton: NFR8.3、u3-catalog: NFR8.5、u3-catalog: NFR8.6、u4-web-order: NFR8.7… |
| NFR9 | 未達 | u1-walking-skeleton: NFR9.1、u1-walking-skeleton: NFR9.2、u2-inventory: NFR9.3、u2-inventory: NFR9.4、u2-inventory: NFR9.5、u3-catalog: NFR9.9… |
| NFR10 | 達成 | u1-walking-skeleton: NFR10.1、u1-walking-skeleton: NFR10.2、u2-inventory: NFR10.3、u3-catalog: NFR10.5、u4-web-order: NFR10.6、u4-web-order: NFR10.7… |
| NFR11 | 達成 | u2-inventory: NFR11.5、u2-inventory: NFR11.6、u3-catalog: NFR11.16、u3-catalog: NFR11.12、u3-catalog: NFR11.13、u3-catalog: NFR11.14… |
| NFR12 | 達成 | u1-walking-skeleton: NFR12.1、u1-walking-skeleton: NFR12.2、u1-walking-skeleton: NFR12.3、u1-walking-skeleton: NFR12.4、u2-inventory: NFR12.5、u2-inventory: NFR12.1… |
| NFR13 | 達成 | u1-walking-skeleton: NFR13.1、u1-walking-skeleton: NFR13.2、u2-inventory: NFR13.3、u2-inventory: NFR13.4、u3-catalog: NFR13.7、u3-catalog: NFR13.8… |
| NFR14 | 達成 | u1-walking-skeleton: NFR14.1、u1-walking-skeleton: NFR14.2、u1-walking-skeleton: NFR14.3、u2-inventory: NFR14.4、u2-inventory: NFR14.5、u3-catalog: NFR14.8… |
| AC1.1.1 | 達成 |  |
| AC1.1.2 | 達成 |  |
| AC1.1.3 | 達成 |  |
| AC1.1.4 | 達成 |  |
| AC1.1.5 | 達成 |  |
| AC1.1.6 | 達成 |  |
| AC1.1.7 | 達成 |  |
| AC1.2.1 | 達成 |  |
| AC1.2.2 | 達成 |  |
| AC1.2.3 | 達成 |  |
| AC1.2.4 | 達成 |  |
| AC1.2.5 | 達成 |  |
| AC1.2.6 | 達成 |  |
| AC1.2.7 | 達成 |  |
| AC1.2.8 | 達成 |  |
| AC1.3.1 | 達成 |  |
| AC1.3.2 | 達成 |  |
| AC1.3.3 | 達成 |  |
| AC1.3.4 | 達成 |  |
| AC1.3.5 | 達成 |  |
| AC2.1.1 | 達成 |  |
| AC2.1.2 | 達成 |  |
| AC2.1.3 | 達成 |  |
| AC2.2.1 | 達成 |  |
| AC2.2.2 | 達成 |  |
| AC2.2.3 | 達成 |  |
| AC2.2.4 | 達成 |  |
| AC2.2.5 | 達成 |  |
| AC2.2.6 | 達成 |  |
| AC2.2.7 | 達成 |  |
| AC2.3.1 | 達成 |  |
| AC2.3.2 | 達成 |  |
| AC2.3.3 | 達成 |  |
| AC2.4.1 | 達成 |  |
| AC2.4.2 | 達成 |  |
| AC2.4.3 | 達成 |  |
| AC2.4.4 | 達成 |  |
| AC2.4.5 | 達成 |  |
| AC2.4.6 | 達成 |  |
| AC3.1.1 | 達成 |  |
| AC3.1.2 | 達成 |  |
| AC3.1.3 | 達成 |  |
| AC3.1.4 | 達成 |  |
| AC3.2.1 | 達成 |  |
| AC3.2.2 | 達成 |  |
| AC3.2.3 | 達成 |  |
| AC3.3.1 | 達成 |  |
| AC3.3.2 | 達成 |  |
| AC3.3.3 | 達成 |  |
| AC4.1.1 | 達成 |  |
| AC4.1.2 | 達成 |  |
| AC4.1.3 | 達成 |  |
| AC4.1.4 | 達成 |  |
| AC4.1.5 | 達成 |  |
| AC4.1.6 | 達成 |  |
| AC4.2.1 | 達成 |  |
| AC4.2.2 | 達成 |  |
| AC4.2.3 | 達成 |  |
| AC4.2.4 | 達成 |  |
| AC4.3.1 | 達成 |  |
| AC4.3.2 | 達成 |  |
| AC4.3.3 | 達成 |  |
| AC4.3.4 | 達成 |  |
| AC4.3.5 | 達成 |  |
| AC4.3.6 | 達成 |  |
| AC4.4.1 | 達成 |  |
| AC4.4.2 | 達成 |  |
| AC4.4.3 | 達成 |  |
| AC4.4.4 | 達成 |  |
| AC4.4.5 | 達成 |  |
| AC4.4.6 | 達成 |  |
| AC4.5.1 | 達成 |  |
| AC4.5.2 | 達成 |  |
| AC4.5.3 | 達成 |  |
| AC4.5.4 | 達成 |  |
| AC4.5.5 | 達成 |  |
| AC4.6.1 | 達成 |  |
| AC4.6.2 | 達成 |  |
| AC4.6.3 | 達成 |  |
| AC5.1.1 | 達成 |  |
| AC5.1.2 | 達成 |  |
| AC5.1.3 | 達成 |  |
| AC5.1.4 | 達成 |  |
| AC5.1.5 | 達成 |  |
| AC5.1.6 | 達成 |  |
| AC5.1.7 | 達成 |  |
| AC5.1.8 | 達成 |  |
| AC5.2.1 | 達成 |  |
| AC5.2.2 | 達成 |  |
| AC5.2.3 | 達成 |  |
| AC5.2.4 | 達成 |  |
| AC5.2.5 | 達成 |  |
| AC6.1.1 | 達成 |  |
| AC6.1.2 | 達成 |  |
| AC6.1.3 | 達成 |  |
| AC6.1.4 | 達成 |  |
| AC7.1.1 | 達成 |  |
| AC7.1.2 | 達成 |  |
| AC7.1.3 | 達成 |  |
| AC7.1.4 | 達成 |  |
| AC7.1.5 | 達成 |  |
