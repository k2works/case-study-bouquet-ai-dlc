package bouquet.staffweb;

import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;

import bouquet.accounts.StaffIdentity;
import bouquet.catalog.Catalog;
import bouquet.catalog.DuplicateCode;
import bouquet.catalog.Item;
import bouquet.catalog.ProductInput;
import bouquet.catalog.ProductPhotos;
import bouquet.catalog.ProductRecord;
import bouquet.catalog.RecipeLine;
import bouquet.shared.Conflict;
import bouquet.shared.InputNormalizer;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.staffweb.BasicInfoPages.Difference;
import bouquet.staffweb.BasicInfoPages.StatusPart;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 基本情報（S8）の商品。 */
@Controller
class ProductController {
  private static final String LIST = "/basic-info/products";
  private static final String EDIT = LIST + "/{productCode}/edit";
  private static final String EDIT_HEADING = "商品を直す";

  /** 構成の行を足すか外す、送信ボタンの名前。JavaScript がなくても使える。 */
  private static final String ACTION = "action";

  private static final String ADD_LINE = "add-line";
  private static final String REMOVE_LINE = "remove-line-";

  private final Catalog catalog;
  private final BasicInfoPages pages;

  ProductController(Catalog catalog, BasicInfoPages pages) {
    this.catalog = catalog;
    this.pages = pages;
  }

  /**
   * 一覧の 1 行。
   *
   * @param photo 写真の番号。なければ null
   * @param stopped 注文できない理由。停止中の単品を使っていなければ null（BR8.5）
   */
  public record Row(
      String productCode,
      String name,
      String price,
      String recipe,
      @Nullable String photo,
      boolean isActive,
      @Nullable String stopped) {}

  /** 初めに開く画面。 */
  @GetMapping("/")
  ModelAndView home() {
    return Pages.redirect(ReturnPath.HOME);
  }

