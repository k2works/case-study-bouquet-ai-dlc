package com.example.bouquet.customer.adapter.persistence;

import com.example.bouquet.customer.domain.model.customer.Customer;
import com.example.bouquet.customer.domain.model.customer.CustomerId;
import com.example.bouquet.customer.domain.model.customer.CustomerName;
import com.example.bouquet.customer.domain.model.customer.CustomerRepository;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** 得意先リポジトリの MyBatis 実装 */
@Repository
@SecondaryAdapter
public class MyBatisCustomerRepository implements CustomerRepository {

    private final CustomerMapper mapper;

    public MyBatisCustomerRepository(CustomerMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Customer save(Customer customer) {
        CustomerRow row = new CustomerRow();
        row.setAccountId(customer.accountId());
        row.setName(customer.name().value());
        row.setContact(customer.contact());
        mapper.insert(row);
        return customer.withId(new CustomerId(row.getCustomerId()));
    }

    @Override
    public Optional<Customer> findById(CustomerId id) {
        return Optional.ofNullable(mapper.selectById(id.value())).map(MyBatisCustomerRepository::toDomain);
    }

    @Override
    public Optional<Customer> findByAccountId(long accountId) {
        return Optional.ofNullable(mapper.selectByAccountId(accountId)).map(MyBatisCustomerRepository::toDomain);
    }

    private static Customer toDomain(CustomerRow row) {
        return Customer.restore(new CustomerId(row.getCustomerId()), row.getAccountId(),
                new CustomerName(row.getName()), row.getContact());
    }
}
