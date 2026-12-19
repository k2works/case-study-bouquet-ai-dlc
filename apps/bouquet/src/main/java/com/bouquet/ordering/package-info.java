/** 受注。確定用の番号、注文の確定（契約 C4）、受注の一覧を受け持ちます。 */
@ApplicationModule(allowedDependencies = {"shared", "accounts::parts", "catalog::parts"})
package com.bouquet.ordering;

import org.springframework.modulith.ApplicationModule;
