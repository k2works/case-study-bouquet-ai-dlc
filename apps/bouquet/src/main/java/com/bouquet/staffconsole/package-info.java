/** スタッフ向けの画面（S-03、S-04、S-04b、S-05b、S-06、S-10）とメニューです。 */
@ApplicationModule(
    allowedDependencies = {
      "shared",
      "web",
      "accounts::screen",
      "catalog::screen",
      "inventory::screen",
      "ordering::screen",
      "projection::screen"
    })
package com.bouquet.staffconsole;

import org.springframework.modulith.ApplicationModule;
