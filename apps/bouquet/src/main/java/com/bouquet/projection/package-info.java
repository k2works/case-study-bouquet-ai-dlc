/** 在庫推移。単品ごとに、今日から 14 日分の在庫予定数、廃棄、不足を求めます（契約 C7）。表は持たず、値は C3、C5、C6 の入口からだけ読みます（NFR11.17）。 */
@ApplicationModule(
    allowedDependencies = {
      "shared",
      "accounts::parts",
      "catalog::parts",
      "catalog::screen",
      "inventory::parts",
      "ordering::parts"
    })
package com.bouquet.projection;

import org.springframework.modulith.ApplicationModule;
