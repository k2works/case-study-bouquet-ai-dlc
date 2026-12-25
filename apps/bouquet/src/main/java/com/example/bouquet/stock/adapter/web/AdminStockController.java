package com.example.bouquet.stock.adapter.web;

import com.example.bouquet.stock.application.StockService;
import com.example.bouquet.stock.application.StockService.ItemProjection;
import com.example.bouquet.stock.domain.model.DomainViolation;
import com.example.bouquet.stock.domain.model.lot.Lot;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * 在庫推移（A-06）
 *
 * <p>単品を指定しないときは、すべての単品を表示する。期間の既定は今日から 30 日（NFR-P-03）。
 */
@Controller
@RequestMapping("/admin/stock")
@PrimaryAdapter
public class AdminStockController {

    static final int DEFAULT_DAYS = 30;

    private final StockService stock;
    private final Clock clock;

    public AdminStockController(StockService stock, Clock clock) {
        this.stock = stock;
        this.clock = clock;
    }

    @GetMapping
    public String all(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                      Model model) {
        LocalDate start = from == null ? LocalDate.now(clock) : from;
        LocalDate end = periodEnd(start, to);
        List<ItemProjection> items = stock.projectAll(start, end);
        model.addAttribute("items", items);
        model.addAttribute("from", start);
        model.addAttribute("to", end);
        return "admin/stock/stock";
    }

    @GetMapping("/{itemId}")
    public String one(@PathVariable long itemId,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                      Model model) {
        LocalDate start = from == null ? LocalDate.now(clock) : from;
        LocalDate end = periodEnd(start, to);
        try {
            ItemProjection item = stock.projectionOf(itemId, start, end);
            List<Lot> lots = stock.stockOf(itemId).lots().stream().filter(lot -> lot.quantity() > 0).toList();
            model.addAttribute("items", List.of(item));
            model.addAttribute("lots", lots);
            model.addAttribute("itemId", itemId);
        } catch (DomainViolation e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
        model.addAttribute("from", start);
        model.addAttribute("to", end);
        return "admin/stock/stock";
    }

    private static LocalDate periodEnd(LocalDate start, LocalDate to) {
        return to == null || to.isBefore(start) ? start.plusDays(DEFAULT_DAYS - 1) : to;
    }
}
