package com.example.bouquet.order.adapter.web;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.application.CatalogService.ProductInfo;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.OrderView;
import com.example.bouquet.order.application.OrderService.PlaceResult;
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

import java.security.Principal;

/**
 * 得意先の注文（商品の一覧・注文・自分の注文の一覧と詳細）
 *
 * <p>得意先は、認証されたログイン ID から決まる。他の得意先の注文は、存在しないものとして扱う（NFR-S-02）。
 */
@Controller
@RequestMapping("/shop")
@PrimaryAdapter
public class ShopController {

    private final OrderService orders;
    private final CatalogService catalog;
    private final CustomerService customers;

    public ShopController(OrderService orders, CatalogService catalog, CustomerService customers) {
        this.orders = orders;
        this.catalog = catalog;
        this.customers = customers;
    }

    @GetMapping("/products")
    public String products(Model model) {
        model.addAttribute("products", catalog.listProductInfos());
        return "order/shop-products";
    }

    /** 注文の入力。destinationId を渡すと、自分の過去の届け先を入力済みにする（US-15）。 */
    @GetMapping("/products/{productId}/order")
    public String orderForm(Principal principal, @PathVariable long productId,
                            @RequestParam(required = false) String destinationId, Model model) {
        OrderForm form = OrderFormSupport.newForm(productId);
        long customerId = customerId(principal);
        copyDestination(customerId, destinationId, form);
        showForm(model, customerId, productId, form);
        return "order/shop-order-form";
    }

    @PostMapping("/orders")
    public String place(Principal principal, @ModelAttribute("form") OrderForm form, BindingResult errors,
                        Model model, RedirectAttributes redirect) {
        long customerId = customerId(principal);
        String[] rejection = new String[1];
        PlaceResult.Placed placed = OrderFormSupport.place(orders, customerId, form, errors, m -> rejection[0] = m);
        if (placed == null) {
            model.addAttribute("rejection", rejection[0]);
            long productId = parseProductId(form.getProductId());
            showForm(model, customerId, productId, form);
            return "order/shop-order-form";
        }
        redirect.addFlashAttribute("message", placed.duplicate()
                ? "この注文は、すでに受け付けています" : "ご注文を受け付けました");
        return "redirect:/shop/orders/" + placed.orderId();
    }

    @GetMapping("/orders")
    public String list(Principal principal, Model model) {
        model.addAttribute("orders", orders.listByCustomer(customerId(principal)));
        return "order/shop-orders";
    }

    @GetMapping("/orders/{orderId}")
    public String detail(Principal principal, @PathVariable long orderId, Model model) {
        OrderView view = orders.findForCustomer(customerId(principal), orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("order", view);
        return "order/shop-order-detail";
    }

    private void showForm(Model model, long customerId, long productId, OrderForm form) {
        ProductInfo product = catalog.findProductInfo(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("form", form);
        model.addAttribute("product", product);
        model.addAttribute("destinations", customers.destinations(customerId));
    }

    /** 選んだ届け先を入力済みにする。自分の届け先だけが読める（他の得意先の届け先は、読めない扱い）。 */
    private void copyDestination(long customerId, String destinationId, OrderForm form) {
        if (destinationId == null) {
            return;
        }
        try {
            customers.findDestination(customerId, Long.parseLong(destinationId.strip())).ifPresent(d -> {
                form.setDestinationName(d.name());
                form.setDestinationAddress(d.address());
                form.setDestinationPhone(d.phone());
            });
        } catch (NumberFormatException e) {
            // 数でない指定は、コピーしない
        }
    }

    private long customerId(Principal principal) {
        return customers.findCustomerId(principal.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }

    private static long parseProductId(String text) {
        try {
            return Long.parseLong(text.strip());
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }
}
