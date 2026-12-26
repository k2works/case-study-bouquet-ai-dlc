package com.example.bouquet.catalog.adapter.web;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.DomainViolation;
import com.example.bouquet.catalog.domain.model.item.Item;
import com.example.bouquet.catalog.domain.model.item.ItemName;
import com.example.bouquet.catalog.domain.model.item.LeadTimeDays;
import com.example.bouquet.catalog.domain.model.item.PurchaseUnit;
import com.example.bouquet.catalog.domain.model.item.ShelfLifeDays;
import com.example.bouquet.catalog.domain.model.supplier.Supplier;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;

/**
 * 単品の一覧・登録・更新（A-01、A-02、A-13）
 */
@Controller
@RequestMapping("/admin/items")
@PrimaryAdapter
public class AdminItemController {

    private final CatalogService service;

    public AdminItemController(CatalogService service) {
        this.service = service;
    }

    /** 一覧の 1 行。仕入先名を添える。 */
    public record Row(Item item, String supplierName) {
    }

    @GetMapping
    public String list(Model model) {
        Map<Long, String> names = new HashMap<>();
        for (Supplier supplier : service.listSuppliers()) {
            names.put(supplier.id().value(), supplier.name().value());
        }
        List<Row> rows = service.listItems().stream()
                .map(item -> new Row(item, names.getOrDefault(item.supplierId().value(), "")))
                .toList();
        model.addAttribute("rows", rows);
        return "admin/catalog/items";
    }

    @GetMapping("/new")
    public String form(Model model) {
        model.addAttribute("form", new ItemForm());
        return formView(model, null);
    }

    @PostMapping
    public String register(@ModelAttribute("form") ItemForm form, BindingResult errors, Model model,
            RedirectAttributes redirect) {
        if (validate(form, errors)) {
            try {
                Item saved = service.registerItem(form.getName(),
                        FormSupport.toInt(form.getShelfLifeDays(), 0), FormSupport.toInt(form.getPurchaseUnit(), 0),
                        FormSupport.toInt(form.getLeadTimeDays(), 0), Long.parseLong(form.getSupplierId().strip()));
                redirect.addFlashAttribute("message", "単品「" + saved.name().value() + "」を登録しました");
                return "redirect:/admin/items";
            } catch (DomainViolation e) {
                FormSupport.record(errors, e);
            } catch (NumberFormatException e) {
                errors.rejectValue("supplierId", "violation", "仕入先を選択してください");
            }
        }
        return formView(model, null);
    }

    /** 更新の画面（A-13）。現在の属性を入力済みで表示する。 */
    @GetMapping("/{itemId}/edit")
    public String editForm(@PathVariable long itemId, Model model) {
        Item item = service.findItem(itemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("form", ItemForm.of(item));
        return formView(model, itemId);
    }

    @PostMapping("/{itemId}")
    public String update(@PathVariable long itemId, @ModelAttribute("form") ItemForm form, BindingResult errors,
            Model model, RedirectAttributes redirect) {
        if (validate(form, errors)) {
            try {
                Item saved = service.updateItem(itemId, form.getName(),
                        FormSupport.toInt(form.getShelfLifeDays(), 0), FormSupport.toInt(form.getPurchaseUnit(), 0),
                        FormSupport.toInt(form.getLeadTimeDays(), 0), Long.parseLong(form.getSupplierId().strip()));
                redirect.addFlashAttribute("message", "単品「" + saved.name().value() + "」を更新しました");
                return "redirect:/admin/items";
            } catch (DomainViolation e) {
                FormSupport.record(errors, e);
            } catch (NumberFormatException e) {
                errors.rejectValue("supplierId", "violation", "仕入先を選択してください");
            }
        }
        return formView(model, itemId);
    }

    private boolean validate(ItemForm form, BindingResult errors) {
        boolean valid = FormSupport.check(errors, () -> new ItemName(form.getName()));
        valid &= FormSupport.check(errors, () -> new ShelfLifeDays(FormSupport.toInt(form.getShelfLifeDays(), 0)));
        valid &= FormSupport.check(errors, () -> new PurchaseUnit(FormSupport.toInt(form.getPurchaseUnit(), 0)));
        valid &= FormSupport.check(errors, () -> new LeadTimeDays(FormSupport.toInt(form.getLeadTimeDays(), 0)));
        valid &= FormSupport.check(errors, () -> {
            if (FormSupport.isBlank(form.getSupplierId())) {
                throw new DomainViolation("supplierId", "仕入先を選択してください");
            }
        });
        return valid;
    }

    /** 登録と更新で共通のフォーム画面。editId が null なら登録、あれば更新。 */
    private String formView(Model model, Long editId) {
        model.addAttribute("suppliers", service.listSuppliers());
        model.addAttribute("editId", editId);
        model.addAttribute("heading", editId == null ? "単品を登録する" : "単品を更新する");
        model.addAttribute("submitLabel", editId == null ? "登録する" : "更新する");
        return "admin/catalog/item-form";
    }
}
