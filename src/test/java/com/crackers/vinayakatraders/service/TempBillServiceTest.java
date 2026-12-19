package com.crackers.vinayakatraders.service;

import com.crackers.vinayakatraders.dto.*;
import com.crackers.vinayakatraders.entity.TempBill;
import com.crackers.vinayakatraders.entity.TempPurchase;
import com.crackers.vinayakatraders.exception.TempBillNotFoundException;
import com.crackers.vinayakatraders.repository.TempBillRepository;
import com.crackers.vinayakatraders.repository.TempPurchaseRepository;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TempBillServiceTest {

    @Mock
    private TempBillRepository tempBillRepository;

    @Mock
    private TempPurchaseRepository tempPurchaseRepository;

    @InjectMocks
    private TempBillService tempBillService;

    @Test
    void getAllCommentsAndAmountsReturnsProjectionList() {
        List<CommentsAndFinalizedAmt> expected = List.of(
                new CommentsAndFinalizedAmt(1L, "Hold till evening", 1500),
                new CommentsAndFinalizedAmt(2L, "Call before packing", 2400)
        );
        when(tempBillRepository.findAllCommentsAndFinalizedAmounts()).thenReturn(expected);

        List<CommentsAndFinalizedAmt> actual = tempBillService.getAllCommentsAndAmounts();

        assertEquals(expected, actual);
        verify(tempBillRepository).findAllCommentsAndFinalizedAmounts();
    }

    @Test
    void saveTempBillPersistsEntitiesAndGeneratesPdfWithNaCustomerDetails() throws Exception {
        TempBillDetails request = new TempBillDetails(
                "Ravi",
                "9876543210",
                500.0,
                480.0,
                "Pickup at 6pm",
                "50%",
                List.of(new TempBillItemDto(500, "Sparklers", 2, "50%", 500.0))
        );

        when(tempBillRepository.save(any(TempBill.class))).thenAnswer(invocation -> {
            TempBill tb = invocation.getArgument(0);
            tb.setId(42L);
            return tb;
        });

        PreviewBillResponse response = tempBillService.saveTempBill(request);

        assertNotNull(response.file());
        assertTrue(response.file().length > 0);
        assertTrue(response.filename().startsWith("temp_bill_"));
        assertTrue(response.filename().endsWith(".pdf"));

        ArgumentCaptor<TempBill> billCaptor = ArgumentCaptor.forClass(TempBill.class);
        verify(tempBillRepository).save(billCaptor.capture());
        TempBill savedBill = billCaptor.getValue();
        assertEquals("Ravi", savedBill.getUser());
        assertEquals("9876543210", savedBill.getMobile());
        assertEquals("Pickup at 6pm", savedBill.getComments());
        assertEquals(BigDecimal.valueOf(500.0), savedBill.getGrandTotal());
        assertEquals(480, savedBill.getFinalizedAmt());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TempPurchase>> purchasesCaptor = ArgumentCaptor.forClass(List.class);
        verify(tempPurchaseRepository).saveAll(purchasesCaptor.capture());
        assertEquals(1, purchasesCaptor.getValue().size());
        TempPurchase savedPurchase = purchasesCaptor.getValue().getFirst();
        assertEquals(42L, savedPurchase.getTempBill().getId());
        assertEquals("Sparklers", savedPurchase.getItem());
        assertEquals(BigDecimal.valueOf(500.0), savedPurchase.getSubTotal());

        PdfReader reader = new PdfReader(response.file());
        try {
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            String text = extractor.getTextFromPage(1);
            String normalized = text.replaceAll("\\s+", "");
            assertTrue(normalized.contains("Customer:NA"), "PDF text was: " + text);
            assertTrue(normalized.contains("Mobile:NA"), "PDF text was: " + text);
            assertTrue(normalized.contains("BillID:NA"), "PDF text was: " + text);
        } finally {
            reader.close();
        }
    }

    @Test
    void saveTempBillWithoutTopLevelDiscountUsesItemDiscount() {
        TempBillDetails request = new TempBillDetails(
                "Ravi",
                "9876543210",
                500.0,
                0.0,
                "No top level discount",
                "",
                List.of(new TempBillItemDto(500, "Rockets", 2, "50%", 500.0))
        );

        when(tempBillRepository.save(any(TempBill.class))).thenAnswer(invocation -> {
            TempBill tb = invocation.getArgument(0);
            tb.setId(7L);
            return tb;
        });

        tempBillService.saveTempBill(request);

        ArgumentCaptor<TempBill> billCaptor = ArgumentCaptor.forClass(TempBill.class);
        verify(tempBillRepository).save(billCaptor.capture());
        assertEquals(BigDecimal.valueOf(500.0), billCaptor.getValue().getGrandTotal());
        assertEquals(500, billCaptor.getValue().getFinalizedAmt());
    }

    @Test
    void saveTempBillRejectsFinalizedAmountBelowMinusTenPercent() {
        TempBillDetails request = new TempBillDetails(
                "Ravi",
                "9876543210",
                500.0,
                400.0,
                "Too low amount",
                "50%",
                List.of(new TempBillItemDto(500, "Sparklers", 2, "50%", 500.0))
        );

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> tempBillService.saveTempBill(request)
        );
        assertTrue(ex.getMessage().contains("450"));
        verifyNoInteractions(tempBillRepository, tempPurchaseRepository);
    }

    @Test
    void getSavedBillAndDeleteReturnsResponseAndDeletesChildrenBeforeParent() {
        TempBill tempBill = TempBill.builder()
                .id(10L)
                .user("Ravi")
                .mobile("9876543210")
                .comments("Evening pickup")
                .grandTotal(new BigDecimal("1000.00"))
                .finalizedAmt(950)
                .build();

        TempPurchase purchase = TempPurchase.builder()
                .id(20L)
                .tempBill(tempBill)
                .mobile("9876543210")
                .mrpOrNet(500)
                .item("Flower Pots")
                .quantity(2)
                .discount("0%")
                .subTotal(new BigDecimal("1000.00"))
                .build();

        when(tempBillRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(tempBill));
        when(tempPurchaseRepository.findByTempBillIdOrderByIdAsc(10L)).thenReturn(List.of(purchase));

        TempBillResponse response = tempBillService.getSavedBillAndDelete(10L);

        assertEquals(10L, response.id());
        assertEquals("Ravi", response.user());
        assertEquals("9876543210", response.mobile());
        assertEquals("Evening pickup", response.comments());
        assertEquals(new BigDecimal("1000.00"), response.grandTotal());
        assertEquals(950, response.finalizedAmt());
        assertEquals(1, response.items().size());
        assertEquals("Flower Pots", response.items().getFirst().item());
        assertEquals(1000.0, response.items().getFirst().subTotal());

        InOrder order = inOrder(tempPurchaseRepository, tempBillRepository);
        order.verify(tempPurchaseRepository).deleteByTempBillId(10L);
        order.verify(tempBillRepository).delete(tempBill);
    }

    @Test
    void getSavedBillAndDeleteThrowsWhenNotFound() {
        when(tempBillRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThrows(TempBillNotFoundException.class, () -> tempBillService.getSavedBillAndDelete(99L));
        verifyNoInteractions(tempPurchaseRepository);
        verify(tempBillRepository, never()).delete(any());
    }
}
