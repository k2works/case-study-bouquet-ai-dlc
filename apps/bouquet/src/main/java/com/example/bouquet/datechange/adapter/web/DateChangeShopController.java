package com.example.bouquet.datechange.adapter.web;

import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.datechange.application.DateChangeService;
import com.example.bouquet.datechange.application.DateChangeService.DateChangeViolation;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.OrderView;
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

import java.security.Principal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * 得意先の届け日変更の申込（C-07）
 *
 * <p>得意先は、認証されたログイン ID から決まる。他の得意先の受注は、存在しないものとして扱う（NFR-S-02）。
 * 申込は受注を変えない。結果は、スタッフの判断のあとで、注文の詳細に示される。
 */
@Controller
@RequestMapping("/shop/orders/{orderId}/date-change")
@PrimaryAdapter
public class DateChangeShopController {

    private final DateChangeService changes;
    private final OrderService orders;
    private final CustomerService customers;

    public DateChangeShopController(DateChangeService changes, OrderService orders, CustomerService customers) {
        this.changes = changes;
        this.orders = orders;
        this.customers = customers;
    }

    @GetMapping
    public String form(Principal principal, @PathVariable long orderId, @ModelAttribute("form") DateChangeForm form,
                       Model model) {
        long customerId = customerId(principal);
        show(model, customerId, orderId);
        return "datechange/shop-date-change";
    }

    @PostMapping
    public String request(Principal principal, @PathVariable long orderId,
                          @ModelAttribute("form") DateChangeForm form, BindingResult errors, Model model,
                          RedirectAttributes redirect) {
        long customerId = customerId(principal);
        OrderView order = find(customerId, orderId);
        LocalDate newDate = parse(form.getDeliveryDate());
        if (newDate == null) {
            errors.rejectValue("deliveryDate", "violation", "届け日は日付（年-月-日）で入力してください");
        } else {
            try {
                changes.request(customerId, orderId, newDate);
                redirect.addFlashAttribute("message",
                        "届け日の変更を申し込みました。お店が在庫を確かめて、結果をお知らせします");
                return "redirect:/shop/orders/" + order.orderId();
            } catch (DateChangeViolation e) {
                // 受注全体の拒否（申込中・回数・期限など）は、全体の誤りとして示す
                if ("deliveryDate".equals(e.field())) {
                    errors.rejectValue("deliveryDate", "violation", e.getMessage());
                } else {
                    errors.reject("violation", e.getMessage());
                }
            }
        }
        show(model, customerId, orderId);
        return "datechange/shop-date-change";
    }

    private void show(Model model, long customerId, long orderId) {
        model.addAttribute("order", find(customerId, orderId));
        model.addAttribute("obstacle", changes.obstacle(customerId, orderId).orElse(null));
        model.addAttribute("latest", changes.latestFor(customerId, orderId).orElse(null));
    }

    private OrderView find(long customerId, long orderId) {
        return orders.findForCustomer(customerId, orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private long customerId(Principal principal) {
        return customers.findCustomerId(principal.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }

    private static LocalDate parse(String text) {
        try {
            return LocalDate.parse(text.strip());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
