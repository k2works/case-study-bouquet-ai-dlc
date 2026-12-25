package com.example.bouquet.staffui;

import com.example.bouquet.catalogremoval.application.CatalogRemoval;
import com.example.bouquet.catalogremoval.application.RemovalOutcome;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.InputText;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** S5 花材の登録、変更、削除（W21、W24、W25）。 */
@Controller
class MaterialsController {

  private static final String REGISTER = "registerMaterial";
  private static final String UPDATE = "updateMaterial";
  private static final String REMOVE = "removeMaterial";

  /** 花材が消されていたときの文（BR22.2）。 */
  private static final String GONE = "この花材は、ほかの人が消しました。一覧から選び直してください";

  private final ProductCatalog catalog;
  private final CatalogRemoval removal;
  private final SaveProblems problems;
  private final OperationLog operationLog;

  MaterialsController(
      ProductCatalog catalog,
      CatalogRemoval removal,
      SaveProblems problems,
      OperationLog operationLog) {
    this.catalog = catalog;
    this.removal = removal;
    this.problems = problems;
    this.operationLog = operationLog;
  }

  @GetMapping(StaffAddresses.MATERIALS)
  ModelAndView showMaterials(
      @RequestParam(required = false) String add,
      @RequestParam(required = false) String saved,
      @RequestParam(required = false) String edit) {
    if (edit != null) {
      return find(edit).map(material -> form(Form.of(material))).orElseGet(this::gone);
    }
    ModelAndView screen = add == null ? list() : form(Form.EMPTY);
    return screen.addObject("saved", saved != null);
  }

  @PostMapping(StaffAddresses.MATERIALS)
  ModelAndView saveMaterial(
      @RequestParam MultiValueMap<String, String> sent,
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now) {
    Form form = Form.of(sent);
    String operation = form.isNew() ? REGISTER : UPDATE;
    CatalogSaveResult<MaterialView> result;
    try {
      result =
          form.isNew()
              ? catalog.registerMaterial(form.name(), form.shelfLifeDays())
              : catalog.updateMaterial(
                  form.materialId(), form.name(), form.shelfLifeDays(), form.version(), now);
    } catch (RuntimeException fault) {
      return problems.fault(form(form), operation, fault);
    }
    return switch (result) {
      case CatalogSaveResult.Saved<MaterialView> saved -> {
        operationLog.done(operation, saved.item().materialId());
        yield SeeOther.to(StaffAddresses.MATERIALS + "?saved");
      }
      case CatalogSaveResult.InvalidInput<MaterialView> invalid ->
          form(form)
              .addObject(
                  "errors",
                  CatalogMessages.material(invalid.errors(), InputText.strip(form.name())));
      case CatalogSaveResult.Conflict<MaterialView> conflict -> {
        operationLog.conflict(operation, form.materialId());
        yield conflict(form, conflict.current());
      }
      case CatalogSaveResult.NotFound<MaterialView> _ -> gone();
      default -> problems.busy(form(form), operation, result);
    };
  }

  /** 「この花材を消す」。消せるかだけを確かめ、消せるときだけ確認の窓を開く（BR21.3）。 */
  @PostMapping(StaffAddresses.MATERIALS_REMOVE_CHECK)
  ModelAndView checkRemoval(@RequestParam MultiValueMap<String, String> sent) {
    Form form = Form.of(sent);
    return removing(form, () -> removal.checkMaterialRemoval(form.materialId()));
  }

  /** 確認の窓の「はい、消す」。消す操作が、もう一度確かめてから消す（BR21.3）。 */
  @PostMapping(StaffAddresses.MATERIALS_REMOVE)
  ModelAndView remove(@RequestParam MultiValueMap<String, String> sent) {
    Form form = Form.of(sent);
    return removing(form, () -> removal.removeMaterial(form.materialId()));
  }

