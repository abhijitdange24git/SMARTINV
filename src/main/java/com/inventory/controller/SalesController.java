package com.inventory.controller;

import com.inventory.service.SalesService;
import com.inventory.service.SalesInvoiceService;
import com.inventory.service.ProductService;
import com.inventory.service.ReportService;
import com.inventory.entity.PaymentMethod;
import com.inventory.entity.PaymentStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Controller
@RequestMapping("/sales")
public class SalesController {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter REVENUE_DATE_LABEL = DateTimeFormatter.ofPattern("dd MMM yyyy");

    @Autowired
    private SalesService salesService;

    @Autowired
    private ProductService productService;

    @Autowired
    private SalesInvoiceService salesInvoiceService;

    @Autowired
    private ReportService reportService;

    @GetMapping
    @PreAuthorize("hasAnyRole('STAFF','ADMIN','MANAGER')")
    public String sales(Model model,
                        @RequestParam(value = "applyFilter", required = false) Boolean applyFilter,
                        @RequestParam(value = "startDate", required = false) LocalDate startDate,
                        @RequestParam(value = "endDate", required = false) LocalDate endDate) {
        LocalDate businessDate = LocalDate.now(BUSINESS_ZONE);
        boolean filterApplied = Boolean.TRUE.equals(applyFilter);
        LocalDate selectedStartDate = startDate;
        LocalDate selectedEndDate = endDate;

        if (selectedEndDate != null && selectedEndDate.isAfter(businessDate)) {
            selectedEndDate = businessDate;
        }

        if (filterApplied && selectedStartDate == null) {
            selectedStartDate = selectedEndDate != null ? selectedEndDate : businessDate;
        }

        if (filterApplied && selectedEndDate == null) {
            selectedEndDate = selectedStartDate;
        }

        if (filterApplied && selectedStartDate.isAfter(selectedEndDate)) {
            LocalDate temp = selectedStartDate;
            selectedStartDate = selectedEndDate;
            selectedEndDate = temp;
        }

        model.addAttribute("products", productService.getAllProducts());
        model.addAttribute("defaultSaleDate", businessDate);
        model.addAttribute("maxSaleDate", businessDate);
        model.addAttribute("selectedStartDate", selectedStartDate);
        model.addAttribute("selectedEndDate", selectedEndDate);
        
        LocalDate rangeStartDate = selectedStartDate;
        LocalDate rangeEndDate = selectedEndDate;
        if (filterApplied) {
            rangeStartDate = rangeStartDate != null ? rangeStartDate : businessDate;
            rangeEndDate = rangeEndDate != null ? rangeEndDate : rangeStartDate;
        }

        List<com.inventory.entity.Sale> allSales = salesService.getAllSales();
        List<com.inventory.entity.Sale> displayedSales = filterApplied
                ? salesService.getSalesForDateRange(rangeStartDate, rangeEndDate)
                : allSales;
        double todaysRevenue = salesService.getRevenueForDate(businessDate);
        double filteredRevenue = filterApplied
                ? salesService.getRevenueForDateRange(rangeStartDate, rangeEndDate)
                : totalCompletedRevenue(allSales);
        double totalRevenue = allSales.stream()
                .filter(s -> s.getPaymentStatus() == PaymentStatus.COMPLETED)
                .mapToDouble(s -> s.getTotalPrice().doubleValue())
                .sum();
                
        String revenueDateLabel = "Revenue for all recorded sales";
        if (filterApplied) {
            LocalDate effectiveStartDate = rangeStartDate != null ? rangeStartDate : businessDate;
            LocalDate effectiveEndDate = rangeEndDate != null ? rangeEndDate : effectiveStartDate;
            revenueDateLabel = effectiveStartDate.equals(effectiveEndDate)
                    ? "Revenue for " + effectiveStartDate.format(REVENUE_DATE_LABEL)
                    : "Revenue from " + effectiveStartDate.format(REVENUE_DATE_LABEL)
                    + " to " + effectiveEndDate.format(REVENUE_DATE_LABEL);
        }

        model.addAttribute("sales", displayedSales);
        model.addAttribute("todaysRevenue", todaysRevenue);
        model.addAttribute("filteredSalesCount", displayedSales.size());
        model.addAttribute("filteredRevenue", filteredRevenue);
        model.addAttribute("totalRevenue", totalRevenue);
        model.addAttribute("filterApplied", filterApplied);
        model.addAttribute("revenueDateLabel", revenueDateLabel);
        model.addAttribute("salesTableTitle", filterApplied
                ? "Transactions In Selected Period"
                : "All Sales History");
        model.addAttribute("salesEmptyMessage", filterApplied
                ? "No sales were found for the selected date range."
                : "No sales history is available yet.");
        model.addAttribute("pageTitle", "Sales Management");
        return "sales";
    }

