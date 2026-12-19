package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.Quote;
import org.springframework.web.servlet.ModelAndView;

/** C3 内容の確認（BR3.4）。届いた値だけで作れるので、保存先が故障していても示せる。 */
final class ConfirmationScreen {

  private ConfirmationScreen() {}

  static ModelAndView of(OrderForm form, Quote quote) {
    return new ModelAndView("storefrontui/order-confirmation")
        .addObject("form", form)
        .addObject("quote", quote)
        .addObject("deliveryDate", DeliveryDates.label(form.order().deliveryDate()));
  }
}
