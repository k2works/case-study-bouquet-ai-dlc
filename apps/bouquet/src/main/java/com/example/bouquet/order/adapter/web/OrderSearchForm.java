package com.example.bouquet.order.adapter.web;

import com.example.bouquet.order.domain.model.DomainViolation;
import com.example.bouquet.order.domain.model.order.OrderSearch;
import com.example.bouquet.order.domain.model.order.OrderStatus;
import org.springframework.validation.BindingResult;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * 受注の絞り込みの入力（A-14）
 *
 * <p>画面の入力はすべて文字列で受ける（誤りを入力のまま戻すため）。空の条件は、絞り込まない。
 */
public class OrderSearchForm {

    private String shipFrom = "";
    private String shipTo = "";
    private String deliveryFrom = "";
    private String deliveryTo = "";
    private String status = "";

    /**
     * 入力を検査して絞り込みの条件にする。誤りがあれば、項目の誤りとして記録して null を返す
     * （誤った条件のまま、全件を出さない）。
     */
    OrderSearch toSearch(BindingResult errors) {
        LocalDate shipFromDate = date(shipFrom, "shipFrom", "出荷日（開始）", errors);
        LocalDate shipToDate = date(shipTo, "shipTo", "出荷日（終了）", errors);
        LocalDate deliveryFromDate = date(deliveryFrom, "deliveryFrom", "届け日（開始）", errors);
        LocalDate deliveryToDate = date(deliveryTo, "deliveryTo", "届け日（終了）", errors);
        OrderStatus statusValue = null;
        if (status != null && !status.isBlank()) {
            try {
                statusValue = OrderStatus.valueOf(status.strip());
            } catch (IllegalArgumentException e) {
                errors.rejectValue("status", "violation", "状態を選んでください");
            }
        }
        if (errors.hasErrors()) {
            return null;
        }
        try {
            return OrderSearch.of(shipFromDate, shipToDate, deliveryFromDate, deliveryToDate, statusValue);
        } catch (DomainViolation e) {
            errors.rejectValue("shipDateTo".equals(e.field()) ? "shipTo" : "deliveryTo", "violation", e.getMessage());
            return null;
        }
    }

    private static LocalDate date(String text, String field, String label, BindingResult errors) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text.strip());
        } catch (DateTimeParseException e) {
            errors.rejectValue(field, "violation", label + "は 2026-06-10 の形式で入力してください");
            return null;
        }
    }

    public String getShipFrom() { return shipFrom; }
    public void setShipFrom(String shipFrom) { this.shipFrom = shipFrom; }
    public String getShipTo() { return shipTo; }
    public void setShipTo(String shipTo) { this.shipTo = shipTo; }
    public String getDeliveryFrom() { return deliveryFrom; }
    public void setDeliveryFrom(String deliveryFrom) { this.deliveryFrom = deliveryFrom; }
    public String getDeliveryTo() { return deliveryTo; }
    public void setDeliveryTo(String deliveryTo) { this.deliveryTo = deliveryTo; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
