package com.example.bouquet.customer.application;

import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.customer.domain.model.DomainViolation;
import com.example.bouquet.customer.domain.model.customer.Customer;
import com.example.bouquet.customer.domain.model.customer.CustomerId;
import com.example.bouquet.customer.domain.model.customer.CustomerName;
import com.example.bouquet.customer.domain.model.customer.CustomerRepository;
import com.example.bouquet.customer.domain.model.customer.CustomerSearch;
import com.example.bouquet.customer.domain.model.customer.Destination;
import com.example.bouquet.customer.domain.model.customer.SavedDestination;
import org.jmolecules.architecture.hexagonal.PrimaryPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 得意先の契約
 *
 * <p>得意先を登録し（得意先 ID を発行し）、認証されたログイン ID から得意先 ID を引く（ADR-0002）。
 * 認証は unit-account の契約に任せる。業務ルール違反は {@link CustomerViolation}（アカウントの違反も同じ型で返す）。
 */
@Service
@Transactional
@PrimaryPort
public class CustomerService {

    /** 契約が呼び出し元に返す業務ルール違反。どの項目かを {@link #field()} で示す。 */
    /** 得意先の検索の上限（これ以上は示さない）。画面は、上限に達したことを示す。 */
    public static final int SEARCH_LIMIT = com.example.bouquet.customer.domain.model.customer.CustomerSearch.LIMIT;

    public static class CustomerViolation extends RuntimeException {

        private final String field;

        public CustomerViolation(String field, String message) {
            super(message);
            this.field = field;
        }

        public String field() {
            return field;
        }
    }

    /** 得意先の要約。他の Unit に見せる値。 */
    public record CustomerInfo(long customerId, String name) {
    }

    /** 得意先の一覧・詳細の見出し。個人情報（氏名・連絡先）を含むので、文字列表現に出さない。 */
    public record CustomerSummary(long customerId, String name, String contact, boolean hasAccount) {
        @Override
        public String toString() {
            return "CustomerSummary[id=" + customerId + "]";
        }
    }

    /** 得意先が保存している届け先（コピー・削除の指定に使う ID つき）。個人情報なので、文字列表現に出さない。 */
    public record DestinationView(long destinationId, String name, String address, String phone) {
        @Override
        public String toString() {
            return "DestinationView[id=" + destinationId + "]";
        }
    }

    /** 得意先の詳細（情報と届け先）。注文履歴は、UI が unit-order から取得して合成する（ADR-0002）。 */
    public record CustomerDetail(CustomerSummary summary, List<DestinationView> destinations) {
    }

    private final CustomerRepository customers;
    private final AccountService accounts;

    public CustomerService(CustomerRepository customers, AccountService accounts) {
        this.customers = customers;
        this.accounts = accounts;
    }

    /**
     * 得意先を登録し、得意先 ID を返す。アカウント（ログイン ID・パスワード）も同じトランザクションで作る。
     * どちらかが業務ルールに違反すれば、何も保存しない。
     */
    public long register(String name, String loginId, String rawPassword, String contact) {
        // 氏名の誤りを、アカウントを作る前に検出する
        CustomerName customerName;
        try {
            customerName = new CustomerName(name);
        } catch (DomainViolation e) {
            throw new CustomerViolation(e.field(), e.getMessage());
        }
        long accountId;
        try {
            accountId = accounts.registerCustomer(loginId, rawPassword);
        } catch (AccountService.AccountViolation e) {
            throw new CustomerViolation(e.field(), e.getMessage());
        }
        try {
            return customers.save(Customer.register(accountId, customerName, contact)).id().value();
        } catch (DomainViolation e) {
            throw new CustomerViolation(e.field(), e.getMessage());
        }
    }

    /** ログイン ID から得意先 ID を引く。得意先でない（スタッフ・存在しない）なら空。 */
    @Transactional(readOnly = true)
    public Optional<Long> findCustomerId(String loginId) {
        return accounts.findAccountId(loginId)
                .flatMap(customers::findByAccountId)
                .map(c -> c.id().value());
    }

    @Transactional(readOnly = true)
    public Optional<CustomerInfo> findInfo(long customerId) {
        return customers.findById(new CustomerId(customerId))
                .map(c -> new CustomerInfo(c.id().value(), c.name().value()));
    }

