package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.Conflict;
import bouquet.shared.InputNormalizer;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.staffweb.Confirmation.Execution;
import bouquet.stockplanning.Disposal;
import bouquet.stockplanning.ExpiredLot;
import bouquet.stockplanning.Recorded;
import bouquet.stockplanning.StockLot;
import bouquet.stockplanning.StockPlanning;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 廃棄の記録（S3-2、US8.1）。期限が来た入荷分を見て、確かめてから記録する。取り消しはない（BR14.4）。 */
@Controller
class DisposalController {
  static final String LIST = "/disposals";
  private static final String DISPOSE = "/lots/{lotId}/dispose";
  private static final String QUANTITY_MESSAGE = "本数は 1 以上を入れてください。";
  private static final int MAX_QUANTITY = 1_000_000;

  private final StockPlanning planning;
  private final BusinessCalendar calendar;
  private final BasicInfoPages pages;

  DisposalController(StockPlanning planning, BusinessCalendar calendar, BasicInfoPages pages) {
    this.planning = planning;
    this.calendar = calendar;
    this.pages = pages;
  }

  /** 一覧の 1 行。 */
  public record Row(
      String lotId,
      String itemCode,
      String itemName,
      String arrival,
      String expiry,
      int remaining,
      boolean isOverdue,
      long days) {}

  // ---- 一覧 ----

  @Screen
  @GetMapping(LIST)
  ModelAndView list(
      @RequestParam(defaultValue = "1") String page,
      @RequestParam(required = false) @Nullable String saved,
      @RequestParam(required = false) @Nullable String lot,
      @RequestParam(required = false) @Nullable String quantity) {
    var expired = planning.listExpiredLots(BasicInfoPages.pageNumber(page));
    var today = calendar.today();
    var rows = expired.items().stream().map(one -> rowOf(one, today)).toList();
    var model = new HashMap<String, Object>();
    model.put("page", expired);
    model.put("rows", rows);
    model.put("notice", noticeOf(saved, lot, quantity));
    model.put("lotForNotice", saved == null ? null : lot);
    return Pages.show("staff/disposals", model);
  }

  private static Row rowOf(ExpiredLot expired, LocalDate today) {
    var lot = expired.lot();
    return new Row(
        lot.lotId(),
        lot.itemCode(),
        expired.itemName(),
        JapaneseText.shortDate(lot.arrivalDate()),
        JapaneseText.shortDate(lot.expiryDate()),
        lot.remainingQuantity(),
        expired.isOverdue(),
        ChronoUnit.DAYS.between(lot.expiryDate(), today));
  }

  /** 場所に書かれた値は信じない。入荷分があることと、本数が数であることを確かめてから示す。 */
  private @Nullable String noticeOf(
      @Nullable String saved, @Nullable String lotId, @Nullable String quantity) {
    if (!"disposed".equals(saved) || lotId == null) {
      return null;
    }
    var count = InputNormalizer.integer(quantity);
    return planning
        .findLot(lotId)
        .filter(lot -> count != null && count >= 1 && count <= MAX_QUANTITY)
        .map(lot ->
            "%s の %d本を廃棄しました。残り %d本。間違えたときは、在庫数の修正で戻せます。"
                .formatted(lot.itemCode(), count, lot.remainingQuantity()))
        .orElse(null);
  }

  // ---- 確かめ ----

  @Screen
  @GetMapping(DISPOSE)
  ModelAndView confirm(
      @PathVariable String lotId, @RequestParam(defaultValue = "") String quantity) {
    var lot =
        planning.findLot(lotId).orElseThrow(() -> new FailureException(Failure.LOT_NOT_FOUND));
    var count = InputNormalizer.integer(quantity);
    if (count == null || count < 1) {
      return refusal(lot, QUANTITY_MESSAGE).show(422);
    }
    if (count > lot.remainingQuantity()) {
      return refusal(lot, remainingText(lot)).show(422);
    }
    var fields = new HashMap<String, String>();
    fields.put("quantity", String.valueOf(count));
    fields.put("key", UUID.randomUUID().toString());
    return Confirmation.ask(
            "%s の %d本を廃棄しますか".formatted(lot.itemCode(), count),
            factsOf(lot, count),
            new Execution(
                "/lots/" + lotId + "/dispose", "%d本を廃棄する".formatted(count), lot.version(), fields),
            LIST)
        .show(200);
  }

