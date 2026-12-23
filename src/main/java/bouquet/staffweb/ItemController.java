package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import bouquet.catalog.Catalog;
import bouquet.catalog.DuplicateCode;
import bouquet.catalog.ItemRecord;
import bouquet.catalog.SupplierRecord;
import bouquet.shared.Conflict;
import bouquet.shared.InputNormalizer;
import bouquet.shared.Refusal;
import bouquet.staffweb.BasicInfoPages.Difference;
import bouquet.staffweb.BasicInfoPages.StatusPart;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 基本情報（S8）の単品。 */
@Controller
class ItemController {
  private static final String LIST = "/basic-info/items";
  private static final String EDIT = LIST + "/{itemCode}/edit";
  private static final String EDIT_HEADING = "単品を直す";

  private final Catalog catalog;
  private final BasicInfoPages pages;

  ItemController(Catalog catalog, BasicInfoPages pages) {
    this.catalog = catalog;
    this.pages = pages;
  }

  @Screen
  @GetMapping(LIST)
  ModelAndView list(
      @RequestParam(defaultValue = "1") String page,
      @RequestParam(required = false) @Nullable String stopped,
      @RequestParam(required = false) @Nullable String saved,
      @RequestParam(required = false) @Nullable String code) {
    var place = ListPlace.of(LIST, stopped);
    var items = catalog.listItems(BasicInfoPages.pageNumber(page), place.includesStopped());
    var isFound = code != null && catalog.findItem(code).isPresent();
    var notice = BasicInfoPages.noticeOf(saved, "単品", code, isFound);
    return pages
        .list("staff/items", place, items, items.items(), notice)
        .addObject("hasStopped", items.total() == 0 && catalog.listItems(1, true).total() > 0);
  }

  // ---- 登録 ----

  @Screen
  @GetMapping(LIST + "/new")
  ModelAndView openNew(@RequestParam(required = false) @Nullable String stopped) {
    return newForm(200, ListPlace.of(LIST, stopped), ItemForm.EMPTY, FormErrors.NONE);
  }

  @PostMapping(LIST + "/new")
  ModelAndView register(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(required = false) @Nullable String stopped,
      @ModelAttribute("form") ItemForm form,
      HttpServletRequest request) {
    var place = ListPlace.of(LIST, stopped);
    var code = InputNormalizer.code(form.itemCode());
    var result = catalog.registerItem(identity.actor(), code, form.toInput());
    if (result.isDone()) {
      return BasicInfoPages.afterRegister(
          place, catalog.pageOfItem(code, place.includesStopped()), code);
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    if (refusal.details() instanceof DuplicateCode used) {
      var message = "この単品コードは使われています: " + used.code() + " " + used.name();
      return newForm(409, place, form, FormErrors.of("itemCode", message));
    }
    return newForm(422, place, form, new FormErrors(refusal.fieldErrors()));
  }

  // ---- 変更 ----

  @Screen
  @GetMapping(EDIT)
  ModelAndView openEdit(
      @PathVariable String itemCode, @RequestParam(required = false) @Nullable String stopped) {
    var item =
        catalog.findItem(itemCode).orElseThrow(() -> new FailureException(Failure.ITEM_NOT_FOUND));
    var place = ListPlace.of(LIST, stopped);
    var status = statusPart(place, itemCode, item.version(), item.isActive(), item.isUsed());
    return editForm(200, status, ItemForm.of(item), FormErrors.NONE);
  }

  @PostMapping(EDIT)
  ModelAndView change(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String itemCode,
      @RequestParam(required = false) @Nullable String stopped,
      @RequestParam(defaultValue = "") String version,
      @ModelAttribute("form") ItemForm form,
      HttpServletRequest request) {
    var place = ListPlace.of(LIST, stopped);
    var readVersion = BasicInfoPages.readVersion(version);
    var result = catalog.changeItem(identity.actor(), itemCode, readVersion, form.toInput());
    if (result.isDone()) {
      return BasicInfoPages.afterChange(
          place,
          catalog.pageOfItem(itemCode, place.includesStopped()),
          result.value().isChanged(),
          itemCode);
    }
    var refusal = result.refusal();
    if (refusal.reason().equals(Refusal.INVALID_INPUT)) {
      RequestFacts.refuse(request, refusal.reason());
      var isUsed = catalog.findItem(itemCode).map(ItemRecord::isUsed).orElse(true);
      var status =
          statusPart(place, itemCode, readVersion, BasicInfoPages.wasActive(request), isUsed);
      return editForm(422, status, form, new FormErrors(refusal.fieldErrors()));
    }
    var conflict = BasicInfoPages.conflictIn(request, refusal, Failure.ITEM_NOT_FOUND);
    return conflict(request, place, form, conflict);
  }

  private static StatusPart statusPart(
      ListPlace place, String itemCode, int version, boolean isActive, boolean isUsed) {
    return new StatusPart(CatalogSection.ITEM.pathOf(itemCode), version, isActive, isUsed, place);
  }

  private ModelAndView conflict(
      HttpServletRequest request, ListPlace place, ItemForm form, Conflict conflict) {
    var current = (ItemRecord) conflict.currentValue();
    var own = form.toInput();
    return pages.conflict(
        EDIT_HEADING,
        request.getServletPath() + place.keep(),
        conflict,
        List.of(
            new Difference("name", "名称", current.name(), own.name()),
            new Difference(
                "supplierId",
                "仕入先",
                supplierName(current.supplierId()),
                supplierName(own.supplierId())),
            number("shelfLifeDays", "品質維持可能日数", current.shelfLifeDays(), own.shelfLifeDays()),
            number("leadTimeDays", "発注リードタイム", current.leadTimeDays(), own.leadTimeDays()),
            number("purchaseUnit", "購入単位数", current.purchaseUnit(), own.purchaseUnit()),
            BasicInfoPages.statusDifference(request, current)));
  }

  private static Difference number(String field, String label, int current, @Nullable Integer own) {
    return new Difference(field, label, String.valueOf(current), String.valueOf(own));
  }

  private String supplierName(String supplierId) {
    return catalog.findSupplier(supplierId).map(SupplierRecord::name).orElse("");
  }

  // ---- フォーム ----

  private ModelAndView newForm(int status, ListPlace place, ItemForm form, FormErrors errors) {
    return form(status, "単品を追加する", place, Optional.empty(), form, errors);
  }

  private ModelAndView editForm(int status, StatusPart part, ItemForm form, FormErrors errors) {
    return form(status, EDIT_HEADING, part.place(), Optional.of(part), form, errors);
  }

  /**
   * 登録と変更に共通のフォーム。仕入先は、停止していないものと、今付いているものから選ぶ（BR8.3）。
   *
   * @param part 空なら登録、値があれば変更のフォームにする
   */
  private ModelAndView form(
      int status,
      String heading,
      ListPlace place,
      Optional<StatusPart> part,
      ItemForm form,
      FormErrors errors) {
    var suppliers =
        catalog.getSuppliers().stream()
            .filter(one -> one.isActive() || one.supplierId().equals(form.supplierId()))
            .toList();
    var model = new HashMap<String, Object>();
    model.put("heading", heading);
    model.put("place", place);
    model.put("status", part.orElse(null));
    model.put("form", form);
    model.put("errors", errors);
    model.put("suppliers", suppliers);
    return Pages.show("staff/item-form", status, model);
  }
}
