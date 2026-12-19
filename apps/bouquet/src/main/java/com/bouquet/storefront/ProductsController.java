package com.bouquet.storefront;

import static com.bouquet.storefront.StorefrontPages.page;
import static com.bouquet.storefront.StorefrontPages.showOr;

import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.LoginNotice;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 商品一覧（S-01）です。ログインしていなくても見られます（BR3.3）。 */
@Controller
class ProductsController {

  private final StorefrontPages pages;
  private final CatalogScreen catalog;

  ProductsController(StorefrontPages pages, CatalogScreen catalog) {
    this.pages = pages;
    this.catalog = catalog;
  }

  /**
   * 一覧を出します。
   *
   * @param notice ログアウトの後に伝える知らせ。決まった値のほかは無視する
   */
  @GetMapping("/")
  ModelAndView products(
      SessionToken token,
      @RequestParam(name = LoginNotice.PARAMETER, defaultValue = "") String notice) {
    return showOr(
        pages.visitor(token),
        visitor ->
            showOr(
                catalog.onSaleBouquets(),
                bouquets ->
                    page("products", visitor)
                        .addObject("bouquets", bouquets)
                        .addObject("notice", LoginNotice.textOf(notice))));
  }
}
