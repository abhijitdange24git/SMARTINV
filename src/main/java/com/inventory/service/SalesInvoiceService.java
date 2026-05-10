package com.inventory.service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.inventory.entity.Sale;
import com.inventory.repository.SaleRepository;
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
public class SalesInvoiceService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy hh:mm a");

    private static final Font TITLE_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20, new BaseColor(15, 23, 42));
    private static final Font SECTION_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, new BaseColor(30, 41, 59));
    private static final Font BODY_FONT = FontFactory.getFont(FontFactory.HELVETICA, 10, new BaseColor(51, 65, 85));
    private static final Font SMALL_FONT = FontFactory.getFont(FontFactory.HELVETICA, 9, new BaseColor(100, 116, 139));
    private static final Font TABLE_HEADER_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, BaseColor.WHITE);

    @Autowired
    private SaleRepository saleRepository;

    @Autowired
    private StoreSettingsService storeSettingsService;

    public byte[] generateInvoicePdf(long saleId) {
        Sale sale = saleRepository.findById(saleId)
                .orElseThrow(() -> new RuntimeException("Sale not found with ID: " + saleId));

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
            Paragraph title = new Paragraph("Sales Invoice", SECTION_FONT);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(12f);
            document.add(title);

            // Invoice details
            document.add(new Paragraph("Invoice #: INV-" + sale.getId(), BODY_FONT));
            document.add(new Paragraph("Date: " + (sale.getSaleDate() != null ? sale.getSaleDate().format(DATE_FMT) : "N/A"), BODY_FONT));
            document.add(new Paragraph("Payment Method: " + (sale.getPaymentMethod() != null ? sale.getPaymentMethod().name() : "N/A"), BODY_FONT));
            document.add(new Paragraph("Payment Status: " + (sale.getPaymentStatus() != null ? sale.getPaymentStatus().name() : "N/A"), BODY_FONT));
            document.add(new Paragraph(" "));

            // Items table
            PdfPTable table = new PdfPTable(4);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{4f, 1.5f, 2f, 2f});

            addTableHeader(table, "Product");
            addTableHeader(table, "Qty");
            addTableHeader(table, "Unit Price");
            addTableHeader(table, "Total");

            String productName = sale.getProduct() != null ? sale.getProduct().getName() : "N/A";
            addTableCell(table, productName);
            addTableCell(table, String.valueOf(sale.getQuantity()));
            addTableCell(table, currency(sale.getUnitPrice()));
            addTableCell(table, currency(sale.getTotalPrice()));

            document.add(table);

            // Total box
            PdfPTable totals = new PdfPTable(1);
            totals.setWidthPercentage(100);
            totals.setSpacingBefore(12f);
            PdfPCell totalCell = new PdfPCell(new Phrase("Total Amount: " + currency(sale.getTotalPrice()), SECTION_FONT));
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
        } catch (Exception ex) {
            throw new RuntimeException("Unable to generate invoice PDF", ex);
        }
    }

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

    private String currency(BigDecimal amount) {
        BigDecimal value = amount != null ? amount : BigDecimal.ZERO;
        return "Rs. " + value.setScale(2, RoundingMode.HALF_UP);
    }
}