  @Screen
  @GetMapping(LIST)
  ModelAndView list(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "1") String page,
      @RequestParam(required = false) @Nullable String stopped,
      @RequestParam(required = false) @Nullable String saved,
      @RequestParam(required = false) @Nullable String code) {
    var place = ListPlace.of(LIST, stopped);
    var products = catalog.listProducts(BasicInfoPages.pageNumber(page), place.includesStopped());
    var items = itemsIn(products.items().stream().flatMap(product -> product.recipe().stream()));
    var rows = products.items().stream().map(product -> rowOf(product, items)).toList();
    return pages
        .list("staff/products", place, products, rows, noticeOf(identity, saved, code))
        .addObject(
            "hasStopped", products.total() == 0 && catalog.listProducts(1, true).total() > 0);
  }

  private static Row rowOf(ProductRecord product, Map<String, Item> items) {
    var stoppedItems = stoppedItemsText(product.recipe(), items);
    return new Row(
        product.productCode(),
        product.name(),
        JapaneseText.money(product.priceIncludingTax()),
        recipeText(product.recipe(), items),
        product.photo(),
        product.isActive(),
        stoppedItems.isEmpty() ? null : stoppedItems + "注文できません。");
  }

  private @Nullable String noticeOf(
      StaffIdentity identity, @Nullable String saved, @Nullable String code) {
    if (BasicInfoPages.LEFT_ADMIN.equals(saved)) {
      return identity.actor().isAdmin() ? null : "管理者から外れました。";
    }
    var product = Optional.ofNullable(code).flatMap(catalog::findProduct);
    var notice = BasicInfoPages.noticeOf(saved, "商品", code, product.isPresent());
    if (notice == null || product.isEmpty() || !BasicInfoPages.RESUMED.equals(saved)) {
      return notice;
    }
    var recipe = product.get().recipe();
    var stoppedItems = stoppedItemsText(recipe, itemsIn(recipe.stream()));
    return stoppedItems.isEmpty() ? notice : notice + stoppedItems + "まだ注文できません。";
  }

  private Map<String, Item> itemsIn(Stream<RecipeLine> lines) {
    Collection<String> codes = lines.map(RecipeLine::itemCode).collect(toSet());
    return catalog.getItems(codes).stream().collect(toMap(Item::itemCode, Function.identity()));
  }

  /** バラ 赤 4本、カスミソウ 2本 */
  private static String recipeText(List<RecipeLine> recipe, Map<String, Item> items) {
    return recipe.stream()
        .map(line -> {
          var item = items.get(line.itemCode());
          return (item == null ? line.itemCode() : item.name()) + " " + line.quantity() + "本";
        })
        .collect(joining("、"));
  }

  /** 使っている停止中の単品を、単品コードの順にすべて並べた文の初め。なければ空。 */
  private static String stoppedItemsText(List<RecipeLine> recipe, Map<String, Item> items) {
    var codes =
        recipe.stream()
            .map(line -> items.get(line.itemCode()))
            .filter(item -> item != null && !item.isActive())
            .map(Item::itemCode)
            .sorted()
            .collect(joining("、"));
    return codes.isEmpty() ? "" : "停止中の単品 " + codes + " を使うため、";
  }

  // ---- 登録 ----

  @Screen
  @GetMapping(LIST + "/new")
  ModelAndView openNew(@RequestParam(required = false) @Nullable String stopped) {
    var place = ListPlace.of(LIST, stopped);
    return newForm(200, place, ProductForm.EMPTY, FormErrors.NONE, false);
  }

  @PostMapping(LIST + "/new")
  ModelAndView register(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam MultiValueMap<String, String> values,
      HttpServletRequest request) {
    var place = ListPlace.of(LIST, values.getFirst("stopped"));
    var form = ProductForm.read(values);
    var photo = Uploads.readPhoto(request);
    var changedLines = changeLines(form, values.getFirst(ACTION));
    if (changedLines.isPresent()) {
      return newForm(200, place, changedLines.get(), FormErrors.NONE, photo != null);
    }
    var code = InputNormalizer.code(form.productCode());
    var result = catalog.registerProduct(identity.actor(), code, form.toInput(photo));
    if (result.isDone()) {
      return BasicInfoPages.afterRegister(
          place, catalog.pageOfProduct(code, place.includesStopped()), code);
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    if (refusal.details() instanceof DuplicateCode used) {
      var message = "この商品コードは使われています: " + used.code() + " " + used.name();
      return newForm(409, place, form, FormErrors.of("productCode", message), photo != null);
    }
    return newForm(statusOf(refusal), place, form, errorsOf(refusal), photo != null);
  }

  // ---- 変更 ----

  @Screen
  @GetMapping(EDIT)
  ModelAndView openEdit(
      @PathVariable String productCode, @RequestParam(required = false) @Nullable String stopped) {
    var product =
        catalog
            .findProduct(productCode)
            .orElseThrow(() -> new FailureException(Failure.PRODUCT_NOT_FOUND));
    var status =
        new StatusPart(
            CatalogSection.PRODUCT.pathOf(productCode),
            product.version(),
            product.isActive(),
            product.isUsed(),
            ListPlace.of(LIST, stopped));
    return editForm(200, productCode, status, ProductForm.of(product), FormErrors.NONE, false);
  }

  @PostMapping(EDIT)
  ModelAndView change(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String productCode,
      @RequestParam MultiValueMap<String, String> values,
      HttpServletRequest request) {
    var place = ListPlace.of(LIST, values.getFirst("stopped"));
    var form = ProductForm.read(values);
    var photo = Uploads.readPhoto(request);
    var readVersion = BasicInfoPages.readVersion(values.getFirst("version"));
    var changedLines = changeLines(form, values.getFirst(ACTION));
    if (changedLines.isPresent()) {
      var status = readStatusPart(request, productCode, readVersion, place);
      return editForm(200, productCode, status, changedLines.get(), FormErrors.NONE, photo != null);
    }
    var input = form.toInput(photo);
    var result = catalog.changeProduct(identity.actor(), productCode, readVersion, input);
    if (result.isDone()) {
      return BasicInfoPages.afterChange(
          place,
          catalog.pageOfProduct(productCode, place.includesStopped()),
          result.value().isChanged(),
          productCode);
    }
    var refusal = result.refusal();
    if (refusal.reason().equals(Refusal.INVALID_INPUT)
        || refusal.reason().equals(ProductPhotos.NOT_SAVED)) {
      RequestFacts.refuse(request, refusal.reason());
      var status = readStatusPart(request, productCode, readVersion, place);
      return editForm(
          statusOf(refusal), productCode, status, form, errorsOf(refusal), photo != null);
    }
    return conflict(
            request,
            place,
            form,
            input,
            BasicInfoPages.conflictIn(request, refusal, Failure.PRODUCT_NOT_FOUND))
        .addObject("hasLostPhoto", photo != null);
  }

  /** 同じ画面をもう一度示すときの、停止などの欄。初めに開いたときの版と状態のままとする。 */
  private StatusPart readStatusPart(
      HttpServletRequest request, String productCode, int readVersion, ListPlace place) {
    return new StatusPart(
        CatalogSection.PRODUCT.pathOf(productCode),
        readVersion,
        BasicInfoPages.wasActive(request),
        catalog.findProduct(productCode).map(ProductRecord::isUsed).orElse(true),
        place);
  }

  /** 写真を置けないのは、仕組みの側の失敗である（NFR9.6）。ほかの入力は残す。 */
  private static int statusOf(Refusal refusal) {
    return refusal.reason().equals(ProductPhotos.NOT_SAVED) ? 503 : 422;
  }

  private static FormErrors errorsOf(Refusal refusal) {
    return refusal.reason().equals(ProductPhotos.NOT_SAVED)
        ? FormErrors.of(Uploads.PHOTO, "写真を保存できませんでした。ほかの入力は残っています。もう一度選んでください。")
        : new FormErrors(refusal.fieldErrors());
  }

  private ModelAndView conflict(
      HttpServletRequest request,
      ListPlace place,
      ProductForm form,
      ProductInput own,
      Conflict conflict) {
    var current = (ProductRecord) conflict.currentValue();
    var ownRecipe =
        own.recipe().stream()
            .map(line -> new RecipeLine(line.itemCode(), Objects.requireNonNull(line.quantity())))
            .toList();
    var names = itemsIn(Stream.concat(current.recipe().stream(), ownRecipe.stream()));
    return pages.conflict(
        EDIT_HEADING,
        request.getServletPath() + place.keep(),
        conflict,
        List.of(
            new Difference("name", "名称", current.name(), own.name()),
            new Difference("description", "説明", current.description(), own.description()),
            new Difference(
                "priceIncludingTax",
                "税込価格",
                JapaneseText.money(current.priceIncludingTax()),
                JapaneseText.money(Objects.requireNonNull(own.priceIncludingTax()))),
            new Difference(
                "recipe", "構成", recipeText(current.recipe(), names), recipeText(ownRecipe, names)),
            photoDifference(current, form, own),
            new Difference(
                "photoDescription",
                "写真の説明",
                Objects.requireNonNullElse(current.photoDescription(), ""),
                own.photo().description()),
            BasicInfoPages.statusDifference(request, current)));
  }

  /** 写真は、あるかないかと、同じ写真かだけを文字で示す。 */
  private static Difference photoDifference(
      ProductRecord current, ProductForm form, ProductInput own) {
    var currentId = Objects.requireNonNullElse(current.photo(), "");
    var readId = own.photo().isRemoved() ? "" : form.photo().readId();
    var isSame = own.photo().file() == null && currentId.equals(readId);
    var hasOwn = own.photo().file() != null || !readId.isEmpty();
    String ownText;
    if (!hasOwn) {
      ownText = "写真なし";
    } else {
      ownText = isSame || currentId.isEmpty() ? "写真あり" : "別の写真";
    }
    return new Difference("photo", "写真", currentId.isEmpty() ? "写真なし" : "写真あり", ownText);
  }

  // ---- フォーム ----

  /** 構成の行を足すか外すボタンが押されたなら、そのとおりにしたフォーム。保存なら空。 */
  private static Optional<ProductForm> changeLines(ProductForm form, @Nullable String action) {
    if (ADD_LINE.equals(action)) {
      return Optional.of(form.withNewLine());
    }
    if (action != null && action.startsWith(REMOVE_LINE)) {
      var index = InputNormalizer.integer(action.substring(REMOVE_LINE.length()));
      return Optional.of(index == null ? form : form.withoutLine(index));
    }
    return Optional.empty();
  }

  private ModelAndView newForm(
      int status, ListPlace place, ProductForm form, FormErrors errors, boolean hasLostPhoto) {
    var code = form.productCode();
    return form(status, "商品を追加する", code, place, Optional.empty(), form, errors, hasLostPhoto);
  }

  private ModelAndView editForm(
      int status,
      String productCode,
      StatusPart part,
      ProductForm form,
      FormErrors errors,
      boolean hasLostPhoto) {
    return form(
        status,
        EDIT_HEADING,
        productCode,
        part.place(),
        Optional.of(part),
        form,
        errors,
        hasLostPhoto);
  }

  /**
   * 登録と変更に共通のフォーム。単品は、停止していないものと、今使っているものから選ぶ（BR8.6）。
   *
   * @param part 空なら登録、値があれば変更のフォームにする
   * @param hasLostPhoto 選んだ写真が残らないため、選び直しを頼むか
   */
  private ModelAndView form(
      int status,
      String heading,
      String productCode,
      ListPlace place,
      Optional<StatusPart> part,
      ProductForm form,
      FormErrors errors,
      boolean hasLostPhoto) {
    var used = form.lines().stream().map(ProductForm.Line::itemCode).collect(toSet());
    var items =
        catalog.getItems(null).stream()
            .filter(item -> item.isActive() || used.contains(item.itemCode()))
            .toList();
    var model = new HashMap<String, Object>();
    model.put("heading", heading);
    model.put("productCode", productCode);
    model.put("place", place);
    model.put("status", part.orElse(null));
    model.put("form", form);
    model.put("errors", errors);
    model.put("hasLostPhoto", hasLostPhoto);
    model.put("items", items);
    return Pages.show("staff/product-form", status, model);
  }
}
