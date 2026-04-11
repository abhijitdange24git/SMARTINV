package com.inventory.service;

import com.inventory.entity.Inventory;
import com.inventory.entity.Product;
import com.inventory.entity.Sale;
import com.inventory.repository.InventoryRepository;
import com.inventory.repository.ProductRepository;
import com.inventory.repository.SaleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import com.inventory.entity.PaymentMethod;
import com.inventory.entity.PaymentStatus;

@Service
@SuppressWarnings("null")
public class SalesService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");

    @Autowired
    private SaleRepository saleRepository;
    @Autowired
    private InventoryRepository inventoryRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private AuditLogService auditLogService;
    @Autowired
    private OrderService orderService;

    @Transactional
    public Sale recordSale(Long productId, int quantity, LocalDate saleDate, PaymentMethod paymentMethod, PaymentStatus paymentStatus) {
        Product product = productRepository.findById(productId).orElseThrow();
        Inventory inventory = inventoryRepository.findByProductId(productId).orElseThrow();
        LocalDate businessDate = LocalDate.now(BUSINESS_ZONE);

        if (saleDate != null && saleDate.isAfter(businessDate)) {
            throw new RuntimeException("Sale date cannot be in the future.");
        }

        if (inventory.getCurrentStock() < quantity) {
            throw new RuntimeException("Operational Failure: Insufficient inventory for " + product.getName()
                    + ". Available: " + inventory.getCurrentStock() + ", Requested: " + quantity);
        }

        inventory.setCurrentStock(inventory.getCurrentStock() - quantity);
        inventory.setLastUpdated(LocalDateTime.now());
        inventoryRepository.save(inventory);

        Sale sale = new Sale();
        sale.setProduct(product);
        sale.setQuantity(quantity);
        sale.setUnitPrice(product.getUnitPrice());
        sale.setTotalPrice(product.getUnitPrice().multiply(BigDecimal.valueOf(quantity)));
        LocalDateTime recordedAt = (saleDate != null ? saleDate : businessDate)
                .atTime(LocalTime.now(BUSINESS_ZONE));
        sale.setSaleDate(recordedAt);
        sale.setPaymentMethod(paymentMethod);
        sale.setPaymentStatus(paymentStatus);

        Sale savedSale = saleRepository.save(sale);
        auditLogService.logAction("system", "SALE_RECORDED",
                String.format("Product: %s, Quantity: %d, Total: %s", product.getName(), quantity,
                        sale.getTotalPrice()));
        orderService.createAutoReorderIfNeeded(productId);
        return savedSale;
    }

    public List<Sale> getSalesInRange(LocalDateTime start, LocalDateTime end) {
        // Simple implementation for demo
        return saleRepository.findAll();
    }

    public List<Sale> getAllSales() {
        return saleRepository.findAllByOrderBySaleDateDescIdDesc();
    }

    public List<Sale> getSalesForDateRange(LocalDate startDate, LocalDate endDate) {
        LocalDate rangeStart = startDate != null ? startDate : LocalDate.now(BUSINESS_ZONE);
        LocalDate rangeEnd = endDate != null ? endDate : rangeStart;

        if (rangeStart.isAfter(rangeEnd)) {
            LocalDate temp = rangeStart;
            rangeStart = rangeEnd;
            rangeEnd = temp;
        }

        final LocalDate start = rangeStart;
        final LocalDate end = rangeEnd;

        return getAllSales().stream()
                .filter(sale -> sale.getSaleDate() != null)
                .filter(sale -> {
                    LocalDate saleDay = sale.getSaleDate().toLocalDate();
                    return !saleDay.isBefore(start) && !saleDay.isAfter(end);
                })
                .toList();
    }

    public double getRevenueForDate(LocalDate targetDate) {
        LocalDate businessDate = targetDate != null ? targetDate : LocalDate.now(BUSINESS_ZONE);
        return getRevenueForDateRange(businessDate, businessDate);
    }

    public double getRevenueForDateRange(LocalDate startDate, LocalDate endDate) {
        LocalDate rangeStart = startDate != null ? startDate : LocalDate.now(BUSINESS_ZONE);
        LocalDate rangeEnd = endDate != null ? endDate : rangeStart;

        if (rangeStart.isAfter(rangeEnd)) {
            LocalDate temp = rangeStart;
            rangeStart = rangeEnd;
            rangeEnd = temp;
        }

        return getSalesForDateRange(rangeStart, rangeEnd).stream()
                .filter(sale -> sale.getPaymentStatus() == PaymentStatus.COMPLETED)
                .map(Sale::getTotalPrice)
                .filter(java.util.Objects::nonNull)
                .mapToDouble(BigDecimal::doubleValue)
                .sum();
    }

    public List<Integer> getLastNDaysSalesData(Long productId, int days) {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        List<Integer> dailySales = new ArrayList<>();
        List<Sale> productSales = saleRepository.findAll().stream()
                .filter(sale -> sale.getProduct() != null && sale.getProduct().getId().equals(productId))
                .toList();

        for (int i = days - 1; i >= 0; i--) {
            LocalDate targetDate = today.minusDays(i);
            int total = productSales.stream()
                    .filter(sale -> sale.getSaleDate() != null && sale.getSaleDate().toLocalDate().equals(targetDate))
                    .mapToInt(Sale::getQuantity)
                    .sum();
            dailySales.add(total);
        }

        return dailySales;
    }
}
