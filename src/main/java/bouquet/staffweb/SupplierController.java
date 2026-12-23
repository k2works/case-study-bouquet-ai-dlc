package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import bouquet.catalog.Catalog;
import bouquet.catalog.SupplierRecord;
import bouquet.shared.Conflict;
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
      @RequestParam(required = false) @Nullable String stopped,
      @RequestParam(required = false) @Nullable String saved,
      @RequestParam(required = false) @Nullable String code) {
    var place = ListPlace.of(LIST, stopped);
    var suppliers = catalog.listSuppliers(BasicInfoPages.pageNumber(page), place.includesStopped());
    return pages
        .list("staff/suppliers", place, suppliers, suppliers.items(), noticeOf(saved, code))
        .addObject(
            "hasStopped", suppliers.total() == 0 && catalog.listSuppliers(1, true).total() > 0);
  }

  /** 消した仕入先の番号は、見ても分からないため示さない。 */
  private @Nullable String noticeOf(@Nullable String saved, @Nullable String code) {
    if (code == null) {
      return null;
    }
    var supplier = catalog.findSupplier(code);
    return supplier.isEmpty() && BasicInfoPages.DELETED.equals(saved)
        ? "仕入先を削除しました。"
        : BasicInfoPages.noticeOf(saved, supplier.map(one -> "仕入先 " + one.name()));
  }

  // ---- 登録 ----

  @Screen
  @GetMapping(LIST + "/new")
  ModelAndView openNew(@RequestParam(required = false) @Nullable String stopped) {
    var place = ListPlace.of(LIST, stopped);
    return newForm(200, place, catalog.newSupplierId(), SupplierForm.EMPTY, FormErrors.NONE);
  }

  /** フォームが持つ番号で、同じ登録が 2 回届いたことを見分ける（BR2.8）。 */
  @PostMapping(LIST + "/new")
  ModelAndView register(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(required = false) @Nullable String stopped,
      @RequestParam(defaultValue = "") String supplierId,
      @ModelAttribute("form") SupplierForm form,
      HttpServletRequest request) {
    var place = ListPlace.of(LIST, stopped);
    var result = catalog.registerSupplier(identity.actor(), supplierId, form.toInput());
    if (!result.isDone()) {
      RequestFacts.refuse(request, result.refusal().reason());
      return newForm(422, place, supplierId, form, new FormErrors(result.refusal().fieldErrors()));
    }
    return BasicInfoPages.afterRegister(
        place, catalog.pageOfSupplier(supplierId, place.includesStopped()), supplierId);
  }

  // ---- 変更 ----

  @Screen
  @GetMapping(EDIT)
  ModelAndView openEdit(
      @PathVariable String supplierId, @RequestParam(required = false) @Nullable String stopped) {
    var supplier =
        catalog
            .findSupplier(supplierId)
            .orElseThrow(() -> new FailureException(Failure.SUPPLIER_NOT_FOUND));
    var place = ListPlace.of(LIST, stopped);
    var status =
        statusPart(place, supplierId, supplier.version(), supplier.isActive(), supplier.isUsed());
    return editForm(200, status, SupplierForm.of(supplier), FormErrors.NONE);
  }

  @PostMapping(EDIT)
  ModelAndView change(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String supplierId,
      @RequestParam(required = false) @Nullable String stopped,
      @RequestParam(defaultValue = "") String version,
      @ModelAttribute("form") SupplierForm form,
      HttpServletRequest request) {
    var place = ListPlace.of(LIST, stopped);
    var readVersion = BasicInfoPages.readVersion(version);
    var result = catalog.changeSupplier(identity.actor(), supplierId, readVersion, form.toInput());
    if (result.isDone()) {
      return BasicInfoPages.afterChange(
          place,
          catalog.pageOfSupplier(supplierId, place.includesStopped()),
          result.value().isChanged(),
          supplierId);
    }
    var refusal = result.refusal();
    if (refusal.reason().equals(Refusal.INVALID_INPUT)) {
      RequestFacts.refuse(request, refusal.reason());
      var isUsed = catalog.findSupplier(supplierId).map(SupplierRecord::isUsed).orElse(true);
      var status =
          statusPart(place, supplierId, readVersion, BasicInfoPages.wasActive(request), isUsed);
      return editForm(422, status, form, new FormErrors(refusal.fieldErrors()));
    }
    var conflict = BasicInfoPages.conflictIn(request, refusal, Failure.SUPPLIER_NOT_FOUND);
    return conflict(request, place, form, conflict);
  }

  private static StatusPart statusPart(
      ListPlace place, String supplierId, int version, boolean isActive, boolean isUsed) {
    return new StatusPart(
        CatalogSection.SUPPLIER.pathOf(supplierId), version, isActive, isUsed, place);
  }

  private ModelAndView conflict(
      HttpServletRequest request, ListPlace place, SupplierForm form, Conflict conflict) {
    var current = (SupplierRecord) conflict.currentValue();
    var own = form.toInput();
    return pages.conflict(
        EDIT_HEADING,
        request.getServletPath() + place.keep(),
        conflict,
        List.of(
            new Difference("name", "名称", current.name(), own.name()),
            new Difference("contact", "連絡先", current.contact(), own.contact()),
            BasicInfoPages.statusDifference(request, current)));
  }

  // ---- フォーム ----

  private static ModelAndView newForm(
      int status, ListPlace place, String supplierId, SupplierForm form, FormErrors errors) {
    return form(
        status, "仕入先を追加する", place, "supplierId", supplierId, Optional.empty(), form, errors);
  }

  private static ModelAndView editForm(
      int status, StatusPart part, SupplierForm form, FormErrors errors) {
    var version = String.valueOf(part.version());
    return form(
        status, EDIT_HEADING, part.place(), "version", version, Optional.of(part), form, errors);
  }

  /**
   * 登録と変更に共通のフォーム。
   *
   * @param keyName 見えない値の名前。登録では仕入先の番号、変更では読んだときの版
   * @param part 変更のときだけ出す、停止などの欄
   */
  private static ModelAndView form(
      int status,
      String heading,
      ListPlace place,
      String keyName,
      String keyValue,
      Optional<StatusPart> part,
      SupplierForm form,
      FormErrors errors) {
    var model = new HashMap<String, Object>();
    model.put("heading", heading);
    model.put("place", place);
    model.put("keyName", keyName);
    model.put("keyValue", keyValue);
    model.put("status", part.orElse(null));
    model.put("form", form);
    model.put("errors", errors);
    return Pages.show("staff/supplier-form", status, model);
  }
}
