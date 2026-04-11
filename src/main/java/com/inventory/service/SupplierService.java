package com.inventory.service;

import com.inventory.dto.SupplierDTO;
import com.inventory.entity.Payment;
import com.inventory.entity.Product;
import com.inventory.entity.PurchaseOrder;
import com.inventory.entity.Supplier;
import com.inventory.repository.PaymentRepository;
import com.inventory.repository.ProductRepository;
import com.inventory.repository.PurchaseOrderRepository;
import com.inventory.repository.SupplierRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@SuppressWarnings("null")
public class SupplierService {
    @Autowired
    private SupplierRepository supplierRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    public List<Supplier> getAllSuppliers() {
        return supplierRepository.findAll();
    }

    public List<SupplierDTO> getAllSupplierSummaries() {
        return supplierRepository.findAll().stream()
                .map(this::toSupplierDTO)
                .toList();
    }

    public Supplier saveSupplier(Supplier supplier) {
        return supplierRepository.save(supplier);
    }

    public Supplier getSupplierById(Long id) {
        return supplierRepository.findById(id).orElseThrow();
    }

    public int getLeadTimeDaysForProduct(Product product) {
        if (product == null) {
            return 0;
        }
        return Math.max(product.getLeadTimeDays(), 0);
    }

    private SupplierDTO toSupplierDTO(Supplier supplier) {
        SupplierDTO dto = new SupplierDTO();
        dto.setId(supplier.getId());
        dto.setName(supplier.getName());
        dto.setContactPerson(supplier.getContactPerson());
        dto.setEmail(supplier.getEmail());
        dto.setCategoryName(supplier.getCategory() != null ? supplier.getCategory().getName() : "Uncategorized");
        return dto;
    }

    @Transactional
    public void deleteSupplier(Long id) {
        Supplier supplier = supplierRepository.findById(id).orElseThrow();

        List<Product> products = productRepository.findAllBySupplierId(id);
        for (Product product : products) {
            product.setSupplier(null);
        }
        productRepository.saveAll(products);

        List<PurchaseOrder> purchaseOrders = purchaseOrderRepository.findAllBySupplierId(id);
        List<Long> purchaseOrderIds = new ArrayList<>();
        for (PurchaseOrder purchaseOrder : purchaseOrders) {
            purchaseOrderIds.add(purchaseOrder.getId());
        }
        if (!purchaseOrderIds.isEmpty()) {
            List<Payment> payments = paymentRepository.findAllByPurchaseOrderIdIn(purchaseOrderIds);
            paymentRepository.deleteAll(payments);
        }
        purchaseOrderRepository.deleteAll(purchaseOrders);

        supplierRepository.delete(supplier);
    }
}
