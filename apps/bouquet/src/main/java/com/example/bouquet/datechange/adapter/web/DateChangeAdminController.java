package com.example.bouquet.datechange.adapter.web;

import com.example.bouquet.datechange.application.DateChangeService;
import com.example.bouquet.datechange.application.DateChangeService.DateChangeViolation;
import com.example.bouquet.datechange.application.DateChangeService.DecisionResult;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.Clock;
import java.time.LocalDate;

/**
 * スタッフの届け日変更の判断（A-15）
 *
 * <p>申込中の一覧と、判断の画面（在庫推移・確定できるか）、確定・不可。受注担当とオーナーだけが使える。
 * 結果は PRG で一覧へ戻って示す。在庫が足りないときは、申込は不可になり、受注と確保は変わらない。
 */
@Controller
@RequestMapping("/admin/date-change-requests")
@PrimaryAdapter
public class DateChangeAdminController {

    private final DateChangeService changes;
    private final Clock clock;

    public DateChangeAdminController(DateChangeService changes, Clock clock) {
        this.changes = changes;
        this.clock = clock;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("closedRequests", changes.closeExpired());
        model.addAttribute("requests", changes.openRequests());
        // 元の出荷日（届け日の前日）が明日以前の申込は、本日中に判断する（届け日が今日から 2 日後まで）
        model.addAttribute("urgentLimit", LocalDate.now(clock).plusDays(2));
        return "datechange/admin-date-change-requests";
    }

    @GetMapping("/{requestId}")
    public String decision(@PathVariable long requestId, Model model) {
        changes.closeExpired();
        model.addAttribute("decision", changes.decisionView(requestId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "datechange/admin-date-change-decision";
    }

    @PostMapping("/{requestId}/confirm")
    public String confirm(Principal principal, @PathVariable long requestId, RedirectAttributes redirect) {
        try {
            report(changes.confirm(requestId, principal.getName()), requestId, redirect);
        } catch (DateChangeViolation e) {
            // 判断の途中で他の操作が先に決めた、あるいは申込がない
            if (changes.findRequest(requestId).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/date-change-requests";
    }

    @PostMapping("/{requestId}/reject")
    public String reject(Principal principal, @PathVariable long requestId, RedirectAttributes redirect) {
        try {
            report(changes.reject(requestId, principal.getName()), requestId, redirect);
        } catch (DateChangeViolation e) {
            if (changes.findRequest(requestId).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/date-change-requests";
    }

    private void report(DecisionResult result, long requestId, RedirectAttributes redirect) {
        String order = changes.findRequest(requestId).map(r -> "（受注 " + r.orderId() + "）").orElse("");
        switch (result) {
            case DecisionResult.Confirmed ignored ->
                    redirect.addFlashAttribute("message", "届け日の変更を確定しました" + order);
            case DecisionResult.Rejected ignored ->
                    redirect.addFlashAttribute("message", "届け日の変更を不可にしました" + order);
            case DecisionResult.ShortOfStock s -> redirect.addFlashAttribute("error",
                    s.itemName() + "の在庫が " + s.firstShortageDate() + " に足りないため確定できませんでした。"
                            + "申込は不可にしました" + order);
            case DecisionResult.Expired ignored -> redirect.addFlashAttribute("error",
                    "出荷日の当日以降（または出荷済）のため、確定できませんでした。申込は不可にしました" + order);
            case DecisionResult.AlreadyDecided a ->
                    redirect.addFlashAttribute("error", "この申込はすでに判断済み（" + a.statusLabel() + "）です");
        }
    }
}
