/** 得意先向けの画面（S-01、S-02a〜S-02c、S-08、S-09）です。 */
@ApplicationModule(
    allowedDependencies = {
      "shared",
      "web",
      "accounts::screen",
      "catalog::screen",
      "ordering::screen"
    })
package com.bouquet.storefront;

import org.springframework.modulith.ApplicationModule;
