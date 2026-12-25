package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.DeliveryRange;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * C3 から、入力をすべて残して C2 に戻る操作（BR25.1、BR25.3、SD25、Q2）。何も保存しない。見えない欄の値は、確かめずに C2
 * の欄へ文字として戻し、確かめは次の確認に任せる。
 */
@Controller
class OrderEditController {

  private static final String OPERATION = "editOrder";

  /** 「届け日を選び直す」で押されたときの値。ほかの値と値がないときは「入力に戻って直す」とする。 */
  private static final String CHOOSE_DELIVERY_DATE = "chooseDeliveryDate";

  private final ProductCatalog catalog;
  private final Ordering ordering;
  private final EntryScreen entryScreen;
  private final SubmissionKeyCheck keyCheck;
  private final JapanClock clock;
  private final OperationLog operationLog;

  OrderEditController(
      ProductCatalog catalog,
      Ordering ordering,
      EntryScreen entryScreen,
      SubmissionKeyCheck keyCheck,
      JapanClock clock,
      OperationLog operationLog) {
    this.catalog = catalog;
    this.ordering = ordering;
    this.entryScreen = entryScreen;
    this.keyCheck = keyCheck;
    this.clock = clock;
    this.operationLog = operationLog;
  }

  @PostMapping(StorefrontAddresses.EDIT)
  ModelAndView editOrder(@RequestParam MultiValueMap<String, String> sent) {
    OrderForm form = OrderForm.read(sent);
    keyCheck.require(form, OPERATION);
    DeliveryRange range = ordering.getDeliveryRange(clock.now());
    EntryScreen.Shown bouquet;
    try {
      bouquet = listed(form.order().bouquetId());
    } catch (RuntimeException fault) {
      operationLog.fault(OPERATION, fault);
      // 確定は押していないので、「注文は完了していません」とは示さない（BR25.3）
      return OrderEntryController.problem(
              ConfirmationScreen.of(form, SentQuote.read(sent)),
              HttpStatus.INTERNAL_SERVER_ERROR,
              "入力の画面を開けませんでした。もう一度お試しください")
          .addObject("inquiryNumber", operationLog.currentId());
    }
    if (bouquet == null) {
      return OrderEntryController.problem(
          entryScreen.of(form, null, range),
          HttpStatus.CONFLICT,
          OrderEntryController.NOT_ORDERABLE);
    }
    ModelAndView screen = entryScreen.returning(form, bouquet, range, List.of());
    return CHOOSE_DELIVERY_DATE.equals(OrderForm.value(sent, "purpose"))
        ? EntryScreen.focusingDeliveryDate(screen)
        : screen;
  }

  /** 「出す」の花束の名前と価格。ないか「出さない」なら null。 */
  private EntryScreen.Shown listed(String bouquetId) {
    return catalog
        .getBouquet(bouquetId)
        .filter(BouquetView::listed)
        .map(view -> new EntryScreen.Shown(view.name(), view.price()))
        .orElse(null);
  }
}
