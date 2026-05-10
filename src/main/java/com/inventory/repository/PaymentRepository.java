package com.inventory.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.inventory.entity.Payment;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    List<Payment> findByPurchaseOrderId(Long purchaseOrderId);

    List<Payment> findAllByPurchaseOrderIdIn(Collection<Long> purchaseOrderIds);

    Optional<Payment> findByReferenceId(String referenceId);
}
