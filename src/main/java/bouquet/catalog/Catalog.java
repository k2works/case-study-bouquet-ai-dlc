package bouquet.catalog;

import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.shared.Actor;
import bouquet.shared.Conflict;
import bouquet.shared.FieldErrors;
import bouquet.shared.Page;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.TimeOrderedIds;
import bouquet.shared.database.Transactions;
import java.time.Clock;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/** 基本情報（K4 と、S8 の登録と変更）。 */
@Service
public class Catalog {
  /** details は DuplicateCode。 */
  public static final String DUPLICATE_CODE = "duplicate-code";

  private static final Pattern SUPPLIER_ID = Pattern.compile("[0-9a-f-]{36}");

  private final CatalogStore store;
  private final OperationLog operationLog;
  private final Transactions transactions;
  private final TimeOrderedIds ids;
  private final Clock clock;

  Catalog(
      CatalogStore store,
      OperationLog operationLog,
      Transactions transactions,
      TimeOrderedIds ids,
      Clock clock) {
    this.store = store;
    this.operationLog = operationLog;
    this.transactions = transactions;
    this.ids = ids;
    this.clock = clock;
  }

  // ---- 仕入先 ----

  /** 追加のフォームに持たせる番号。同じフォームから 2 件作らないため（BR2.8）。 */
  public String newSupplierId() {
    return ids.next();
  }

  /** 仕入先を登録する。同じ番号で同じ内容なら、登録できたものとして同じ仕入先を返す。 */
  public Result<SupplierRecord> registerSupplier(
      Actor actor, String supplierId, SupplierInput input) {
    var errors = new FieldErrors();
    if (!SUPPLIER_ID.matcher(supplierId).matches()) {
      errors.add("name", "追加の画面を開き直してから、もう一度入れてください。");
    }
    CatalogRules.check(errors, input);
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    return transactions.runInOneTransaction(
        actor,
        () -> {
          var supplier = SupplierRecord.first(supplierId, input, actor.id(), clock.instant());
          if (!store.insertSupplier(supplier)) {
            return sameSupplierOrRefuse(supplierId, input);
          }
          record(
              actor, "supplier.registered", "supplier", supplierId, EntryText.registered(supplier));
          return Result.done(supplier);
        });
  }

  private Result<SupplierRecord> sameSupplierOrRefuse(String supplierId, SupplierInput input) {
    var existing = store.findSupplier(supplierId).orElseThrow();
    if (existing.hasSameValues(input)) {
      return Result.done(existing);
    }
    var errors = new FieldErrors();
    errors.add("name", "この仕入先は登録済みです。直すときは、一覧から直してください。");
    return errors.toResult();
  }

  public Result<Change<SupplierRecord>> changeSupplier(
      Actor actor, String supplierId, int readVersion, SupplierInput input) {
    var errors = new FieldErrors();
    CatalogRules.check(errors, input);
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    return transactions.runInOneTransaction(
        actor,
        () ->
            findForChange(() -> store.findSupplier(supplierId), readVersion)
                .then(before -> {
                  if (before.hasSameValues(input)) {
                    return Result.done(new Change<>(before, false));
                  }
                  var changed =
                      SupplierRecord.first(supplierId, input, actor.id(), clock.instant());
                  if (!store.updateSupplier(changed, readVersion)) {
                    return conflictWith(store.findSupplier(supplierId));
                  }
                  var after = store.findSupplier(supplierId).orElseThrow();
                  record(
                      actor,
                      "supplier.changed",
                      "supplier",
                      supplierId,
                      EntryText.changed(before, after));
                  return Result.done(new Change<>(after, true));
                }));
  }

  public Optional<SupplierRecord> findSupplier(String supplierId) {
    return store.findSupplier(supplierId);
  }

  /** 名称の順の一覧。 */
  public Page<SupplierSummary> listSuppliers(int pageNumber) {
    return Page.load(
        pageNumber, store.countSuppliers(), offset -> store.listSuppliers(offset, Page.SIZE));
  }

  /** 選択肢に使う、全部の仕入先。 */
  public List<SupplierRecord> getSuppliers() {
    return store.listSuppliers(0, Integer.MAX_VALUE).stream()
        .map(SupplierSummary::supplier)
        .toList();
  }

