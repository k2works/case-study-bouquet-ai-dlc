package bouquet.staffweb;

import static java.util.stream.Collectors.joining;

import bouquet.accounts.StaffIdentity;
import bouquet.catalog.Catalog;
import bouquet.catalog.CatalogRecord;
import bouquet.catalog.CatalogStatus;
import bouquet.catalog.ItemRecord;
import bouquet.catalog.ItemsInUse;
import bouquet.catalog.Product;
import bouquet.catalog.ProductRecord;
import bouquet.catalog.SupplierRecord;
import bouquet.shared.Refusal;
import bouquet.staffweb.Confirmation.Execution;
import bouquet.stockplanning.StockPlanning;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 仕入先、単品、商品の停止、停止の解除、削除（S8、F11 から F13）。 */
@Controller
class CatalogStatusController {
  private static final String STOP = CatalogSection.ONE + "/stop";
  private static final String RESUME = CatalogSection.ONE + "/resume";
  private static final String DELETE = CatalogSection.ONE + "/delete";

  private final Catalog catalog;
  private final CatalogStatus status;
  private final StockPlanning planning;
  private final BasicInfoPages pages;

  CatalogStatusController(
      Catalog catalog, CatalogStatus status, StockPlanning planning, BasicInfoPages pages) {
    this.catalog = catalog;
    this.status = status;
    this.planning = planning;
    this.pages = pages;
  }

  /** 操作の対象。 */
  private record Target(CatalogSection section, String code, ListPlace place) {

    static Target of(String list, String code, @Nullable String stopped) {
      var section = CatalogSection.of(list);
      return new Target(section, code, section.place(stopped));
    }

    String path(String action) {
      return section.pathOf(code) + action;
    }

    /** やめたときに戻る、「直す」の画面。 */
    String back() {
      return path("/edit") + place.keep();
    }

    Execution execution(String action, String label, int version) {
      return new Execution(path(action) + place.keep(), label, version);
    }
  }

  // ---- 停止 ----

  @Screen
  @GetMapping(STOP)
  ModelAndView openStop(
      @PathVariable String list,
      @PathVariable String code,
      @RequestParam(required = false) @Nullable String version,
      @RequestParam(required = false) @Nullable String stopped,
      HttpServletRequest request) {
    var target = Target.of(list, code, stopped);
    var found = find(target);
    var name = shortNameOf(found);
    var facts = List.of(fullNameOf(found));
    if (!found.isActive()) {
      return Confirmation.refuse(name + " は停止しています", facts, "すでに停止中です。", target.back()).show(409);
    }
    if (found instanceof SupplierRecord) {
      var items = status.findActiveItemsOf(code);
      if (items.isPresent()) {
        RequestFacts.refuse(request, CatalogStatus.SUPPLIER_IN_USE);
        return Confirmation.refuse(name + " を停止できません", facts, inUseText(items.get()), target.back())
            .show(409);
      }
    }
    var heading = name + " を停止しますか";
    var readVersion = version == null ? found.version() : BasicInfoPages.readVersion(version);
    try {
      return Confirmation.ask(
              heading,
              effectsOf(found),
              target.execution("/stop", name + " を停止する", readVersion),
              target.back())
          .show(200);
    } catch (DataAccessException e) {
      RequestFacts.fail(request, e);
      var reload = target.path("/stop") + "?version=" + readVersion + target.place().keepMore();
      return Confirmation.retry(heading, facts, "在庫と受注の数を読み込めませんでした。", reload, target.back())
          .show(500);
    }
  }

  /** 小窓に示す、対象と、停止したときの影響（BR8.4）。 */
  private List<String> effectsOf(CatalogRecord found) {
    var name = fullNameOf(found);
    return switch (found) {
      case ItemRecord item -> {
        var counts = planning.getItemCounts(item.itemCode());
        yield List.of(
            name,
            String.format(
                Locale.ROOT,
                "在庫 %,d本 / 出荷前の受注 %,d件 / 入荷前の発注 %,d件",
                counts.stock(),
                counts.openOrders(),
                counts.openPurchases()),
            lostProductsText(catalog.getActiveProductsUsing(item.itemCode())));
      }
      case ProductRecord product -> List.of(name, "注文画面から消えます。受付済みの受注は、届け先に届くまで続けられます。");
      case SupplierRecord supplier -> List.of(name);
    };
  }

  private static String lostProductsText(List<Product> products) {
    return products.isEmpty()
        ? "この単品を使う商品はありません。"
        : "注文画面から消える商品: " + products.stream().map(Product::name).collect(joining("、"));
  }

  @PostMapping(STOP)
  ModelAndView stop(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String list,
      @PathVariable String code,
      @RequestParam(defaultValue = "") String version,
      @RequestParam(required = false) @Nullable String stopped,
      HttpServletRequest request) {
    return setActive(identity, Target.of(list, code, stopped), version, false, request);
  }

  // ---- 解除 ----

  /** すぐに元へ戻せるため、確かめずに行う（F12）。 */
  @PostMapping(RESUME)
  ModelAndView resume(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String list,
      @PathVariable String code,
      @RequestParam(defaultValue = "") String version,
      @RequestParam(required = false) @Nullable String stopped,
      HttpServletRequest request) {
    return setActive(identity, Target.of(list, code, stopped), version, true, request);
  }