    @PostMapping("/record")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN','MANAGER')")
    public String recordSale(@RequestParam Long productId, @RequestParam int quantity, 
                             @RequestParam LocalDate saleDate,
                             @RequestParam PaymentMethod paymentMethod, @RequestParam PaymentStatus paymentStatus,
                             RedirectAttributes redirectAttributes) {
        try {
            salesService.recordSale(productId, quantity, saleDate, paymentMethod, paymentStatus);
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("saleError", ex.getMessage());
            return "redirect:/sales";
        }
        return "redirect:/sales";
    }

    @GetMapping(value = { "/{saleId}/invoice", "/invoice/{saleId}" }, produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('STAFF','ADMIN','MANAGER')")
    public ResponseEntity<byte[]> downloadInvoice(@PathVariable Long saleId) {
        byte[] pdf = salesInvoiceService.generateInvoicePdf(saleId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("sale-invoice-" + saleId + ".pdf")
                .build());
        return ResponseEntity.ok()
                .headers(headers)
                .body(pdf);
    }

    @GetMapping(value = "/report/export", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public ResponseEntity<byte[]> downloadSalesReport(
            @RequestParam(value = "applyFilter", required = false) Boolean applyFilter,
            @RequestParam(value = "startDate", required = false) LocalDate startDate,
            @RequestParam(value = "endDate", required = false) LocalDate endDate) {
        LocalDate businessDate = LocalDate.now(BUSINESS_ZONE);
        boolean filterApplied = Boolean.TRUE.equals(applyFilter);
        LocalDate selectedStartDate = startDate;
        LocalDate selectedEndDate = endDate;

        if (selectedEndDate != null && selectedEndDate.isAfter(businessDate)) {
            selectedEndDate = businessDate;
        }

        if (filterApplied && selectedStartDate == null) {
            selectedStartDate = selectedEndDate != null ? selectedEndDate : businessDate;
        }

        if (filterApplied && selectedEndDate == null) {
            selectedEndDate = selectedStartDate;
        }

        if (filterApplied && selectedStartDate != null && selectedEndDate != null
                && selectedStartDate.isAfter(selectedEndDate)) {
            LocalDate temp = selectedStartDate;
            selectedStartDate = selectedEndDate;
            selectedEndDate = temp;
        }

        List<com.inventory.entity.Sale> reportSales = filterApplied
                ? salesService.getSalesForDateRange(selectedStartDate, selectedEndDate)
                : salesService.getAllSales();
        byte[] pdf = reportService.generateSalesReportPdf(reportSales,
                filterApplied ? selectedStartDate : null,
                filterApplied ? selectedEndDate : null);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(filterApplied ? "sales-report-filtered.pdf" : "sales-report.pdf")
                .build());

        return ResponseEntity.ok()
                .headers(headers)
                .body(pdf);
    }

    private double totalCompletedRevenue(List<com.inventory.entity.Sale> sales) {
        return sales.stream()
                .filter(s -> s.getPaymentStatus() == PaymentStatus.COMPLETED)
                .mapToDouble(s -> s.getTotalPrice().doubleValue())
                .sum();
    }
}
