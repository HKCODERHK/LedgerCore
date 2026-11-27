package com.himanshu.ledgercore.web;

import com.himanshu.ledgercore.transfer.TransferResult;
import com.himanshu.ledgercore.transfer.TransferService;
import com.himanshu.ledgercore.web.dto.Dtos.TransferRequest;
import com.himanshu.ledgercore.web.dto.Dtos.TransferResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transfers")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    /**
     * POST /api/transfers
     * Header: Idempotency-Key: any-unique-string
     * Body:   {"fromAccountId":1,"toAccountId":2,"amount":250.00}
     *
     * 201 Created on the first call; 200 OK (replayed=true) if the same key is sent again.
     */
    @PostMapping
    public ResponseEntity<TransferResponse> create(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                                   @Valid @RequestBody TransferRequest request) {
        TransferResult result = transferService.transfer(idempotencyKey,
                request.fromAccountId(), request.toAccountId(), request.amount());
        HttpStatus status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(TransferResponse.from(result));
    }

    /** GET /api/transfers/1 */
    @GetMapping("/{id}")
    public TransferResponse get(@PathVariable("id") Long id) {
        return TransferResponse.from(transferService.get(id), false);
    }
}
