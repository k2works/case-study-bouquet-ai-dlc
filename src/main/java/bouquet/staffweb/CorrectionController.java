package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import bouquet.catalog.Catalog;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.Conflict;
import bouquet.shared.InputNormalizer;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.staffweb.BasicInfoPages.Difference;
import bouquet.stockplanning.Correction;
import bouquet.stockplanning.Correction.Reason;
import bouquet.stockplanning.Recorded;
import bouquet.stockplanning.StockLot;
import bouquet.stockplanning.StockPlanning;
import bouquet.stockplanning.calculation.Shortage;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 入荷分の一覧と、在庫数の修正（S3-3、US4.6）。 */
@Controller
class CorrectionController {
  private static final String LOTS = "/items/{itemCode}/lots";
  private static final String CORRECTION = "/lots/{lotId}/correction";
  private static final int SHORTAGE_DAYS = 30;
  private static final int MAX_QUANTITY = 1_000_000;

  private final StockPlanning planning;
  private final Catalog catalog;
  private final BusinessCalendar calendar;
  private final BasicInfoPages pages;

  CorrectionController(
      StockPlanning planning, Catalog catalog, BusinessCalendar calendar, BasicInfoPages pages) {
    this.planning = planning;
    this.catalog = catalog;
    this.calendar = calendar;
    this.pages = pages;
  }

  /** 入力の形。画面に戻すため、読めなかった文字も残す。 */
  public record Form(String quantity, String reason, String key) {
    static Form of(StockLot lot) {
      return new Form(String.valueOf(lot.remainingQuantity()), "", UUID.randomUUID().toString());
    }
  }

  /** 不足の 1 行。 */
  public record ShortageLine(
      String date, int quantity, String deadline, boolean isInTime, List<String> orders) {}

  // ---- 入荷分の一覧 ----

  @Screen
  @GetMapping(LOTS)
  ModelAndView lots(
      @PathVariable String itemCode,
      @RequestParam(required = false) @Nullable String saved,
      @RequestParam(required = false) @Nullable String lot) {
    var item =
        catalog.getItems(List.of(itemCode)).stream()
            .findFirst()
            .orElseThrow(() -> new FailureException(Failure.ITEM_NOT_FOUND));
    var today = calendar.today();
    var model = new HashMap<String, Object>();
    model.put("item", item);
    model.put("lots", planning.listLots(itemCode));
    model.put("today", today);
    model.put("shortages", shortagesOf(itemCode, today));
    model.put("notice", "corrected".equals(saved) ? noticeOf(itemCode, lot) : null);
    return Pages.show("staff/lots", model);
  }

  private @Nullable String noticeOf(String itemCode, @Nullable String lotId) {
    if (lotId == null) {
      return null;
    }
    return planning
        .findLot(lotId)
        .filter(found -> found.itemCode().equals(itemCode))
        .map(found -> "%s の入荷分の残りを、%d本に直しました。".formatted(itemCode, found.remainingQuantity()))
        .orElse(null);
  }

  /** 直した後に不足が生じたら、ここに示す（BR15.3）。 */
  private List<ShortageLine> shortagesOf(String itemCode, LocalDate today) {
    return planning.listShortages(List.of(itemCode), today, SHORTAGE_DAYS).value().stream()
        .map(CorrectionController::lineOf)
        .toList();
  }

  static ShortageLine lineOf(Shortage shortage) {
    return new ShortageLine(
        JapaneseText.shortDate(shortage.date()),
        shortage.quantity(),
        JapaneseText.shortDate(shortage.orderDeadline()),
        shortage.inTime(),
        shortage.affectedOrders());
  }

  // ---- 修正 ----

  @Screen
  @GetMapping(CORRECTION)
  ModelAndView open(@PathVariable String lotId) {
    var lot =
        planning.findLot(lotId).orElseThrow(() -> new FailureException(Failure.LOT_NOT_FOUND));
    return form(200, lot, Form.of(lot), FormErrors.NONE);
  }

