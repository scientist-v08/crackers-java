package com.crackers.vinayakatraders.service;

import com.crackers.vinayakatraders.dto.BillItemsRequest;
import com.crackers.vinayakatraders.dto.PreviewBillRequest;
import com.crackers.vinayakatraders.dto.PreviewBillResponse;
import com.crackers.vinayakatraders.dto.SubTotalGrandTotal;
import com.crackers.vinayakatraders.entity.Billing;
import com.crackers.vinayakatraders.entity.Purchase;
import com.crackers.vinayakatraders.repository.BillingRepository;
import com.crackers.vinayakatraders.repository.PurchaseRepository;
import com.lowagie.text.*;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.*;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
@AllArgsConstructor
public class BillService {

    private final BillingRepository billingRepository;
    private final PurchaseRepository purchaseRepository;

    @Transactional(rollbackFor = Exception.class)
    public PreviewBillResponse generateBill(PreviewBillRequest request) {
        SubTotalGrandTotal calculations = validateBill(request);
        Long id = this.saveToDb(request, calculations);
        byte[] pdfBytes = createPdf(request, calculations, id);

        String timestamp = LocalDateTime.now(ZoneId.of("Asia/Kolkata")).format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String filename = "bill_preview_" + timestamp + ".pdf";

        return new PreviewBillResponse(pdfBytes, filename);
    }

    private SubTotalGrandTotal validateBill(PreviewBillRequest req) {
        if (req.billItems() == null || req.billItems().isEmpty()) {
            throw new IllegalArgumentException("Bill items cannot be empty");
        }

        // Calculate grand total from items
        double discountMultiplier = this.parseDiscount(req.discount());
        double grandTotal = 0;
        ArrayList<Double> values = new ArrayList<>();
        for (BillItemsRequest item: req.billItems()) {
            double mrp = item.mrpOrNet();
            double quantity = item.quantity();
            double subtotal = this.calculateSubTotal(item.item(), mrp, quantity, discountMultiplier);
            values.add(subtotal);
            grandTotal += subtotal;
        }
        grandTotal = Math.round(grandTotal * 100.0) / 100.0;

        // Finalized Amount must be within -10% of Grand Total
        if (req.finalizedAmt() != null && req.finalizedAmt() > 0) {
            double minAllowed = Math.ceil(grandTotal * 0.9);

            if (req.finalizedAmt() < minAllowed) {
                throw new IllegalArgumentException(
                        String.format(Locale.US, "Finalized amount must be greater than %.0f (above -10%% of Grand Total)", minAllowed)
                );
            }
        }

        // Return grand total
        return new SubTotalGrandTotal(grandTotal, values);
    }

    private Long saveToDb(PreviewBillRequest bill, SubTotalGrandTotal calc) {
        Integer finalAmt = 0;
        if (bill.finalizedAmt() != null && bill.finalizedAmt() > 0) {
            finalAmt = bill.finalizedAmt();
        } else {
            finalAmt = bill.grandTotal();
        }
        Billing billing = Billing.builder()
                .user(bill.user())
                .mobile(bill.mobile())
                .grandTotal(BigDecimal.valueOf(calc.grandTotal()))
                .finalizedAmt(finalAmt)
                .build();
        Billing savedBilling = this.billingRepository.save(billing);
        int i = 0;
        List<Purchase> purchases = new ArrayList<>();
        for (BillItemsRequest req: bill.billItems()) {
            Purchase newPurchase = Purchase.builder()
                            .billing(savedBilling)
                            .mobile(bill.mobile())
                            .mrpOrNet(req.mrpOrNet())
                            .item(req.item())
                            .quantity(req.quantity())
                            .discount(req.discount())
                            .subTotal(BigDecimal.valueOf(calc.subtotals().get(i)))
                            .build();
            purchases.add(newPurchase);
            i++;
        }
        this.purchaseRepository.saveAll(purchases);
        return savedBilling.getId();
    }

    private byte[] createPdf(PreviewBillRequest bill, SubTotalGrandTotal calc, Long id) {
        float MM_TO_PT = 72f / 25.4f;
        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 10 * MM_TO_PT, 10 * MM_TO_PT, 10 * MM_TO_PT, 10 * MM_TO_PT);
            PdfWriter.getInstance(document, byteArrayOutputStream);
            document.open();

            try {
                // Preferred: load from classpath (recommended for Spring Boot / production)
                Image ganesha = Image.getInstance(
                        Objects.requireNonNull(
                                getClass().getClassLoader().getResource("assets/ganesha.png")
                        )
                );

                float imgSize = 10 * MM_TO_PT;
                ganesha.scaleAbsolute(imgSize, imgSize);
                ganesha.setAlignment(Element.ALIGN_CENTER);
                ganesha.setSpacingAfter(3 * MM_TO_PT);  // small gap before the title
                document.add(ganesha);
            } catch (Exception e) {
                // Optional: log and continue without the image
                // log.warn("Could not load ganesha.png", e);
                throw new RuntimeException("Unable to load Ganesha", e);
            }

            // Fonts
            Font titleFont = new Font(Font.HELVETICA, 16, Font.BOLD);
            Font boldFont = new Font(Font.HELVETICA, 10, Font.BOLD);
            Font totalFont = new Font(Font.HELVETICA, 12, Font.BOLD);
            Font normalFont = new Font(Font.HELVETICA, 10, Font.NORMAL);

