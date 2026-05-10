package com.inventory.service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.inventory.dto.PredictionDTO;
import com.inventory.entity.OrderStatus;
import com.inventory.entity.PaymentMethod;
import com.inventory.entity.PaymentStatus;
import com.inventory.entity.PurchaseOrder;
import com.inventory.entity.PurchaseOrderItem;
import com.inventory.entity.Role;
import com.inventory.entity.Sale;
import com.inventory.entity.Supplier;
import com.inventory.entity.User;
import com.inventory.repository.PurchaseOrderRepository;
import com.inventory.repository.SupplierRepository;
import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Document;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.FontFactory;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.Rectangle;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;

@Service
public class ReportService {
    private static final DateTimeFormatter REPORT_TIMESTAMP = DateTimeFormatter.ofPattern("dd MMM yyyy hh:mm a");
    private static final DateTimeFormatter REPORT_DATE = DateTimeFormatter.ofPattern("dd MMM yyyy");
    private static final DateTimeFormatter REPORT_SALE_DATE = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");

    private static final Font TITLE_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20, new BaseColor(15, 23, 42));
    private static final Font SECTION_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, new BaseColor(30, 41, 59));
    private static final Font BODY_FONT = FontFactory.getFont(FontFactory.HELVETICA, 10, new BaseColor(51, 65, 85));
    private static final Font SMALL_FONT = FontFactory.getFont(FontFactory.HELVETICA, 9, new BaseColor(100, 116, 139));
    private static final Font TABLE_HEADER_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, BaseColor.WHITE);

    @org.springframework.beans.factory.annotation.Autowired
    private StoreSettingsService storeSettingsService;

    public byte[] generatePurchaseOrderPdf(PurchaseOrder order) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 36, 36, 36, 36);
        try {
            PdfWriter.getInstance(document, out);
            document.open();

            // Company name
            String companyName = storeSettingsService != null ? storeSettingsService.getBusinessName() : "";
            Paragraph company = new Paragraph(companyName, TITLE_FONT);
            company.setAlignment(Element.ALIGN_CENTER);
            company.setSpacingBefore(6f);
            document.add(company);

            // Invoice title
            Paragraph title = new Paragraph("Purchase Order Invoice", SECTION_FONT);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(12f);
            document.add(title);

            // Order details
            document.add(new Paragraph("PO #: PO-" + order.getId(), BODY_FONT));
            document.add(new Paragraph("Date: " + (order.getOrderDate() != null ? order.getOrderDate().format(REPORT_TIMESTAMP) : "N/A"), BODY_FONT));
            document.add(new Paragraph("Supplier: " + (order.getSupplier() != null ? order.getSupplier().getName() : "N/A"), BODY_FONT));
            document.add(new Paragraph("Status: " + (order.getStatus() != null ? order.getStatus().name() : "N/A"), BODY_FONT));
            if (order.getExpectedDeliveryDate() != null) {
                document.add(new Paragraph("Expected Delivery: " + order.getExpectedDeliveryDate().format(REPORT_TIMESTAMP), BODY_FONT));
            }
            document.add(new Paragraph(" "));

            // Items table
            PdfPTable table = new PdfPTable(4);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{4f, 1.5f, 2f, 2f});

            addTableHeader(table, "Product");
            addTableHeader(table, "Qty");
            addTableHeader(table, "Unit Price");
            addTableHeader(table, "Total");

            if (order.getItems() != null && !order.getItems().isEmpty()) {
                for (PurchaseOrderItem item : order.getItems()) {
                    String productName = item.getProduct() != null ? item.getProduct().getName() : "N/A";
                    addTableCell(table, productName);
                    addTableCell(table, String.valueOf(item.getQuantity()));
                    addTableCell(table, currency(item.getUnitPrice()));
                    BigDecimal lineTotal = item.getUnitPrice() != null
                            ? item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()))
                            : BigDecimal.ZERO;
                    addTableCell(table, currency(lineTotal));
                }
            } else {
                addTableCell(table, "N/A");
                addTableCell(table, String.valueOf(order.getQuantity()));
                addTableCell(table, "-");
                addTableCell(table, currency(order.getTotalAmount()));
            }
            document.add(table);

            // Total box
            PdfPTable totals = new PdfPTable(1);
            totals.setWidthPercentage(100);
            totals.setSpacingBefore(12f);
            PdfPCell totalCell = new PdfPCell(new Phrase("Total Amount: " + currency(order.getTotalAmount()), SECTION_FONT));
            totalCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totalCell.setPadding(10f);
            totalCell.setBorder(Rectangle.BOX);
            totalCell.setBorderColor(new BaseColor(226, 232, 240));
            totalCell.setBackgroundColor(new BaseColor(240, 253, 244));
            totals.addCell(totalCell);
            document.add(totals);

            // Footer
            document.add(new Paragraph(" "));
            Paragraph footer = new Paragraph("Thank you for your business!", SMALL_FONT);
            footer.setAlignment(Element.ALIGN_CENTER);
            document.add(footer);

            document.close();
            return out.toByteArray();
        } catch (com.itextpdf.text.DocumentException e) {
            throw new RuntimeException("Error generating PDF", e);
        }
    }

    public byte[] generateInventoryReportPdf(List<PredictionDTO> predictions) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document();
        try {
            PdfWriter.getInstance(document, out);
            document.open();
            Paragraph company = new Paragraph(storeSettingsService != null ? storeSettingsService.getBusinessName() : "", TITLE_FONT);
            company.setAlignment(Element.ALIGN_CENTER);
            company.setSpacingBefore(6f);
            document.add(company);

            Paragraph title = new Paragraph("Inventory Intelligence Report", SECTION_FONT);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);
            document.add(new Paragraph("Generated: " + java.time.LocalDateTime.now(), SMALL_FONT));
            document.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(4);
            table.setWidthPercentage(100);
            addTableHeader(table, "Product");
            addTableHeader(table, "Predicted Demand");
            addTableHeader(table, "Days To Stockout");
            addTableHeader(table, "Reorder Qty");

            for (PredictionDTO p : predictions) {
                addTableCell(table, p.getProductName());
                addTableCell(table, String.format("%.2f", p.getPredictedDemand()));
                addTableCell(table, String.valueOf(p.getDaysToStockout()));
                addTableCell(table, String.valueOf(p.getRecommendedReorderQty()));
            }
            document.add(table);

            document.close();
            return out.toByteArray();
        } catch (com.itextpdf.text.DocumentException e) {
            throw new RuntimeException("Error generating Inventory PDF", e);
        }
    }

    public byte[] generateSalesReportPdf(List<Sale> sales, LocalDate startDate, LocalDate endDate) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
        try {
            PdfWriter.getInstance(document, out);
            document.open();

            String companyName = storeSettingsService != null ? storeSettingsService.getBusinessName() : "";

            Paragraph company = new Paragraph(companyName, TITLE_FONT);
            company.setAlignment(Element.ALIGN_CENTER);
            company.setSpacingBefore(6f);
            document.add(company);

            Paragraph title = new Paragraph("Sales Report", SECTION_FONT);
            title.setAlignment(Element.ALIGN_LEFT);
            document.add(title);

            Paragraph gen = new Paragraph("Generated: " + LocalDateTime.now().format(REPORT_TIMESTAMP), SMALL_FONT);
            gen.setSpacingAfter(4f);
            document.add(gen);

            Paragraph period = new Paragraph("Period: " + buildPeriodLabel(startDate, endDate), SMALL_FONT);
            period.setSpacingAfter(12f);
            document.add(period);

            BigDecimal totalRevenue = sales.stream()
                .filter(sale -> sale.getPaymentStatus() == PaymentStatus.COMPLETED)
                .map(Sale::getTotalPrice)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

            long completedOrders = sales.stream()
                .filter(sale -> sale.getPaymentStatus() == PaymentStatus.COMPLETED)
                .count();

            long pendingOrders = sales.stream()
                .filter(sale -> sale.getPaymentStatus() == PaymentStatus.PENDING)
                .count();

            long failedOrRefundedOrders = sales.stream()
                .filter(sale -> sale.getPaymentStatus() == PaymentStatus.FAILED
                    || sale.getPaymentStatus() == PaymentStatus.REFUNDED)
                .count();

            int totalItemsSold = sales.stream()
                .mapToInt(Sale::getQuantity)
                .sum();

            BigDecimal averageOrderValue = sales.isEmpty()
                ? BigDecimal.ZERO
                : totalRevenue.divide(BigDecimal.valueOf(Math.max(completedOrders, 1L)), 2, RoundingMode.HALF_UP);

            Optional<ProductSalesSummary> topSellingProduct = sales.stream()
                .filter(sale -> sale.getProduct() != null)
                .collect(Collectors.groupingBy(sale -> sale.getProduct().getName()))
                .entrySet()
                .stream()
                .map(entry -> buildProductSalesSummary(entry.getKey(), entry.getValue()))
                .max(Comparator.comparingInt(ProductSalesSummary::quantitySold)
                    .thenComparing(ProductSalesSummary::revenue));

            // Summary - keep all lines left aligned
            document.add(new Paragraph("Summary", SECTION_FONT));
            document.add(new Paragraph("Total Revenue: " + currency(totalRevenue), BODY_FONT));
            document.add(new Paragraph("Number of Orders: " + sales.size(), BODY_FONT));
            document.add(new Paragraph("Completed Orders: " + completedOrders, BODY_FONT));
            document.add(new Paragraph("Pending Orders: " + pendingOrders, BODY_FONT));
            document.add(new Paragraph("Failed / Refunded Orders: " + failedOrRefundedOrders, BODY_FONT));
            document.add(new Paragraph("Items Sold: " + totalItemsSold, BODY_FONT));
            document.add(new Paragraph("Average Completed Order Value: " + currency(averageOrderValue), BODY_FONT));
            if (topSellingProduct.isPresent()) {
                ProductSalesSummary topProduct = topSellingProduct.get();
                document.add(new Paragraph("Top Selling Product: " + topProduct.productName(), BODY_FONT));
                document.add(new Paragraph("Top Product Units Sold: " + topProduct.quantitySold(), BODY_FONT));
                document.add(new Paragraph("Top Product Revenue: " + currency(topProduct.revenue()), BODY_FONT));
            } else {
                document.add(new Paragraph("Top Selling Product: N/A", BODY_FONT));
            }
            document.add(new Paragraph(" "));

            // Order details table
            document.add(new Paragraph("Order Details", SECTION_FONT));
            document.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(7);
            table.setWidthPercentage(100);
            table.setWidths(new float[] { 2.2f, 3.2f, 1.2f, 1.5f, 1.7f, 1.7f, 1.7f });

            addTableHeader(table, "Date & Time");
            addTableHeader(table, "Product");
            addTableHeader(table, "Qty");
            addTableHeader(table, "Unit Price");
            addTableHeader(table, "Total");
            addTableHeader(table, "Payment");
            addTableHeader(table, "Status");

            if (sales.isEmpty()) {
            PdfPTable emptyTable = new PdfPTable(1);
            emptyTable.setWidthPercentage(100);
            emptyTable.addCell("No sales were found for the selected period.");
            document.add(emptyTable);
            } else {
            for (Sale sale : sales) {
                addTableCell(table, sale.getSaleDate() != null ? sale.getSaleDate().format(REPORT_SALE_DATE) : "N/A");
                addTableCell(table, sale.getProduct() != null ? sale.getProduct().getName() : "N/A");
                addTableCell(table, String.valueOf(sale.getQuantity()));
                addTableCell(table, currency(sale.getUnitPrice()));
                addTableCell(table, currency(sale.getTotalPrice()));
                addTableCell(table, safePaymentMethod(sale.getPaymentMethod()));
                addTableCell(table, sale.getPaymentStatus() != null ? sale.getPaymentStatus().name() : "N/A");
            }
            document.add(table);
            }

            // Highlighted total box
            PdfPTable totals = new PdfPTable(1);
            totals.setWidthPercentage(100);
            totals.setSpacingBefore(12f);
            PdfPCell totalCell = new PdfPCell(new Phrase("Total Revenue: " + currency(totalRevenue), SECTION_FONT));
            totalCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totalCell.setPadding(10f);
            totalCell.setBorder(Rectangle.BOX);
            totalCell.setBorderColor(new BaseColor(226, 232, 240));
            totalCell.setBackgroundColor(new BaseColor(240, 253, 244));
            totals.addCell(totalCell);
            document.add(totals);

            document.close();
            return out.toByteArray();
        } catch (com.itextpdf.text.DocumentException e) {
            throw new RuntimeException("Error generating Sales PDF", e);
        }
    }

    public byte[] generatePurchaseReportPdf(List<PurchaseOrder> orders, LocalDate startDate, LocalDate endDate) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
        try {
            PdfWriter.getInstance(document, out);
            document.open();
            String companyName = storeSettingsService != null ? storeSettingsService.getBusinessName() : "";

            Paragraph company = new Paragraph(companyName, TITLE_FONT);
            company.setAlignment(Element.ALIGN_CENTER);
            company.setSpacingBefore(6f);
            document.add(company);

            Paragraph title = new Paragraph("Purchase Report", SECTION_FONT);
            title.setAlignment(Element.ALIGN_LEFT);
            document.add(title);

            Paragraph gen = new Paragraph("Generated: " + LocalDateTime.now().format(REPORT_TIMESTAMP), SMALL_FONT);
            gen.setSpacingAfter(4f);
            document.add(gen);

            Paragraph period = new Paragraph("Period: " + buildPeriodLabel(startDate, endDate), SMALL_FONT);
            period.setSpacingAfter(12f);
            document.add(period);

            BigDecimal totalPurchaseAmount = orders.stream()
                .map(PurchaseOrder::getTotalAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

            long pendingOrders = orders.stream()
                .filter(order -> order.getStatus() == OrderStatus.PENDING)
                .count();

            long approvedOrders = orders.stream()
                .filter(order -> order.getStatus() == OrderStatus.APPROVED)
                .count();

            long paidOrders = orders.stream()
                .filter(order -> order.getStatus() == OrderStatus.PAID)
                .count();

            long deliveredOrders = orders.stream()
                .filter(order -> order.getStatus() == OrderStatus.DELIVERED
                    || order.getStatus() == OrderStatus.RECEIVED)
                .count();

            int totalUnitsOrdered = orders.stream()
                .mapToInt(PurchaseOrder::getQuantity)
                .sum();

            BigDecimal averageOrderValue = orders.isEmpty()
                ? BigDecimal.ZERO
                : totalPurchaseAmount.divide(BigDecimal.valueOf(orders.size()), 2, RoundingMode.HALF_UP);

            Optional<SupplierPurchaseSummary> topSupplier = orders.stream()
                .filter(order -> order.getSupplier() != null && order.getSupplier().getName() != null)
                .collect(Collectors.groupingBy(order -> order.getSupplier().getName()))
                .entrySet()
                .stream()
                .map(entry -> buildSupplierPurchaseSummary(entry.getKey(), entry.getValue()))
                .max(Comparator.comparing(SupplierPurchaseSummary::purchaseAmount)
                    .thenComparingInt(SupplierPurchaseSummary::orderCount));

            // Summary - keep all lines left aligned
            document.add(new Paragraph("Summary", SECTION_FONT));
            document.add(new Paragraph("Total Purchase Amount: " + currency(totalPurchaseAmount), BODY_FONT));
            document.add(new Paragraph("Number of Orders: " + orders.size(), BODY_FONT));
            document.add(new Paragraph("Pending Orders: " + pendingOrders, BODY_FONT));
            document.add(new Paragraph("Approved Orders: " + approvedOrders, BODY_FONT));
            document.add(new Paragraph("Paid Orders: " + paidOrders, BODY_FONT));
            document.add(new Paragraph("Delivered / Received Orders: " + deliveredOrders, BODY_FONT));
            document.add(new Paragraph("Units Ordered: " + totalUnitsOrdered, BODY_FONT));
            document.add(new Paragraph("Average Order Value: " + currency(averageOrderValue), BODY_FONT));
            if (topSupplier.isPresent()) {
                SupplierPurchaseSummary supplierSummary = topSupplier.get();
                document.add(new Paragraph("Top Supplier: " + supplierSummary.supplierName(), BODY_FONT));
                document.add(new Paragraph("Top Supplier Orders: " + supplierSummary.orderCount(), BODY_FONT));
                document.add(new Paragraph("Top Supplier Purchase Amount: " + currency(supplierSummary.purchaseAmount()), BODY_FONT));
            } else {
                document.add(new Paragraph("Top Supplier: N/A", BODY_FONT));
            }
            document.add(new Paragraph(" "));

            // Order details
            document.add(new Paragraph("Order Details", SECTION_FONT));
            document.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(7);
            table.setWidthPercentage(100);
            table.setWidths(new float[] { 1.2f, 2.5f, 1.5f, 1.8f, 1.8f, 1.8f, 1.7f });

            addTableHeader(table, "Order ID");
            addTableHeader(table, "Supplier");
            addTableHeader(table, "Status");
            addTableHeader(table, "Amount");
            addTableHeader(table, "Order Date");
            addTableHeader(table, "Expected Delivery");
            addTableHeader(table, "Quantity");

            if (orders.isEmpty()) {
            PdfPTable emptyTable = new PdfPTable(1);
            emptyTable.setWidthPercentage(100);
            emptyTable.addCell("No purchase orders were found for the selected period.");
            document.add(emptyTable);
            } else {
            for (PurchaseOrder order : orders) {
                addTableCell(table, order.getId() != null ? String.valueOf(order.getId()) : "N/A");
                addTableCell(table, order.getSupplier() != null && order.getSupplier().getName() != null
                    ? order.getSupplier().getName()
                    : "N/A");
                addTableCell(table, order.getStatus() != null ? order.getStatus().name() : "N/A");
                addTableCell(table, currency(order.getTotalAmount()));
                addTableCell(table, order.getOrderDate() != null ? order.getOrderDate().format(REPORT_SALE_DATE) : "N/A");
                addTableCell(table, order.getExpectedDeliveryDate() != null
                    ? order.getExpectedDeliveryDate().format(REPORT_SALE_DATE)
                    : "N/A");
                addTableCell(table, String.valueOf(order.getQuantity()));
            }
            document.add(table);
            }

            // Highlighted total box
            PdfPTable totals = new PdfPTable(1);
            totals.setWidthPercentage(100);
            totals.setSpacingBefore(12f);
            PdfPCell totalCell = new PdfPCell(new Phrase("Total Purchase Amount: " + currency(totalPurchaseAmount), SECTION_FONT));
            totalCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totalCell.setPadding(10f);
            totalCell.setBorder(Rectangle.BOX);
            totalCell.setBorderColor(new BaseColor(226, 232, 240));
            totalCell.setBackgroundColor(new BaseColor(240, 253, 244));
            totals.addCell(totalCell);
            document.add(totals);

            document.close();
            return out.toByteArray();
        } catch (com.itextpdf.text.DocumentException e) {
            throw new RuntimeException("Error generating Purchase PDF", e);
        }
    }

    // summary rows are now rendered as left-aligned paragraphs; helper removed

    private void addTableHeader(PdfPTable table, String text) {
        PdfPCell cell = new PdfPCell(new Phrase(text, TABLE_HEADER_FONT));
        cell.setBackgroundColor(new BaseColor(79, 70, 229));
        cell.setBorderColor(new BaseColor(224, 231, 255));
        cell.setPadding(8f);
        table.addCell(cell);
    }

    private void addTableCell(PdfPTable table, String text) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "N/A", BODY_FONT));
        cell.setPadding(8f);
        cell.setBorderColor(new BaseColor(226, 232, 240));
        table.addCell(cell);
    }

    @Autowired
    private PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    private SupplierRepository supplierRepository;

    @Autowired
    private com.inventory.repository.ProductRepository productRepository;

    /**
     * Generate a CSV summary per supplier with these columns:
     * Supplier Name, Email/Contact, Category, Total Amount Purchased, Number of Orders, Pending POs, Order IDs
     */
    public byte[] generateSupplierSummaryCsv() {
        List<Supplier> suppliers = supplierRepository.findAll();

        StringBuilder sb = new StringBuilder();
        sb.append("Supplier Name,Email,Contact Person,Category,Total Amount Purchased,Number of Orders,Pending POs,Order IDs\n");

        for (Supplier supplier : suppliers) {
            List<PurchaseOrder> orders = purchaseOrderRepository.findAllBySupplierId(supplier.getId());
            java.math.BigDecimal total = orders.stream()
                    .map(PurchaseOrder::getTotalAmount)
                    .filter(Objects::nonNull)
                    .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
            long orderCount = orders.size();
            long pending = orders.stream().filter(o -> o.getStatus() == OrderStatus.PENDING).count();
            String orderIds = orders.stream()
                    .map(o -> o.getId() != null ? String.valueOf(o.getId()) : "N/A")
                    .collect(Collectors.joining(";"));

            // Escape values with quotes when necessary
            sb.append(escapeCsv(supplier.getName())).append(',')
                    .append(escapeCsv(supplier.getEmail())).append(',')
                    .append(escapeCsv(supplier.getContactPerson())).append(',')
                    .append(escapeCsv(supplier.getCategory() != null ? supplier.getCategory().getName() : "Uncategorized")).append(',')
                    .append('"').append(total.setScale(2, RoundingMode.HALF_UP).toString()).append('"').append(',')
                    .append(orderCount).append(',')
                    .append(pending).append(',')
                    .append('"').append(orderIds).append('"')
                    .append('\n');
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Generate a PDF summary per supplier with columns:
     * Supplier Name, Email, Contact Person, Category, Total Amount Purchased,
     * Number of Orders, Pending POs, Order IDs
     */
    public byte[] generateSupplierSummaryPdf() {
        List<Supplier> suppliers = supplierRepository.findAll();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
        try {
            PdfWriter.getInstance(document, out);
            document.open();

            Paragraph company = new Paragraph(storeSettingsService != null ? storeSettingsService.getBusinessName() : "", TITLE_FONT);
            company.setAlignment(Element.ALIGN_CENTER);
            company.setSpacingBefore(6f);
            document.add(company);

            Paragraph title = new Paragraph("Supplier Summary Report", SECTION_FONT);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);
            document.add(new Paragraph("Generated: " + LocalDateTime.now().format(REPORT_TIMESTAMP), SMALL_FONT));
            document.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(7);
            table.setWidthPercentage(100);
            table.setWidths(new float[] { 2.8f, 3f, 2f, 2f, 2.0f, 1.2f, 1.2f });

            addTableHeader(table, "Supplier Name");
            addTableHeader(table, "Email");
            addTableHeader(table, "Contact");
            addTableHeader(table, "Category");
            addTableHeader(table, "Total Purchased");
            addTableHeader(table, "# Orders");
            addTableHeader(table, "Pending POs");

            if (suppliers.isEmpty()) {
                PdfPTable empty = new PdfPTable(1);
                empty.setWidthPercentage(100);
                empty.addCell("No suppliers found.");
                document.add(empty);
            } else {
                for (Supplier supplier : suppliers) {
                    List<PurchaseOrder> orders = purchaseOrderRepository.findAllBySupplierId(supplier.getId());
                    BigDecimal total = orders.stream()
                            .map(PurchaseOrder::getTotalAmount)
                            .filter(Objects::nonNull)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    long orderCount = orders.size();
                    long pending = orders.stream().filter(o -> o.getStatus() == OrderStatus.PENDING).count();

                    addTableCell(table, supplier.getName());
                    addTableCell(table, supplier.getEmail());
                    addTableCell(table, supplier.getContactPerson());
                    addTableCell(table, supplier.getCategory() != null ? supplier.getCategory().getName() : "Uncategorized");
                    addTableCell(table, currency(total));
                    addTableCell(table, String.valueOf(orderCount));
                    addTableCell(table, String.valueOf(pending));
                }
                document.add(table);
            }

            document.close();
            return out.toByteArray();
        } catch (com.itextpdf.text.DocumentException e) {
            throw new RuntimeException("Error generating Supplier PDF", e);
        }
    }

    public byte[] generateUserReportPdf(java.util.List<User> users) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
        try {
            PdfWriter.getInstance(document, out);
            document.open();

            Paragraph company = new Paragraph(storeSettingsService != null ? storeSettingsService.getBusinessName() : "", TITLE_FONT);
            company.setAlignment(Element.ALIGN_CENTER);
            company.setSpacingBefore(6f);
            document.add(company);

            Paragraph title = new Paragraph("User Report", SECTION_FONT);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);
            document.add(new Paragraph("Generated: " + LocalDateTime.now().format(REPORT_TIMESTAMP), SMALL_FONT));
            document.add(new Paragraph(" "));

            long admins = users.stream().filter(u -> u.getRole() == Role.ADMIN).count();
            long managers = users.stream().filter(u -> u.getRole() == Role.MANAGER).count();
            long staff = users.stream().filter(u -> u.getRole() == Role.STAFF).count();
            long suppliers = users.stream().filter(u -> u.getRole() == Role.SUPPLIER).count();

            // keep these summary lines in the same left position
            document.add(new Paragraph("Number of Admins: " + admins));
            document.add(new Paragraph("Number of Managers: " + managers));
            document.add(new Paragraph("Number of Staff: " + staff));
            document.add(new Paragraph("Number of Supplier: " + suppliers));
            document.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(5);
            table.setWidthPercentage(100);
            table.setWidths(new float[] { 2f, 3f, 4f, 2f, 1.5f });

            addTableHeader(table, "Username");
            addTableHeader(table, "Full Name");
            addTableHeader(table, "Email");
            addTableHeader(table, "Role");
            addTableHeader(table, "Status");

            if (users.isEmpty()) {
                PdfPTable empty = new PdfPTable(1);
                empty.setWidthPercentage(100);
                empty.addCell("No users found.");
                document.add(empty);
            } else {
                for (User u : users) {
                    addTableCell(table, u.getUsername());
                    addTableCell(table, u.getFullName());
                    addTableCell(table, u.getEmail());
                    addTableCell(table, u.getRole() != null ? u.getRole().name() : "");
                    addTableCell(table, u.isEnabled() ? "Active" : "Inactive");
                }
                document.add(table);
            }

            document.close();
            return out.toByteArray();
        } catch (com.itextpdf.text.DocumentException e) {
            throw new RuntimeException("Error generating User PDF", e);
        }
    }

    // headerCell and safeCell helpers removed; use addTableHeader/addTableCell instead

    private String escapeCsv(String s) {
        if (s == null) return "";
        String out = s.replace("\"", "\"\"");
        if (out.contains(",") || out.contains("\n") || out.contains("\r") || out.contains("\"")) {
            return '"' + out + '"';
        }
        return out;
    }

    private String buildPeriodLabel(LocalDate startDate, LocalDate endDate) {
        if (startDate == null && endDate == null) {
            return "All recorded sales";
        }

        LocalDate effectiveStart = startDate != null ? startDate : endDate;
        LocalDate effectiveEnd = endDate != null ? endDate : effectiveStart;

        if (effectiveStart == null || effectiveEnd == null) {
            return "All recorded sales";
        }

        if (effectiveStart.isAfter(effectiveEnd)) {
            LocalDate temp = effectiveStart;
            effectiveStart = effectiveEnd;
            effectiveEnd = temp;
        }

        if (effectiveStart.equals(effectiveEnd)) {
            return effectiveStart.format(REPORT_DATE);
        }

        return effectiveStart.format(REPORT_DATE) + " to " + effectiveEnd.format(REPORT_DATE);
    }

    private String currency(BigDecimal amount) {
        BigDecimal value = amount != null ? amount : BigDecimal.ZERO;
        return "Rs. " + value.setScale(2, RoundingMode.HALF_UP);
    }

    private String safePaymentMethod(PaymentMethod paymentMethod) {
        return paymentMethod != null ? paymentMethod.name() : "N/A";
    }

    /**
     * Generate an inventory PDF listing Product Name, Category, Supplier, Unit Price,
     * Stock Quantity and Status (In Stock / Critical).
     */
    public byte[] generateInventorySummaryPdf() {
        List<com.inventory.entity.Product> products = productRepository.findAll();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
        try {
            PdfWriter.getInstance(document, out);
            document.open();

            Paragraph company = new Paragraph(storeSettingsService != null ? storeSettingsService.getBusinessName() : "", TITLE_FONT);
            company.setAlignment(Element.ALIGN_CENTER);
            company.setSpacingBefore(6f);
            document.add(company);

            Paragraph title = new Paragraph("Inventory Report", SECTION_FONT);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);
            document.add(new Paragraph("Generated: " + LocalDateTime.now().format(REPORT_TIMESTAMP), SMALL_FONT));
            document.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(6);
            table.setWidthPercentage(100);
            table.setWidths(new float[] { 3f, 2f, 2f, 1.6f, 1.2f, 1.2f });

            addTableHeader(table, "Product Name");
            addTableHeader(table, "Category");
            addTableHeader(table, "Supplier");
            addTableHeader(table, "Unit Price");
            addTableHeader(table, "Stock Qty");
            addTableHeader(table, "Status");

            if (products.isEmpty()) {
                PdfPTable empty = new PdfPTable(1);
                empty.setWidthPercentage(100);
                empty.addCell("No products found.");
                document.add(empty);
            } else {
                for (com.inventory.entity.Product p : products) {
                    String name = p.getName() != null ? p.getName() : "";
                    String category = p.getCategory() != null ? p.getCategory().getName() : "Uncategorized";
                    String supplier = p.getSupplier() != null ? p.getSupplier().getName() : "No Supplier";
                    String unitPrice = p.getUnitPrice() != null ? p.getUnitPrice().setScale(2, RoundingMode.HALF_UP).toString() : "0.00";
                    int qty = (p.getInventory() != null) ? p.getInventory().getCurrentStock() : 0;
                    String status;
                    if (p.getInventory() == null) {
                        status = "Unknown";
                    } else if (qty <= p.getMinStockLevel()) {
                        status = "Critical";
                    } else {
                        status = "In Stock";
                    }

                    addTableCell(table, name);
                    addTableCell(table, category);
                    addTableCell(table, supplier);
                    addTableCell(table, "Rs. " + unitPrice);
                    addTableCell(table, String.valueOf(qty));
                    addTableCell(table, status);
                }
                document.add(table);
            }

            document.close();
            return out.toByteArray();
        } catch (com.itextpdf.text.DocumentException e) {
            throw new RuntimeException("Error generating Inventory PDF", e);
        }
    }

    private ProductSalesSummary buildProductSalesSummary(String productName, List<Sale> productSales) {
        int quantitySold = productSales.stream()
                .mapToInt(Sale::getQuantity)
                .sum();

        BigDecimal revenue = productSales.stream()
                .filter(sale -> sale.getPaymentStatus() == PaymentStatus.COMPLETED)
                .map(Sale::getTotalPrice)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new ProductSalesSummary(productName, quantitySold, revenue);
    }

    private record ProductSalesSummary(String productName, int quantitySold, BigDecimal revenue) {
    }

    private SupplierPurchaseSummary buildSupplierPurchaseSummary(String supplierName, List<PurchaseOrder> supplierOrders) {
        BigDecimal purchaseAmount = supplierOrders.stream()
                .map(PurchaseOrder::getTotalAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new SupplierPurchaseSummary(supplierName, supplierOrders.size(), purchaseAmount);
    }

    private record SupplierPurchaseSummary(String supplierName, int orderCount, BigDecimal purchaseAmount) {
    }
}
