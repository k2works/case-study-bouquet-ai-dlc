package com.example.bouquet.customer.domain.model.customer;

import org.jmolecules.architecture.hexagonal.SecondaryPort;
import org.jmolecules.ddd.annotation.Repository;

import java.util.List;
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

    /** 氏名・連絡先を更新する。更新する得意先がなければ例外にする（更新件数が 0）。 */
    void update(Customer customer);

    /** 氏名・連絡先の部分一致で探す。氏名の順で、{@link CustomerSearch#LIMIT} 件まで。 */
    List<Customer> search(CustomerSearch search);

    /** 届け先を得意先に保存する。同じ内容がすでにあれば何もしない（冪等。同時の保存で重複しない）。 */
    void rememberDestination(CustomerId customerId, Destination destination, java.time.LocalDateTime usedAt);

    /** 得意先の届け先。新しく保存した順。 */
    List<SavedDestination> destinationsOf(CustomerId customerId);

    /** 得意先の届け先を 1 件。他の得意先の届け先は返さない。 */
    Optional<SavedDestination> findDestination(CustomerId customerId, long destinationId);

    /** 得意先の届け先を削除する。消したら true。他の得意先の届け先、すでにないものは消さずに false。 */
    boolean deleteDestination(CustomerId customerId, long destinationId);
}
