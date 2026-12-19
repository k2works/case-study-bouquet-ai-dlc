/** 画面に共通の仕組み。Cookie、CSRF、ログインの期限と戻り先、応答の見出し、失敗の画面、ログ、使えるかどうかの確認です。 */
@ApplicationModule(allowedDependencies = {"shared", "accounts::screen"})
package com.bouquet.web;

import org.springframework.modulith.ApplicationModule;
