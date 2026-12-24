package bouquet.customerweb;

import bouquet.catalog.ShopContact;
import bouquet.catalog.ShopContacts;
import bouquet.shared.database.Transactions;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** 店の連絡先と受付時間を、画面に添える。読めなかったときは、連絡先なしとして扱い、画面は出す。 */
@Component
class ShopContactView {
  private static final Duration LIMIT = Duration.ofMillis(1500);

  private final ShopContacts contacts;
  private final Transactions transactions;

  ShopContactView(ShopContacts contacts, Transactions transactions) {
    this.contacts = contacts;
    this.transactions = transactions;
  }

  /** 登録がなければ、または読めなければ null。 */
  @Nullable ShopContact read() {
    try {
      return transactions.readWithin(LIMIT, contacts::getShopContact).orElse(null);
    } catch (RuntimeException e) {
      return null;
    }
  }
}
