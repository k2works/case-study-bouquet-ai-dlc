package com.bouquet.staffconsole;

import com.bouquet.ordering.screen.OrderListFilter;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.shared.SessionToken;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

/** 受注一覧（S-03）です。 */
@Controller
class OrdersController {

  private final StaffPages pages;
  private final OrderingScreen ordering;

  OrdersController(StaffPages pages, OrderingScreen ordering) {
    this.pages = pages;
    this.ordering = ordering;
  }

  @GetMapping(StaffMenu.ORDERS)
  ModelAndView orders(SessionToken token) {
    return pages.open(
        token,
        StaffMenu.ORDERS,
        opened ->
            pages.showOr(
                ordering.orders(token, OrderListFilter.none()),
                opened,
                page ->
                    pages
                        .page("orders", StaffMenu.ORDERS, opened)
                        .addObject("orders", page.rows())));
  }
}
