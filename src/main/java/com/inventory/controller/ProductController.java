package com.inventory.controller;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

import com.inventory.entity.Category;
import com.inventory.entity.Product;
import com.inventory.repository.CategoryRepository;
import com.inventory.service.ProductService;
import com.inventory.service.SupplierService;

@Controller
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class ProductController {

    private static final List<String> PRODUCT_CATEGORY_ORDER = List.of(
            "Electronic",
            "Appliances",
            "Fashion",
            "Groceries",
            "Sports & Fitness",
            "Furniture",
            "Books & Stationary");

    @Autowired
    private ProductService productService;

    @Autowired
    private SupplierService supplierService;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private com.inventory.service.ReportService reportService;

    @GetMapping("/inventory")
    public String listProducts(Model model) {
        List<Product> products = productService.getAllProducts();

        model.addAttribute("products", products);
        model.addAttribute("totalItems", products.size());
        model.addAttribute("pageTitle", "Product Inventory");
        return "products";
    }

    @GetMapping("/inventory/add")
    public String addProductForm(Model model) {
        Product product = new Product();
        com.inventory.entity.Inventory inventory = new com.inventory.entity.Inventory();
        inventory.setCurrentStock(0);
        product.setInventory(inventory);

        model.addAttribute("product", product);
        model.addAttribute("categories", getAllowedProductCategories());
        model.addAttribute("suppliers", supplierService.getAllSuppliers());
        model.addAttribute("pageTitle", "Add New Product");
        return "product-form";
    }

    @GetMapping("/inventory/edit/{id}")
    public String editProductForm(@PathVariable Long id, Model model) {
        Product product = productService.getProductById(id);
        if (product.getInventory() == null) {
            com.inventory.entity.Inventory inventory = new com.inventory.entity.Inventory();
            inventory.setCurrentStock(0);
            product.setInventory(inventory);
        }
        model.addAttribute("product", product);
        model.addAttribute("categories", getAllowedProductCategories());
        model.addAttribute("suppliers", supplierService.getAllSuppliers());
        model.addAttribute("pageTitle", "Edit Product");
        return "product-form";
    }

    private List<Category> getAllowedProductCategories() {
        return categoryRepository.findAll().stream()
                .filter(category -> PRODUCT_CATEGORY_ORDER.contains(category.getName()))
                .sorted((left, right) -> Integer.compare(
                        PRODUCT_CATEGORY_ORDER.indexOf(left.getName()),
                        PRODUCT_CATEGORY_ORDER.indexOf(right.getName())))
                .collect(Collectors.toList());
    }

    @PostMapping("/inventory/save")
    public String saveProduct(@ModelAttribute Product product, BindingResult result) {
        if (result.hasErrors()) {
            return "product-form";
        }
        // Null out category/supplier if no valid one was selected
        if (product.getCategory() != null && product.getCategory().getId() == null) {
            product.setCategory(null);
        }
        if (product.getSupplier() != null && product.getSupplier().getId() == null) {
            product.setSupplier(null);
        }
        productService.saveProduct(product);
        return "redirect:/inventory";
    }

    @GetMapping("/inventory/delete/{id}")
    public String deleteProduct(@PathVariable Long id) {
        productService.deleteProduct(id);
        return "redirect:/inventory";
    }

    @GetMapping("/inventory/report/export/pdf")
    public org.springframework.http.ResponseEntity<byte[]> exportInventoryReportPdf() {
        byte[] pdf = reportService.generateInventorySummaryPdf();
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.add(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=inventory-report.pdf");
        headers.add(org.springframework.http.HttpHeaders.CONTENT_TYPE, "application/pdf");
        return new org.springframework.http.ResponseEntity<>(pdf, headers, org.springframework.http.HttpStatus.OK);
    }

    @GetMapping({ "/products", "/products/**" })
    public String redirectLegacyProductRoutes() {
        return "redirect:/inventory";
    }
}
