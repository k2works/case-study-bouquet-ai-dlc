package com.example.bouquet.order.adapter.web;

import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.customer.application.CustomerService.CustomerDetail;
import com.example.bouquet.customer.application.CustomerService.CustomerSummary;
import com.example.bouquet.customer.application.CustomerService.CustomerViolation;
import com.example.bouquet.customer.application.CustomerService.DestinationView;
import com.example.bouquet.order.application.OrderService;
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

/**
 * 得意先の管理（A-16。経営者・受注スタッフ）
 *
 * <p>得意先の検索・詳細（情報・届け先・注文履歴）・修正・届け先の削除。得意先の情報と届け先は unit-customer の契約、
 * 注文履歴は unit-order の契約から取り、画面で合成する（Unit をまたぐ参照は契約を通す。ADR-0002）。
 * 画面の合成は、customer を知ってよい order 側に置く（customer は order に依存しない。ADR-0004）。
 * 修正の履歴は残さない（承認済みの判断 5）。
 */
@Controller
@RequestMapping("/admin/customers")
@PrimaryAdapter
public class AdminCustomerController {

    private final CustomerService customers;
    private final OrderService orders;

    public AdminCustomerController(CustomerService customers, OrderService orders) {
        this.customers = customers;
        this.orders = orders;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String q, Model model) {
        model.addAttribute("q", q == null ? "" : q);
        List<CustomerSummary> found = customers.search(q);
        model.addAttribute("customers", found);
        model.addAttribute("truncated", found.size() >= CustomerService.SEARCH_LIMIT);
        model.addAttribute("limit", CustomerService.SEARCH_LIMIT);
        return "customer/admin-customers";
    }

    @GetMapping("/{customerId}")
    public String detail(@PathVariable long customerId, Model model) {
        CustomerDetail detail = find(customerId);
        CustomerForm form = new CustomerForm();
        form.setName(detail.summary().name());
        form.setContact(detail.summary().contact() == null ? "" : detail.summary().contact());
        model.addAttribute("form", form);
        showDetail(model, detail);
        return "customer/admin-customer-detail";
    }

    @PostMapping("/{customerId}")
    public String update(@PathVariable long customerId, @ModelAttribute("form") CustomerForm form,
                         BindingResult errors, Model model, RedirectAttributes redirect) {
        CustomerDetail detail = find(customerId);
        try {
            customers.update(customerId, form.getName(), form.getContact());
        } catch (CustomerViolation e) {
            if (errors.getFieldType(e.field()) != null) {
                errors.rejectValue(e.field(), "violation", e.getMessage());
            } else {
                errors.reject("violation", e.getMessage());
            }
            showDetail(model, detail);
            return "customer/admin-customer-detail";
        }
        redirect.addFlashAttribute("message", "得意先の情報を修正しました");
        return "redirect:/admin/customers/" + customerId;
    }

    /** 届け先の削除の確認。削除しても、過去の受注の届け先は変わらない（受注は届け先を複写して持つ）。 */
    @GetMapping("/{customerId}/destinations/{destinationId}/delete")
    public String confirmDeleteDestination(@PathVariable long customerId, @PathVariable long destinationId,
                                           Model model) {
        DestinationView destination = customers.findDestination(customerId, destinationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("customerId", customerId);
        model.addAttribute("destination", destination);
        return "customer/admin-destination-delete";
    }

    @PostMapping("/{customerId}/destinations/{destinationId}/delete")
    public String deleteDestination(@PathVariable long customerId, @PathVariable long destinationId,
                                    RedirectAttributes redirect) {
        if (!customers.deleteDestination(customerId, destinationId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        redirect.addFlashAttribute("message", "届け先を削除しました");
        return "redirect:/admin/customers/" + customerId;
    }

    private CustomerDetail find(long customerId) {
        return customers.detail(customerId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private void showDetail(Model model, CustomerDetail detail) {
        model.addAttribute("customer", detail.summary());
        model.addAttribute("destinations", detail.destinations());
        model.addAttribute("history", orders.listByCustomer(detail.summary().customerId()));
    }
}
