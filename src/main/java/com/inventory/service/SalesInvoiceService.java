package com.inventory.service;

import java.io.ByteArrayOutputStream;

import org.springframework.stereotype.Service;

import com.itextpdf.text.Document;
import com.itextpdf.text.FontFactory;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.pdf.PdfWriter;

@Service
public class SalesInvoiceService {

    public byte[] generateInvoicePdf(Long saleId) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document();
        try {
            PdfWriter.getInstance(document, out);
            document.open();
            document.add(new Paragraph("Sales Invoice", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18)));
            document.add(new Paragraph("Sale ID: " + saleId));
            document.add(new Paragraph("Recovered invoice service placeholder."));
            document.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("Unable to generate invoice PDF", ex);
        }
    }
}