  /** その仕入先が出ている、一覧のページの番号。 */
  public int pageOfSupplier(String supplierId) {
    return pageAt(store.positionOfSupplier(supplierId));
  }

  // ---- 単品 ----

  public Result<ItemRecord> registerItem(Actor actor, String itemCode, ItemInput input) {
    return transactions.runInOneTransaction(
        actor,
        () -> {
          var supplier = store.findSupplier(input.supplierId());
          var errors = new FieldErrors();
          CatalogRules.checkCode(errors, "itemCode", itemCode);
          CatalogRules.check(errors, input, supplier.isPresent());
          if (!errors.isEmpty()) {
            return errors.toResult();
          }
          var item = ItemRecord.first(itemCode, input, actor.id(), clock.instant());
          if (!store.insertItem(item)) {
            var existing = store.findItem(itemCode).orElseThrow();
            return Result.refused(DUPLICATE_CODE, new DuplicateCode(itemCode, existing.name()));
          }
          store.markUsed(CatalogKind.SUPPLIER, item.supplierId());
          record(
              actor,
              "item.registered",
              "item",
              itemCode,
              EntryText.registered(item, supplier.orElseThrow().name()));
          return Result.done(item);
        });
  }

  /** 単品を変える。入荷済みの分の期限は変わらない（BR2.7）。 */
  public Result<Change<ItemRecord>> changeItem(
      Actor actor, String itemCode, int readVersion, ItemInput input) {
    return transactions.runInOneTransaction(
        actor,
        () -> {
          var supplier = store.findSupplier(input.supplierId());
          var errors = new FieldErrors();
          CatalogRules.check(errors, input, supplier.isPresent());
          if (!errors.isEmpty()) {
            return errors.toResult();
          }
          var changed = ItemRecord.first(itemCode, input, actor.id(), clock.instant());
          return findForChange(() -> store.findItem(itemCode), readVersion)
              .then(before -> {
                if (before.hasSameValues(changed)) {
                  return Result.done(new Change<>(before, false));
                }
                if (!store.updateItem(changed, readVersion)) {
                  return conflictWith(store.findItem(itemCode));
                }
                store.markUsed(CatalogKind.SUPPLIER, changed.supplierId());
                var after = store.findItem(itemCode).orElseThrow();
                var supplierBefore = store.findSupplier(before.supplierId()).orElseThrow();
                record(
                    actor,
                    "item.changed",
                    "item",
                    itemCode,
                    EntryText.changed(
                        before, supplierBefore.name(), after, supplier.orElseThrow().name()));
                return Result.done(new Change<>(after, true));
              });
        });
  }

  public Optional<ItemRecord> findItem(String itemCode) {
    return store.findItem(itemCode);
  }

  /** 単品コードの順の一覧。 */
  public Page<Item> listItems(int pageNumber) {
    return Page.load(pageNumber, store.countItems(), offset -> store.listItems(offset, Page.SIZE));
  }

  public int pageOfItem(String itemCode) {
    return pageAt(store.positionOfItem(itemCode));
  }

  // ---- 商品 ----

  public Result<ProductRecord> registerProduct(
      Actor actor, String productCode, ProductInput input) {
    return transactions.runInOneTransaction(
        actor,
        () -> {
          var errors = new FieldErrors();
          CatalogRules.checkCode(errors, "productCode", productCode);
          checkWithLockedItems(errors, input);
          if (!errors.isEmpty()) {
            return errors.toResult();
          }
          var product = ProductRecord.first(productCode, input, actor.id(), clock.instant());
          if (!store.insertProduct(product)) {
            var existing = store.findProduct(productCode).orElseThrow();
            return Result.refused(DUPLICATE_CODE, new DuplicateCode(productCode, existing.name()));
          }
          markRecipeUsed(product);
          record(
              actor, "product.registered", "product", productCode, EntryText.registered(product));
          return Result.done(product);
        });
  }

