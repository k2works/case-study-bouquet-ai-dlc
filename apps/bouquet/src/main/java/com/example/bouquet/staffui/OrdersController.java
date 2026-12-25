package com.example.bouquet.staffui;

import java.time.OffsetDateTime;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** S2 受注一覧（W7、W34 から W37）。ログインしたあとに最初に開く。組み立ては OrderDeskScreen が行う（LC27）。 */
@Controller
class OrdersController {

  private final OrderDeskScreen screen;

  OrdersController(OrderDeskScreen screen) {
    this.screen = screen;
  }

  @GetMapping(StaffAddresses.ORDERS)
  ModelAndView listOrders(
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now,
      @RequestParam MultiValueMap<String, String> query) {
    return screen.show(now, query);
  }
}
