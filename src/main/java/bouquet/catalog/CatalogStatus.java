package bouquet.catalog;

import bouquet.shared.Actor;
import bouquet.shared.Change;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * 仕入先、単品、商品の停止、停止の解除、削除（F11 から F13、BR8）。
 *
 * <p>登録、変更、使われた印と同じ行を押さえてから確かめるため、確かめることと変えることの間に、ほかの操作が入らない（BR8.11）。
 */
@Service
public class CatalogStatus {
  /** 使用中の単品があるため、仕入先を停止できない。details は ItemsInUse。 */
  public static final String SUPPLIER_IN_USE = "supplier-in-use";

  /** 仕入先が停止中のため、単品の停止を解除できない。details は SupplierRecord。 */
  public static final String SUPPLIER_STOPPED = "supplier-stopped";

  /** 使われたことがあるため、削除できない。 */
  public static final String IN_USE = "in-use";

  private final CatalogStore store;
  private final ProductPhotos photos;
  private final CatalogChanges changes;
  private final Transactions transactions;
  private final Clock clock;

  CatalogStatus(
      CatalogStore store,
      ProductPhotos photos,
      CatalogChanges changes,
      Transactions transactions,
      Clock clock) {
    this.store = store;
    this.photos = photos;
    this.changes = changes;
    this.transactions = transactions;
    this.clock = clock;
  }

  /**
   * 停止するか、停止を解除する。すでにその状態なら、何も変えない（BR8.1）。
   *
   * @param isActive 停止するなら「いいえ」、解除するなら「はい」
   */
  public Result<Change<CatalogRecord>> setActive(
      Actor actor, CatalogKind kind, String code, int readVersion, boolean isActive) {
    return transactions.runInOneTransaction(
        actor,
        () -> {
          // 仕入先を、単品より先に押さえる（NFR7.5）。
          var supplier =
              kind == CatalogKind.ITEM ? lockSupplierOf(code) : Optional.<SupplierRecord>empty();
          return CatalogChanges.checkVersion(lock(kind, code), readVersion)
              .then(before -> {
                if (before.isActive() == isActive) {
                  return Result.done(new Change<>(before, false));
                }
                return (isActive ? checkResumable(before, supplier) : checkStoppable(before))
                    .then(checked -> change(actor, kind, code, checked, isActive));
              });
        });
  }

  private Optional<SupplierRecord> lockSupplierOf(String itemCode) {
    return store
        .findItem(itemCode)
        .flatMap(item -> store.lockSuppliers(List.of(item.supplierId())).stream().findFirst());
  }

  private Optional<? extends CatalogRecord> lock(CatalogKind kind, String code) {
    return switch (kind) {
      case SUPPLIER -> store.lockSuppliers(List.of(code)).stream().findFirst();
      case ITEM -> store.lockItem(code);
      case PRODUCT -> store.lockProduct(code, LockMode.UPDATE);
    };
  }

  /** 使用中の単品が使う仕入先は、停止できない（BR8.2）。 */
  private Result<CatalogRecord> checkStoppable(CatalogRecord before) {
    if (before instanceof SupplierRecord supplier) {
      var items = store.findActiveItemsOf(supplier.supplierId());
      if (items.isPresent()) {
        return Result.refused(SUPPLIER_IN_USE, items.get());
      }
    }
    return Result.done(before);
  }

  /** 仕入先が停止中の単品は、解除できない（BR8.3）。 */
  private static Result<CatalogRecord> checkResumable(
      CatalogRecord before, Optional<SupplierRecord> supplier) {
    if (before instanceof ItemRecord item) {
      var current = supplier.filter(one -> one.supplierId().equals(item.supplierId()));
      if (current.isEmpty()) {
        // 仕入先を押さえてから単品を押さえるまでに、単品の仕入先が変わっていた。
        return CatalogChanges.conflictWith(Optional.of(item));
      }
      if (!current.get().isActive()) {
        return Result.refused(SUPPLIER_STOPPED, current.get());
      }
    }
    return Result.done(before);
  }

  private Result<Change<CatalogRecord>> change(
      Actor actor, CatalogKind kind, String code, CatalogRecord before, boolean isActive) {
    store.setActive(kind, code, isActive, actor.id(), clock.instant());
    changes.record(
        actor,
        kind.code() + (isActive ? ".resumed" : ".stopped"),
        kind.code(),
        code,
        isActive ? EntryText.resumed(kind, before.name()) : EntryText.stopped(kind, before.name()));
    return Result.done(new Change<>(lock(kind, code).orElseThrow(), true));
  }

  /** 一度も使われていないものを削除する（BR8.7）。商品なら、構成を消し、写真を外す（BR8.9）。消したものを返す。 */
  public Result<CatalogRecord> delete(Actor actor, CatalogKind kind, String code, int readVersion) {
    return transactions.runInOneTransaction(
        actor,
        () ->
            CatalogChanges.checkVersion(lock(kind, code), readVersion)
                .then(before -> {
                  if (before.isUsed()) {
                    return Result.refused(IN_USE);
                  }
                  store.delete(kind, code);
                  if (before instanceof ProductRecord product && product.photo() != null) {
                    photos.detach(product.photo());
                  }
                  changes.record(
                      actor,
                      kind.code() + ".deleted",
                      kind.code(),
                      code,
                      EntryText.deleted(kind, before.name()));
                  return Result.done(before);
                }));
  }

  /** その仕入先を使う、停止していない単品。1 つもなければ空で、仕入先を停止できる。 */
  public Optional<ItemsInUse> findActiveItemsOf(String supplierId) {
    return store.findActiveItemsOf(supplierId);
  }
}
