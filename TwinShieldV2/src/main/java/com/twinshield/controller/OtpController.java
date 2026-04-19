package com.twinshield.controller;

import com.twinshield.service.OtpService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * OtpController — REST endpoints for OTP-based transaction verification.
 *
 * Endpoints:
 *   POST /api/otp/verify  → verify OTP and approve/block transaction
 *   POST /api/otp/resend  → resend OTP (generates new code, invalidates old)
 */
@RestController
@RequestMapping("/api/otp")
@CrossOrigin(origins = "*")
public class OtpController {

    private static final Logger logger = LoggerFactory.getLogger(OtpController.class);

    @Autowired
    private OtpService otpService;

    /**
     * Verify OTP for a blocked HIGH-risk transaction.
     *
     * Request body:
     * {
     *   "transactionId": 7,
     *   "otp": "482916"
     * }
     *
     * Response:
     * {
     *   "success": true,
     *   "message": "OTP verified. Transaction approved successfully!",
     *   "isBlocked": false
     * }
     */
    @PostMapping("/verify")
    public ResponseEntity<Map<String, Object>> verifyOtp(
            @RequestBody Map<String, Object> body) {

        Long   txId = Long.valueOf(body.get("transactionId").toString());
        String otp  = body.get("otp").toString().trim();

        logger.info("[TwinShield][API] POST /api/otp/verify → txId={}", txId);

        OtpService.OtpResult result = otpService.verifyOtp(txId, otp);

        return ResponseEntity.ok(Map.of(
                "success",   result.isSuccess(),
                "message",   result.getMessage(),
                "isBlocked", result.isBlocked()
        ));
    }

    /**
     * Resend OTP for a pending transaction.
     *
     * Request body:
     * {
     *   "transactionId": 7,
     *   "userId": 1,
     *   "amount": 75000.0
     * }
     */
    @PostMapping("/resend")
    public ResponseEntity<Map<String, Object>> resendOtp(
            @RequestBody Map<String, Object> body) {

        Long   txId   = Long.valueOf(body.get("transactionId").toString());
        Long   userId = Long.valueOf(body.get("userId").toString());
        Double amount = Double.valueOf(body.get("amount").toString());

        logger.info("[TwinShield][API] POST /api/otp/resend → txId={} userId={}", txId, userId);

        otpService.generateAndSend(userId, txId, amount);

        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "New OTP sent to your registered email. Valid for 5 minutes."
        ));
    }
}
