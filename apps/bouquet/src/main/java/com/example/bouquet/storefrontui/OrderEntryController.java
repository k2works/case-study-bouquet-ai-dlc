package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.DeliveryRange;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.ListedBouquetView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** C2 注文の入力と、C3 へ進む操作（BR3.1 から BR3.5）。 */
@Controller
class OrderEntryController {

  private static final String OPERATION = "checkOrder";
  private static final String NOT_ORDERABLE = "この花束は、いま注文できません";

  /** 業務の欄の名前から、画面の欄と、空のときの文を引く。 */
  private static final Map<String, Field> FIELDS =
      Map.of(
          "deliveryDate", new Field("deliveryDate", "届け日を選んでください"),
          "recipient.name", new Field("recipientName", "届け先のお名前を入力してください"),
          "recipient.address", new Field("recipientAddress", "届け先の住所を入力してください"),
          "recipient.phone", new Field("recipientPhone", "届け先の電話番号を入力してください"),
          "customer.name", new Field("customerName", "ご注文者のお名前を入力してください"),
          "customer.phone", new Field("customerPhone", "ご注文者の電話番号を入力してください"));

  private final ProductCatalog catalog;
  private final Ordering ordering;
  private final SubmissionKeys submissionKeys;
  private final SubmissionKeyCheck keyCheck;
  private final JapanClock clock;
  private final OperationLog operationLog;

  OrderEntryController(
      ProductCatalog catalog,
      Ordering ordering,
      SubmissionKeys submissionKeys,
      SubmissionKeyCheck keyCheck,
      JapanClock clock,
      OperationLog operationLog) {
    this.catalog = catalog;
    this.ordering = ordering;
    this.submissionKeys = submissionKeys;
    this.keyCheck = keyCheck;
    this.clock = clock;
    this.operationLog = operationLog;
  }

  /** 開くたびに、新しい注文として印を作る（BR4.1）。 */
  @GetMapping(StorefrontAddresses.ORDER)
  ModelAndView showEntry(@RequestParam(defaultValue = "") String bouquetId) {
    Optional<ListedBouquetView> bouquet = find(bouquetId);
    if (bouquet.isEmpty()) {
      return problem(
          new ModelAndView("storefrontui/order-entry"), HttpStatus.NOT_FOUND, NOT_ORDERABLE);
    }
    return screen(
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
            screen(form, find(form.order().bouquetId()), range)
                .addObject("errors", messages(invalid.errors(), range));
        case OrderCheckResult.NotOrderable _ ->
            problem(screen(form, Optional.empty(), range), HttpStatus.CONFLICT, NOT_ORDERABLE);
      };
    } catch (RuntimeException fault) {
      operationLog.fault(OPERATION, fault);
      // 花束を読めないことがあるので、名前と価格は示さない
      return problem(
              screen(form, Optional.empty(), range),
              HttpStatus.INTERNAL_SERVER_ERROR,
              "確認に進めませんでした。もう一度お試しください")
          .addObject("inquiryNumber", operationLog.currentId());
    }
  }

  private Optional<ListedBouquetView> find(String bouquetId) {
    return catalog.listListedBouquets().stream()
        .filter(bouquet -> bouquet.bouquetId().equals(bouquetId))
        .findFirst();
  }

  private static ModelAndView screen(
      OrderForm form, Optional<ListedBouquetView> bouquet, DeliveryRange range) {
    return new ModelAndView("storefrontui/order-entry")
        .addObject("form", form)
        .addObject("bouquet", bouquet.orElse(null))
        .addObject("errors", Map.of())
        .addObject("deliveryDates", DeliveryDates.choices(range))
        .addObject("deliveryPeriod", DeliveryDates.period(range));
  }

  private static ModelAndView problem(ModelAndView screen, HttpStatus status, String message) {
    screen.setStatus(status);
    return screen.addObject("problem", message);
  }

  private static Map<String, String> messages(List<FieldError> errors, DeliveryRange range) {
    Map<String, String> messages = new LinkedHashMap<>();
    for (FieldError error : errors) {
      Field field = FIELDS.get(error.field());
      messages.put(
          field.id(),
          error.kind() == FieldError.Kind.OUT_OF_RANGE
              ? "届け日は、" + DeliveryDates.period(range) + "を選んでください"
              : field.missing());
    }
    return messages;
  }

  private record Field(String id, String missing) {}
}