  private List<String> factsOf(StockLot lot, int count) {
    return List.of(
        "%s の入荷分: %s 入荷、期限 %s、残り %d本"
            .formatted(
                lot.itemCode(),
                JapaneseText.shortDate(lot.arrivalDate()),
                JapaneseText.shortDate(lot.expiryDate()),
                lot.remainingQuantity()),
        "廃棄の後の残り: %d本".formatted(lot.remainingQuantity() - count),
        "記録する日は、今日（" + JapaneseText.shortDate(calendar.today()) + "）です。選べません。",
        "取り消しはありません。間違えたときは、在庫数の修正で戻します。");
  }

  private static String remainingText(StockLot lot) {
    return "残りは %d 本です。".formatted(lot.remainingQuantity());
  }

  private static Confirmation refusal(StockLot lot, String message) {
    return Confirmation.refuse(
        lot.itemCode() + " を廃棄できません",
        List.of(lot.itemCode() + " の入荷分: 残り " + lot.remainingQuantity() + "本"),
        message,
        LIST);
  }

  // ---- 記録 ----

  @PostMapping(DISPOSE)
  ModelAndView dispose(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String lotId,
      @RequestParam(defaultValue = "") String quantity,
      @RequestParam(defaultValue = "") String version,
      @RequestParam(defaultValue = "") String key,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    var count = InputNormalizer.integer(quantity);
    var result =
        planning.disposeLot(
            identity.actor(), new Disposal(lotId, count, readVersion, InputNormalizer.text(key)));
    if (result.isDone()) {
      return Pages.redirect(
          "%s?saved=disposed&lot=%s&quantity=%d"
              .formatted(LIST, BasicInfoPages.encode(lotId), count));
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    return switch (refusal.reason()) {
      case Refusal.INVALID_INPUT -> invalid(lotId, refusal);
      case Refusal.CHANGED_BY_OTHER -> changed(refusal);
      case Refusal.NOT_FOUND -> throw new FailureException(Failure.LOT_NOT_FOUND);
      case "duplicate-submission" -> duplicate((Recorded) refusal.details());
      default -> throw new IllegalStateException("思いがけない断りです: " + refusal.reason());
    };
  }

  private ModelAndView invalid(String lotId, Refusal refusal) {
    var lot =
        planning.findLot(lotId).orElseThrow(() -> new FailureException(Failure.LOT_NOT_FOUND));
    var message =
        refusal.fieldErrors().stream()
            .map(bouquet.shared.FieldError::message)
            .findFirst()
            .orElse(QUANTITY_MESSAGE);
    return refusal(lot, message).show(422);
  }

  private ModelAndView changed(Refusal refusal) {
    var conflict = (Conflict) refusal.details();
    var lot = (StockLot) conflict.currentValue();
    return Confirmation.refuse(
            lot.itemCode() + " の入荷分は、先に変わっています",
            List.of(pages.changedText(conflict), "今の残り: %d本".formatted(lot.remainingQuantity())),
            "先に変わっています。最新の本数を確かめてください。",
            LIST)
        .show(409);
  }

  /** 二重の送信。何も変えず、1 回目に記録した内容を示す（NFR7.8）。 */
  private ModelAndView duplicate(Recorded recorded) {
    return new Confirmation("すでに記録しました", duplicateFacts(recorded), null, null, null, LIST)
        .show(200);
  }

  private List<String> duplicateFacts(Recorded recorded) {
    var change = recorded.change();
    return List.of(
        "単品: " + recorded.lot().itemCode(),
        "本数: %d本".formatted(Math.abs(change.quantity())),
        "記録した時刻: " + JapaneseText.dateTime(change.recordedAt()),
        "同じ内容を、もう一度記録することはしていません。");
  }
}
