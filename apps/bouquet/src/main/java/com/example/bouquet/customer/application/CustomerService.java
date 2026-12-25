package com.example.bouquet.customer.application;

import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.customer.domain.model.DomainViolation;
import com.example.bouquet.customer.domain.model.customer.Customer;
import com.example.bouquet.customer.domain.model.customer.CustomerId;
import com.example.bouquet.customer.domain.model.customer.CustomerName;
import com.example.bouquet.customer.domain.model.customer.CustomerRepository;
import org.jmolecules.architecture.hexagonal.PrimaryPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
}
