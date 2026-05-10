package com.inventory.controller;

import com.inventory.service.PaymentService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/payments")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/create-order")
    public ResponseEntity<Map<String, Object>> createOrder(@RequestBody Map<String, Long> payload) throws Exception {
        Long purchaseOrderId = payload.get("purchaseOrderId");
        if (purchaseOrderId == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "purchaseOrderId is required"));
        }
        return ResponseEntity.ok(paymentService.createRazorpayOrder(purchaseOrderId));
    }

    @PostMapping("/verify")
    public ResponseEntity<Map<String, Object>> verifyPayment(@RequestBody Map<String, String> payload) throws Exception {
        Long purchaseOrderId = Long.valueOf(payload.get("purchaseOrderId"));
        paymentService.verifyAndRecordRazorpayPayment(
                purchaseOrderId,
                payload.get("razorpay_order_id"),
                payload.get("razorpay_payment_id"),
                payload.get("razorpay_signature"));
        return ResponseEntity.ok(Map.of("success", true));
    }
}
