package com.example.bouquet.procurement.adapter.web;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.procurement.application.ProcurementService;
import com.example.bouquet.procurement.domain.model.DomainViolation;
import com.example.bouquet.procurement.domain.model.purchaseorder.Arrival;
import com.example.bouquet.procurement.domain.model.purchaseorder.OrderStatus;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrder;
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

import java.time.Clock;
import java.time.LocalDate;

/**
 * 入荷の登録（A-08）
 *
 * <p>受取数量は発注の数量と違ってもよい。登録に成功すると、受取数量と差異（受取 − 発注）を示す。
 */
@Controller
@RequestMapping("/admin/purchase-orders/{id}/arrival")
@PrimaryAdapter
public class AdminArrivalController {

    private final ProcurementService procurement;
    private final CatalogService catalog;
    private final Clock clock;

    public AdminArrivalController(ProcurementService procurement, CatalogService catalog, Clock clock) {
        this.procurement = procurement;
        this.catalog = catalog;
        this.clock = clock;
    }

    @GetMapping
    public String form(@PathVariable long id, Model model, RedirectAttributes redirect) {
        PurchaseOrder order = find(id);
        if (order.status() == OrderStatus.RECEIVED) {
            redirect.addFlashAttribute("error", "この発注はすでに入荷済です");
            return "redirect:/admin/purchase-orders";
        }
        ArrivalForm form = new ArrivalForm();
        form.setArrivalDate(LocalDate.now(clock).toString());
        form.setQuantity(String.valueOf(order.quantity()));
        model.addAttribute("form", form);
        prepare(order, model);
        return "admin/procurement/arrival-form";
    }

    @PostMapping
    public String register(@PathVariable long id, @ModelAttribute("form") ArrivalForm form, BindingResult errors,
                           Model model, RedirectAttributes redirect) {
        PurchaseOrder order = find(id);
        LocalDate arrivalDate = FormSupport.toDate(form.getArrivalDate());
        Integer quantity = FormSupport.toInt(form.getQuantity());
        if (arrivalDate == null) {
            errors.rejectValue("arrivalDate", "violation", "入荷日を yyyy-MM-dd の形式で入力してください");
        }
        if (quantity == null) {
            errors.rejectValue("quantity", "violation", "受取数量は整数で入力してください");
        }
        if (!errors.hasErrors()) {
            try {
                PurchaseOrder received = procurement.receive(id, arrivalDate, quantity, form.getNote());
                Arrival arrival = received.arrival().orElseThrow();
                redirect.addFlashAttribute("message", "入荷を登録しました（受取数量 " + arrival.quantity()
                        + "、差異 " + arrival.difference() + "）");
                return "redirect:/admin/purchase-orders";
            } catch (DomainViolation e) {
                FormSupport.record(errors, e);
            }
        }
        prepare(order, model);
        return "admin/procurement/arrival-form";
    }

    private PurchaseOrder find(long id) {
        return procurement.find(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "発注がありません"));
    }

    private void prepare(PurchaseOrder order, Model model) {
        String itemName = catalog.findItemInfo(order.itemId())
                .map(CatalogService.ItemInfo::name).orElse("");
        model.addAttribute("order", order);
        model.addAttribute("itemName", itemName);
        model.addAttribute("orderId", order.id().value());
    }
}
