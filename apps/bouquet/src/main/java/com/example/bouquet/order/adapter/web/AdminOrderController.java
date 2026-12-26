package com.example.bouquet.order.adapter.web;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.OrderView;
import com.example.bouquet.order.application.OrderService.PlaceResult;
import com.example.bouquet.order.domain.model.order.OrderSearch;
import com.example.bouquet.order.domain.model.order.OrderStatus;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;

/**
 * 受注の一覧・詳細と、電話注文の代理登録（スタッフ）
 *
 * <p>受注スタッフは、届け日の昇順の一覧を見て、電話で受けた注文を得意先の代わりに登録する。登録の処理は、
 * 得意先自身の注文と同じ（確保・冪等性・締め時刻）。
 */
@Controller
@RequestMapping("/admin/orders")
@PrimaryAdapter
public class AdminOrderController {

    private final OrderService orders;
    private final CatalogService catalog;
    private final CustomerService customers;

    public AdminOrderController(OrderService orders, CatalogService catalog, CustomerService customers) {
        this.orders = orders;
        this.catalog = catalog;
        this.customers = customers;
    }

    /** 一覧と絞り込み（A-09、A-14）。条件は GET のクエリで渡す。条件の誤りは示して、全件を出さない。 */
    @GetMapping
    public String list(@ModelAttribute("search") OrderSearchForm form, BindingResult errors, Model model) {
        OrderSearch search = form.toSearch(errors);
        model.addAttribute("orders", search == null ? List.<OrderView>of() : orders.search(search));
        model.addAttribute("invalid", search == null);
        model.addAttribute("statuses", OrderStatus.values());
        return "order/admin-orders";
    }

    @GetMapping("/new")
    public String form(Model model) {
        OrderForm form = OrderFormSupport.newForm(0);
        form.setProductId("");
        model.addAttribute("form", form);
        model.addAttribute("products", catalog.listProductInfos());
        return "order/admin-order-form";
    }

    @PostMapping
    public String place(@ModelAttribute("form") OrderForm form, BindingResult errors, Model model,
                        RedirectAttributes redirect) {
        Optional<Long> customerId = form.getCustomerLoginId() == null ? Optional.empty()
                : customers.findCustomerId(form.getCustomerLoginId().strip());
        PlaceResult.Placed placed = null;
        String[] rejection = new String[1];
        if (customerId.isEmpty()) {
            errors.rejectValue("customerLoginId", "violation", "得意先が見つかりません。ログイン ID を確認してください");
        } else {
            placed = OrderFormSupport.place(orders, customerId.get(), form, errors, m -> rejection[0] = m);
        }
        if (placed == null) {
            model.addAttribute("rejection", rejection[0]);
            model.addAttribute("products", catalog.listProductInfos());
            return "order/admin-order-form";
        }
        redirect.addFlashAttribute("message", placed.duplicate()
                ? "この注文は、すでに受け付けています" : "電話注文を登録しました");
        return "redirect:/admin/orders/" + placed.orderId();
    }

    @GetMapping("/{orderId}")
    public String detail(@PathVariable long orderId, @ModelAttribute("search") OrderSearchForm form, Model model) {
        OrderView view = orders.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("order", view);
        return "order/admin-order-detail";
    }
}
