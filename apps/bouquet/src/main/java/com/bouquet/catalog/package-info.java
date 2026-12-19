/** 商品。単品と花束の登録と、花材の日数の計算（契約 C3）を受け持ちます。 */
@ApplicationModule(allowedDependencies = {"shared", "accounts::parts"})
package com.bouquet.catalog;

import org.springframework.modulith.ApplicationModule;
