package com.bouquet.storefront;

import static com.bouquet.storefront.StorefrontPages.page;
import static com.bouquet.storefront.StorefrontPages.showOr;

import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.shared.SessionToken;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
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

  @GetMapping("/")
  ModelAndView products(SessionToken token) {
    return showOr(
        pages.visitor(token),
        BouquetChoice.NONE,
        visitor ->
            showOr(
                catalog.onSaleBouquets(),
                BouquetChoice.NONE,
                bouquets -> page("products", visitor).addObject("bouquets", bouquets)));
  }
}
