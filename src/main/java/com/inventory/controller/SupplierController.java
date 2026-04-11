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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.inventory.dto.SupplierDTO;
import com.inventory.entity.Category;
import com.inventory.entity.Supplier;
import com.inventory.repository.CategoryRepository;
import com.inventory.service.SupplierService;

@Controller
@RequestMapping("/suppliers")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class SupplierController {

    private static final List<String> SERVICE_CATEGORY_ORDER = List.of(
            "Electronic",
            "Appliances",
            "Fashion",
            "Groceries",
            "Sports & Fitness",
            "Furniture",
            "Books & Stationary");

    @Autowired
    private SupplierService supplierService;

    @Autowired
    private com.inventory.service.ReportService reportService;

    @Autowired
    private CategoryRepository categoryRepository;

    @GetMapping
    public String suppliers(Model model, @RequestParam(value = "status", required = false) String status) {
        List<SupplierDTO> suppliers = supplierService.getAllSupplierSummaries();
        model.addAttribute("suppliers", suppliers);
        model.addAttribute("pageTitle", "Supplier Management");
        model.addAttribute("status", status);
        return "suppliers";
    }

    @GetMapping("/report/export")
    public org.springframework.http.ResponseEntity<byte[]> exportSupplierReport() {
        byte[] csv = reportService.generateSupplierSummaryCsv();
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.add(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename= supplier-summary.csv");
        headers.add(org.springframework.http.HttpHeaders.CONTENT_TYPE, "text/csv; charset=UTF-8");
        return new org.springframework.http.ResponseEntity<>(csv, headers, org.springframework.http.HttpStatus.OK);
    }

    @GetMapping("/report/export/pdf")
    public org.springframework.http.ResponseEntity<byte[]> exportSupplierReportPdf() {
        byte[] pdf = reportService.generateSupplierSummaryPdf();
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.add(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=supplier-summary.pdf");
        headers.add(org.springframework.http.HttpHeaders.CONTENT_TYPE, "application/pdf");
        return new org.springframework.http.ResponseEntity<>(pdf, headers, org.springframework.http.HttpStatus.OK);
    }

    @GetMapping("/add")
    public String addSupplierForm(Model model) {
        Supplier supplier = new Supplier();
        model.addAttribute("supplier", supplier);
        model.addAttribute("categories", getSupplierServiceCategories());
        model.addAttribute("pageTitle", "Add New Supplier");
        return "supplier-form";
    }

    @GetMapping("/edit/{id}")
    public String editSupplierForm(@PathVariable Long id, Model model) {
        model.addAttribute("supplier", supplierService.getSupplierById(id));
        model.addAttribute("categories", getSupplierServiceCategories());
        model.addAttribute("pageTitle", "Edit Supplier");
        return "supplier-form";
    }

    private List<Category> getSupplierServiceCategories() {
        return categoryRepository.findAll().stream()
                .filter(category -> SERVICE_CATEGORY_ORDER.contains(category.getName()))
                .sorted((left, right) -> Integer.compare(
                        SERVICE_CATEGORY_ORDER.indexOf(left.getName()),
                        SERVICE_CATEGORY_ORDER.indexOf(right.getName())))
                .collect(Collectors.toList());
    }

    @PostMapping("/save")
    public String saveSupplier(@ModelAttribute Supplier supplier, BindingResult result) {
        if (result.hasErrors()) {
            return "supplier-form";
        }
        // Null out category if no valid one was selected
        if (supplier.getCategory() != null && supplier.getCategory().getId() == null) {
            supplier.setCategory(null);
        }
        supplierService.saveSupplier(supplier);
        return "redirect:/suppliers";
    }

    @PostMapping("/delete/{id}")
    public String deleteSupplier(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            supplierService.deleteSupplier(id);
            redirectAttributes.addAttribute("status", "deleted");
        } catch (Exception ex) {
            redirectAttributes.addAttribute("status", "error");
        }
        return "redirect:/suppliers";
    }
}
