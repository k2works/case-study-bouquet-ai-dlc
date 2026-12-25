package com.example.bouquet.staffui;

import com.example.bouquet.catalogremoval.application.CatalogRemoval;
import com.example.bouquet.catalogremoval.application.RemovalOutcome;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.InputText;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.application.Session;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** S6 花束の登録、変更、削除と、写真の扱い（W22 から W25）。 */
@Controller
class BouquetsController {

  private static final String REGISTER = "registerBouquet";
  private static final String UPDATE = "updateBouquet";
  private static final String REMOVE = "removeBouquet";

  /** 花束が消されていたときの文（BR22.2）。 */
  private static final String GONE = "この花束は、ほかの人が消しました。一覧から選び直してください";

  private final ProductCatalog catalog;
  private final CatalogRemoval removal;
  private final PendingPhotos pendingPhotos;
  private final SaveProblems problems;
  private final OperationLog operationLog;

  BouquetsController(
      ProductCatalog catalog,
      CatalogRemoval removal,
      PendingPhotos pendingPhotos,
      SaveProblems problems,
      OperationLog operationLog) {
    this.catalog = catalog;
    this.removal = removal;
    this.pendingPhotos = pendingPhotos;
    this.problems = problems;
    this.operationLog = operationLog;
  }

  @GetMapping(StaffAddresses.BOUQUETS)
  ModelAndView showBouquets(
      @RequestParam(required = false) String add,
      @RequestParam(required = false) String saved,
      @RequestParam(required = false) String edit) {
    if (edit != null) {
      return catalog
          .getBouquet(edit)
          .map(bouquet -> form(BouquetForm.of(bouquet), bouquet.photo(), Optional.empty()))
          .orElseGet(this::gone);
    }
    ModelAndView screen =
        add == null ? list() : form(BouquetForm.empty(), Optional.empty(), Optional.empty());
    return screen.addObject("saved", saved != null);
  }

  @PostMapping(StaffAddresses.BOUQUETS)
  ModelAndView saveBouquet(
      @RequestParam MultiValueMap<String, String> sent,
      @RequestAttribute(StaffScreenAdvice.SESSION) Session session,
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now) {
    BouquetForm form = BouquetForm.of(sent);
    String operation = form.isNew() ? REGISTER : UPDATE;
    Optional<PendingPhotos.Held> held =
        form.replacesPhoto()
            ? pendingPhotos.find(session.sessionId(), form.pendingPhotoId(), now)
            : Optional.empty();
    CatalogSaveResult<BouquetView> result;
    try {
      result =
          form.isNew()
              ? catalog.registerBouquet(form.toInput(held))
              : catalog.updateBouquet(form.bouquetId(), form.toInput(held), form.version(), now);
    } catch (RuntimeException fault) {
      return problems.fault(form(form, currentPhoto(form), held), operation, fault);
    }
    return switch (result) {
      case CatalogSaveResult.Saved<BouquetView> saved -> {
        pendingPhotos.drop(session.sessionId());
        operationLog.doneForBouquet(
            operation, saved.item().bouquetId(), saved.item().photo().isPresent());
        yield SeeOther.to(StaffAddresses.BOUQUETS + "?saved");
      }
      case CatalogSaveResult.InvalidInput<BouquetView> invalid -> invalid(form, held, invalid);
      case CatalogSaveResult.Conflict<BouquetView> conflict -> {
        operationLog.conflictForBouquet(operation, form.bouquetId());
        yield conflict(form, held, conflict.current());
      }
      case CatalogSaveResult.NotFound<BouquetView> _ -> gone();
      default -> problems.busy(form(form, currentPhoto(form), held), operation, result);
    };
  }

  /** 「この花束を消す」。消せるかだけを確かめ、消せるときだけ確認の窓を開く（BR21.3）。 */
  @PostMapping(StaffAddresses.BOUQUETS_REMOVE_CHECK)
  ModelAndView checkRemoval(
      @RequestParam MultiValueMap<String, String> sent,
      @RequestAttribute(StaffScreenAdvice.SESSION) Session session,
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now) {
    BouquetForm form = BouquetForm.of(sent);
    return removing(
        form, held(form, session, now), () -> removal.checkBouquetRemoval(form.bouquetId()));
  }

  /** 確認の窓の「はい、消す」。消す操作が、もう一度確かめてから消す。写真も一緒に消える（BR21.6）。 */
  @PostMapping(StaffAddresses.BOUQUETS_REMOVE)
  ModelAndView remove(
      @RequestParam MultiValueMap<String, String> sent,
      @RequestAttribute(StaffScreenAdvice.SESSION) Session session,
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now) {
    BouquetForm form = BouquetForm.of(sent);
    return removing(form, held(form, session, now), () -> removal.removeBouquet(form.bouquetId()));
  }