  private ModelAndView removing(Form form, Supplier<RemovalOutcome> operation) {
    Optional<MaterialView> current = find(form.materialId());
    RemovalOutcome outcome;
    try {
      outcome = operation.get();
    } catch (RuntimeException fault) {
      return problems.fault(form(form), REMOVE, fault, "消せませんでした。もう一度お試しください");
    }
    String name = current.map(MaterialView::name).orElse("");
    return switch (outcome) {
      case RemovalOutcome.Removable _ -> form(form).addObject("confirmsRemoval", name);
      case RemovalOutcome.Removed _ -> {
        operationLog.done(REMOVE, form.materialId());
        yield list().addObject("removed", name);
      }
      case RemovalOutcome.MaterialInUse inUse ->
          form(form).addObject("blocked", name + "は消せません").addObject("uses", uses(inUse));
      default -> gone();
    };
  }

  private ModelAndView conflict(Form form, MaterialView current) {
    ModelAndView screen =
        form(form.conflicted(current.version()))
            .addObject("changedAt", current.changedAt().map(DateTexts::time).orElse(null))
            .addObject(
                "current",
                List.of("花材名：" + current.name(), "品質維持日数：" + current.shelfLifeDays() + " 日"));
    screen.setStatus(HttpStatus.CONFLICT);
    return screen;
  }

  /** 消せない理由。0 のものと、ないものは示さない（BR22.1）。 */
  private static List<String> uses(RemovalOutcome.MaterialInUse inUse) {
    List<String> uses = new ArrayList<>();
    if (!inUse.bouquetNames().isEmpty()) {
      uses.add("使っている花束：" + String.join("、", inUse.bouquetNames()));
    }
    if (inUse.orderCount() > 0) {
      uses.add("受注：" + inUse.orderCount() + " 件");
    }
    if (inUse.remainingStock() > 0) {
      uses.add("在庫：" + inUse.remainingStock() + " 本");
    }
    if (inUse.remainingArrivals() > 0) {
      uses.add("入荷予定：" + inUse.remainingArrivals() + " 本");
    }
    return uses;
  }

  private Optional<MaterialView> find(String materialId) {
    return catalog.listMaterials().stream()
        .filter(material -> material.materialId().equals(materialId))
        .findFirst();
  }

  private ModelAndView list() {
    return new ModelAndView("staffui/materials").addObject("materials", catalog.listMaterials());
  }

  private ModelAndView gone() {
    return list().addObject("gone", GONE);
  }

  private ModelAndView form(Form form) {
    return list().addObject("form", form);
  }

  /**
   * 入力の枠に入っている文字。
   *
   * @param materialId 直す花材の番号。足すときは空
   * @param version 開いたときの版の番号
   * @param name 花材名
   * @param shelfLifeDays 品質維持日数
   * @param opened 開いたときの花材名と品質維持日数。保存していない入力を確かめるために使う（W26）
   * @param conflicted 先の変更を知らせている途中か
   */
  record Form(
      String materialId,
      String version,
      String name,
      String shelfLifeDays,
      List<String> opened,
      boolean conflicted) {

    static final Form EMPTY = new Form("", "", "", "", List.of("", ""), false);

    static Form of(MaterialView material) {
      String shelfLifeDays = String.valueOf(material.shelfLifeDays());
      return new Form(
          material.materialId(),
          String.valueOf(material.version()),
          material.name(),
          shelfLifeDays,
          List.of(material.name(), shelfLifeDays),
          false);
    }

    static Form of(MultiValueMap<String, String> sent) {
      return new Form(
          SentRows.last(sent, "materialId"),
          SentRows.last(sent, "version"),
          SentRows.last(sent, "name"),
          SentRows.last(sent, "shelfLifeDays"),
          List.of(SentRows.last(sent, "openedName"), SentRows.last(sent, "openedShelfLifeDays")),
          false);
    }

    public boolean isNew() {
      return materialId.isEmpty();
    }

    /** 先の変更を知らせる。保存し直すときは、示した今の内容の版の番号を使う（BR22.3）。 */
    Form conflicted(int currentVersion) {
      return new Form(
          materialId, String.valueOf(currentVersion), name, shelfLifeDays, opened, true);
    }
  }
}
