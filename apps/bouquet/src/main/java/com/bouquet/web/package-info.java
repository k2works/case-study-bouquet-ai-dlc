/** 画面に共通の仕組み。Cookie、CSRF、応答の見出し、失敗の画面、ログ、使えるかどうかの確認です。 */
@ApplicationModule(allowedDependencies = "shared")
package com.bouquet.web;

import org.springframework.modulith.ApplicationModule;
