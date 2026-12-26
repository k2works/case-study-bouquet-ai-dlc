/**
 * デモ環境の架空のデータです。デモ起動（プロファイル demo）のときだけ動き、起動のたびに作り直します。
 *
 * <p>ほかのまとまりの画面用の入口と、スタッフの追加だけを使います。表には、空にするときだけ触れます。
 */
@ApplicationModule(
    allowedDependencies = {
      "shared",
      "accounts::parts",
      "accounts::screen",
      "catalog::screen",
      "inventory::screen",
      "ordering::screen"
    })
package com.bouquet.demo;

import org.springframework.modulith.ApplicationModule;