  private ModelAndView setActive(
      StaffIdentity identity,
      Target target,
      String version,
      boolean isActive,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    var result =
        status.setActive(
            identity.actor(), target.section().kind(), target.code(), readVersion, isActive);
    if (!result.isDone()) {
      var what = isActive ? " の停止を解除できません" : " を停止できません";
      return refuse(request, target, result.refusal(), what);
    }
    if (!result.value().isChanged()) {
      return BasicInfoPages.afterChange(target.place(), pageOf(target), false, target.code());
    }
    var saved = isActive ? BasicInfoPages.RESUMED : BasicInfoPages.STOPPED;
    return BasicInfoPages.afterSave(target.place(), pageOf(target), saved, target.code());
  }

  // ---- 削除 ----

  @Screen
  @GetMapping(DELETE)
  ModelAndView openDelete(
      @PathVariable String list,
      @PathVariable String code,
      @RequestParam(required = false) @Nullable String version,
      @RequestParam(required = false) @Nullable String stopped,
      HttpServletRequest request) {
    var target = Target.of(list, code, stopped);
    var found = find(target);
    var name = shortNameOf(found);
    if (found.isUsed()) {
      RequestFacts.refuse(request, CatalogStatus.IN_USE);
      return Confirmation.refuse(
              name + " を削除できません", List.of(fullNameOf(found)), usedText(target), target.back())
          .show(409);
    }
    var readVersion = version == null ? found.version() : BasicInfoPages.readVersion(version);
    return Confirmation.ask(
            name + " を削除しますか",
            List.of(fullNameOf(found), "削除すると、元に戻せません。"),
            target.execution("/delete", name + " を削除する", readVersion),
            target.back())
        .show(200);
  }

  @PostMapping(DELETE)
  ModelAndView delete(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String list,
      @PathVariable String code,
      @RequestParam(defaultValue = "") String version,
      @RequestParam(required = false) @Nullable String stopped,
      HttpServletRequest request) {
    var target = Target.of(list, code, stopped);
    var readVersion = BasicInfoPages.readVersion(version);
    var result = status.delete(identity.actor(), target.section().kind(), code, readVersion);
    return result.isDone()
        ? BasicInfoPages.afterSave(target.place(), pageOf(target), BasicInfoPages.DELETED, code)
        : refuse(request, target, result.refusal(), " を削除できません");
  }

  // ---- 共通 ----

  /** 確かめた後に変わっていて、できなかったとき。理由と直し方を、確かめと同じ形の画面で示す。 */
  private ModelAndView refuse(
      HttpServletRequest request, Target target, Refusal refusal, String what) {
    var text =
        switch (refusal.reason()) {
          case CatalogStatus.SUPPLIER_IN_USE -> inUseText((ItemsInUse) refusal.details());
          case CatalogStatus.SUPPLIER_STOPPED ->
              "仕入先 %s が停止中です。先に仕入先の停止を解除するか、仕入先を変えてください。"
                  .formatted(((SupplierRecord) refusal.details()).name());
          case CatalogStatus.IN_USE -> usedText(target);
          default ->
              pages.changedText(
                  BasicInfoPages.conflictIn(request, refusal, target.section().notFound()));
        };
    RequestFacts.refuse(request, refusal.reason());
    var found = find(target);
    return Confirmation.refuse(
            shortNameOf(found) + what, List.of(fullNameOf(found)), text, target.back())
        .show(409);
  }

  private static String inUseText(ItemsInUse items) {
    var others = items.others() == 0 ? "" : "、ほか " + items.others() + "種";
    return "停止できません。この仕入先の単品が使用中です: %s %s%s。先に単品を停止するか、仕入先を変えてください。"
        .formatted(items.itemCode(), items.itemName(), others);
  }

  private static String usedText(Target target) {
    return target.section() == CatalogSection.SUPPLIER
        ? "単品に使われたことがあるため、削除できません。停止はできます。"
        : "受注、構成、発注、入荷に使われたことがあるため、削除できません。停止はできます。";
  }

  private CatalogRecord find(Target target) {
    Optional<? extends CatalogRecord> found =
        switch (target.section()) {
          case PRODUCT -> catalog.findProduct(target.code());
          case ITEM -> catalog.findItem(target.code());
          case SUPPLIER -> catalog.findSupplier(target.code());
        };
    return found.orElseThrow(() -> new FailureException(target.section().notFound()));
  }

  private int pageOf(Target target) {
    var includesStopped = target.place().includesStopped();
    return switch (target.section()) {
      case PRODUCT -> catalog.pageOfProduct(target.code(), includesStopped);
      case ITEM -> catalog.pageOfItem(target.code(), includesStopped);
      case SUPPLIER -> catalog.pageOfSupplier(target.code(), includesStopped);
    };
  }

  /** 見出しとボタンに書く名前。コードのない仕入先は、名称とする。 */
  private static String shortNameOf(CatalogRecord record) {
    return switch (record) {
      case ItemRecord item -> item.itemCode();
      case ProductRecord product -> product.productCode();
      case SupplierRecord supplier -> supplier.name();
    };
  }

  /** 取り違えないように示す、コードと名称。仕入先は、名称と連絡先。 */
  private static String fullNameOf(CatalogRecord record) {
    return switch (record) {
      case ItemRecord item -> item.itemCode() + " " + item.name();
      case ProductRecord product -> product.productCode() + " " + product.name();
      case SupplierRecord supplier -> supplier.name() + " " + supplier.contact();
    };
  }
}