            // Title
            Paragraph title = new Paragraph("Vinayaka Traders", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(5 * MM_TO_PT);
            document.add(title);

            // Customer & Terms Section
            PdfPTable headerTable = new PdfPTable(2);
            headerTable.setWidths(new float[]{90, 90});
            headerTable.setTotalWidth(190 * MM_TO_PT);
            headerTable.setLockedWidth(true);
            headerTable.setHorizontalAlignment(Element.ALIGN_LEFT);

            // Left - Customer Info
            PdfPCell leftCell = new PdfPCell();
            leftCell.setBorder(Rectangle.NO_BORDER);
            leftCell.setPadding(0);
            leftCell.addElement(new Paragraph("Customer: " + bill.user(), normalFont));
            leftCell.addElement(new Paragraph("Mobile: " + bill.mobile(), normalFont));
            leftCell.addElement(new Paragraph("Bill ID: " + id.toString(), normalFont));
            headerTable.addCell(leftCell);

            // Right - Terms
            PdfPCell rightCell = new PdfPCell();
            rightCell.setBorder(Rectangle.NO_BORDER);
            rightCell.setPadding(0);
            Paragraph terms = new Paragraph("T&C: Quality not guaranteed by retailer. Contact brand for complaints.", normalFont);
            terms.setAlignment(Element.ALIGN_RIGHT);
            rightCell.addElement(terms);
            headerTable.addCell(rightCell);

            document.add(headerTable);
            document.add(new Paragraph("\n"));

            // Table
            PdfPTable table = new PdfPTable(7);
            table.setWidths(new float[]{15, 58, 23, 18, 28, 23, 25});
            table.setTotalWidth(190 * MM_TO_PT);
            table.setLockedWidth(true);
            table.setHorizontalAlignment(Element.ALIGN_CENTER);
            table.setSplitRows(false);

            // Headers
            String[] headers = {"Sl.No", "Item", "MRP/Net", "Quantity", "SubTotal w/o Disc", "Discount", "SubTotal"};
            Color headerColor = new Color(217, 221, 220);
            float headerHeight = 12 * MM_TO_PT;
            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, boldFont));
                cell.setBackgroundColor(headerColor);
                cell.setBorder(Rectangle.BOX);
                cell.setBorderWidth(0.5f);
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
                cell.setPadding(0);
                cell.setFixedHeight(headerHeight);
                table.addCell(cell);
            }

            // Configure default alignment for all row cells
            table.getDefaultCell().setHorizontalAlignment(Element.ALIGN_CENTER);
            table.getDefaultCell().setVerticalAlignment(Element.ALIGN_MIDDLE);

            // Rows
            int i =0;
            for (BillItemsRequest item : bill.billItems()) {
                // SlNo
                table.addCell(new Phrase(new Phrase(String.valueOf(item.slNo()) + ".", normalFont)));

                // Item
                table.addCell(new Phrase(new Phrase(item.item(), normalFont)));

                // MRP/Net
                table.addCell(new Phrase(new Phrase(String.valueOf(item.mrpOrNet()), normalFont)));

                // Quantity
                table.addCell(new Phrase(new Phrase(String.valueOf(item.quantity()), normalFont)));

                // SubTotal without discount = MRP * Qty
                double subNoDisc = Math.round(item.mrpOrNet() * item.quantity() * 100.0) / 100.0;
                table.addCell(new Phrase(new Phrase(String.format("%.2f", subNoDisc), normalFont)));

                // Discount
                table.addCell(new Phrase(new Phrase(item.discount() != null ? item.discount() : "", normalFont)));

                // SubTotal
                table.addCell(new Phrase(new Phrase(String.valueOf(calc.subtotals().get(i)), normalFont)));
                i++;
            }

            document.add(table);

            // Grand Total
            document.add(new Paragraph("\n"));
            Paragraph grandTotalPara = new Paragraph("Grand Total: " + calc.grandTotal(), totalFont);
            grandTotalPara.setAlignment(Element.ALIGN_RIGHT);
            document.add(grandTotalPara);

            // Finalized Amount
            if (bill.finalizedAmt() != null && bill.finalizedAmt() > 0) {
                Paragraph finalized = new Paragraph("Finalized Amount: " + bill.finalizedAmt(), totalFont);
                finalized.setAlignment(Element.ALIGN_RIGHT);
                document.add(finalized);
            }

            document.close();
            return byteArrayOutputStream.toByteArray();

        } catch (Exception e) {
            throw new RuntimeException("Failed to generate PDF", e);
        }
    }

    private double parseDiscount(String discount) {

        String value = discount.trim();

        if (value.endsWith("%")) {
            value = value.substring(0, value.length() - 1).trim();
        }

        double parsed;

        try {
            parsed = Double.parseDouble(value);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid discount: " + discount, ex);
        }

        if (!Double.isFinite(parsed)) {
            throw new IllegalArgumentException("Invalid discount: " + discount);
        }

        return parsed >= 1
                ? 1 - (parsed / 100.0)
                : parsed;
    }

    private double calculateSubTotal(
            String item,
            double mrpOrNet,
            double quantity,
            double discountMultiplier
    ) {

        double subtotal = item.startsWith("Other")
                ? mrpOrNet * quantity
                : mrpOrNet * quantity * discountMultiplier;

        return Math.round(subtotal * 100.0) / 100.0;
    }

}
