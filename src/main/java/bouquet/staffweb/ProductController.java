package bouquet.staffweb;

import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;

import bouquet.accounts.StaffIdentity;
import bouquet.catalog.Catalog;
import bouquet.catalog.DuplicateCode;
import bouquet.catalog.Item;
import bouquet.catalog.ProductInput;
import bouquet.catalog.ProductRecord;
import bouquet.catalog.RecipeLine;
import bouquet.shared.Conflict;
import bouquet.shared.InputNormalizer;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.staffweb.BasicInfoPages.Difference;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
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

  /** 一覧の 1 行。 */
  public record Row(String productCode, String name, String price, String recipe) {}

  /** 初めに開く画面。 */
  @GetMapping("/")
  ModelAndView home() {
    return Pages.redirect(ReturnPath.HOME);
  }

  @Screen
  @GetMapping(LIST)
  ModelAndView list(
      @RequestParam(defaultValue = "1") String page,
      @RequestParam(required = false) @Nullable String saved,
      @RequestParam(required = false) @Nullable String code) {
    var products = catalog.listProducts(BasicInfoPages.pageNumber(page));
    var names = itemNames(products.items().stream().flatMap(product -> product.recipe().stream()));
    var rows =
        products.items().stream()
            .map(product ->
                new Row(
                    product.productCode(),
                    product.name(),
                    JapaneseText.money(product.priceIncludingTax()),
                    recipeText(product.recipe(), names)))
            .toList();
    var target =
        Optional.ofNullable(code)
            .flatMap(catalog::findProduct)
            .map(product -> "商品 " + product.productCode());
    return pages.list("staff/products", products, rows, BasicInfoPages.noticeOf(saved, target));
  }

  private Map<String, String> itemNames(Stream<RecipeLine> lines) {
    Collection<String> codes = lines.map(RecipeLine::itemCode).collect(toSet());
    return catalog.getItems(codes).stream().collect(toMap(Item::itemCode, Item::name));
  }

  /** バラ 赤 4本、カスミソウ 2本 */
  private static String recipeText(List<RecipeLine> recipe, Map<String, String> names) {
    return recipe.stream()
        .map(line -> names.get(line.itemCode()) + " " + line.quantity() + "本")
        .collect(joining("、"));
  }

  // ---- 登録 ----

  @Screen
  @GetMapping(LIST + "/new")
  ModelAndView openNew() {
    return newForm(200, ProductForm.EMPTY, FormErrors.NONE);
  }

  @PostMapping(LIST + "/new")
  ModelAndView register(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam MultiValueMap<String, String> values,
      HttpServletRequest request) {
    var form = ProductForm.read(values);
    var changedLines = changeLines(form, values.getFirst(ACTION));
    if (changedLines.isPresent()) {
      return newForm(200, changedLines.get(), FormErrors.NONE);
    }
    var code = InputNormalizer.code(form.productCode());
    var result = catalog.registerProduct(identity.actor(), code, form.toInput());
    if (result.isDone()) {
      return BasicInfoPages.afterRegister(LIST, catalog.pageOfProduct(code), code);
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    if (refusal.details() instanceof DuplicateCode used) {
      var message = "この商品コードは使われています: " + used.code() + " " + used.name();
      return newForm(409, form, FormErrors.of("productCode", message));
    }
    return newForm(422, form, new FormErrors(refusal.fieldErrors()));
  }

  // ---- 変更 ----

  @Screen
  @GetMapping(EDIT)
  ModelAndView openEdit(@PathVariable String productCode) {
    var product =
        catalog
            .findProduct(productCode)
            .orElseThrow(() -> new FailureException(Failure.PRODUCT_NOT_FOUND));
    return editForm(200, productCode, product.version(), ProductForm.of(product), FormErrors.NONE);
  }

  @PostMapping(EDIT)
  ModelAndView change(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String productCode,
      @RequestParam MultiValueMap<String, String> values,
      HttpServletRequest request) {
    var form = ProductForm.read(values);
    var readVersion =
        BasicInfoPages.readVersion(Objects.requireNonNullElse(values.getFirst("version"), ""));
    var changedLines = changeLines(form, values.getFirst(ACTION));
    if (changedLines.isPresent()) {
      return editForm(200, productCode, readVersion, changedLines.get(), FormErrors.NONE);
    }
    var result = catalog.changeProduct(identity.actor(), productCode, readVersion, form.toInput());
    if (result.isDone()) {
      return BasicInfoPages.afterChange(
          LIST, catalog.pageOfProduct(productCode), result.value().isChanged(), productCode);
    }
    var refusal = result.refusal();
    if (refusal.reason().equals(Refusal.INVALID_INPUT)) {
      RequestFacts.refuse(request, refusal.reason());
      return editForm(422, productCode, readVersion, form, new FormErrors(refusal.fieldErrors()));
    }
    return conflict(
        request,
        form.toInput(),
        BasicInfoPages.conflictIn(request, refusal, Failure.PRODUCT_NOT_FOUND));
  }

  private ModelAndView conflict(HttpServletRequest request, ProductInput own, Conflict conflict) {
    var current = (ProductRecord) conflict.currentValue();
    var ownRecipe =
        own.recipe().stream()
            .map(line -> new RecipeLine(line.itemCode(), Objects.requireNonNull(line.quantity())))
            .toList();
    var names = itemNames(Stream.concat(current.recipe().stream(), ownRecipe.stream()));
    return pages.conflict(
        EDIT_HEADING,
        request.getServletPath(),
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
                "recipe",
                "構成",
                recipeText(current.recipe(), names),
                recipeText(ownRecipe, names))));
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

  private ModelAndView newForm(int status, ProductForm form, FormErrors errors) {
    return form(status, "商品を追加する", form.productCode(), null, form, errors);
  }

  private ModelAndView editForm(
      int status, String productCode, int version, ProductForm form, FormErrors errors) {
    return form(status, EDIT_HEADING, productCode, version, form, errors);
  }

  /** version が null なら登録、値があれば変更のフォームにする。 */
  private ModelAndView form(
      int status,
      String heading,
      String productCode,
      @Nullable Integer version,
      ProductForm form,
      FormErrors errors) {
    var model = new HashMap<String, Object>();
    model.put("heading", heading);
    model.put("productCode", productCode);
    model.put("version", version);
    model.put("form", form);
    model.put("errors", errors);
    model.put("items", catalog.getItems(null));
    return Pages.show("staff/product-form", status, model);
  }
}
