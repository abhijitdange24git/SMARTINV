package com.inventory.service;

import com.inventory.dto.PredictionDTO;
import com.inventory.dto.OrderDTO;
import com.inventory.entity.Product;
import com.inventory.entity.OrderStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
public class PredictionService {
    private static final int HISTORY_WINDOW_DAYS = 7;
    private static final int NO_STOCKOUT_RISK_DAYS = 999;
    private static final String STATUS_CRITICAL = "CRITICAL";
    private static final String STATUS_WARNING = "WARNING";
    private static final String STATUS_SAFE = "SAFE";

    private final SalesService salesService;
    private final ProductService productService;
    private final SupplierService supplierService;
    private final OrderService orderService;

    public PredictionService(SalesService salesService, ProductService productService, SupplierService supplierService,
            OrderService orderService) {
        this.salesService = salesService;
        this.productService = productService;
        this.supplierService = supplierService;
        this.orderService = orderService;
    }

    public double calculateMovingAverage(List<Integer> salesData) {
        if (salesData == null || salesData.isEmpty()) {
            return 0.0;
        }
        return salesData.stream()
                .mapToInt(Integer::intValue)
                .average()
                .orElse(0.0);
    }

    public double predictDemand(Long productId) {
        return calculateMovingAverage(salesService.getLastNDaysSalesData(productId, HISTORY_WINDOW_DAYS));
    }

    public double calculateWeeklyDemand(double predictedDemand) {
        return roundToSingleDecimal(predictedDemand * HISTORY_WINDOW_DAYS);
    }

    public int calculateDaysToStockout(int currentStock, double predictedDemand) {
        if (currentStock <= 0) {
            return 0;
        }
        if (predictedDemand <= 0) {
            return NO_STOCKOUT_RISK_DAYS;
        }
        return (int) Math.floor(currentStock / predictedDemand);
    }

    public double calculateStockoutRisk(double predictedDemand, int leadTime, int currentStock) {
        if (currentStock <= 0) {
            return predictedDemand > 0 ? 100.0 : 0.0;
        }
        if (predictedDemand <= 0 || leadTime <= 0) {
            return 0.0;
        }
        double risk = (predictedDemand * leadTime) / currentStock * 100.0;
        return Math.min(risk, 100.0);
    }

    public int calculateReorderQuantity(double predictedDemand, int leadTime) {
        if (predictedDemand <= 0 || leadTime <= 0) {
            return 0;
        }
        return (int) Math.ceil(predictedDemand * leadTime);
    }

    public PredictionDTO getPrediction(Long productId) {
        Product product = productService.getProductById(productId);
        List<Integer> salesHistory = salesService.getLastNDaysSalesData(productId, HISTORY_WINDOW_DAYS);
        double predictedDemand = roundToSingleDecimal(calculateMovingAverage(salesHistory));
        int currentStock = product.getInventory() != null ? product.getInventory().getCurrentStock() : 0;
        int leadTimeDays = supplierService.getLeadTimeDaysForProduct(product);
        int daysToStockout = calculateDaysToStockout(currentStock, predictedDemand);
        double stockoutRisk = roundToSingleDecimal(calculateStockoutRisk(predictedDemand, leadTimeDays, currentStock));
        int reorderQuantity = calculateReorderQuantity(predictedDemand, leadTimeDays);
        String stockStatus = determineStockStatus(daysToStockout);
        String recommendationMessage = buildRecommendationMessage(stockStatus);

        PredictionDTO dto = new PredictionDTO();
        dto.setProductId(product.getId());
        dto.setProductName(product.getName());
        dto.setCurrentStock(currentStock);
        dto.setLeadTimeDays(leadTimeDays);
        dto.setPredictedDemand(predictedDemand);
        dto.setWeeklyDemand(calculateWeeklyDemand(predictedDemand));
        dto.setDaysToStockout(daysToStockout);
        dto.setStockoutRisk(stockoutRisk);
        dto.setRecommendedReorderQty(reorderQuantity);
        dto.setStockStatus(stockStatus);
        dto.setRecommendationMessage(recommendationMessage);
        dto.setDemandInsight(buildDemandInsight(salesHistory));
        dto.setAiInsightMessage(buildAiInsight(product.getName(), daysToStockout, recommendationMessage, stockStatus));
        dto.setSalesDates(buildSalesDates());
        dto.setLast7DaysSales(salesHistory);
        dto.setAlertMessage(recommendationMessage);

        if (STATUS_CRITICAL.equals(stockStatus)) {
            triggerAutoPurchaseOrder(productId, reorderQuantity);
        }

        return dto;
    }

