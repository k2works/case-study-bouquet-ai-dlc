package bouquet.catalog;

import bouquet.shared.Actor;
import bouquet.shared.Change;
import bouquet.shared.FieldError;
import bouquet.shared.FieldErrors;
import bouquet.shared.Page;
import bouquet.shared.Result;
import bouquet.shared.TimeOrderedIds;
import bouquet.shared.database.Transactions;
import java.time.Clock;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 基本情報（K4 と、S8 の登録と変更）。 */
@Service
public class Catalog {
  /** details は DuplicateCode。 */
  public static final String DUPLICATE_CODE = "duplicate-code";

  private static final Pattern SUPPLIER_ID = Pattern.compile("[0-9a-f-]{36}");

  private final CatalogStore store;
  private final ProductPhotos photos;
  private final CatalogChanges changes;
  private final Transactions transactions;
  private final TimeOrderedIds ids;
  private final Clock clock;

  Catalog(
      CatalogStore store,
      ProductPhotos photos,
      CatalogChanges changes,
      Transactions transactions,
      TimeOrderedIds ids,
      Clock clock) {
    this.store = store;
    this.photos = photos;
    this.changes = changes;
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
          changes.record(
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
            CatalogChanges.checkVersion(
                    store.lockSuppliers(List.of(supplierId)).stream().findFirst(), readVersion)
                .then(before -> {
                  if (before.hasSameValues(input)) {
                    return Result.done(new Change<>(before, false));
                  }
                  store.updateSupplier(
                      SupplierRecord.first(supplierId, input, actor.id(), clock.instant()),
                      readVersion);
                  var after = store.findSupplier(supplierId).orElseThrow();
                  changes.record(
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

  /** 名称の順の一覧。停止中のものは、頼まれたときだけ含める（BR8.10）。 */
  public Page<SupplierSummary> listSuppliers(int pageNumber, boolean includesStopped) {
    return Page.load(
        pageNumber,
        store.countSuppliers(includesStopped),
        offset -> store.listSuppliers(includesStopped, offset, Page.SIZE));
  }

  /** 選択肢に使う、全部の仕入先。 */
  public List<SupplierRecord> getSuppliers() {
    return store.listSuppliers(true, 0, Integer.MAX_VALUE).stream()
        .map(SupplierSummary::supplier)
        .toList();
  }

  /** その仕入先が出ている、一覧のページの番号。 */
  public int pageOfSupplier(String supplierId, boolean includesStopped) {
    return pageAt(store.positionOfSupplier(includesStopped, supplierId));
  }

  // ---- 単品 ----

  public Result<ItemRecord> registerItem(Actor actor, String itemCode, ItemInput input) {
    return transactions.runInOneTransaction(
        actor,
        () -> {
          // 確かめた後に、仕入先が停止か削除されないよう、先に押さえる（BR8.2）。
          var supplier =
              store.lockSuppliers(List.of(input.supplierId())).stream().findFirst().orElse(null);
          var errors = new FieldErrors();
          CatalogRules.checkCode(errors, "itemCode", itemCode);
          CatalogRules.check(errors, input, supplier, false);
          if (supplier == null || !errors.isEmpty()) {
            return errors.toResult();
          }
          var item = ItemRecord.first(itemCode, input, actor.id(), clock.instant());
          if (!store.insertItem(item)) {
            var existing = store.findItem(itemCode).orElseThrow();
            return Result.refused(DUPLICATE_CODE, new DuplicateCode(itemCode, existing.name()));
          }
          store.markUsed(CatalogKind.SUPPLIER, item.supplierId());
          changes.record(
              actor,
              "item.registered",
              "item",
              itemCode,
              EntryText.registered(item, supplier.name()));
          return Result.done(item);
        });
  }

  /** 単品を変える。入荷済みの分の期限は変わらない（BR2.7）。 */
  public Result<Change<ItemRecord>> changeItem(
      Actor actor, String itemCode, int readVersion, ItemInput input) {
    return transactions.runInOneTransaction(
        actor,
        () -> {
          var suppliers = lockSuppliersOf(itemCode, input.supplierId());
          var current = store.lockItem(itemCode);
          var errors = new FieldErrors();
          var keepsSupplier =
              current
                  .filter(item -> !item.isActive())
                  .filter(item -> item.supplierId().equals(input.supplierId()))
                  .isPresent();
          CatalogRules.check(errors, input, suppliers.get(input.supplierId()), keepsSupplier);
          if (!errors.isEmpty()) {
            return errors.toResult();
          }
          var changed = ItemRecord.first(itemCode, input, actor.id(), clock.instant());
          return CatalogChanges.checkVersion(current, readVersion)
              .then(before -> {
                var supplierBefore = suppliers.get(before.supplierId());
                if (supplierBefore == null) {
                  return CatalogChanges.conflictWith(current);
                }
                if (before.hasSameValues(changed)) {
                  return Result.done(new Change<>(before, false));
                }
                store.updateItem(changed, readVersion);
                store.markUsed(CatalogKind.SUPPLIER, changed.supplierId());
                var after = store.findItem(itemCode).orElseThrow();
                changes.record(
                    actor,
                    "item.changed",
                    "item",
                    itemCode,
                    EntryText.changed(
                        before,
                        supplierBefore.name(),
                        after,
                        suppliers.get(after.supplierId()).name()));
                return Result.done(new Change<>(after, true));
              });
        });
  }

  /**
   * 単品を押さえる前に、今の仕入先と、新しい仕入先を押さえる（NFR7.5）。
   *
   * <p>今の仕入先を読んでから押さえるまでに、単品が作り直されることがある。使う側は、今の仕入先が含まれるかを確かめる。
   */
  private Map<String, SupplierRecord> lockSuppliersOf(String itemCode, String newSupplierId) {
    var ids = new HashSet<>(Set.of(newSupplierId));
    store.findItem(itemCode).ifPresent(item -> ids.add(item.supplierId()));
    return store.lockSuppliers(ids).stream()
        .collect(Collectors.toMap(SupplierRecord::supplierId, Function.identity()));
  }

  public Optional<ItemRecord> findItem(String itemCode) {
    return store.findItem(itemCode);
  }

  /** 単品コードの順の一覧。 */
  public Page<Item> listItems(int pageNumber, boolean includesStopped) {
    return Page.load(
        pageNumber,
        store.countItems(includesStopped),
        offset -> store.listItems(includesStopped, offset, Page.SIZE));
  }

  public int pageOfItem(String itemCode, boolean includesStopped) {
    return pageAt(store.positionOfItem(includesStopped, itemCode));
  }

  // ---- 商品 ----

  /** 商品を登録する。写真を選んでいれば、先に置いてから、商品と一緒に付ける（BR9.3）。 */
  public Result<ProductRecord> registerProduct(
      Actor actor, String productCode, ProductInput input) {
    return storePhotoFirst(
            input, photoErrors -> checkNew(productCode, input, readRecipeItems(input), photoErrors))
        .then(photo ->
            transactions.runInOneTransaction(
                actor,
                () ->
                    checkNew(productCode, input, lockRecipeItems(input), List.of())
                        .then(checked -> register(actor, productCode, checked, photo))));
  }

  private Result<ProductInput> checkNew(
      String productCode,
      ProductInput input,
      List<LockedItem> items,
      List<FieldError> photoErrors) {
    var errors = new FieldErrors();
    CatalogRules.checkCode(errors, "productCode", productCode);
    var hasPhoto = input.photo().file() != null;
    CatalogRules.check(errors, input, items, Set.of(), photoErrors, hasPhoto);
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    return store
        .findProduct(productCode)
        .<Result<ProductInput>>map(existing -> duplicate(productCode, existing))
        .orElseGet(() -> Result.done(input));
  }

  private static <T> Result<T> duplicate(String productCode, ProductRecord existing) {
    return Result.refused(DUPLICATE_CODE, new DuplicateCode(productCode, existing.name()));
  }

  private Result<ProductRecord> register(
      Actor actor, String productCode, ProductInput input, Optional<ProductPhotos.Stored> photo) {
    photo.ifPresent(photos::insertInformation);
    var photoId = photo.map(ProductPhotos.Stored::photoId).orElse(null);
    var product = ProductRecord.first(productCode, input, photoId, actor.id(), clock.instant());
    if (!store.insertProduct(product)) {
      return duplicate(productCode, store.findProduct(productCode).orElseThrow());
    }
    markRecipeUsed(product);
    changes.record(
        actor, "product.registered", "product", productCode, EntryText.registered(product));
    return Result.done(product);
  }

  /** 商品を変える。新しい写真を選んでいなければ、今の写真のままとする。 */
  public Result<Change<ProductRecord>> changeProduct(
      Actor actor, String productCode, int readVersion, ProductInput input) {
    return storePhotoFirst(
            input,
            photoErrors ->
                checkChange(
                    readRecipeItems(input),
                    store.findProduct(productCode),
                    readVersion,
                    input,
                    photoErrors))
        .then(photo ->
            transactions.runInOneTransaction(
                actor,
                () -> {
                  var items = lockRecipeItems(input);
                  var current = store.lockProduct(productCode, LockMode.UPDATE);
                  return checkChange(items, current, readVersion, input, List.of())
                      .then(before -> change(actor, before, input, photo));
                }));
  }

  private static Result<ProductRecord> checkChange(
      List<LockedItem> items,
      Optional<ProductRecord> current,
      int readVersion,
      ProductInput input,
      List<FieldError> photoErrors) {
    var found = CatalogChanges.checkVersion(current, readVersion);
    var photo = input.photo();
    // ほかの人が写真を外していたら、説明の誤りとせず、先に変えられたこととして断る。
    var hasPhoto =
        photo.file() != null
            || !found.isDone()
            || (!photo.isRemoved() && found.value().photo() != null);
    var errors = new FieldErrors();
    var savedItems = current.map(ProductRecord::itemCodes).orElse(Set.of());
    CatalogRules.check(errors, input, items, savedItems, photoErrors, hasPhoto);
    return errors.isEmpty() ? found : errors.toResult();
  }

  private Result<Change<ProductRecord>> change(
      Actor actor, ProductRecord before, ProductInput input, Optional<ProductPhotos.Stored> photo) {
    var kept = input.photo().isRemoved() ? null : before.photo();
    var photoId = photo.map(ProductPhotos.Stored::photoId).orElse(kept);
    var changed =
        ProductRecord.first(before.productCode(), input, photoId, actor.id(), clock.instant());
    if (before.hasSameValues(changed)) {
      return Result.done(new Change<>(before, false));
    }
    photo.ifPresent(photos::insertInformation);
    store.updateProduct(changed, before.version());
    if (before.photo() != null && !before.photo().equals(photoId)) {
      photos.detach(before.photo());
    }
    markRecipeUsed(changed);
    var after = store.findProduct(before.productCode()).orElseThrow();
    changes.record(
        actor,
        "product.changed",
        "product",
        before.productCode(),
        EntryText.changed(before, after));
    return Result.done(new Change<>(after, true));
  }

  /**
   * 選んだ写真を、商品を保存するまとまりの前に、縮めて置く（BR9.3）。選んでいなければ何もしない。
   *
   * <p>時間がかかるため、保存場所へのつなぎを持たずに行う。ほかの項目に誤りがあれば、写真の誤りとまとめて返し、置かない。
   *
   * @param check 写真の誤りを受け取り、ほかの項目と合わせて確かめる
   */
  private <T> Result<Optional<ProductPhotos.Stored>> storePhotoFirst(
      ProductInput input, Function<List<FieldError>, Result<T>> check) {
    var file = input.photo().file();
    if (file == null) {
      return Result.done(Optional.empty());
    }
    var photo = photos.check(file);
    List<FieldError> photoErrors = photo.isDone() ? List.of() : photo.refusal().fieldErrors();
    return transactions
        .readAtOnePoint(() -> check.apply(photoErrors))
        .then(checked -> photos.store(photo.value()))
        .then(stored -> Result.done(Optional.of(stored)));
  }

  /** 構成の単品をコードの順に押さえる。確かめた後に、停止か削除されないようにするため（BR8.6）。 */
  private List<LockedItem> lockRecipeItems(ProductInput input) {
    return store.lockItems(recipeCodesOf(input));
  }

  private List<LockedItem> readRecipeItems(ProductInput input) {
    return store.readItems(recipeCodesOf(input)).stream()
        .map(item -> new LockedItem(item.itemCode(), item.shelfLifeDays(), item.isActive()))
        .toList();
  }

  private static Set<String> recipeCodesOf(ProductInput input) {
    return input.recipe().stream().map(ProductInput.Line::itemCode).collect(Collectors.toSet());
  }

  private void markRecipeUsed(ProductRecord product) {
    product.recipe().forEach(line -> store.markUsed(CatalogKind.ITEM, line.itemCode()));
  }

  public Optional<ProductRecord> findProduct(String productCode) {
    return store.findProduct(productCode);
  }

  /** 商品コードの順の一覧。 */
  public Page<ProductRecord> listProducts(int pageNumber, boolean includesStopped) {
    return Page.load(
        pageNumber,
        store.countProducts(includesStopped),
        offset -> store.listProducts(includesStopped, offset, Page.SIZE));
  }

  public int pageOfProduct(String productCode, boolean includesStopped) {
    return pageAt(store.positionOfProduct(includesStopped, productCode));
  }

  // ---- ほかの部品が使うもの（K4） ----

  /** 単品をコードの順に返す。codes が null なら全部。ないコードは含めない。 */
  public List<Item> getItems(@Nullable Collection<String> codes) {
    return store.readItems(codes);
  }

  /** 商品をコードの順に返す。codes が null なら全部。ないコードは含めない。 */
  public List<Product> getProducts(@Nullable Collection<String> codes) {
    return store.readProducts(codes).stream().map(ProductRecord::toProduct).toList();
  }

  /** 注文できる商品をコードの順に返す。商品も、構成のすべての単品も、停止していないものだけ（BR8.5）。 */
  public List<Product> listOrderableProducts() {
    return store.readOrderableProducts().stream().map(ProductRecord::toProduct).toList();
  }

  /** その単品を構成に使う、停止していない商品をコードの順に返す（BR8.4）。 */
  public List<Product> getActiveProductsUsing(String itemCode) {
    return store.readActiveProductsUsing(itemCode).stream().map(ProductRecord::toProduct).toList();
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

  /**
   * 商品の行を、まとまりが終わるまで押さえて読む（K4。U5 が足した）。単品を先に押さえておく。
   *
   * <p>取引の中だけで使える。ない商品は空を返す。
   *
   * @throws IllegalStateException 取引の外で呼んだとき
   */
  public Optional<LockedProduct> lockProduct(String productCode, LockMode mode) {
    if (!TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException("商品の押さえは、取引の中だけで行えます。");
    }
    return store
        .lockProduct(productCode, mode)
        .map(product ->
            new LockedProduct(
                product.productCode(),
                product.name(),
                product.description(),
                product.priceIncludingTax(),
                product.recipe(),
                product.photo(),
                product.photoDescription(),
                product.isActive(),
                product.isUsed()));
  }

  private static int pageAt(int position) {
    return position / Page.SIZE + 1;
  }
}
