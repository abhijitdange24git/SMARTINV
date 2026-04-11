package com.inventory.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

    @Transactional
    public void reconcilePaidOrderInventory(Long orderId) {
        // Recovery stub: the recovered order screens expect this hook,
        // but the original implementation is not available in the repo snapshot.
    }
}
