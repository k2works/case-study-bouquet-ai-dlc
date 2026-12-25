package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.DeliveryRange;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.SubmissionKeys;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.time.OffsetDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** C2 注文の入力と、C3 へ進む操作（BR3.1 から BR3.5、W29）。 */
@Controller
class OrderEntryController {

  private static final String OPERATION = "checkOrder";

  /** 花束がないか「出さない」ときの文（BR27.3）。 */
  static final String NOT_ORDERABLE = "この花束は、いま注文できません";

  private final ProductCatalog catalog;
  private final Ordering ordering;
  private final EntryScreen entryScreen;
  private final SubmissionKeys submissionKeys;
  private final SubmissionKeyCheck keyCheck;
  private final JapanClock clock;
  private final OperationLog operationLog;

  OrderEntryController(
      ProductCatalog catalog,
      Ordering ordering,
      EntryScreen entryScreen,
      SubmissionKeys submissionKeys,
      SubmissionKeyCheck keyCheck,
      JapanClock clock,
      OperationLog operationLog) {
    this.catalog = catalog;
    this.ordering = ordering;
    this.entryScreen = entryScreen;
    this.submissionKeys = submissionKeys;
    this.keyCheck = keyCheck;
    this.clock = clock;
    this.operationLog = operationLog;
  }

  /** 開くたびに、新しい注文として印を作る（BR4.1）。 */
  @GetMapping(StorefrontAddresses.ORDER)
  ModelAndView showEntry(@RequestParam(defaultValue = "") String bouquetId) {
    EntryScreen.Shown bouquet = find(bouquetId);
    if (bouquet == null) {
      return problem(
          new ModelAndView("storefrontui/order-entry"), HttpStatus.NOT_FOUND, NOT_ORDERABLE);
    }
    return entryScreen.of(
        OrderForm.empty(submissionKeys.create(), bouquetId),
        bouquet,
        ordering.getDeliveryRange(clock.now()));
  }

  @PostMapping(StorefrontAddresses.CONFIRM)
  ModelAndView checkOrder(@RequestParam MultiValueMap<String, String> sent) {
    OrderForm form = OrderForm.read(sent);
    keyCheck.require(form, OPERATION);
    OffsetDateTime now = clock.now();
    DeliveryRange range = ordering.getDeliveryRange(now);
    try {
      return switch (ordering.checkOrder(form.order(), now)) {
        case OrderCheckResult.Ok ok -> ConfirmationScreen.of(form, ok.quote());
        case OrderCheckResult.InvalidInput invalid ->
            entryScreen.withErrors(form, find(form.order().bouquetId()), range, invalid.errors());
        case OrderCheckResult.NotOrderable _ ->
            problem(entryScreen.of(form, null, range), HttpStatus.CONFLICT, NOT_ORDERABLE);
      };
    } catch (RuntimeException fault) {
      operationLog.fault(OPERATION, fault);
      // 花束を読めないことがあるので、名前と価格は示さない
      return problem(
              entryScreen.of(form, null, range),
              HttpStatus.INTERNAL_SERVER_ERROR,
              "確認に進めませんでした。もう一度お試しください")
          .addObject("inquiryNumber", operationLog.currentId());
    }
  }

  /** 「出す」の花束の名前と価格。なければ null。 */
  private EntryScreen.Shown find(String bouquetId) {
    return catalog.listListedBouquets().stream()
        .filter(bouquet -> bouquet.bouquetId().equals(bouquetId))
        .findFirst()
        .map(bouquet -> new EntryScreen.Shown(bouquet.name(), bouquet.price()))
        .orElse(null);
  }

  static ModelAndView problem(ModelAndView screen, HttpStatus status, String message) {
    screen.setStatus(status);
    return screen.addObject("problem", message);
  }
}