    public List<PredictionDTO> getPredictions() {
        return productService.getAllProducts().stream()
                .map(product -> getPrediction(product.getId()))
                .toList();
    }

    public double getAverageStockoutRisk() {
        return getPredictions().stream()
                .mapToDouble(PredictionDTO::getStockoutRisk)
                .average()
                .orElse(0.0);
    }

    public long getCriticalProductCount() {
        return getPredictions().stream()
                .filter(prediction -> STATUS_CRITICAL.equals(prediction.getStockStatus()))
                .count();
    }

    public String getTopAlertBannerMessage() {
        long criticalCount = getCriticalProductCount();
        if (criticalCount == 0) {
            return null;
        }
        return String.format("%d products are at risk of stockout. Immediate action required.", criticalCount);
    }

    private List<String> buildSalesDates() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd MMM");
        List<String> labels = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (int i = HISTORY_WINDOW_DAYS - 1; i >= 0; i--) {
            labels.add(today.minusDays(i).format(formatter));
        }
        return labels;
    }

    private String determineStockStatus(int daysToStockout) {
        if (daysToStockout <= 3) {
            return STATUS_CRITICAL;
        }
        if (daysToStockout <= 7) {
            return STATUS_WARNING;
        }
        return STATUS_SAFE;
    }

    private String buildRecommendationMessage(String stockStatus) {
        return switch (stockStatus) {
            case STATUS_CRITICAL -> "Reorder immediately";
            case STATUS_WARNING -> "Reorder soon";
            default -> "Stock level is sufficient";
        };
    }

    private String buildAiInsight(String productName, int daysToStockout, String recommendationMessage, String stockStatus) {
        if (STATUS_SAFE.equals(stockStatus)) {
            return String.format("%s has healthy stock cover. %s.", productName, recommendationMessage);
        }
        return String.format("%s stock will run out in %d days. %s.", productName, daysToStockout, recommendationMessage);
    }

    private String buildDemandInsight(List<Integer> salesHistory) {
        if (salesHistory == null || salesHistory.size() < 2) {
            return "Demand trend is stable";
        }

        int midpoint = salesHistory.size() / 2;
        double earlierAverage = salesHistory.subList(0, midpoint).stream()
                .mapToInt(Integer::intValue)
                .average()
                .orElse(0.0);
        double recentAverage = salesHistory.subList(midpoint, salesHistory.size()).stream()
                .mapToInt(Integer::intValue)
                .average()
                .orElse(0.0);

        if (recentAverage > earlierAverage) {
            return "Average demand is increasing trend";
        }
        if (recentAverage < earlierAverage) {
            return "Average demand is slowing down";
        }
        return "Demand trend is stable";
    }

    private double roundToSingleDecimal(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    public void triggerAutoPurchaseOrder(Long productId, int reorderQty) {
        Product product = productService.getProductById(productId);
        if (product.getSupplier() == null || orderService.existsPendingPO(productId)) {
            return;
        }

        int leadTimeDays = supplierService.getLeadTimeDaysForProduct(product);
        int quantityToOrder = reorderQty > 0 ? reorderQty : Math.max(product.getReorderThreshold(), 1);
        OrderDTO orderDTO = OrderDTO.builder()
                .productId(productId)
                .quantity(quantityToOrder)
                .supplierId(product.getSupplier().getId())
                .supplierName(product.getSupplier().getName())
                .status(OrderStatus.PENDING)
                .orderDate(java.time.LocalDateTime.now())
                .expectedDeliveryDate(java.time.LocalDateTime.now().plusDays(Math.max(leadTimeDays, 3)))
                .autoGenerated(true)
                .build();

        orderService.createPurchaseOrder(orderDTO);
    }
}
