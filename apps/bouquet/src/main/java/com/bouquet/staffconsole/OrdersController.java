package com.bouquet.staffconsole;

import com.bouquet.ordering.screen.OrderDetail;
import com.bouquet.ordering.screen.OrderListFilter;
import com.bouquet.ordering.screen.OrderListPage;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.Alert;
import com.bouquet.web.FormInput;
import com.bouquet.web.OneTimeNotice;
import com.bouquet.web.OpenedScreen;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.util.UriComponentsBuilder;

/** 受注一覧（S-03）、受注の詳細（S-11）、取り消しの確認と取り消しです。 */
@Controller
class OrdersController {

  private static final String DETAIL = StaffMenu.ORDERS + "/{orderNumber}";
  private static final String CANCEL = DETAIL + "/cancel";
  private static final String DETAIL_TEMPLATE = "order-detail";

  private final StaffPages pages;
  private final OrderingScreen ordering;

  private final OneTimeNotice notices;

  OrdersController(StaffPages pages, OrderingScreen ordering, OneTimeNotice notices) {
    this.pages = pages;
    this.ordering = ordering;
    this.notices = notices;
  }

  @GetMapping(StaffMenu.ORDERS)
  ModelAndView orders(SessionToken token, @RequestParam MultiValueMap<String, String> query) {
    FormInput form = FormInput.of(query);
    OrderListFilter filter =
        new OrderListFilter(
            form.get("deliveryDate"),
            form.get("shippingDate"),
            form.get("status"),
            form.get("page"));
    return pages.open(
        token,
        StaffMenu.ORDERS,
        opened -> {
          Result<OrderListPage> result = ordering.orders(token, filter);
          return result instanceof Result.Ok<OrderListPage>(OrderListPage page)
              ? list(opened, form, page)
              : pages.again(
                  result,
                  token,
                  OrderFilterFields.TEXTS,
                  shown -> pages.page("orders", StaffMenu.ORDERS, shown).addObject("form", form));
        });
  }

  @GetMapping(DETAIL)
  ModelAndView detail(
      SessionToken token,
      @PathVariable String orderNumber,
      HttpServletRequest request,
      HttpServletResponse response) {
    return pages.open(
        token,
        StaffMenu.ORDERS,
        opened ->
            pages.showOr(
                read(token, orderNumber),
                opened,
                order ->
                    pages
                        .page(DETAIL_TEMPLATE, StaffMenu.ORDERS, opened)
                        .addObject("order", order)
                        .addObject(
                            "alreadyPlaced",
                            notices.take(
                                request,
                                response,
                                StaffMenu.ORDERS,
                                StaffNotices.ALREADY_PLACED + order.orderNumber().display()))));
  }

  /** JavaScript が動かないときに開く、取り消しの確認の画面です。取り消せないときは、詳細に理由を出します。 */
  @GetMapping(CANCEL)
  ModelAndView confirmCancel(SessionToken token, @PathVariable String orderNumber) {
    return pages.open(
        token,
        StaffMenu.ORDERS,
        opened ->
            pages.showOr(
                read(token, orderNumber),
                opened,
                order ->
                    order.cancellable()
                        ? pages
                            .page("order-cancel", StaffMenu.ORDERS, opened)
                            .addObject("order", order)
                        : new ModelAndView(
                            "redirect:" + StaffMenu.ORDERS + "/" + order.orderNumber().display())));
  }

  @PostMapping(CANCEL)
  ModelAndView cancel(SessionToken token, @PathVariable String orderNumber) {
    Result<OrderDetail> result =
        OrderNumber.parse(orderNumber)
            .map(number -> ordering.cancelOrder(token, number))
            .orElseGet(() -> Result.refused(RefusalReason.NOT_FOUND));
    return pages.open(
        token,
        StaffMenu.ORDERS,
        opened ->
            result.refusedFor(RefusalReason.ALREADY_UPDATED)
                    || result.refusedFor(RefusalReason.CANCEL_TOO_LATE)
                ? latest(token, orderNumber, opened, result)
                : pages.showOr(
                    result,
                    opened,
                    order ->
                        pages
                            .page(DETAIL_TEMPLATE, StaffMenu.ORDERS, opened)
                            .addObject("order", order)
                            .addObject("cancelledNow", true)));
  }

  /** 取り消せなかったときに、最新の状態と理由を出します。 */
  private ModelAndView latest(
      SessionToken token, String orderNumber, OpenedScreen opened, Result<?> refused) {
    String reason =
        refused.refusedFor(RefusalReason.ALREADY_UPDATED)
            ? "ほかの人が先に取り消しました。"
            : "出荷日の前日までしか取り消せません。取り消しは受け付けませんでした。";
    return pages.showOr(
        read(token, orderNumber),
        opened,
        order ->
            new Alert(reason, null, HttpStatus.CONFLICT)
                .addTo(
                    pages
                        .page(DETAIL_TEMPLATE, StaffMenu.ORDERS, opened)
                        .addObject("order", order)));
  }

  private Result<OrderDetail> read(SessionToken token, String orderNumber) {
    return OrderNumber.parse(orderNumber)
        .map(number -> ordering.orderDetail(token, number))
        .orElseGet(() -> Result.refused(RefusalReason.NOT_FOUND));
  }

  private ModelAndView list(OpenedScreen opened, FormInput form, OrderListPage page) {
    ModelAndView view =
        pages
            .page("orders", StaffMenu.ORDERS, opened)
            .addObject("form", form)
            .addObject("orders", page);
    if (page.hasPrevious()) {
      view.addObject("previousAddress", pageAddress(form, page.page() - 1));
    }
    if (page.hasNext()) {
      view.addObject("nextAddress", pageAddress(form, page.page() + 1));
    }
    return view;
  }

  /** 条件を残したまま、別のページを開くアドレスです。入れるのは日付と状態とページの番号だけです（NFR6.11）。 */
  private static String pageAddress(FormInput form, int page) {
    UriComponentsBuilder address = UriComponentsBuilder.fromPath(StaffMenu.ORDERS);
    for (String name : new String[] {"deliveryDate", "shippingDate", "status"}) {
      if (!form.get(name).isBlank()) {
        address.queryParam(name, form.get(name).strip());
      }
    }
    if (page > 1) {
      address.queryParam("page", page);
    }
    return address.build().encode().toUriString();
  }
}
