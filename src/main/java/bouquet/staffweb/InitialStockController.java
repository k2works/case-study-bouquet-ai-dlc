package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import bouquet.catalog.Catalog;
import bouquet.catalog.Item;
import bouquet.shared.InputNormalizer;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.stockplanning.InitialStock;
import bouquet.stockplanning.Recorded;
import bouquet.stockplanning.StockPlanning;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 基本情報（S8）の手元の在庫。使い始めの在庫を、1 回に 1 単品ずつ登録する（US1.5）。 */
@Controller
class InitialStockController {
  static final String PATH = "/basic-info/stock";
  static final String TAB = "stock";
  private static final int MAX_QUANTITY = 1_000_000;
  private static final String DATE_MESSAGE = "入荷日は 2026-04-01 のような形で入れてください。";

  private final StockPlanning planning;
  private final Catalog catalog;
  private final BasicInfoPages pages;

  InitialStockController(StockPlanning planning, Catalog catalog, BasicInfoPages pages) {
    this.planning = planning;
    this.catalog = catalog;
    this.pages = pages;
  }

  /** 入れた内容。画面に戻すため、読めなかった文字も残す。 */
  public record Form(String itemCode, String arrivalDate, String quantity, String key) {
    static Form empty() {
      return new Form("", "", "", UUID.randomUUID().toString());
    }
  }

  @Screen
  @GetMapping(PATH)
  ModelAndView open(
      @RequestParam(required = false) @Nullable String saved,
      @RequestParam(required = false) @Nullable String code,
      @RequestParam(required = false) @Nullable String quantity) {
    return form(200, Form.empty(), FormErrors.NONE, noticeOf(saved, code, quantity), null);
  }

  private @Nullable String noticeOf(
      @Nullable String saved, @Nullable String code, @Nullable String quantity) {
    var count = InputNormalizer.integer(quantity);
    if (!"registered".equals(saved) || code == null || count == null) {
      return null;
    }
    return catalog.getItems(List.of(code)).isEmpty() || count < 1 || count > MAX_QUANTITY
        ? null
        : "%s の %d本を登録しました。".formatted(code, count);
  }

  @PostMapping(PATH)
  ModelAndView register(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "") String itemCode,
      @RequestParam(defaultValue = "") String arrivalDate,
      @RequestParam(defaultValue = "") String quantity,
      @RequestParam(defaultValue = "") String key,
      HttpServletRequest request) {
    var own = new Form(InputNormalizer.code(itemCode), arrivalDate, quantity, key);
    var date = dateOf(arrivalDate);
    var result =
        planning.registerInitialStock(
            identity.actor(),
            new InitialStock(
                own.itemCode(),
                date,
                InputNormalizer.integer(quantity),
                InputNormalizer.text(key)));
    if (result.isDone()) {
      return Pages.redirect(
          "%s?saved=registered&code=%s&quantity=%d"
              .formatted(
                  PATH, BasicInfoPages.encode(own.itemCode()), result.value().change().quantity()));
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    if (refusal.reason().equals("duplicate-submission")) {
      return form(200, Form.empty(), FormErrors.NONE, null, (Recorded) refusal.details());
    }
    if (!refusal.reason().equals(Refusal.INVALID_INPUT)) {
      throw new IllegalStateException("思いがけない断りです: " + refusal.reason());
    }
    var errors = new java.util.ArrayList<>(refusal.fieldErrors());
    if (date == null && !arrivalDate.isBlank()) {
      errors.removeIf(error -> error.field().equals("arrivalDate"));
      errors.add(new bouquet.shared.FieldError("arrivalDate", DATE_MESSAGE));
    }
    return form(422, own, new FormErrors(errors, LABELS), null, null);
  }

  private static final java.util.Map<String, String> LABELS =
      java.util.Map.of("itemCode", "単品", "arrivalDate", "入荷日", "quantity", "本数");

  private static @Nullable LocalDate dateOf(String text) {
    try {
      return LocalDate.parse(InputNormalizer.text(text));
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  private ModelAndView form(
      int status,
      Form form,
      FormErrors errors,
      @Nullable String notice,
      @Nullable Recorded duplicate) {
    var model = new HashMap<String, Object>();
    model.put("form", form);
    model.put("errors", errors);
    model.put("items", catalog.getItems(null).stream().filter(Item::isActive).toList());
    model.put("duplicate", duplicate == null ? null : duplicateText(duplicate));
    return pages.show("staff/stock-form", status, notice, model);
  }

  private static String duplicateText(Recorded recorded) {
    var change = recorded.change();
    return "すでに記録しました: %s の %d本（%s）"
        .formatted(
            recorded.lot().itemCode(),
            change.quantity(),
            JapaneseText.dateTime(change.recordedAt()));
  }
}
