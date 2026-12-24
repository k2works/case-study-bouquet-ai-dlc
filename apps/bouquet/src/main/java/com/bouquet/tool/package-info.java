/**
 * 手順書の道具。画面を持たず、スタッフの追加、停止、パスワードの再設定、個人情報の消去を、Gradle
 * のタスクから動かします（NFR5.39）。業務の決まりは持たず、引数と入出力だけを受け持ちます。
 */
@ApplicationModule(allowedDependencies = {"shared", "accounts::parts", "ordering::parts"})
package com.bouquet.tool;

import org.springframework.modulith.ApplicationModule;
