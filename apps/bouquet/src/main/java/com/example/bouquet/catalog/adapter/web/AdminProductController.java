package com.example.bouquet.catalog.adapter.web;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.DomainViolation;
import com.example.bouquet.catalog.domain.model.item.Item;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.catalog.domain.model.product.Price;
import com.example.bouquet.catalog.domain.model.product.Product;
import com.example.bouquet.catalog.domain.model.product.ProductName;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;

/**
 * 商品の一覧と登録（A-04、A-05）
 */
@Controller
@RequestMapping("/admin/products")
@PrimaryAdapter
public class AdminProductController {

    private static final int INITIAL_LINES = 3;

    private final CatalogService service;

    public AdminProductController(CatalogService service) {
        this.service = service;
    }

    /** 一覧の 1 行。構成の単品名を添える。 */
    public record Row(Product product, List<String> composition) {
    }

    @GetMapping
    public String list(Model model) {
        Map<Long, String> names = itemNames();
        List<Row> rows = service.listProducts().stream()
                .map(p -> new Row(p, p.composition().stream()
                        .map(l -> names.getOrDefault(l.itemId().value(), "?") + " × " + l.quantity())
                        .toList()))
                .toList();
        model.addAttribute("rows", rows);
        return "admin/catalog/products";
    }

    @GetMapping("/new")
    public String form(Model model) {
        model.addAttribute("form", ProductForm.blank(INITIAL_LINES));
        model.addAttribute("items", service.listItems());
        return "admin/catalog/product-form";
    }

    /** 構成の行を 1 行足して、入力を保持したまま再表示する。 */
    @PostMapping(params = "addLine")
    public String addLine(@ModelAttribute("form") ProductForm form, Model model) {
        form.getLines().add(new ProductForm.Line());
        model.addAttribute("items", service.listItems());
        return "admin/catalog/product-form";
    }

    @PostMapping
    public String register(@ModelAttribute("form") ProductForm form, BindingResult errors, Model model,
            RedirectAttributes redirect) {
        boolean valid = FormSupport.check(errors, () -> new ProductName(form.getName()));
        valid &= FormSupport.check(errors, () -> new Price(FormSupport.toInt(form.getPrice(), -1)));

        List<CompositionLine> composition = new ArrayList<>();
        for (int i = 0; i < form.getLines().size(); i++) {
            ProductForm.Line line = form.getLines().get(i);
            if (FormSupport.isBlank(line.getItemId()) && FormSupport.isBlank(line.getQuantity())) {
                continue;
            }
            String path = "lines[" + i + "]";
            if (FormSupport.isBlank(line.getItemId())) {
                errors.rejectValue(path + ".itemId", "violation", "単品を選択してください");
                valid = false;
                continue;
            }
            try {
                composition.add(new CompositionLine(new ItemId(Long.parseLong(line.getItemId().strip())),
                        FormSupport.toInt(line.getQuantity(), 0)));
            } catch (DomainViolation e) {
                errors.rejectValue(path + "." + e.field(), "violation", e.getMessage());
                valid = false;
            } catch (NumberFormatException e) {
                errors.rejectValue(path + ".itemId", "violation", "単品を選択してください");
                valid = false;
            }
        }

        if (valid) {
            try {
                Product saved = service.registerProduct(form.getName(), FormSupport.toInt(form.getPrice(), -1),
                        composition);
                redirect.addFlashAttribute("message", "商品「" + saved.name().value() + "」を登録しました");
                return "redirect:/admin/products";
            } catch (DomainViolation e) {
                FormSupport.record(errors, e);
            }
        }
        model.addAttribute("items", service.listItems());
        return "admin/catalog/product-form";
    }

    private Map<Long, String> itemNames() {
        Map<Long, String> names = new HashMap<>();
        for (Item item : service.listItems()) {
            names.put(item.id().value(), item.name().value());
        }
        return names;
    }
}
