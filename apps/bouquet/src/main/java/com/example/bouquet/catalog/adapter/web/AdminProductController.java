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
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;

/**
 * 商品の一覧・登録・更新（A-04、A-05、A-13）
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
        return formView(model, null);
    }

    /** 構成の行を 1 行足して、入力を保持したまま再表示する（登録）。 */
    @PostMapping(params = "addLine")
    public String addLine(@ModelAttribute("form") ProductForm form, Model model) {
        form.getLines().add(new ProductForm.Line());
        return formView(model, null);
    }

    @PostMapping
    public String register(@ModelAttribute("form") ProductForm form, BindingResult errors, Model model,
            RedirectAttributes redirect) {
        List<CompositionLine> composition = new ArrayList<>();
        if (validate(form, errors, composition)) {
            try {
                Product saved = service.registerProduct(form.getName(), FormSupport.toInt(form.getPrice(), -1),
                        composition);
                redirect.addFlashAttribute("message", "商品「" + saved.name().value() + "」を登録しました");
                return "redirect:/admin/products";
            } catch (DomainViolation e) {
                FormSupport.record(errors, e);
            }
        }
        return formView(model, null);
    }

    /** 更新の画面（A-13）。現在の名前・価格・構成を入力済みで表示する。 */
    @GetMapping("/{productId}/edit")
    public String editForm(@PathVariable long productId, Model model) {
        Product product = service.findProduct(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("form", ProductForm.of(product));
        return formView(model, productId);
    }

    /** 構成の行を 1 行足して、入力を保持したまま再表示する（更新）。 */
    @PostMapping(path = "/{productId}", params = "addLine")
    public String addLineWhileEditing(@PathVariable long productId, @ModelAttribute("form") ProductForm form,
            Model model) {
        form.getLines().add(new ProductForm.Line());
        return formView(model, productId);
    }

    @PostMapping("/{productId}")
    public String update(@PathVariable long productId, @ModelAttribute("form") ProductForm form,
            BindingResult errors, Model model, RedirectAttributes redirect) {
        List<CompositionLine> composition = new ArrayList<>();
        if (validate(form, errors, composition)) {
            try {
                Product saved = service.updateProduct(productId, form.getName(),
                        FormSupport.toInt(form.getPrice(), -1), composition);
                redirect.addFlashAttribute("message", "商品「" + saved.name().value() + "」を更新しました");
                return "redirect:/admin/products";
            } catch (DomainViolation e) {
                FormSupport.record(errors, e);
            }
        }
        return formView(model, productId);
    }

    /** 入力を検査し、構成の行を composition に集める。誤りがなければ true。 */
    private boolean validate(ProductForm form, BindingResult errors, List<CompositionLine> composition) {
        boolean valid = FormSupport.check(errors, () -> new ProductName(form.getName()));
        valid &= FormSupport.check(errors, () -> new Price(FormSupport.toInt(form.getPrice(), -1)));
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
        return valid;
    }

    /** 登録と更新で共通のフォーム画面。editId が null なら登録、あれば更新。 */
    private String formView(Model model, Long editId) {
        model.addAttribute("items", service.listItems());
        model.addAttribute("editId", editId);
        model.addAttribute("heading", editId == null ? "商品（花束）を登録する" : "商品を更新する");
        model.addAttribute("submitLabel", editId == null ? "登録する" : "更新する");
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