    // ---- 管理（Bolt 6。H8・US-15・US-16） ----

    /** ログインしない得意先（電話の客）を登録し、得意先 ID を返す。氏名・連絡先が必須。 */
    public long registerPhoneCustomer(String name, String contact) {
        try {
            return customers.save(Customer.registerWithoutAccount(new CustomerName(name), contact)).id().value();
        } catch (DomainViolation e) {
            throw new CustomerViolation(e.field(), e.getMessage());
        }
    }

    /**
     * 同じ連絡先の得意先を探す（電話の客の二重登録を防ぐための確認）。ハイフン・空白の違いは同じとみなし、
     * 部分一致は同じとみなさない（連絡先が長いだけの別の得意先は含めない）。連絡先が空なら、いない。
     */
    @Transactional(readOnly = true)
    public List<CustomerSummary> findSameContact(String contact) {
        String wanted = CustomerSearch.normalize(contact == null ? "" : contact);
        if (wanted.isEmpty()) {
            return List.of();
        }
        return customers.search(CustomerSearch.of(contact)).stream()
                .filter(c -> wanted.equals(CustomerSearch.normalize(c.contact() == null ? "" : c.contact())))
                .map(CustomerService::summary).toList();
    }

    /** 氏名・連絡先の部分一致で探す。検索語が空なら全員（上限の件数まで）。 */
    @Transactional(readOnly = true)
    public List<CustomerSummary> search(String keyword) {
        return customers.search(CustomerSearch.of(keyword)).stream().map(CustomerService::summary).toList();
    }

    @Transactional(readOnly = true)
    public Optional<CustomerDetail> detail(long customerId) {
        return customers.findById(new CustomerId(customerId))
                .map(c -> new CustomerDetail(summary(c), destinations(customerId)));
    }

    /** 氏名・連絡先を修正する。誤りがあれば何も更新しない。 */
    public void update(long customerId, String name, String contact) {
        Customer current = customers.findById(new CustomerId(customerId))
                .orElseThrow(() -> new CustomerViolation("customerId", "得意先が見つかりません"));
        try {
            customers.update(current.update(new CustomerName(name), contact));
        } catch (DomainViolation e) {
            throw new CustomerViolation(e.field(), e.getMessage());
        }
    }

    /**
     * 届け先を得意先に保存する（注文の成立時に、unit-order が呼ぶ）。同じ内容は 1 件にまとまる（冪等）。
     * 注文と同じトランザクションの中で呼ばれる。
     */
    public void rememberDestination(long customerId, String name, String address, String phone,
                                    java.time.LocalDateTime usedAt) {
        Destination destination;
        try {
            destination = new Destination(name, address, phone);
        } catch (DomainViolation e) {
            throw new CustomerViolation(e.field(), e.getMessage());
        }
        if (customers.findById(new CustomerId(customerId)).isEmpty()) {
            throw new CustomerViolation("customerId", "得意先が見つかりません");
        }
        customers.rememberDestination(new CustomerId(customerId), destination, usedAt);
    }

    /** 得意先の届け先。新しく保存した順。 */
    @Transactional(readOnly = true)
    public List<DestinationView> destinations(long customerId) {
        return customers.destinationsOf(new CustomerId(customerId)).stream().map(CustomerService::view).toList();
    }

    /** 得意先の届け先を 1 件。他の得意先の届け先は返さない。 */
    @Transactional(readOnly = true)
    public Optional<DestinationView> findDestination(long customerId, long destinationId) {
        return customers.findDestination(new CustomerId(customerId), destinationId).map(CustomerService::view);
    }

    /** 届け先を削除する。過去の受注は届け先を複写して持つので、変わらない。消したら true。 */
    public boolean deleteDestination(long customerId, long destinationId) {
        return customers.deleteDestination(new CustomerId(customerId), destinationId);
    }

    private static CustomerSummary summary(Customer c) {
        return new CustomerSummary(c.id().value(), c.name().value(), c.contact(), c.hasAccount());
    }

    private static DestinationView view(SavedDestination saved) {
        Destination d = saved.destination();
        return new DestinationView(saved.id(), d.name(), d.address(), d.phone());
    }
}
