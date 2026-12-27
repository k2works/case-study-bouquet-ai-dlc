package com.example.bouquet.datechange.adapter.web;

import com.example.bouquet.datechange.application.DateChangeService;
import com.example.bouquet.datechange.application.DateChangeService.StatusView;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Optional;
import java.util.Set;

/**
 * 受注・注文履歴の画面に、届け日の変更の結果を示すための読み取り口
 *
 * <p>{@code order} は {@code datechange} に依存しない（B1）。そのため、受注の画面（Thymeleaf）は、この
 * 画面部品（{@code datechange/status} の fragment）を差し込んで使い、状態は {@code dateChanges} 経由で読む。
 * 値は、画面が使うときに初めて読む（使わない画面では、何も読まない）。
 */
@ControllerAdvice(basePackages = "com.example.bouquet.order.adapter.web")
class DateChangeStatusAdvice {

    private final ObjectProvider<DateChangeService> service;

    DateChangeStatusAdvice(ObjectProvider<DateChangeService> service) {
        this.service = service;
    }

    @ModelAttribute("dateChanges")
    Lookup dateChanges() {
        return new Lookup(service);
    }

    /** 画面から呼ぶ読み取り。申込中の受注の一覧は、1 回の表示で 1 度だけ読む。 */
    public static final class Lookup {

        private final ObjectProvider<DateChangeService> service;
        private Set<Long> open;
        private final java.util.Map<Long, StatusView> statuses = new java.util.HashMap<>();

        private Lookup(ObjectProvider<DateChangeService> service) {
            this.service = service;
        }

        public boolean isOpen(long orderId) {
            DateChangeService s = service.getIfAvailable();
            if (s == null) {
                return false;
            }
            if (open == null) {
                open = s.openOrderIds();
            }
            return open.contains(orderId);
        }

        /** 申込中の申込の番号（判断の画面への直接のリンク用）。なければ null。 */
        public Long requestId(long orderId) {
            DateChangeService s = service.getIfAvailable();
            return s == null ? null : s.openRequestIdOf(orderId).orElse(null);
        }

        public StatusView status(long orderId) {
            // 同じ画面で何度も呼ばれるので、受注ごとに 1 回だけ読む
            return statuses.computeIfAbsent(orderId, id -> {
                DateChangeService s = service.getIfAvailable();
                Optional<StatusView> status = s == null ? Optional.empty() : s.statusOf(id);
                return status.orElse(null);
            });
        }
    }
}