  @PostMapping(CORRECTION)
  ModelAndView correct(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String lotId,
      @RequestParam(defaultValue = "") String quantity,
      @RequestParam(defaultValue = "") String reason,
      @RequestParam(defaultValue = "") String version,
      @RequestParam(defaultValue = "") String key,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    var count = InputNormalizer.integer(quantity);
    var result =
        planning.correctLot(
            identity.actor(),
            new Correction(lotId, count, reasonOf(reason), readVersion, InputNormalizer.text(key)));
    if (result.isDone()) {
      var saved = result.value().lot();
      return Pages.redirect(
          "/items/%s/lots?saved=corrected&lot=%s"
              .formatted(BasicInfoPages.encode(saved.itemCode()), BasicInfoPages.encode(lotId)));
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    var own = new Form(quantity, reason, key);
    return switch (refusal.reason()) {
      case Refusal.INVALID_INPUT -> {
        var lot =
            planning.findLot(lotId).orElseThrow(() -> new FailureException(Failure.LOT_NOT_FOUND));
        yield form(422, lot, own, new FormErrors(refusal.fieldErrors(), FIELD_LABELS));
      }
      case Refusal.CHANGED_BY_OTHER -> changed(lotId, (Conflict) refusal.details(), own);
      case Refusal.NOT_FOUND -> throw new FailureException(Failure.LOT_NOT_FOUND);
      case "duplicate-submission" -> duplicate((Recorded) refusal.details());
      default -> throw new IllegalStateException("思いがけない断りです: " + refusal.reason());
    };
  }

  private static final java.util.Map<String, String> FIELD_LABELS =
      java.util.Map.of("quantity", "新しい本数", "reason", "理由");

  private static @Nullable Reason reasonOf(String reason) {
    return switch (reason) {
      case "damaged" -> Reason.DAMAGED;
      case "miscounted" -> Reason.MISCOUNTED;
      default -> null;
    };
  }

  private ModelAndView form(int status, StockLot lot, Form form, FormErrors errors) {
    var model = new HashMap<String, Object>();
    model.put("lot", lot);
    model.put("form", form);
    model.put("errors", errors);
    model.put("max", MAX_QUANTITY);
    return Pages.show("staff/correction", status, model);
  }

  /** 先に変わっていたとき。今の本数と、自分が入れた本数を並べる（BR15.6）。 */
  private ModelAndView changed(String lotId, Conflict conflict, Form own) {
    var current = (StockLot) conflict.currentValue();
    var model = new HashMap<String, Object>();
    model.put("heading", "在庫数を直す");
    model.put("message", "先に変わっています。最新の本数を確かめてください。" + pages.changedText(conflict));
    model.put(
        "differences",
        List.of(
            new Difference(
                "quantity", "残りの本数", current.remainingQuantity() + "本", own.quantity() + "本"),
            new Difference("reason", "理由", "", reasonText(own.reason()))));
    model.put("editPath", "/lots/" + lotId + "/correction");
    return Pages.show("staff/conflict", 409, model);
  }

  private static String reasonText(String reason) {
    return switch (reason) {
      case "damaged" -> "傷み";
      case "miscounted" -> "数え違い";
      default -> "";
    };
  }

  /** 二重の送信。何も変えず、1 回目の内容を示す（NFR7.8）。 */
  private ModelAndView duplicate(Recorded recorded) {
    var change = recorded.change();
    return new Confirmation(
            "すでに記録しました",
            List.of(
                "単品: " + recorded.lot().itemCode(),
                String.format(Locale.ROOT, "増減: %+d本", change.quantity()),
                "記録した時刻: " + JapaneseText.dateTime(change.recordedAt()),
                "同じ内容を、もう一度記録することはしていません。"),
            null,
            null,
            null,
            "/items/" + recorded.lot().itemCode() + "/lots")
        .show(200);
  }
}
