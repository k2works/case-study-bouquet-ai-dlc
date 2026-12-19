package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import bouquet.catalog.Catalog;
import bouquet.catalog.SupplierRecord;
import bouquet.shared.Conflict;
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

/** 基本情報（S8）の仕入先。 */
@Controller
class SupplierController {
  private static final String LIST = "/basic-info/suppliers";
  private static final String EDIT = LIST + "/{supplierId}/edit";
  private static final String EDIT_HEADING = "仕入先を直す";

  private final Catalog catalog;
  private final BasicInfoPages pages;

  SupplierController(Catalog catalog, BasicInfoPages pages) {
    this.catalog = catalog;
    this.pages = pages;
  }

  @Screen
  @GetMapping(LIST)
  ModelAndView list(
      @RequestParam(defaultValue = "1") String page,
      @RequestParam(required = false) @Nullable String saved,
      @RequestParam(required = false) @Nullable String code) {
    var suppliers = catalog.listSuppliers(BasicInfoPages.pageNumber(page));
    var target =
        Optional.ofNullable(code)
            .flatMap(catalog::findSupplier)
            .map(supplier -> "仕入先 " + supplier.name());
    return pages.list(
        "staff/suppliers", suppliers, suppliers.items(), BasicInfoPages.noticeOf(saved, target));
  }

  // ---- 登録 ----

  @Screen
  @GetMapping(LIST + "/new")
  ModelAndView openNew() {
    return newForm(200, catalog.newSupplierId(), SupplierForm.EMPTY, FormErrors.NONE);
  }

  /** フォームが持つ番号で、同じ登録が 2 回届いたことを見分ける（BR2.8）。 */
  @PostMapping(LIST + "/new")
  ModelAndView register(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "") String supplierId,
      @ModelAttribute("form") SupplierForm form,
      HttpServletRequest request) {
    var result = catalog.registerSupplier(identity.actor(), supplierId, form.toInput());
    if (!result.isDone()) {
      RequestFacts.refuse(request, result.refusal().reason());
      return newForm(422, supplierId, form, new FormErrors(result.refusal().fieldErrors()));
    }
    return BasicInfoPages.afterRegister(LIST, catalog.pageOfSupplier(supplierId), supplierId);
  }

  // ---- 変更 ----

  @Screen
  @GetMapping(EDIT)
  ModelAndView openEdit(@PathVariable String supplierId) {
    var supplier =
        catalog
            .findSupplier(supplierId)
            .orElseThrow(() -> new FailureException(Failure.SUPPLIER_NOT_FOUND));
    return editForm(200, supplier.version(), SupplierForm.of(supplier), FormErrors.NONE);
  }

  @PostMapping(EDIT)
  ModelAndView change(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String supplierId,
      @RequestParam(defaultValue = "") String version,
      @ModelAttribute("form") SupplierForm form,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    var result = catalog.changeSupplier(identity.actor(), supplierId, readVersion, form.toInput());
    if (result.isDone()) {
      return BasicInfoPages.afterChange(
          LIST, catalog.pageOfSupplier(supplierId), result.value().isChanged(), supplierId);
    }
    var refusal = result.refusal();
    if (refusal.reason().equals(Refusal.INVALID_INPUT)) {
      RequestFacts.refuse(request, refusal.reason());
      return editForm(422, readVersion, form, new FormErrors(refusal.fieldErrors()));
    }
    return conflict(
        request, form, BasicInfoPages.conflictIn(request, refusal, Failure.SUPPLIER_NOT_FOUND));
  }

  private ModelAndView conflict(HttpServletRequest request, SupplierForm form, Conflict conflict) {
    var current = (SupplierRecord) conflict.currentValue();
    var own = form.toInput();
    return pages.conflict(
        EDIT_HEADING,
        request.getServletPath(),
        conflict,
        List.of(
            new Difference("name", "名称", current.name(), own.name()),
            new Difference("contact", "連絡先", current.contact(), own.contact())));
  }

  // ---- フォーム ----

  private static ModelAndView newForm(
      int status, String supplierId, SupplierForm form, FormErrors errors) {
    return form(status, "仕入先を追加する", "supplierId", supplierId, form, errors);
  }

  private static ModelAndView editForm(
      int status, int version, SupplierForm form, FormErrors errors) {
    return form(status, EDIT_HEADING, "version", String.valueOf(version), form, errors);
  }

  /**
   * 登録と変更に共通のフォーム。
   *
   * @param keyName 見えない値の名前。登録では仕入先の番号、変更では読んだときの版
   */
  private static ModelAndView form(
      int status,
      String heading,
      String keyName,
      String keyValue,
      SupplierForm form,
      FormErrors errors) {
    var model = new HashMap<String, Object>();
    model.put("heading", heading);
    model.put("keyName", keyName);
    model.put("keyValue", keyValue);
    model.put("form", form);
    model.put("errors", errors);
    return Pages.show("staff/supplier-form", status, model);
  }
}
