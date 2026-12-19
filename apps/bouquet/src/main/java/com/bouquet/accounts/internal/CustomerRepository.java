package com.bouquet.accounts.internal;

import java.util.Optional;
import org.springframework.data.repository.Repository;

/** 得意先の読み書きです。 */
interface CustomerRepository extends Repository<Customer, Long> {

  Customer save(Customer customer);

  Optional<Customer> findById(long customerId);

  Optional<Customer> findByEmail(String email);
}
