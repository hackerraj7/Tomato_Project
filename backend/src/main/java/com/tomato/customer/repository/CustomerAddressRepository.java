package com.tomato.customer.repository;

import com.tomato.customer.domain.CustomerAddress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerAddressRepository extends JpaRepository<CustomerAddress, UUID> {

    List<CustomerAddress> findByCustomerIdOrderByIsDefaultDescCreatedAtDesc(UUID customerId);

    Optional<CustomerAddress> findByIdAndCustomerId(UUID id, UUID customerId);

    long countByCustomerId(UUID customerId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE CustomerAddress a SET a.isDefault = false WHERE a.customerId = :customerId AND a.isDefault = true")
    int clearDefaultForCustomer(@Param("customerId") UUID customerId);
}
