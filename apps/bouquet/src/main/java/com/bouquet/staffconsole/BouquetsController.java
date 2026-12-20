package com.bouquet.staffconsole;

import static com.bouquet.staffconsole.StaffMenu.BOUQUETS;

import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.staffconsole.ProductNotice.Kind;
import com.bouquet.web.Alert;
import com.bouquet.web.FieldErrors;
import com.bouquet.web.FormInput;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 花束の一覧と、販売状態の切り替え（S-05）です。 */
@Controller
class BouquetsController {

  private static final String LIST = "bouquets";

  private final StaffPages pages;
  private final CatalogScreen catalog;

  BouquetsController(StaffPages pages, CatalogScreen catalog) {
    this.pages = pages;
    this.catalog = catalog;
  }

  /**
   * 一覧を出します。
   *
   * @param query 今保存した花束の知らせ。{@link ProductNotice} が読む
   */
  @GetMapping(BOUQUETS)
  ModelAndView bouquets(SessionToken token, @RequestParam MultiValueMap<String, String> query) {
    return pages.open(
        token,
        BOUQUETS,
        opened ->
            pages.showOr(
                catalog.bouquets(token),
                opened,
                bouquets ->
                    pages
                        .page(LIST, BOUQUETS, opened)
                        .addObject("bouquets", bouquets)
                        .addObject("productNotice", noticeIn(query, bouquets))));
  }

  /** 販売状態を切り替えます。変えられなかったときは、一覧を読み直さずに、開き直すリンクだけを出します（NFR8.23）。 */
  @PostMapping("/staff/bouquets/{bouquetId}/sale-status")
  ModelAndView changeSaleStatus(
      SessionToken token,
      @PathVariable String bouquetId,
      @RequestParam(defaultValue = "") String saleStatus) {
    Result<SaleStatus> result = catalog.changeSaleStatus(token, bouquetId, saleStatus);
    if (result instanceof Result.Ok<SaleStatus>(SaleStatus now)) {
      Kind kind = now == SaleStatus.STOPPED ? Kind.STOPPED : Kind.RESUMED;
      long id = new InputCheck().id("bouquetId", bouquetId);
      return new ModelAndView("redirect:" + kind.listAddress(BOUQUETS, id));
    }
    ModelAndView page =
        pages.again(
            result,
            token,
            ProductField.BOUQUET_TEXTS,
            opened -> pages.page(LIST, BOUQUETS, opened));
    // この画面には入力欄がないので、欄の理由を、画面の上の知らせにする
    return page.getModel().remove("fieldErrors") instanceof FieldErrors errors
        ? new Alert(errors.get("saleStatus"), null, HttpStatus.UNPROCESSABLE_CONTENT).addTo(page)
        : page;
  }

  private static ProductNotice noticeIn(
      MultiValueMap<String, String> query, List<BouquetSnapshot> bouquets) {
    Map<String, String> names =
        bouquets.stream()
            .collect(
                Collectors.toMap(
                    bouquet -> String.valueOf(bouquet.bouquetId()), BouquetSnapshot::name));
    return ProductNotice.in(FormInput.of(query), names, Kind.values());
  }
}
