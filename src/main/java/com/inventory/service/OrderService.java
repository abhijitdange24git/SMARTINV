package com.inventory.service;

import com.inventory.entity.Product;
import com.inventory.entity.PurchaseOrder;
import com.inventory.entity.PurchaseOrderItem;
import com.inventory.entity.Supplier;
import com.inventory.entity.OrderStatus;
import com.inventory.dto.OrderDTO;
import com.inventory.repository.PaymentRepository;
import com.inventory.repository.ProductRepository;
import com.inventory.repository.PurchaseOrderRepository;
import com.inventory.repository.SupplierRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
@SuppressWarnings("null")
public class OrderService {
    @Autowired
    private PurchaseOrderRepository orderRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private AuditLogService auditLogService;
    @Autowired
    private PaymentRepository paymentRepository;
    @Autowired
    private SupplierRepository supplierRepository;

    public List<PurchaseOrder> getAllOrders() {
        return sortOrdersDescending(orderRepository.findAll());
    }

    @Transactional(readOnly = true)
    public List<PurchaseOrder> getOrdersForSupplier(Long supplierId) {
        if (supplierId == null) {
            return List.of();
        }
        return orderRepository.findAllWithDetailsBySupplierId(supplierId).stream()
                .map(this::synchronizeOrderSummary)
                .sorted(Comparator.comparing(PurchaseOrder::getId, Comparator.nullsLast(Long::compareTo)).reversed())
                .toList();
    }

    public List<PurchaseOrder> getOrdersForDateRange(LocalDate startDate, LocalDate endDate) {
        LocalDate rangeStart = startDate != null ? startDate : LocalDate.now();
        LocalDate rangeEnd = endDate != null ? endDate : rangeStart;

        if (rangeStart.isAfter(rangeEnd)) {
            LocalDate temp = rangeStart;
            rangeStart = rangeEnd;
            rangeEnd = temp;
        }

        final LocalDate start = rangeStart;
        final LocalDate finish = rangeEnd;

        return getAllOrders().stream()
                .filter(order -> order.getOrderDate() != null)
                .filter(order -> {
                    LocalDate orderDay = order.getOrderDate().toLocalDate();
                    return !orderDay.isBefore(start) && !orderDay.isAfter(finish);
                })
                .toList();
    }

    public Optional<PurchaseOrder> getOrderById(Long orderId) {
        return orderRepository.findById(orderId).map(this::synchronizeOrderSummary);
    }

    @Transactional(readOnly = true)
    public Optional<PurchaseOrder> getOrderDetailsById(Long orderId) {
        return orderRepository.findByIdWithDetails(orderId).map(this::synchronizeOrderSummary);
    }

    public boolean existsPendingPO(Long productId) {
        return orderRepository.existsByItemsProductIdAndStatus(productId, OrderStatus.PENDING);
    }

    @Transactional
    public void generateOrder(Long productId, int quantity) {
        Product product = productRepository.findById(productId).orElseThrow();
        Supplier supplier = calculateOptimalOrderSource(product);

        PurchaseOrder order = new PurchaseOrder();
        order.setSupplier(supplier);
        order.setStatus(OrderStatus.PENDING);
        order.setOrderDate(java.time.LocalDateTime.now());
        order.setQuantity(quantity);

        // In a real system, we'd add an item to the PO
        orderRepository.save(order);
    }

    @Transactional
    public PurchaseOrder createPurchaseOrder(OrderDTO dto) {
        Product product = productRepository.findById(dto.getProductId()).orElseThrow();
        Supplier supplier = resolveOrderSupplier(dto, product);
        int quantity = dto.getQuantity() != null ? dto.getQuantity() : 0;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime sanitizedOrderDate = dto.getOrderDate() != null && dto.getOrderDate().isAfter(now)
                ? now
                : dto.getOrderDate();
        BigDecimal totalAmount = dto.getTotalAmount();
        BigDecimal unitPrice = resolveUnitPrice(product, totalAmount, quantity);

        PurchaseOrder order = new PurchaseOrder();
        order.setSupplier(supplier);
        order.setStatus(dto.getStatus() != null ? dto.getStatus() : OrderStatus.PENDING);
        order.setOrderDate(sanitizedOrderDate != null ? sanitizedOrderDate : now);
        order.setExpectedDeliveryDate(dto.getExpectedDeliveryDate() != null
                ? dto.getExpectedDeliveryDate()
                : order.getOrderDate().plusDays(Math.max(product.getLeadTimeDays(), 3)));
        order.setActualDeliveryDate(dto.getActualDeliveryDate());
        order.setQuantity(quantity);

        PurchaseOrderItem item = new PurchaseOrderItem();
        item.setPurchaseOrder(order);
        item.setProduct(product);
        item.setQuantity(quantity);
        item.setUnitPrice(unitPrice);

        List<PurchaseOrderItem> items = new ArrayList<>();
        items.add(item);
        order.setItems(items);
        order.setTotalAmount(totalAmount != null && totalAmount.compareTo(BigDecimal.ZERO) > 0
                ? totalAmount
                : unitPrice.multiply(BigDecimal.valueOf(quantity)));

        PurchaseOrder savedOrder = orderRepository.save(synchronizeOrderSummary(order));
        String auditDetails = dto.isAutoGenerated()
                ? String.format("Auto-generated PO for product %s, quantity %d", product.getName(), quantity)
                : String.format("Manual PO created for product %s, quantity %d", product.getName(), quantity);
        auditLogService.logAction("system", "PURCHASE_ORDER_CREATED", auditDetails);
        return savedOrder;
    }

