package com.example.bouquet.procurement.adapter.web;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.application.CatalogService.ItemInfo;
import com.example.bouquet.catalog.application.CatalogService.SupplierInfo;
import com.example.bouquet.procurement.application.ProcurementService;
import com.example.bouquet.procurement.domain.model.DomainViolation;
import com.example.bouquet.procurement.domain.model.purchaseorder.OrderStatus;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrder;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 発注の一覧と登録（A-07）
 *
 * <p>発注は人の操作でのみ登録する（BR-08）。登録に成功すると、仕入先に伝える内容（単品・数量・入荷予定日）を示す。
 * メールなどの外部連携はしない（P8）。
 */
@Controller
@RequestMapping("/admin/purchase-orders")
@PrimaryAdapter
public class AdminPurchaseOrderController {

    private final ProcurementService procurement;
    private final CatalogService catalog;
    private final Clock clock;

    public AdminPurchaseOrderController(ProcurementService procurement, CatalogService catalog, Clock clock) {
        this.procurement = procurement;
        this.catalog = catalog;
        this.clock = clock;
    }

    /** 一覧の 1 行。単品名・仕入先名を添え、入荷予定日を過ぎた入荷待ちを示す。 */
    public record Row(PurchaseOrder order, String itemName, String supplierName, boolean overdue) {
    }

    /** 単品の選択肢。 */
    public record ItemOption(long id, String label) {
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("form", new PurchaseOrderForm());
        prepare(model);
        return "admin/procurement/purchase-orders";
    }

    @PostMapping
    public String place(@ModelAttribute("form") PurchaseOrderForm form, BindingResult errors, Model model,
                        RedirectAttributes redirect) {
        Long itemId = FormSupport.toLong(form.getItemId());
        Integer quantity = FormSupport.toInt(form.getQuantity());
        LocalDate expectedDate = FormSupport.toDate(form.getExpectedDate());
        if (itemId == null) {
            errors.rejectValue("itemId", "violation", "単品を選択してください");
        }
        if (quantity == null) {
            errors.rejectValue("quantity", "violation", "数量は整数で入力してください");
        }
        if (expectedDate == null) {
            errors.rejectValue("expectedDate", "violation", "入荷予定日を yyyy-MM-dd の形式で入力してください");
        }
        if (!errors.hasErrors()) {
            ItemInfo item = catalog.findItemInfo(itemId).orElse(null);
            if (item == null) {
                errors.rejectValue("itemId", "violation", "登録されていない単品です");
            } else {
                try {
                    procurement.place(itemId, item.supplierId(), quantity, expectedDate);
                    redirect.addFlashAttribute("message", "発注を登録しました。仕入先「" + supplierName(item.supplierId())
                            + "」に伝える内容: 単品「" + item.name() + "」、数量 " + quantity
                            + "、入荷予定日 " + expectedDate);
                    return "redirect:/admin/purchase-orders";
                } catch (DomainViolation e) {
                    FormSupport.record(errors, e);
                }
            }
        }
        prepare(model);
        return "admin/procurement/purchase-orders";
    }

    private void prepare(Model model) {
        Map<Long, String> suppliers = supplierNames();
        Map<Long, String> items = new HashMap<>();
        LocalDate today = LocalDate.now(clock);
        List<ItemOption> options = catalog.listItemInfos().stream().map(item -> {
            items.put(item.itemId(), item.name());
            // 発注の条件（購入単位の倍数、リードタイム以降）を、選ぶときに見えるようにする
            return new ItemOption(item.itemId(),
                    item.name() + "（" + suppliers.getOrDefault(item.supplierId(), "") + "）"
                            + "購入単位 " + item.purchaseUnit() + "・リードタイム " + item.leadTimeDays() + " 日"
                            + "・最短の入荷予定日 " + today.plusDays(item.leadTimeDays()));
        }).toList();
        List<Row> rows = procurement.list().stream()
                .map(o -> new Row(o, items.getOrDefault(o.itemId(), ""), suppliers.getOrDefault(o.supplierId(), ""),
                        o.status() == OrderStatus.ORDERED && o.expectedDate().isBefore(today)))
                .toList();
        model.addAttribute("rows", rows);
        model.addAttribute("itemOptions", options);
    }

    private String supplierName(long supplierId) {
        return supplierNames().getOrDefault(supplierId, "");
    }

    private Map<Long, String> supplierNames() {
        Map<Long, String> names = new HashMap<>();
        for (SupplierInfo supplier : catalog.listSupplierInfos()) {
            names.put(supplier.supplierId(), supplier.name());
        }
        return names;
    }
}
