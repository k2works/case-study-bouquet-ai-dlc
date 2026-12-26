package com.example.bouquet.shipping.adapter.web;

import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.shipping.application.ShippingService;
import com.example.bouquet.shipping.application.ShippingService.RegisterResult;
import com.example.bouquet.shipping.application.ShippingService.ShippingViolation;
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

/**
 * 出荷一覧（A-11）
 *
 * <p>出荷日が今日の受注と、必要な単品の数量、出荷日が過ぎて受注済のままの受注（出荷漏れ）を表示する。
 * 出荷の登録は取り消せないため、確認の画面を挟み、登録は POST のあと一覧へ戻す（PRG）。
 */
@Controller
@RequestMapping("/admin/shipments")
@PrimaryAdapter
public class AdminShipmentController {

    private final ShippingService shipping;
    private final OrderService orders;

    public AdminShipmentController(ShippingService shipping, OrderService orders) {
        this.shipping = shipping;
        this.orders = orders;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("board", shipping.board());
        return "shipping/admin-shipments";
    }

    @GetMapping("/{orderId}/confirm")
    public String confirm(@PathVariable long orderId, Model model) {
        model.addAttribute("order", orders.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "受注がありません")));
        return "shipping/admin-shipment-confirm";
    }

    @PostMapping("/{orderId}")
    public String register(@PathVariable long orderId, RedirectAttributes redirect) {
        try {
            RegisterResult result = shipping.register(orderId);
            switch (result) {
                case RegisterResult.Registered registered ->
                        redirect.addFlashAttribute("message", "受注 " + orderId + destinationNote(orderId)
                                + "の出荷を登録しました");
                case RegisterResult.AlreadyShipped alreadyShipped ->
                        redirect.addFlashAttribute("message", "受注 " + orderId + destinationNote(orderId)
                                + "はすでに出荷済です（二重には登録されていません）");
                case RegisterResult.Insufficient insufficient ->
                        redirect.addFlashAttribute("error", "「" + insufficient.itemName() + "」が足りないため、"
                                + "出荷を登録できません（使える数量 " + insufficient.available() + "、必要な数量 "
                                + insufficient.required() + "）。在庫を確かめてください");
            }
        } catch (ShippingViolation e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/shipments";
    }

    /** 取り違えを防ぐため、メッセージに届け先の名前を添える。受注が読めなければ、空白だけを返す。 */
    private String destinationNote(long orderId) {
        return orders.findById(orderId).map(o -> "（届け先 " + o.destinationName() + "）").orElse(" ");
    }
}