  public Result<Change<ProductRecord>> changeProduct(
      Actor actor, String productCode, int readVersion, ProductInput input) {
    return transactions.runInOneTransaction(
        actor,
        () -> {
          var errors = new FieldErrors();
          checkWithLockedItems(errors, input);
          if (!errors.isEmpty()) {
            return errors.toResult();
          }
          var changed = ProductRecord.first(productCode, input, actor.id(), clock.instant());
          return findForChange(() -> store.findProduct(productCode), readVersion)
              .then(before -> {
                if (before.hasSameValues(changed)) {
                  return Result.done(new Change<>(before, false));
                }
                if (!store.updateProduct(changed, readVersion)) {
                  return conflictWith(store.findProduct(productCode));
                }
                markRecipeUsed(changed);
                var after = store.findProduct(productCode).orElseThrow();
                record(
                    actor,
                    "product.changed",
                    "product",
                    productCode,
                    EntryText.changed(before, after));
                return Result.done(new Change<>(after, true));
              });
        });
  }

  /** 構成の単品をコードの順に押さえてから、確かめる。在庫の処理と同じ順番にするため。 */
  private void checkWithLockedItems(FieldErrors errors, ProductInput input) {
    var codes =
        input.recipe().stream().map(ProductInput.Line::itemCode).collect(Collectors.toSet());
    var existing =
        store.lockItems(codes).stream().map(LockedItem::itemCode).collect(Collectors.toSet());
    CatalogRules.check(errors, input, existing);
  }

  private void markRecipeUsed(ProductRecord product) {
    product.recipe().forEach(line -> store.markUsed(CatalogKind.ITEM, line.itemCode()));
  }

  public Optional<ProductRecord> findProduct(String productCode) {
    return store.findProduct(productCode);
  }

  /** 商品コードの順の一覧。 */
  public Page<ProductRecord> listProducts(int pageNumber) {
    return Page.load(
        pageNumber, store.countProducts(), offset -> store.listProducts(offset, Page.SIZE));
  }

  public int pageOfProduct(String productCode) {
    return pageAt(store.positionOfProduct(productCode));
  }

  // ---- ほかの部品が使うもの（K4） ----

  /** 単品をコードの順に返す。codes が null なら全部。ないコードは含めない。 */
  public List<Item> getItems(@Nullable Collection<String> codes) {
    return store.readItems(codes);
  }

  /** 商品をコードの順に返す。codes が null なら全部。ないコードは含めない。 */
  public List<Product> getProducts(@Nullable Collection<String> codes) {
    return store.readProducts(codes).stream()
        .map(product ->
            new Product(
                product.productCode(),
                product.name(),
                product.description(),
                product.priceIncludingTax(),
                product.recipe(),
                product.photo(),
                product.photoDescription(),
                product.isActive()))
        .toList();
  }

  /** 初めて使ったときに印を付ける。使うことと同じまとまりの中で呼ぶ（ADR-006）。 */
  public void markUsed(CatalogKind kind, String code) {
    store.markUsed(kind, code);
  }

  /**
   * 単品の行を、コードの順に、まとまりが終わるまで押さえる（NFR7.2）。
   *
   * <p>在庫と予定を変える部品が、読み書きの前に呼ぶ。ないコードは含めない。
   */
  public List<LockedItem> lockItems(Collection<String> codes) {
    return store.lockItems(new HashSet<>(codes));
  }

  // ---- 変更に共通する処理 ----

  private <R extends Versioned> Result<R> findForChange(
      Supplier<Optional<R>> find, int readVersion) {
    var found = find.get();
    if (found.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    return found.get().version() == readVersion ? Result.done(found.get()) : conflictWith(found);
  }

  private static <T> Result<T> conflictWith(Optional<? extends Versioned> found) {
    var current = found.orElseThrow();
    return Result.refused(
        Refusal.CHANGED_BY_OTHER, new Conflict(current.updatedBy(), current.updatedAt(), current));
  }

  private void record(
      Actor actor, String operationKind, String targetKind, String targetId, String content) {
    operationLog.appendEntry(actor, NewEntry.of(operationKind, targetKind, targetId, content));
  }

  private static int pageAt(int position) {
    return position / Page.SIZE + 1;
  }
}
