package com.example.bouquet.catalog.adapter.web;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.DomainViolation;
import com.example.bouquet.catalog.domain.model.supplier.Supplier;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;

/**
 * 仕入先の一覧と登録（A-03）
 */
@Controller
@RequestMapping("/admin/suppliers")
@PrimaryAdapter
public class AdminSupplierController {

    private final CatalogService service;

    public AdminSupplierController(CatalogService service) {
        this.service = service;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("form", new SupplierForm());
        model.addAttribute("suppliers", service.listSuppliers());
        return "admin/catalog/suppliers";
    }

    @PostMapping
    public String register(@ModelAttribute("form") SupplierForm form, BindingResult errors, Model model,
            RedirectAttributes redirect) {
        try {
            Supplier saved = service.registerSupplier(form.getName(), blankToNull(form.getContact()));
            redirect.addFlashAttribute("message", "仕入先「" + saved.name().value() + "」を登録しました");
            return "redirect:/admin/suppliers";
        } catch (DomainViolation e) {
            FormSupport.record(errors, e);
            model.addAttribute("suppliers", service.listSuppliers());
            return "admin/catalog/suppliers";
        }
    }

    private static String blankToNull(String text) {
        return FormSupport.isBlank(text) ? null : text.strip();
    }
}
