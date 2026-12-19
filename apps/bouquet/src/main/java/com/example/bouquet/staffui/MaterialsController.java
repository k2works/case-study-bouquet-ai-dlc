package com.example.bouquet.staffui;

import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.MalformedInput;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** S5 花材の一覧と登録（W3）。 */
@Controller
class MaterialsController {

  private static final String OPERATION = "registerMaterial";

  private static final Map<String, String> MESSAGES =
      Map.of("name", "花材名を入力してください", "shelfLifeDays", "品質維持日数は 1 以上の整数で入力してください");

  private final ProductCatalog catalog;
  private final SaveProblems problems;
  private final OperationLog operationLog;

  MaterialsController(ProductCatalog catalog, SaveProblems problems, OperationLog operationLog) {
    this.catalog = catalog;
    this.problems = problems;
    this.operationLog = operationLog;
  }

  @GetMapping(StaffAddresses.MATERIALS)
  ModelAndView showMaterials(
      @RequestParam(required = false) String add, @RequestParam(required = false) String saved) {
    ModelAndView screen = add == null ? list() : form(new Form("", ""));
    return screen.addObject("saved", saved != null);
  }

  @PostMapping(StaffAddresses.MATERIALS)
  ModelAndView registerMaterial(
      @RequestParam(defaultValue = "") String name,
      @RequestParam(defaultValue = "") String shelfLifeDays) {
    Form form = new Form(name, shelfLifeDays);
    CatalogSaveResult<MaterialView> result;
    try {
      result = catalog.registerMaterial(name, shelfLifeDays);
    } catch (MalformedInput malformed) {
      return problems.malformed(form(form), OPERATION, malformed);
    } catch (RuntimeException fault) {
      return problems.fault(form(form), OPERATION, fault);
    }
    return switch (result) {
      case CatalogSaveResult.Saved<MaterialView> saved -> {
        operationLog.done(OPERATION, saved.item().materialId());
        yield SeeOther.to(StaffAddresses.MATERIALS + "?saved");
      }
      case CatalogSaveResult.InvalidInput<MaterialView> invalid ->
          form(form).addObject("errors", messages(invalid.errors()));
    };
  }

  private ModelAndView list() {
    return new ModelAndView("staffui/materials").addObject("materials", catalog.listMaterials());
  }

  private ModelAndView form(Form form) {
    return list().addObject("form", form);
  }

  private static Map<String, String> messages(List<FieldError> errors) {
    Map<String, String> messages = new LinkedHashMap<>();
    errors.forEach(error -> messages.put(error.field(), MESSAGES.get(error.field())));
    return messages;
  }

  /** 入力の枠に入っている文字。 */
  record Form(String name, String shelfLifeDays) {}
}
