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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;

/**
 * 受注の一覧・詳細と、電話注文の代理登録（スタッフ）
 *
 * <p>受注スタッフは、届け日の昇順の一覧を見て、電話で受けた注文を得意先の代わりに登録する。登録の処理は、
 * 得意先自身の注文と同じ（確保・冪等性・締め時刻）。電話の客はログイン ID を言えないので、得意先を氏名・連絡先で
 * 検索して選び、いなければその場で登録してから注文を入力する（H8）。
 */
@Controller
@RequestMapping("/admin/orders")
@PrimaryAdapter
public class AdminOrderController {

    private final OrderService orders;
    private final CatalogService catalog;
    private final CustomerService customers;
    private final java.time.Clock clock;

    public AdminOrderController(OrderService orders, CatalogService catalog, CustomerService customers,
                                java.time.Clock clock) {
        this.orders = orders;
        this.catalog = catalog;
        this.customers = customers;
        this.clock = clock;
    }

    /** 一覧と絞り込み（A-09、A-14）。条件は GET のクエリで渡す。条件の誤りは示して、全件を出さない。 */
    @GetMapping
    public String list(@ModelAttribute("search") OrderSearchForm form, BindingResult errors, Model model) {
        OrderSearch search = form.toSearch(errors);
        model.addAttribute("orders", search == null ? List.<OrderView>of() : orders.search(search));
        model.addAttribute("invalid", search == null);
        model.addAttribute("statuses", OrderStatus.values());
        // 出荷日の定型リンク（本日・明日）。日付はアプリの時計から求める
        java.time.LocalDate today = java.time.LocalDate.now(clock);
        model.addAttribute("today", today);
        model.addAttribute("tomorrow", today.plusDays(1));
        return "order/admin-orders";
    }

    /**
     * 電話注文の入口。得意先を選ぶ前（customerId なし）は、検索（q）と電話の客の登録を出す。
     * 選んだあと（customerId あり）は、注文の入力を出す。destinationId を渡すと、その届け先を入力済みにする。
     */
    @GetMapping("/new")
    public String form(@RequestParam(required = false) String q, @RequestParam(required = false) String customerId,
                       @RequestParam(required = false) String destinationId,
                       @ModelAttribute("form") OrderForm form, Model model) {
        if (customerId == null) {
            return showSelect(model, q, new CustomerForm());
        }
        CustomerService.CustomerDetail detail = customerDetail(customerId);
        // 届け先を選び直したときは、入力済みの値（商品・届け日・メッセージ・注文キー）を引き継ぐ
        if (form.getOrderKey().isBlank()) {
            form.setOrderKey(OrderFormSupport.newForm(0).getOrderKey());
        }
        form.setCustomerId(Long.toString(detail.summary().customerId()));
        OrderFormSupport.copyDestination(customers, detail.summary().customerId(), destinationId, form);
        showOrderForm(model, form, detail);
        return "order/admin-order-form";
    }

    /** 電話の客を登録して、その得意先で注文の入力へ進む。 */
    @PostMapping("/customers")
    public String registerCustomer(@ModelAttribute("phoneForm") CustomerForm form, BindingResult errors, Model model,
                                   @RequestParam(defaultValue = "false") boolean confirmed,
                                   RedirectAttributes redirect) {
        // 同じ連絡先の得意先がすでにいれば、登録せずに知らせる（二重になると、履歴と届け先が割れる）
        if (!confirmed) {
            List<CustomerService.CustomerSummary> same = customers.findSameContact(form.getContact());
            if (!same.isEmpty()) {
                model.addAttribute("duplicates", same);
                return showSelect(model, null, form);
            }
        }
        long customerId;
        try {
            customerId = customers.registerPhoneCustomer(form.getName(), form.getContact());
        } catch (CustomerService.CustomerViolation e) {
            // 画面にない項目の違反でも 500 にしない（全体の誤りとして示す）
            if (errors.getFieldType(e.field()) != null) {
                errors.rejectValue(e.field(), "violation", e.getMessage());
            } else {
                errors.reject("violation", e.getMessage());
            }
            return showSelect(model, null, form);
        }
        redirect.addFlashAttribute("message", "電話の客を登録しました。注文を入力してください");
        return "redirect:/admin/orders/new?customerId=" + customerId;
    }

    private String showSelect(Model model, String q, CustomerForm phoneForm) {
        model.addAttribute("q", q == null ? "" : q);
        model.addAttribute("searched", q != null);
        model.addAttribute("results", q == null ? List.<CustomerService.CustomerSummary>of() : customers.search(q));
        if (!model.containsAttribute("phoneForm")) {
            model.addAttribute("phoneForm", phoneForm);
        }
        return "order/admin-customer-select";
    }

    /** 画面に出す得意先の詳細。選べない（存在しない・数でない）ものは見つからない。 */
    private CustomerService.CustomerDetail customerDetail(String customerId) {
        try {
            return customers.detail(Long.parseLong(customerId.strip()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private void showOrderForm(Model model, OrderForm form, CustomerService.CustomerDetail detail) {
        model.addAttribute("form", form);
        model.addAttribute("customer", detail.summary());
        model.addAttribute("destinations", detail.destinations());
        model.addAttribute("products", catalog.listProductInfos());
    }

    @PostMapping
    public String place(@ModelAttribute("form") OrderForm form, BindingResult errors, Model model,
                        RedirectAttributes redirect) {
        Optional<CustomerService.CustomerDetail> detail = selectedCustomer(form.getCustomerId());
        PlaceResult.Placed placed = null;
        String[] rejection = new String[1];
        if (detail.isEmpty()) {
            return showSelectAfterError(model);
        }
        placed = OrderFormSupport.place(orders, detail.get().summary().customerId(), form, errors,
                m -> rejection[0] = m);
        if (placed == null) {
            model.addAttribute("rejection", rejection[0]);
            showOrderForm(model, form, detail.get());
            return "order/admin-order-form";
        }
        redirect.addFlashAttribute("message", placed.duplicate()
                ? "この注文は、すでに受け付けています" : "電話注文を登録しました");
        return "redirect:/admin/orders/" + placed.orderId();
    }

    private Optional<CustomerService.CustomerDetail> selectedCustomer(String customerId) {
        try {
            return customerId == null ? Optional.empty() : customers.detail(Long.parseLong(customerId.strip()));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    /** 得意先が選ばれていない注文は、受け付けずに、得意先の選択へ戻す（誤りを示す）。 */
    private String showSelectAfterError(Model model) {
        model.addAttribute("selectError", "得意先を選んでください");
        return showSelect(model, "", new CustomerForm());
    }

    @GetMapping("/{orderId}")
    public String detail(@PathVariable long orderId, @ModelAttribute("search") OrderSearchForm form, Model model) {
        OrderView view = orders.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("order", view);
        return "order/admin-order-detail";
    }
}
