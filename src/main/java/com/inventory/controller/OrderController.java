package com.inventory.controller;

import com.inventory.dto.OrderDTO;
import com.inventory.entity.PurchaseOrder;
import com.inventory.entity.PurchaseOrderItem;
import com.inventory.entity.Supplier;
import com.inventory.entity.Payment;
import com.inventory.service.OrderService;
import com.inventory.service.ProductService;
import com.inventory.service.ReportService;
import com.inventory.service.SupplierService;
import com.inventory.repository.PaymentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import com.inventory.service.PaymentService;

@Controller
@RequestMapping("/admin/orders")
public class OrderController {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");

    @Autowired
    private OrderService orderService;

    @Autowired
    private ProductService productService;

    @Autowired
    private SupplierService supplierService;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private ReportService reportService;

    @Value("${razorpay.key.id}")
    private String razorpayKeyId;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public String orders(Model model,
                         @RequestParam(value = "startDate", required = false) LocalDate startDate,
                         @RequestParam(value = "endDate", required = false) LocalDate endDate) {
        LocalDate businessDate = LocalDate.now(BUSINESS_ZONE);
        LocalDate selectedStartDate = startDate;
        LocalDate selectedEndDate = endDate;

        if (selectedEndDate != null && selectedEndDate.isAfter(businessDate)) {
            selectedEndDate = businessDate;
        }

        if (selectedStartDate != null && selectedEndDate == null) {
            selectedEndDate = selectedStartDate;
        }

        if (selectedEndDate != null && selectedStartDate == null) {
            selectedStartDate = selectedEndDate;
        }

        if (selectedStartDate != null && selectedEndDate != null && selectedStartDate.isAfter(selectedEndDate)) {
            LocalDate temp = selectedStartDate;
            selectedStartDate = selectedEndDate;
            selectedEndDate = temp;
        }

        model.addAttribute("orders", orderService.getAllOrders());
        model.addAttribute("selectedStartDate", selectedStartDate);
        model.addAttribute("selectedEndDate", selectedEndDate);
        model.addAttribute("maxOrderDate", businessDate);
        model.addAttribute("pageTitle", "Purchase Orders");
        return "orders";
    }

    @GetMapping(value = "/report/export", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public ResponseEntity<byte[]> downloadPurchaseReport(
            @RequestParam(value = "startDate", required = false) LocalDate startDate,
            @RequestParam(value = "endDate", required = false) LocalDate endDate) {
        LocalDate businessDate = LocalDate.now(BUSINESS_ZONE);
        LocalDate selectedStartDate = startDate;
        LocalDate selectedEndDate = endDate;

        if (selectedEndDate != null && selectedEndDate.isAfter(businessDate)) {
            selectedEndDate = businessDate;
        }

        if (selectedStartDate != null && selectedEndDate == null) {
            selectedEndDate = selectedStartDate;
        }

        if (selectedEndDate != null && selectedStartDate == null) {
            selectedStartDate = selectedEndDate;
        }

        if (selectedStartDate != null && selectedEndDate != null && selectedStartDate.isAfter(selectedEndDate)) {
            LocalDate temp = selectedStartDate;
            selectedStartDate = selectedEndDate;
            selectedEndDate = temp;
        }

        List<PurchaseOrder> orders = selectedStartDate != null && selectedEndDate != null
                ? orderService.getOrdersForDateRange(selectedStartDate, selectedEndDate)
                : orderService.getAllOrders();

        byte[] pdf = reportService.generatePurchaseReportPdf(orders, selectedStartDate, selectedEndDate);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(selectedStartDate != null ? "purchase-report-filtered.pdf" : "purchase-report.pdf")
                .build());

        return ResponseEntity.ok()
                .headers(headers)
                .body(pdf);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public String orderDetails(@PathVariable Long id, Model model) {
        paymentService.reconcilePaidOrderInventory(id);
        PurchaseOrder order = orderService.getOrderDetailsById(id)
                .orElseThrow(() -> new RuntimeException("PO not found"));
        OrderDTO orderDto = orderService.toOrderDTO(order);
        List<Payment> payments = paymentRepository.findByPurchaseOrderId(id);
        int orderedQuantity = orderDto.getQuantity() != null ? orderDto.getQuantity() : 0;
        BigDecimal primaryUnitPrice = null;
        if (order.getItems() != null && !order.getItems().isEmpty()) {
            PurchaseOrderItem firstItem = order.getItems().get(0);
            primaryUnitPrice = firstItem.getUnitPrice();
            if (orderedQuantity <= 0) {
                orderedQuantity = order.getItems().stream().mapToInt(PurchaseOrderItem::getQuantity).sum();
            }
        }
        if (order.getSupplier() == null) {
            order.setSupplier(new Supplier());
        }
        model.addAttribute("order", order);
        model.addAttribute("orderDto", orderDto);
        model.addAttribute("orderedQuantity", orderedQuantity);
        model.addAttribute("primaryUnitPrice", primaryUnitPrice);
        model.addAttribute("payments", payments);
        model.addAttribute("razorpayKeyId", razorpayKeyId);
        model.addAttribute("pageTitle", "Purchase Order #PO-" + id);
        return "order-details";
    }

    @GetMapping("/add")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public String addOrderForm(Model model) {
        PurchaseOrder order = new PurchaseOrder();
        order.setSupplier(new Supplier());
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        model.addAttribute("order", order);
        model.addAttribute("products", productService.getAllProducts());
        model.addAttribute("suppliers", supplierService.getAllSuppliers());
        model.addAttribute("defaultOrderDate", today);
        model.addAttribute("maxOrderDate", today);
        model.addAttribute("pageTitle", "Create Purchase Order");
        return "order-form";
    }

    @PostMapping("/save")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public String saveOrder(@ModelAttribute PurchaseOrder order,
                            BindingResult result,
                            @RequestParam LocalDate orderDate,
                            @RequestParam Long productId) {
        if (result.hasErrors()) {
            modelAttributesForOrderForm(result);
            return "order-form";
        }
        OrderDTO orderDTO = OrderDTO.builder()
                .productId(productId)
                .quantity(order.getQuantity())
                .status(order.getStatus())
                .orderDate(orderDate.atStartOfDay())
                .expectedDeliveryDate(order.getExpectedDeliveryDate())
                .totalAmount(order.getTotalAmount())
                .build();
        orderService.createPurchaseOrder(orderDTO);
        return "redirect:/admin/orders";
    }

    private void modelAttributesForOrderForm(BindingResult result) {
        result.getModel().put("products", productService.getAllProducts());
        result.getModel().put("suppliers", supplierService.getAllSuppliers());
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        result.getModel().put("defaultOrderDate", today);
        result.getModel().put("maxOrderDate", today);
        result.getModel().put("pageTitle", "Create Purchase Order");
    }

    @PostMapping("/generate")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public String generateOrder(@RequestParam Long productId, @RequestParam int quantity) {
        orderService.generateOrder(productId, quantity);
        return "redirect:/admin/orders";
    }

    @PostMapping("/approve/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public String approveOrder(@PathVariable Long id) {
        // We'll use "System Admin" as the approver for now since Principal logic is absent in this method
        orderService.approveOrder(id, "System Admin");
        return "redirect:/admin/orders";
    }

    @PostMapping("/update-quantity/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public String updateOrderQuantity(@PathVariable Long id, @RequestParam int quantity) {
        orderService.updateOrderQuantity(id, quantity);
        return "redirect:/admin/orders/" + id;
    }

    @PostMapping("/delete/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public String deleteOrder(@PathVariable Long id) {
        orderService.deleteOrder(id);
        return "redirect:/admin/orders";
    }
}

