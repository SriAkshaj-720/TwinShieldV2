package com.twinshield.controller;
import com.twinshield.dto.AlertDTO;
import com.twinshield.service.TransactionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/alerts")
@CrossOrigin(origins = "*")
public class AlertController {
    @Autowired private TransactionService transactionService;

    @GetMapping
    public ResponseEntity<List<AlertDTO>> getAlerts() {
        return ResponseEntity.ok(transactionService.getAlerts());
    }
}
