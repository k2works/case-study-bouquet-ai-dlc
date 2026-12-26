package com.example.bouquet.customer.adapter.persistence;

import com.example.bouquet.customer.domain.model.customer.Customer;
import com.example.bouquet.customer.domain.model.customer.CustomerId;
import com.example.bouquet.customer.domain.model.customer.CustomerName;
import com.example.bouquet.customer.domain.model.customer.CustomerRepository;
import com.example.bouquet.customer.domain.model.customer.CustomerSearch;
import com.example.bouquet.customer.domain.model.customer.Destination;
import com.example.bouquet.customer.domain.model.customer.SavedDestination;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Repository;

import java.util.List;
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
    public void update(Customer customer) {
        CustomerRow row = new CustomerRow();
        row.setCustomerId(customer.id().value());
        row.setName(customer.name().value());
        row.setContact(customer.contact());
        if (mapper.update(row) == 0) {
            throw new EmptyResultDataAccessException("更新する得意先が見つかりません: " + customer.id().value(), 1);
        }
    }

    @Override
    public Optional<Customer> findById(CustomerId id) {
        return Optional.ofNullable(mapper.selectById(id.value())).map(MyBatisCustomerRepository::toDomain);
    }

    @Override
    public Optional<Customer> findByAccountId(long accountId) {
        return Optional.ofNullable(mapper.selectByAccountId(accountId)).map(MyBatisCustomerRepository::toDomain);
    }

    @Override
    public List<Customer> search(CustomerSearch search) {
        String pattern = search.isBlank() ? null : "%" + escapeLike(search.normalizedKeyword()) + "%";
        return mapper.search(pattern, CustomerSearch.LIMIT).stream().map(MyBatisCustomerRepository::toDomain).toList();
    }

    /** LIKE のワイルドカード（% _）と、エスケープの文字（\）を、文字そのものとして扱う。 */
    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    @Override
    public void rememberDestination(CustomerId customerId, Destination destination,
                                    java.time.LocalDateTime usedAt) {
        if (mapper.lockCustomer(customerId.value()) == null) {
            throw new EmptyResultDataAccessException("届け先を保存する得意先が見つかりません: " + customerId.value(), 1);
        }
        DestinationRow row = new DestinationRow();
        row.setCustomerId(customerId.value());
        row.setName(destination.name());
        row.setAddress(destination.address());
        row.setPhone(destination.phone());
        row.setLastUsedAt(usedAt);
        mapper.insertDestinationIfAbsent(row);
        mapper.touchDestination(row);
    }

    @Override
    public List<SavedDestination> destinationsOf(CustomerId customerId) {
        return mapper.selectDestinations(customerId.value()).stream()
                .map(MyBatisCustomerRepository::toDestination).toList();
    }

    @Override
    public Optional<SavedDestination> findDestination(CustomerId customerId, long destinationId) {
        return Optional.ofNullable(mapper.selectDestination(customerId.value(), destinationId))
                .map(MyBatisCustomerRepository::toDestination);
    }

    @Override
    public boolean deleteDestination(CustomerId customerId, long destinationId) {
        return mapper.deleteDestination(customerId.value(), destinationId) > 0;
    }

    private static SavedDestination toDestination(DestinationRow row) {
        return new SavedDestination(row.getDestinationId(),
                new Destination(row.getName(), row.getAddress(), row.getPhone()));
    }

    private static Customer toDomain(CustomerRow row) {
        return Customer.restore(new CustomerId(row.getCustomerId()), row.getAccountId(),
                new CustomerName(row.getName()), row.getContact());
    }
}
