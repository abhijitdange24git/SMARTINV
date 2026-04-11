package com.inventory.service;

import com.inventory.entity.Product;
import com.inventory.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class InventoryLevelMonitor {
    private static final Logger log = LoggerFactory.getLogger(InventoryLevelMonitor.class);

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private OrderService orderService;

    // Run every hour to check stock levels
    @Scheduled(initialDelay = 3600000, fixedRate = 3600000)
    public void monitorStockLevels() {
        processLowStockProducts();
    }

    public void processLowStockProducts() {
        log.debug("Running scheduled stock level monitoring");
        List<Product> products = productRepository.findAll();

        for (Product product : products) {
            int currentStock = product.getInventory() != null ? product.getInventory().getCurrentStock() : 0;

            if (currentStock <= product.getReorderThreshold()) {
                log.debug("Low stock detected for product: {}. Current: {}, Threshold: {}",
                        product.getName(), currentStock, product.getReorderThreshold());

                // Automatically suggest a procurement order
                suggestProcurement(product);

                // Notify relevant roles
                notificationService.sendLowStockAlert(product, currentStock);
            }

            if (currentStock >= product.getMaxStockLevel()) {
                log.debug("Overstock detected for product: {}. Current: {}, Max: {}",
                        product.getName(), currentStock, product.getMaxStockLevel());
            }
        }
    }

    private void suggestProcurement(Product product) {
        log.debug("Suggesting procurement for {}", product.getName());
        orderService.createAutoReorderIfNeeded(product.getId());
    }
}