    private Supplier resolveOrderSupplier(OrderDTO dto, Product product) {
        if (dto.getSupplierId() != null) {
            return supplierRepository.findById(dto.getSupplierId())
                    .orElseThrow(() -> new RuntimeException("Selected supplier not found"));
        }

        Supplier productSupplier = calculateOptimalOrderSource(product);
        return productSupplier != null && productSupplier.getId() != null ? productSupplier : null;
    }

    private BigDecimal resolveUnitPrice(Product product, BigDecimal totalAmount, int quantity) {
        if (product.getUnitPrice() != null) {
            return product.getUnitPrice();
        }

        if (totalAmount != null && totalAmount.compareTo(BigDecimal.ZERO) > 0 && quantity > 0) {
            return totalAmount.divide(BigDecimal.valueOf(quantity), 2, RoundingMode.HALF_UP);
        }

        return BigDecimal.ZERO;
    }

    @Transactional
    public PurchaseOrder createAutoReorderIfNeeded(Long productId) {
        Product product = productRepository.findById(productId).orElseThrow();
        int currentStock = product.getInventory() != null ? product.getInventory().getCurrentStock() : 0;

        if (product.getSupplier() == null || currentStock > product.getReorderThreshold() || existsPendingPO(productId)) {
            return null;
        }

        int shortage = product.getReorderThreshold() - currentStock;
        int quantityToOrder = Math.max(shortage + Math.max(product.getLeadTimeDays(), 1), 1);

        OrderDTO orderDTO = OrderDTO.builder()
                .productId(productId)
                .quantity(quantityToOrder)
                .supplierId(product.getSupplier().getId())
                .supplierName(product.getSupplier().getName())
                .status(OrderStatus.PENDING)
                .orderDate(LocalDateTime.now())
                .expectedDeliveryDate(LocalDateTime.now().plusDays(Math.max(product.getLeadTimeDays(), 3)))
                .autoGenerated(true)
                .build();

        return createPurchaseOrder(orderDTO);
    }

    public OrderDTO toOrderDTO(PurchaseOrder order) {
        PurchaseOrder synchronizedOrder = synchronizeOrderSummary(order);
        PurchaseOrderItem primaryItem = synchronizedOrder.getItems() != null && !synchronizedOrder.getItems().isEmpty()
                ? synchronizedOrder.getItems().get(0)
                : null;
        Product product = primaryItem != null ? primaryItem.getProduct() : null;
        Supplier supplier = synchronizedOrder.getSupplier();

        return OrderDTO.builder()
                .id(synchronizedOrder.getId())
                .productId(product != null ? product.getId() : null)
                .productName(product != null ? product.getName() : null)
                .quantity(synchronizedOrder.getQuantity())
                .supplierId(supplier != null ? supplier.getId() : null)
                .supplierName(supplier != null ? supplier.getName() : null)
                .status(synchronizedOrder.getStatus())
                .orderDate(synchronizedOrder.getOrderDate())
                .expectedDeliveryDate(synchronizedOrder.getExpectedDeliveryDate())
                .actualDeliveryDate(synchronizedOrder.getActualDeliveryDate())
                .totalAmount(synchronizedOrder.getTotalAmount())
                .autoGenerated(false)
                .build();
    }

    public Supplier calculateOptimalOrderSource(Product product) {
        // In an enterprise system, this would query all suppliers for this product's
        // category
        // and compare lead times, price, and performance metrics.
        // For now, return the primary supplier or implement simple comparison logic if
        // multiple exist.
        return product.getSupplier();
    }

