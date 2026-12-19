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
      @RequestParam(required = false) @Nullable String saved,
      @RequestParam(required = false) @Nullable String code) {
    var items = catalog.listItems(BasicInfoPages.pageNumber(page));
    var target =
        Optional.ofNullable(code).flatMap(catalog::findItem).map(item -> "単品 " + item.itemCode());
    return pages.list("staff/items", items, items.items(), BasicInfoPages.noticeOf(saved, target));
  }

  // ---- 登録 ----

  @Screen
  @GetMapping(LIST + "/new")
  ModelAndView openNew() {
    return newForm(200, ItemForm.EMPTY, FormErrors.NONE);
  }

  @PostMapping(LIST + "/new")
  ModelAndView register(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @ModelAttribute("form") ItemForm form,
      HttpServletRequest request) {
    var code = InputNormalizer.code(form.itemCode());
    var result = catalog.registerItem(identity.actor(), code, form.toInput());
    if (result.isDone()) {
      return BasicInfoPages.afterRegister(LIST, catalog.pageOfItem(code), code);
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    if (refusal.details() instanceof DuplicateCode used) {
      var message = "この単品コードは使われています: " + used.code() + " " + used.name();
      return newForm(409, form, FormErrors.of("itemCode", message));
    }
    return newForm(422, form, new FormErrors(refusal.fieldErrors()));
  }

  // ---- 変更 ----

  @Screen
  @GetMapping(EDIT)
  ModelAndView openEdit(@PathVariable String itemCode) {
    var item =
        catalog.findItem(itemCode).orElseThrow(() -> new FailureException(Failure.ITEM_NOT_FOUND));
    return editForm(200, item.version(), ItemForm.of(item), FormErrors.NONE);
  }

  @PostMapping(EDIT)
  ModelAndView change(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String itemCode,
      @RequestParam(defaultValue = "") String version,
      @ModelAttribute("form") ItemForm form,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    var result = catalog.changeItem(identity.actor(), itemCode, readVersion, form.toInput());
    if (result.isDone()) {
      return BasicInfoPages.afterChange(
          LIST, catalog.pageOfItem(itemCode), result.value().isChanged(), itemCode);
    }
    var refusal = result.refusal();
    if (refusal.reason().equals(Refusal.INVALID_INPUT)) {
      RequestFacts.refuse(request, refusal.reason());
      return editForm(422, readVersion, form, new FormErrors(refusal.fieldErrors()));
    }
    return conflict(
        request, form, BasicInfoPages.conflictIn(request, refusal, Failure.ITEM_NOT_FOUND));
  }

  private ModelAndView conflict(HttpServletRequest request, ItemForm form, Conflict conflict) {
    var current = (ItemRecord) conflict.currentValue();
    var own = form.toInput();
    return pages.conflict(
        EDIT_HEADING,
        request.getServletPath(),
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
            number("purchaseUnit", "購入単位数", current.purchaseUnit(), own.purchaseUnit())));
  }

  private static Difference number(String field, String label, int current, @Nullable Integer own) {
    return new Difference(field, label, String.valueOf(current), String.valueOf(own));
  }

  private String supplierName(String supplierId) {
    return catalog.findSupplier(supplierId).map(SupplierRecord::name).orElse("");
  }

  // ---- フォーム ----

  private ModelAndView newForm(int status, ItemForm form, FormErrors errors) {
    return form(status, "単品を追加する", null, form, errors);
  }

  private ModelAndView editForm(int status, int version, ItemForm form, FormErrors errors) {
    return form(status, EDIT_HEADING, version, form, errors);
  }

  /** version が null なら登録、値があれば変更のフォームにする。 */
  private ModelAndView form(
      int status, String heading, @Nullable Integer version, ItemForm form, FormErrors errors) {
    var model = new HashMap<String, Object>();
    model.put("heading", heading);
    model.put("version", version);
    model.put("form", form);
    model.put("errors", errors);
    model.put("suppliers", catalog.getSuppliers());
    return Pages.show("staff/item-form", status, model);
  }
}
