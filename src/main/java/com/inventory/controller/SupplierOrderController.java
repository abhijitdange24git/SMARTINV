package com.inventory.controller;

import com.inventory.entity.PurchaseOrder;
import com.inventory.entity.Supplier;
import com.inventory.entity.User;
import com.inventory.entity.OrderStatus;
import com.inventory.entity.Payment;
import com.inventory.entity.PaymentStatus;
import com.inventory.repository.PaymentRepository;
import com.inventory.repository.UserRepository;
import com.inventory.service.OrderService;
import com.inventory.service.ReportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/supplier")
@PreAuthorize("hasRole('SUPPLIER')")
public class SupplierOrderController {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");

    private final OrderService orderService;
    private final UserRepository userRepository;
    private final ReportService reportService;
    private final PaymentRepository paymentRepository;

    public SupplierOrderController(OrderService orderService,
            UserRepository userRepository,
            ReportService reportService,
            PaymentRepository paymentRepository) {
        this.orderService = orderService;
        this.userRepository = userRepository;
        this.reportService = reportService;
        this.paymentRepository = paymentRepository;
    }

    @GetMapping("/orders")
    public String orders(Model model,
            Authentication authentication,
            @RequestParam(value = "status", required = false) String status) {
        Supplier supplier = resolveLinkedSupplier(authentication);
        List<PurchaseOrder> orders = supplier != null
                ? orderService.getOrdersForSupplier(supplier.getId())
                : List.of();

        model.addAttribute("orders", orders);
        model.addAttribute("supplier", supplier);
        model.addAttribute("hasLinkedSupplier", supplier != null);
        model.addAttribute("awaitingResponseCount", countOrdersWithStatus(orders, OrderStatus.APPROVED));
        model.addAttribute("acceptedOrderCount", countAcceptedOrders(orders));
        model.addAttribute("todayEarnings", calculateTodayEarnings(orders));
        model.addAttribute("totalEarnings", calculateTotalEarnings(orders));
        model.addAttribute("status", status);
        model.addAttribute("pageTitle", "Supplier Orders");
        return "supplier-orders";
    }

    @PostMapping("/orders/{id}/accept")
    public String acceptOrder(@PathVariable Long id, Authentication authentication, RedirectAttributes redirectAttributes) {
        Supplier supplier = resolveLinkedSupplier(authentication);
        if (supplier == null) {
            redirectAttributes.addAttribute("status", "supplier-missing");
            return "redirect:/supplier/orders";
        }
        try {
            orderService.acceptSupplierOrder(id, supplier.getId(), authentication.getName());
            redirectAttributes.addAttribute("status", "accepted");
        } catch (RuntimeException ex) {
            redirectAttributes.addAttribute("status", "action-error");
        }
        return "redirect:/supplier/orders";
    }

    @PostMapping("/orders/{id}/reject")
    public String rejectOrder(@PathVariable Long id, Authentication authentication, RedirectAttributes redirectAttributes) {
        Supplier supplier = resolveLinkedSupplier(authentication);
        if (supplier == null) {
            redirectAttributes.addAttribute("status", "supplier-missing");
            return "redirect:/supplier/orders";
        }
        try {
            orderService.rejectSupplierOrder(id, supplier.getId(), authentication.getName());
            redirectAttributes.addAttribute("status", "rejected");
        } catch (RuntimeException ex) {
            redirectAttributes.addAttribute("status", "action-error");
        }
        return "redirect:/supplier/orders";
    }

    @GetMapping(value = "/orders/{id}/invoice", produces = MediaType.APPLICATION_PDF_VALUE)
    @ResponseBody
    public ResponseEntity<byte[]> downloadInvoice(@PathVariable Long id, Authentication authentication) {
        Supplier supplier = resolveLinkedSupplier(authentication);
        if (supplier == null) {
            throw new RuntimeException("Supplier profile not linked");
        }
        PurchaseOrder order = orderService.getOrderDetailsById(id)
                .filter(purchaseOrder -> purchaseOrder.getSupplier() != null
                        && supplier.getId().equals(purchaseOrder.getSupplier().getId()))
                .filter(purchaseOrder -> purchaseOrder.getStatus() == OrderStatus.PAID)
                .orElseThrow(() -> new RuntimeException("Purchase order not found for supplier"));
        byte[] pdf = reportService.generatePurchaseOrderPdf(order);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("Invoice_PO-" + id + ".pdf")
                .build());
        return ResponseEntity.ok()
                .headers(headers)
                .body(pdf);
    }

    private Supplier resolveLinkedSupplier(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            return null;
        }

        return userRepository.findByUsername(authentication.getName())
                .map(User::getSupplier)
                .orElse(null);
    }

    private long countOrdersWithStatus(List<PurchaseOrder> orders, OrderStatus status) {
        return orders.stream()
                .filter(order -> order.getStatus() == status)
                .count();
    }

    private long countAcceptedOrders(List<PurchaseOrder> orders) {
        return orders.stream()
                .filter(order -> order.getStatus() == OrderStatus.SENT
                        || order.getStatus() == OrderStatus.SHIPPED
                        || order.getStatus() == OrderStatus.DELIVERED
                        || order.getStatus() == OrderStatus.RECEIVED
                        || order.getStatus() == OrderStatus.PARTIALLY_RECEIVED
                        || order.getStatus() == OrderStatus.PAID)
                .count();
    }

    private BigDecimal calculateTodayEarnings(List<PurchaseOrder> orders) {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        Set<Long> paidOrderIds = orders.stream()
                .filter(order -> order.getStatus() == OrderStatus.PAID)
                .map(PurchaseOrder::getId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());

        if (paidOrderIds.isEmpty()) {
            return BigDecimal.ZERO;
        }

        return paymentRepository.findAllByPurchaseOrderIdIn(paidOrderIds).stream()
                .filter(payment -> payment.getPaymentStatus() == PaymentStatus.COMPLETED)
                .filter(payment -> payment.getPaymentDate() != null && payment.getPaymentDate().toLocalDate().equals(today))
                .map(Payment::getAmount)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal calculateTotalEarnings(List<PurchaseOrder> orders) {
        return orders.stream()
                .filter(order -> order.getStatus() == OrderStatus.PAID)
                .map(PurchaseOrder::getTotalAmount)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
