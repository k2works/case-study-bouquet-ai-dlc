package bouquet.catalog;

import bouquet.shared.Actor;
import bouquet.shared.Change;
import bouquet.shared.FieldErrors;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import java.time.Clock;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/** 店の連絡先（F15、K4 の getShopContact、BR10）。 */
@Service
public class ShopContacts {
  private final ShopContactStore store;
  private final CatalogChanges changes;
  private final Transactions transactions;
  private final Clock clock;

  ShopContacts(
      ShopContactStore store, CatalogChanges changes, Transactions transactions, Clock clock) {
    this.store = store;
    this.changes = changes;
    this.transactions = transactions;
    this.clock = clock;
  }

  /** 今の店の連絡先。まだ登録されていなければ空。 */
  public Optional<ShopContact> getShopContact() {
    return store.find();
  }

  /**
   * 店の連絡先を登録するか、変える。
   *
   * @param readVersion 読んだときの版。読んだときに、まだ登録されていなければ null（BR10.2）
   */
  public Result<Change<ShopContact>> save(
      Actor actor, @Nullable Integer readVersion, ShopContactInput input) {
    var errors = new FieldErrors();
    CatalogRules.check(errors, input);
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    return transactions.runInOneTransaction(
        actor,
        () -> readVersion == null ? register(actor, input) : change(actor, readVersion, input));
  }

  private Result<Change<ShopContact>> register(Actor actor, ShopContactInput input) {
    var contact = contactOf(input, 1, actor);
    if (!store.insert(contact)) {
      return CatalogChanges.conflictWith(store.find());
    }
    record(actor, EntryText.registered(contact));
    return Result.done(new Change<>(contact, true));
  }

  private Result<Change<ShopContact>> change(Actor actor, int readVersion, ShopContactInput input) {
    return CatalogChanges.checkVersion(store.lock(), readVersion)
        .then(before -> {
          if (before.hasSameValues(input)) {
            return Result.done(new Change<>(before, false));
          }
          var after = contactOf(input, before.version() + 1, actor);
          store.update(after);
          record(actor, EntryText.changed(before, after));
          return Result.done(new Change<>(after, true));
        });
  }

  private ShopContact contactOf(ShopContactInput input, int version, Actor actor) {
    return new ShopContact(
        input.phoneNumber(), input.receptionHours(), version, actor.id(), clock.instant());
  }

  private void record(Actor actor, String content) {
    changes.record(actor, "shop-contact.saved", "shop-contact", "shop", content);
  }
}
