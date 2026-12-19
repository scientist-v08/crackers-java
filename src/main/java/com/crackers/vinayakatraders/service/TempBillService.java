package com.crackers.vinayakatraders.service;

import com.crackers.vinayakatraders.dto.*;
import com.crackers.vinayakatraders.entity.TempBill;
import com.crackers.vinayakatraders.entity.TempPurchase;
import com.crackers.vinayakatraders.exception.TempBillNotFoundException;
import com.crackers.vinayakatraders.repository.TempBillRepository;
import com.crackers.vinayakatraders.repository.TempPurchaseRepository;
import com.crackers.vinayakatraders.utils.BillUtils;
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
public class TempBillService {

    private final TempBillRepository tempBillRepository;
    private final TempPurchaseRepository tempPurchaseRepository;
    private final BillUtils billUtils;

    @Transactional(readOnly = true)
    public List<CommentsAndFinalizedAmt> getAllCommentsAndAmounts() {
        return tempBillRepository.findAllCommentsAndFinalizedAmounts();
    }

    @Transactional(rollbackFor = Exception.class)
    public PreviewBillResponse saveTempBill(TempBillDetails request) {
        SubTotalGrandTotal calculations = validateBill(request);
        saveToDb(request, calculations);
        byte[] pdfBytes = createPdf(request, calculations);

        String timestamp = LocalDateTime.now(ZoneId.of("Asia/Kolkata")).format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String filename = "temp_bill_" + timestamp + ".pdf";

        return new PreviewBillResponse(pdfBytes, filename);
    }

    @Transactional(rollbackFor = Exception.class)
    public TempBillResponse getSavedBillAndDelete(Long id) {
        TempBill tempBill = tempBillRepository.findByIdForUpdate(id)
                .orElseThrow(TempBillNotFoundException::new);

        List<TempPurchase> purchases = tempPurchaseRepository.findByTempBillIdOrderByIdAsc(id);

        List<TempBillItemDto> itemDtos = purchases.stream()
                .map(item -> new TempBillItemDto(
                        item.getMrpOrNet(),
                        item.getItem(),
                        item.getQuantity(),
                        item.getDiscount(),
                        item.getSubTotal() != null ? item.getSubTotal().doubleValue() : null
                ))
                .toList();

        TempBillResponse response = new TempBillResponse(
                tempBill.getId(),
                tempBill.getUser(),
                tempBill.getMobile(),
                tempBill.getComments(),
                tempBill.getGrandTotal(),
                tempBill.getFinalizedAmt(),
                itemDtos
        );

        tempPurchaseRepository.deleteByTempBillId(id);
        tempBillRepository.deleteTempBillById(id);

        return response;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteSavedBill(Long id) {
        tempPurchaseRepository.deleteByTempBillId(id);
        tempBillRepository.deleteTempBillById(id);
    }

    private SubTotalGrandTotal validateBill(TempBillDetails req) {
        if (req.tempBillItems() == null || req.tempBillItems().isEmpty()) {
            throw new IllegalArgumentException("Temp bill items cannot be empty");
        }

        Double topLevelDiscountMultiplier = this.billUtils.parseDiscount(req.discount());

        double grandTotal = 0;
        ArrayList<Double> values = new ArrayList<>();
        for (TempBillItemDto item : req.tempBillItems()) {
            double mrp = item.mrpOrNet();
            double quantity = item.quantity();
            double subtotal = this.billUtils.calculateSubTotal(item.item(), mrp, quantity, topLevelDiscountMultiplier);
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

        return new SubTotalGrandTotal(grandTotal, values);
    }

    private Long saveToDb(TempBillDetails bill, SubTotalGrandTotal calc) {
        int finalAmt = 0;
        if (bill.finalizedAmt() != null && bill.finalizedAmt() > 0) {
            finalAmt = (int) Math.round(bill.finalizedAmt());
        } else {
            finalAmt = (int) Math.round(calc.grandTotal());
        }

        TempBill tempBill = TempBill.builder()
                .user(bill.user())
                .mobile(bill.mobile())
                .comments(bill.comments())
                .grandTotal(BigDecimal.valueOf(calc.grandTotal()))
                .finalizedAmt(finalAmt)
                .build();
        TempBill savedTempBill = tempBillRepository.save(tempBill);

        List<TempPurchase> purchases = new ArrayList<>();
        for (int i = 0; i < bill.tempBillItems().size(); i++) {
            TempBillItemDto req = bill.tempBillItems().get(i);
            TempPurchase newPurchase = TempPurchase.builder()
                    .tempBill(savedTempBill)
                    .mobile(bill.mobile())
                    .mrpOrNet(req.mrpOrNet())
                    .item(req.item())
                    .quantity(req.quantity())
                    .discount(req.discount())
                    .subTotal(BigDecimal.valueOf(calc.subtotals().get(i)))
                    .build();
            purchases.add(newPurchase);
        }
        tempPurchaseRepository.saveAll(purchases);

        return savedTempBill.getId();
    }

    private byte[] createPdf(TempBillDetails bill, SubTotalGrandTotal calc) {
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

            // Left - Temporary Customer Info (always NA)
            PdfPCell leftCell = new PdfPCell();
            leftCell.setBorder(Rectangle.NO_BORDER);
            leftCell.setPadding(0);
            leftCell.addElement(new Paragraph("Customer: NA", normalFont));
            leftCell.addElement(new Paragraph("Mobile: NA", normalFont));
            leftCell.addElement(new Paragraph("Bill ID: NA", normalFont));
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
            for (TempBillItemDto item : bill.tempBillItems()) {
                // SlNo
                table.addCell(new Phrase(new Phrase(String.valueOf(i+1) + ".", normalFont)));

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

}
