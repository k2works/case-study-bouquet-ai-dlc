/** 在庫。単品ごとの、数えた在庫と入荷予定の入力、使える最後の日の判断、在庫と入荷予定を読む部品（契約 C6）を受け持ちます。 */
@ApplicationModule(allowedDependencies = {"shared", "accounts::parts", "catalog::parts"})
package com.bouquet.inventory;

import org.springframework.modulith.ApplicationModule;
