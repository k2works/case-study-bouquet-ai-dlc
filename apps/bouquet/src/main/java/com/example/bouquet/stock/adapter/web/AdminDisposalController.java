package com.example.bouquet.stock.adapter.web;

import com.example.bouquet.stock.application.StockService;
import com.example.bouquet.stock.domain.model.DomainViolation;
import com.example.bouquet.stock.domain.model.disposal.DisposalReason;
import com.example.bouquet.stock.domain.model.lot.Lot;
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
import java.util.List;

/**
 * 廃棄の登録（A-18）
 *
 * <p>単品のロットを選び、数量・理由を指定する。登録後は在庫推移へ戻り、成功メッセージを一度だけ示す。
 */
@Controller
@RequestMapping("/admin/stock/{itemId}/disposals")
@PrimaryAdapter
public class AdminDisposalController {

    private final StockService stock;
    private final Clock clock;

    public AdminDisposalController(StockService stock, Clock clock) {
        this.stock = stock;
        this.clock = clock;
    }

    @GetMapping
    public String form(@PathVariable long itemId, Model model) {
        model.addAttribute("form", new DisposalForm());
        prepare(itemId, model);
        return "admin/stock/disposal-form";
    }

    @PostMapping
    public String register(@PathVariable long itemId, @ModelAttribute("form") DisposalForm form,
                           BindingResult errors, Model model, RedirectAttributes redirect) {
        Long lotId = parse(form.getLotId());
        Integer quantity = parseInt(form.getQuantity());
        if (lotId == null) {
            errors.rejectValue("lotId", "violation", "ロットを選択してください");
        }
        if (quantity == null) {
            errors.rejectValue("quantity", "violation", "数量は 1 以上の整数で入力してください");
        }
        DisposalReason reason = reasonOf(form.getReason());
        if (reason == null) {
            errors.rejectValue("reason", "violation", "理由を選んでください");
        }
        if (!errors.hasErrors()) {
            try {
                stock.dispose(itemId, lotId, quantity, reason, form.getNote());
                redirect.addFlashAttribute("message", "廃棄を登録しました（" + reason.label() + "、数量 " + quantity + "）");
                return "redirect:/admin/stock/" + itemId;
            } catch (DomainViolation e) {
                FormSupport.record(errors, e);
            }
        }
        prepare(itemId, model);
        return "admin/stock/disposal-form";
    }

    private void prepare(long itemId, Model model) {
        try {
            var item = stock.projectionOf(itemId, LocalDate.now(clock), LocalDate.now(clock));
            List<Lot> lots = stock.stockOf(itemId).lots().stream().filter(lot -> lot.quantity() > 0).toList();
            model.addAttribute("itemName", item.itemName());
            model.addAttribute("lots", lots);
        } catch (DomainViolation e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
        model.addAttribute("itemId", itemId);
        model.addAttribute("reasons", DisposalReason.values());
    }

    private static Long parse(String text) {
        try {
            return FormSupport.isBlank(text) ? null : Long.valueOf(text.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer parseInt(String text) {
        try {
            return FormSupport.isBlank(text) ? null : Integer.valueOf(text.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static DisposalReason reasonOf(String text) {
        try {
            return FormSupport.isBlank(text) ? null : DisposalReason.valueOf(text.strip());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