    @Transactional
    public PurchaseOrder approveOrder(Long orderId, String approvedBy) {
        PurchaseOrder order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(OrderStatus.APPROVED);
        order.setApprovedBy(approvedBy);
        PurchaseOrder savedOrder = orderRepository.save(synchronizeOrderSummary(order));
        auditLogService.logAction(approvedBy, "ORDER_APPROVED", "PO ID: " + orderId);
        return savedOrder;
    }

    @Transactional
    public PurchaseOrder acceptSupplierOrder(Long orderId, Long supplierId, String acceptedBy) {
        PurchaseOrder order = orderRepository.findByIdAndSupplierId(orderId, supplierId)
                .orElseThrow(() -> new RuntimeException("Purchase order not found for supplier"));
        if (order.getStatus() != OrderStatus.APPROVED) {
            throw new RuntimeException("Only approved orders can be accepted by suppliers");
        }
        order.setStatus(OrderStatus.SENT);
        PurchaseOrder savedOrder = orderRepository.save(synchronizeOrderSummary(order));
        auditLogService.logAction(acceptedBy, "SUPPLIER_ORDER_ACCEPTED", "PO ID: " + orderId);
        return savedOrder;
    }

    @Transactional
    public PurchaseOrder rejectSupplierOrder(Long orderId, Long supplierId, String rejectedBy) {
        PurchaseOrder order = orderRepository.findByIdAndSupplierId(orderId, supplierId)
                .orElseThrow(() -> new RuntimeException("Purchase order not found for supplier"));
        if (order.getStatus() != OrderStatus.APPROVED) {
            throw new RuntimeException("Only approved orders can be rejected by suppliers");
        }
        order.setStatus(OrderStatus.REJECTED);
        PurchaseOrder savedOrder = orderRepository.save(synchronizeOrderSummary(order));
        auditLogService.logAction(rejectedBy, "SUPPLIER_ORDER_REJECTED", "PO ID: " + orderId);
        return savedOrder;
    }

    public PurchaseOrder saveOrder(PurchaseOrder order) {
        return orderRepository.save(synchronizeOrderSummary(order));
    }

    @Transactional
    public void deleteOrder(Long orderId) {
        PurchaseOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Purchase order not found"));

        // Delete associated payments first to avoid FK constraint violation
        paymentRepository.deleteAll(paymentRepository.findByPurchaseOrderId(orderId));
        orderRepository.deleteById(orderId);
        auditLogService.logAction("system", "PURCHASE_ORDER_DELETED",
                "Deleted purchase order #" + order.getId()
                        + (order.getStatus() != null ? " with status " + order.getStatus() : ""));
    }

    @Transactional
    public PurchaseOrder updateOrderQuantity(Long orderId, int newQuantity) {
        PurchaseOrder order = orderRepository.findByIdWithDetails(orderId)
                .orElseThrow(() -> new RuntimeException("PO not found"));
        if (order.getStatus() != com.inventory.entity.OrderStatus.PENDING) {
            throw new RuntimeException("Only PENDING orders can be edited");
        }
        order.setQuantity(newQuantity);
        if (order.getItems() != null && !order.getItems().isEmpty()) {
            PurchaseOrderItem item = order.getItems().get(0);
            item.setQuantity(newQuantity);
            if (item.getUnitPrice() != null) {
                order.setTotalAmount(item.getUnitPrice().multiply(java.math.BigDecimal.valueOf(newQuantity)));
            }
        }
        return orderRepository.save(order);
    }

    private PurchaseOrder synchronizeOrderSummary(PurchaseOrder order) {
        synchronizeDeliveryTracking(order);

        List<PurchaseOrderItem> items = order.getItems();
        if (items == null || items.isEmpty()) {
            return order;
        }

        int totalQuantity = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (PurchaseOrderItem item : items) {
            item.setPurchaseOrder(order);
            totalQuantity += item.getQuantity();
            if (item.getUnitPrice() != null) {
                totalAmount = totalAmount.add(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
            }
        }

        order.setQuantity(totalQuantity);
        if (totalAmount.compareTo(BigDecimal.ZERO) > 0) {
            order.setTotalAmount(totalAmount);
        }
        return order;
    }

    private List<PurchaseOrder> sortOrdersDescending(List<PurchaseOrder> orders) {
        return orders.stream()
                .sorted(Comparator.comparing(PurchaseOrder::getId, Comparator.nullsLast(Long::compareTo)).reversed())
                .toList();
    }

    private void synchronizeDeliveryTracking(PurchaseOrder order) {
        if (order == null) {
            return;
        }

        if (order.getStatus() == OrderStatus.DELIVERED) {
            if (order.getActualDeliveryDate() == null) {
                order.setActualDeliveryDate(LocalDateTime.now());
            }
            return;
        }

        order.setActualDeliveryDate(null);
    }
}
