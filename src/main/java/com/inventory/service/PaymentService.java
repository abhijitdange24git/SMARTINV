package com.inventory.service;

import com.inventory.entity.Inventory;
import com.inventory.entity.OrderStatus;
import com.inventory.entity.Payment;
import com.inventory.entity.PaymentMethod;
import com.inventory.entity.PaymentStatus;
import com.inventory.entity.Product;
import com.inventory.entity.PurchaseOrder;
import com.inventory.entity.PurchaseOrderItem;
import com.inventory.repository.InventoryRepository;
import com.inventory.repository.PaymentRepository;
import com.inventory.repository.PurchaseOrderRepository;
import com.razorpay.RazorpayClient;
import com.razorpay.Utils;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PurchaseOrderRepository orderRepository;
    private final InventoryRepository inventoryRepository;
    private final String razorpayKeyId;
    private final String razorpayKeySecret;
    private final long maxAmountPaise;

    public PaymentService(PaymentRepository paymentRepository,
                          PurchaseOrderRepository orderRepository,
                          InventoryRepository inventoryRepository,
                          @Value("${razorpay.key.id}") String razorpayKeyId,
                          @Value("${razorpay.key.secret}") String razorpayKeySecret,
                          @Value("${razorpay.max.amount.paise:1000000000}") long maxAmountPaise) {
        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
        this.inventoryRepository = inventoryRepository;
        this.razorpayKeyId = razorpayKeyId;
        this.razorpayKeySecret = razorpayKeySecret;
        this.maxAmountPaise = maxAmountPaise;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> createRazorpayOrder(Long purchaseOrderId) throws Exception {
        PurchaseOrder purchaseOrder = orderRepository.findByIdWithDetails(purchaseOrderId)
                .orElseThrow(() -> new RuntimeException("Purchase order not found"));

        if (!canAcceptPayment(purchaseOrder)) {
            throw new RuntimeException("This purchase order is not eligible for payment");
        }

        long amountPaise = toPaise(purchaseOrder.getTotalAmount());
        if (amountPaise <= 0) {
            throw new RuntimeException("Purchase order amount must be greater than zero");
        }
        if (amountPaise > maxAmountPaise) {
            throw new RuntimeException("Purchase order amount exceeds the configured Razorpay limit");
        }

        JSONObject request = new JSONObject();
        request.put("amount", amountPaise);
        request.put("currency", "INR");
        request.put("receipt", "po_" + purchaseOrder.getId());

        RazorpayClient razorpayClient = new RazorpayClient(razorpayKeyId, razorpayKeySecret);
        com.razorpay.Order razorpayOrder = razorpayClient.orders.create(request);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("key", razorpayKeyId);
        response.put("orderId", razorpayOrder.get("id"));
        response.put("amount", amountPaise);
        response.put("currency", "INR");
        response.put("purchaseOrderId", purchaseOrder.getId());
        response.put("name", "SmartInv");
        response.put("description", "Purchase Order #PO-" + purchaseOrder.getId());
        return response;
    }

    @Transactional
    public void verifyAndRecordRazorpayPayment(Long purchaseOrderId,
                                               String razorpayOrderId,
                                               String razorpayPaymentId,
                                               String razorpaySignature) throws Exception {
        JSONObject signaturePayload = new JSONObject();
        signaturePayload.put("razorpay_order_id", razorpayOrderId);
        signaturePayload.put("razorpay_payment_id", razorpayPaymentId);
        signaturePayload.put("razorpay_signature", razorpaySignature);

        if (!Utils.verifyPaymentSignature(signaturePayload, razorpayKeySecret)) {
            throw new RuntimeException("Payment signature verification failed");
        }

        PurchaseOrder purchaseOrder = orderRepository.findByIdWithDetails(purchaseOrderId)
                .orElseThrow(() -> new RuntimeException("Purchase order not found"));

        if (!canAcceptPayment(purchaseOrder)) {
            throw new RuntimeException("This purchase order is not eligible for payment");
        }

        if (paymentRepository.findByReferenceId(razorpayPaymentId).isPresent()) {
            return;
        }

        Payment payment = new Payment();
        payment.setPurchaseOrder(purchaseOrder);
        payment.setAmount(purchaseOrder.getTotalAmount());
        payment.setPaymentMethod(PaymentMethod.RAZORPAY);
        payment.setPaymentStatus(PaymentStatus.COMPLETED);
        payment.setReferenceId(razorpayPaymentId);
        payment.setPaymentDate(LocalDateTime.now());
        paymentRepository.save(payment);

        purchaseOrder.setStatus(OrderStatus.PAID);
        updateInventoryFromPaidOrder(purchaseOrder);
        orderRepository.save(purchaseOrder);
    }

    @Transactional
    public void reconcilePaidOrderInventory(Long orderId) {
        PurchaseOrder purchaseOrder = orderRepository.findByIdWithDetails(orderId).orElse(null);
        if (purchaseOrder == null || purchaseOrder.getStatus() != OrderStatus.PAID || purchaseOrder.isInventoryUpdated()) {
            return;
        }
        updateInventoryFromPaidOrder(purchaseOrder);
        orderRepository.save(purchaseOrder);
    }

    public boolean canAcceptPayment(PurchaseOrder purchaseOrder) {
        OrderStatus status = purchaseOrder.getStatus();
        return status == OrderStatus.SENT
                || status == OrderStatus.SHIPPED
                || status == OrderStatus.DELIVERED
                || status == OrderStatus.RECEIVED
                || status == OrderStatus.PARTIALLY_RECEIVED;
    }

    private long toPaise(BigDecimal amount) {
        if (amount == null) {
            return 0L;
        }
        return amount.multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    private void updateInventoryFromPaidOrder(PurchaseOrder purchaseOrder) {
        if (purchaseOrder.isInventoryUpdated() || purchaseOrder.getItems() == null) {
            return;
        }

        for (PurchaseOrderItem item : purchaseOrder.getItems()) {
            Product product = item.getProduct();
            if (product == null) {
                continue;
            }

            Inventory inventory = inventoryRepository.findByProductId(product.getId()).orElseGet(() -> {
                Inventory created = new Inventory();
                created.setProduct(product);
                created.setCurrentStock(0);
                return created;
            });
            inventory.setCurrentStock(inventory.getCurrentStock() + item.getQuantity());
            inventory.setLastUpdated(LocalDateTime.now());
            inventoryRepository.save(inventory);
        }

        purchaseOrder.setInventoryUpdated(true);
    }
}
