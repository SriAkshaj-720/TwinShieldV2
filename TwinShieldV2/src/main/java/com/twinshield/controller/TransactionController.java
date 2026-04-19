package com.twinshield.controller;

import com.twinshield.dto.TransactionRequestDTO;
import com.twinshield.dto.TransactionResponseDTO;
import com.twinshield.service.TransactionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/transactions")
@CrossOrigin(origins = "*")
public class TransactionController {

    private static final Logger logger = LoggerFactory.getLogger(TransactionController.class);

    @Autowired private TransactionService transactionService;

    /** Submit and analyze a new transaction */
    @PostMapping
    public ResponseEntity<TransactionResponseDTO> submit(
            @Valid @RequestBody TransactionRequestDTO request,
            HttpServletRequest httpRequest) {

        // Auto-capture real IP if not provided
        if (request.getLocation() == null || request.getLocation().isBlank()) {
            request.setLocation(extractIp(httpRequest));
        }

        logger.info("[API] POST /api/transactions → userId={} ip={}",
                request.getUserId(), request.getLocation());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(transactionService.processTransaction(request));
    }

    /** Get all transactions */
    @GetMapping
    public ResponseEntity<List<TransactionResponseDTO>> getAll() {
        return ResponseEntity.ok(transactionService.getAllTransactions());
    }

    /** Get transactions for one user */
    @GetMapping("/user/{userId}")
    public ResponseEntity<List<TransactionResponseDTO>> getByUser(@PathVariable Long userId) {
        return ResponseEntity.ok(transactionService.getTransactionsByUser(userId));
    }

    private String extractIp(HttpServletRequest req) {
        String[] headers = {"X-Forwarded-For","X-Real-IP","Proxy-Client-IP"};
        for (String h : headers) {
            String ip = req.getHeader(h);
            if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip))
                return ip.split(",")[0].trim();
        }
        return req.getRemoteAddr();
    }
}
