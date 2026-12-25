package com.example.bouquet.customer.domain.model.customer;

import org.jmolecules.architecture.hexagonal.SecondaryPort;
import org.jmolecules.ddd.annotation.Repository;

import java.util.Optional;

/**
 * 得意先リポジトリ
 *
 * <p>ドメインが定義するポート。実装は永続化のアダプターが持つ。
 */
@Repository
@SecondaryPort
public interface CustomerRepository {

    /** 新しい得意先を保存し、採番された ID を持つ得意先を返す。 */
    Customer save(Customer customer);

    Optional<Customer> findById(CustomerId id);

    Optional<Customer> findByAccountId(long accountId);
}
