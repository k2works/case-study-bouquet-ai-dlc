package com.example.bouquet.storefrontui;

import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.operationlog.OperationLog;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

/** C1 商品一覧。「出す」の花束だけを示す（BR2.2）。 */
@Controller
class BouquetListController {

  private final ProductCatalog catalog;
  private final OperationLog operationLog;

  BouquetListController(ProductCatalog catalog, OperationLog operationLog) {
    this.catalog = catalog;
    this.operationLog = operationLog;
  }

  @GetMapping(StorefrontAddresses.BOUQUETS)
  ModelAndView showBouquets() {
    ModelAndView screen = new ModelAndView("storefrontui/bouquets");
    try {
      return screen.addObject("bouquets", catalog.listListedBouquets());
    } catch (RuntimeException fault) {
      // 記録の操作の名前は、CT2 の読み込みの名前にそろえる（OD8）
      operationLog.fault("listBouquets", fault);
      screen.setStatus(HttpStatus.INTERNAL_SERVER_ERROR);
      return screen
          .addObject("problem", "花束を読み込めませんでした。もう一度お試しください")
          .addObject("inquiryNumber", operationLog.currentId());
    }
  }
}
