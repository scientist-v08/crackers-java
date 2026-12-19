package com.crackers.vinayakatraders.controller;

import com.crackers.vinayakatraders.dto.*;
import com.crackers.vinayakatraders.service.TempBillService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@AllArgsConstructor
public class TempBillController {

    private final TempBillService tempBillService;

    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @GetMapping("/all/comments-and-amounts")
    public ResponseEntity<List<CommentsAndFinalizedAmt>> getCommentsAndAmounts() {
        return ResponseEntity.ok(tempBillService.getAllCommentsAndAmounts());
    }

    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @PostMapping("/all/save-temp")
    public ResponseEntity<byte[]> saveTempBill(@Valid @RequestBody TempBillDetails request) {
        PreviewBillResponse response = tempBillService.saveTempBill(request);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(
                ContentDisposition
                        .attachment()
                        .filename(response.filename())
                        .build()
        );
        headers.setContentLength(response.file().length);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .headers(headers)
                .body(response.file());
    }

    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @PostMapping("/all/get-saved")
    public ResponseEntity<TempBillResponse> getSavedBill(@Valid @RequestBody TempBillIDRequest request) {
        return ResponseEntity.ok(tempBillService.getSavedBillAndDelete(request.id()));
    }

    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @PostMapping("/all/delete-saved")
    public ResponseEntity<Void> deleteSavedBill(@Valid @RequestBody TempBillIDRequest request) {
        tempBillService.deleteSavedBill(request.id());
        return ResponseEntity.noContent().build();
    }
}
