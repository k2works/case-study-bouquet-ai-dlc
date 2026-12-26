package com.example.bouquet.order.adapter.web;

import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.OrderViolation;
import com.example.bouquet.order.application.OrderService.PlaceCommand;
import com.example.bouquet.order.application.OrderService.PlaceResult;
import org.springframework.validation.BindingResult;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;

/**
 * 注文の入力を受け付けの依頼にして実行し、結果を画面の誤りに変える補助
 *
 * <p>得意先の画面と、電話注文（スタッフの代理登録）で共有する。
 */
final class OrderFormSupport {

    private OrderFormSupport() {
    }

    static OrderForm newForm(long productId) {
        OrderForm form = new OrderForm();
        form.setProductId(Long.toString(productId));
        form.setOrderKey(UUID.randomUUID().toString());
        return form;
    }

    /**
     * 選んだ届け先を入力済みにする。得意先自身の届け先だけが読める（他の得意先の届け先・数でない指定は、コピーしない）。
     */
    static void copyDestination(com.example.bouquet.customer.application.CustomerService customers, long customerId,
                                String destinationId, OrderForm form) {
        if (destinationId == null) {
            return;
        }
        try {
            customers.findDestination(customerId, Long.parseLong(destinationId.strip())).ifPresent(d -> {
                form.setDestinationName(d.name());
                form.setDestinationAddress(d.address());
                form.setDestinationPhone(d.phone());
            });
        } catch (NumberFormatException e) {
            // 数でない指定は、コピーしない
        }
    }

    /** 注文を受け付ける。受け付けられなければ誤りを記録して null を返す。 */
    static PlaceResult.Placed place(OrderService orders, long customerId, OrderForm form, BindingResult errors,
                                    RejectionSink rejection) {
        long productId;
        try {
            productId = Long.parseLong(form.getProductId().strip());
        } catch (NumberFormatException e) {
            errors.reject("violation", "商品を選んでください");
            return null;
        }
        LocalDate delivery = null;
        if (form.getDeliveryDate() != null && !form.getDeliveryDate().isBlank()) {
            try {
                delivery = LocalDate.parse(form.getDeliveryDate().strip());
            } catch (DateTimeParseException e) {
                errors.rejectValue("deliveryDate", "violation", "届け日は日付（年-月-日）で入力してください");
                return null;
            }
        }
        try {
            PlaceResult result = orders.place(new PlaceCommand(customerId, form.getOrderKey(), productId,
                    form.getDestinationName(), form.getDestinationAddress(), form.getDestinationPhone(), delivery,
                    form.getMessage()));
            if (result instanceof PlaceResult.Rejected rejected) {
                rejection.rejected("「" + rejected.itemName() + "」の在庫が " + rejected.firstShortageDate()
                        + " に足りないため、この届け日ではお受けできません。届け日を変えてお試しください");
                return null;
            }
            return (PlaceResult.Placed) result;
        } catch (OrderViolation e) {
            if (errors.getFieldType(e.field()) != null) {
                errors.rejectValue(e.field(), "violation", e.getMessage());
            } else {
                errors.reject("violation", e.getMessage());
            }
            return null;
        }
    }

    /** 在庫が足りず受け付けられなかった理由の受け渡し。 */
    @FunctionalInterface
    interface RejectionSink {
        void rejected(String message);
    }
}