  private ModelAndView removing(
      BouquetForm form, Optional<PendingPhotos.Held> held, Supplier<RemovalOutcome> operation) {
    Optional<BouquetView> current = catalog.getBouquet(form.bouquetId());
    Optional<BouquetView.Photo> photo = current.flatMap(BouquetView::photo);
    RemovalOutcome outcome;
    try {
      outcome = operation.get();
    } catch (RuntimeException fault) {
      return problems.fault(form(form, photo, held), REMOVE, fault, "消せませんでした。もう一度お試しください");
    }
    String name = current.map(BouquetView::name).orElse("");
    return switch (outcome) {
      case RemovalOutcome.Removable _ -> form(form, photo, held).addObject("confirmsRemoval", name);
      case RemovalOutcome.Removed _ -> {
        operationLog.doneForBouquet(REMOVE, form.bouquetId(), photo.isPresent());
        yield list().addObject("removed", name);
      }
      case RemovalOutcome.BouquetInUse _ ->
          form(form, photo, held).addObject("blocked", name + "は、受注があるため消せません。商品一覧に「出さない」にできます");
      default -> gone();
    };
  }

  private ModelAndView invalid(
      BouquetForm form,
      Optional<PendingPhotos.Held> held,
      CatalogSaveResult.InvalidInput<BouquetView> invalid) {
    Map<String, String> names = materialNames();
    String fileName = held.map(found -> found.content().fileName()).orElse(PhotoNames.UNNAMED);
    Map<String, String> errors =
        CatalogMessages.bouquet(
            invalid.errors(),
            InputText.strip(form.name()),
            row -> names.getOrDefault(form.recipe().get(row).materialId(), ""),
            fileName);
    return form(form, currentPhoto(form), held, Optional.ofNullable(errors.get("photo")))
        .addObject("errors", errors);
  }

  private ModelAndView conflict(
      BouquetForm form, Optional<PendingPhotos.Held> held, BouquetView current) {
    Map<String, String> names = materialNames();
    ModelAndView screen =
        form(form.conflicted(current.version()), current.photo(), held)
            .addObject("changedAt", current.changedAt().map(DateTexts::time).orElse(null))
            .addObject("current", Row.of(current, names).lines());
    screen.setStatus(HttpStatus.CONFLICT);
    return screen;
  }

  private Optional<PendingPhotos.Held> held(BouquetForm form, Session session, OffsetDateTime now) {
    return form.replacesPhoto()
        ? pendingPhotos.find(session.sessionId(), form.pendingPhotoId(), now)
        : Optional.empty();
  }

  private Optional<BouquetView.Photo> currentPhoto(BouquetForm form) {
    return form.isNew()
        ? Optional.empty()
        : catalog.getBouquet(form.bouquetId()).flatMap(BouquetView::photo);
  }

  private Map<String, String> materialNames() {
    return catalog.listMaterials().stream()
        .collect(Collectors.toMap(MaterialView::materialId, MaterialView::name));
  }

  private ModelAndView list() {
    List<MaterialView> materials = catalog.listMaterials();
    Map<String, String> names =
        materials.stream().collect(Collectors.toMap(MaterialView::materialId, MaterialView::name));
    return new ModelAndView("staffui/bouquets")
        .addObject("materials", materials)
        .addObject("materialNames", names)
        .addObject(
            "bouquets",
            catalog.listBouquets().stream().map(bouquet -> Row.of(bouquet, names)).toList());
  }

  private ModelAndView gone() {
    return list().addObject("gone", GONE);
  }

  private ModelAndView form(
      BouquetForm form, Optional<BouquetView.Photo> photo, Optional<PendingPhotos.Held> held) {
    return form(form, photo, held, Optional.empty());
  }

  private ModelAndView form(
      BouquetForm form,
      Optional<BouquetView.Photo> photo,
      Optional<PendingPhotos.Held> held,
      Optional<String> photoError) {
    // 預かりがない取り替えは、番号を残さない。保存すると、また預かりの文になる（BR20.5）
    PhotoPane pane = PhotoPane.of(form.photoChange(), form.bouquetId(), photo, held, photoError);
    return list()
        .addObject("form", form)
        .addObject("photo", pane)
        .addObject("emptyLine", BouquetForm.EMPTY_LINE);
  }

  /**
   * 一覧の 1 行。
   *
   * @param bouquetId 花束の番号
   * @param name 花束名
   * @param price 価格
   * @param recipe 構成を文にしたもの
   * @param listed 商品一覧に出すか
   */
  record Row(String bouquetId, String name, int price, String recipe, boolean listed) {

    private static Row of(BouquetView bouquet, Map<String, String> names) {
      String recipe =
          bouquet.recipe().stream()
              .map(line -> names.get(line.materialId()) + " " + line.quantity() + " 本")
              .collect(Collectors.joining("、"));
      return new Row(
          bouquet.bouquetId(), bouquet.name(), bouquet.price(), recipe, bouquet.listed());
    }

    /** 先の変更の知らせに並べる、今の内容。 */
    List<String> lines() {
      return List.of(
          "花束名：" + name,
          "価格：" + String.format(Locale.ROOT, "%,d", price) + " 円",
          "構成：" + recipe,
          "商品一覧：" + (listed ? "出す" : "出さない"));
    }
  }
}
