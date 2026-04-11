package com.inventory.service;

import com.inventory.entity.Product;
import com.inventory.repository.ProductRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@SuppressWarnings("null")
public class ProductService {
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private OrderService orderService;

    public List<Product> getAllProducts() {
        return productRepository.findAll();
    }

    @Transactional
    public Product saveProduct(Product product) {
        if (product.getInventory() != null) {
            product.getInventory().setProduct(product);
            product.getInventory().setLastUpdated(java.time.LocalDateTime.now());
        }
        Product savedProduct = productRepository.save(product);
        orderService.createAutoReorderIfNeeded(savedProduct.getId());
        return savedProduct;
    }

    public Product getProductById(Long id) {
        return productRepository.findById(id).orElseThrow();
    }

    @Transactional
    public void deleteProduct(Long id) {
        productRepository.deleteById(id);
    }

    public double getAverageLeadTimeDays() {
        List<Product> products = getAllProducts();
        return products.stream()
                .mapToInt(Product::getLeadTimeDays)
                .average()
                .orElse(0.0);
    }
}
