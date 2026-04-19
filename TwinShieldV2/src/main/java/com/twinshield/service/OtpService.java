package com.twinshield.service;

import com.twinshield.entity.*;
import com.twinshield.repository.*;
import com.twinshield.entity.Notification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * OtpService — handles the complete OTP lifecycle for HIGH-risk transactions:
 *
 *  1. generateAndSend()  → Create 6-digit OTP, save to DB, email user
 *  2. verifyOtp()        → Check code, update transaction status
 *  3. blockTransaction() → Mark permanently blocked after 3 failed attempts
 *
 * OTP Flow:
 *   Transaction submitted → HIGH risk detected
 *         ↓
 *   Transaction saved as PENDING_OTP
 *         ↓
 *   6-digit OTP emailed to user
 *         ↓
 *   User submits OTP in dashboard
 *         ↓
 *   Correct? → Transaction → APPROVED
 *   Wrong ×3? → Transaction → BLOCKED
 *   Expired?  → Transaction → BLOCKED
 */
@Service
@Transactional
public class OtpService {

    private static final Logger logger = LoggerFactory.getLogger(OtpService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Autowired
    private OtpVerificationRepository otpRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private UserRepository userRepository;

    @Value("${twinshield.mail.from:noreply@twinshield.com}")
    private String fromEmail;

    // ── Generate OTP and send email ───────────────────────────────

    public OtpVerification generateAndSend(Long userId, Long transactionId, Double amount) {
        // Generate secure 6-digit OTP
        String otp = String.format("%06d", RANDOM.nextInt(1000000));

        // Invalidate any existing pending OTPs for this transaction
        otpRepository.findByTransactionIdAndStatus(transactionId, "PENDING")
                .ifPresent(existing -> {
                    existing.setStatus("EXPIRED");
                    otpRepository.save(existing);
                });

        // Save new OTP record
        OtpVerification record = new OtpVerification(userId, transactionId, otp);
        record = otpRepository.save(record);

        logger.info("[TwinShield][OTP] Generated OTP for userId={} txId={} | expires in 5 min",
                userId, transactionId);

        // ── ALSO save OTP to notifications so user sees it in Messages tab ──
        String notifMsg = String.format(
            "Your OTP for Transaction #%d (₹%.2f) is: [ %s ]\n\n" +
            "This OTP is valid for 5 minutes. Enter it in the dashboard to approve the transaction.\n" +
            "Maximum 3 attempts allowed. Do NOT share this OTP with anyone.",
            transactionId, amount, otp
        );
        Notification n = new Notification(
            userId, transactionId,
            "🔐 OTP for HIGH RISK Transaction #" + transactionId,
            notifMsg, "OTP", com.twinshield.entity.RiskLevel.HIGH
        );
        notificationRepository.save(n);
        logger.info("[TwinShield][OTP] OTP also saved to notifications for userId={}", userId);

        // Send OTP email
        sendOtpEmail(userId, otp, transactionId, amount);

        return record;
    }

    // ── Verify OTP submitted by user ──────────────────────────────

    public OtpResult verifyOtp(Long transactionId, String submittedOtp) {
        Optional<OtpVerification> optOtp =
                otpRepository.findByTransactionIdAndStatus(transactionId, "PENDING");

        if (optOtp.isEmpty()) {
            logger.warn("[TwinShield][OTP] No PENDING OTP found for txId={}", transactionId);
            return new OtpResult(false, "No pending OTP found for this transaction.", false);
        }

        OtpVerification record = optOtp.get();

        // ── Check expiry ───────────────────────────────────────────
        if (record.isExpired()) {
            record.setStatus("EXPIRED");
            otpRepository.save(record);
            blockTransaction(transactionId, "OTP expired after 5 minutes");
            logger.warn("[TwinShield][OTP] OTP expired for txId={}", transactionId);
            return new OtpResult(false, "OTP has expired. Transaction has been blocked.", true);
        }

        // ── Check max attempts ─────────────────────────────────────
        if (record.isMaxAttemptsReached()) {
            record.setStatus("BLOCKED");
            otpRepository.save(record);
            blockTransaction(transactionId, "Maximum OTP attempts exceeded");
            logger.warn("[TwinShield][OTP] Max attempts reached for txId={}", transactionId);
            return new OtpResult(false, "Maximum attempts exceeded. Transaction has been blocked.", true);
        }

        // ── Verify OTP code ────────────────────────────────────────
        if (!record.getOtpCode().equals(submittedOtp.trim())) {
            record.setAttemptCount(record.getAttemptCount() + 1);
            otpRepository.save(record);

            int remaining = 3 - record.getAttemptCount();
            logger.warn("[TwinShield][OTP] Wrong OTP for txId={} | {} attempts remaining",
                    transactionId, remaining);

            if (remaining <= 0) {
                record.setStatus("BLOCKED");
                otpRepository.save(record);
                blockTransaction(transactionId, "Maximum OTP attempts exceeded");
                return new OtpResult(false, "Maximum attempts exceeded. Transaction has been blocked.", true);
            }

            return new OtpResult(false,
                    "Incorrect OTP. " + remaining + " attempt(s) remaining.", false);
        }

        // ── OTP CORRECT → Approve transaction ──────────────────────
        record.setStatus("VERIFIED");
        record.setVerifiedAt(LocalDateTime.now());
        otpRepository.save(record);
        approveTransaction(transactionId);

        logger.info("[TwinShield][OTP] OTP verified successfully for txId={}", transactionId);
        return new OtpResult(true, "OTP verified. Transaction approved successfully!", false);
    }

    // ── Approve transaction ────────────────────────────────────────

    private void approveTransaction(Long transactionId) {
        transactionRepository.findById(transactionId).ifPresent(tx -> {
            tx.setTxStatus(TransactionStatus.APPROVED);
            transactionRepository.save(tx);
            logger.info("[TwinShield][OTP] Transaction {} APPROVED after OTP", transactionId);
        });
    }

    // ── Block transaction ──────────────────────────────────────────

    private void blockTransaction(Long transactionId, String reason) {
        transactionRepository.findById(transactionId).ifPresent(tx -> {
            tx.setTxStatus(TransactionStatus.BLOCKED);
            transactionRepository.save(tx);
            logger.warn("[TwinShield][OTP] Transaction {} BLOCKED — {}", transactionId, reason);
        });
    }

    // ── Send OTP email ─────────────────────────────────────────────

    private void sendOtpEmail(Long userId, String otp, Long transactionId, Double amount) {
        if (mailSender == null) {
            logger.warn("[TwinShield][OTP] Mail not configured — OTP: {} (console only)", otp);
            return;
        }

        userRepository.findById(userId).ifPresent(user -> {
            try {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom(fromEmail);
                msg.setTo(user.getEmail());
                msg.setSubject("[TwinShield] HIGH RISK Transaction — OTP Verification Required");
                msg.setText(buildOtpEmailBody(user.getName(), otp, transactionId, amount));
                mailSender.send(msg);
                logger.info("[TwinShield][OTP] OTP email sent to {}", user.getEmail());
            } catch (Exception e) {
                logger.error("[TwinShield][OTP] Email failed: {}", e.getMessage());
                // Log OTP to console as fallback
                logger.warn("[TwinShield][OTP] FALLBACK — OTP for txId={}: {}", transactionId, otp);
            }
        });
    }

    private String buildOtpEmailBody(String name, String otp, Long txId, Double amount) {
        return String.format(
            "Dear %s,\n\n" +
            "⚠ TwinShield has detected a HIGH RISK transaction on your account.\n\n" +
            "Transaction Details:\n" +
            "  Transaction ID : #%d\n" +
            "  Amount         : ₹%.2f\n" +
            "  Status         : BLOCKED — Awaiting OTP Verification\n\n" +
            "Your One-Time Password (OTP) is:\n\n" +
            "        [ %s ]\n\n" +
            "This OTP is valid for 5 minutes only.\n" +
            "Maximum 3 attempts allowed.\n\n" +
            "To APPROVE this transaction:\n" +
            "  1. Open the TwinShield dashboard\n" +
            "  2. Go to your transaction history\n" +
            "  3. Click 'Verify OTP' next to the pending transaction\n" +
            "  4. Enter the OTP above\n\n" +
            "If you did NOT initiate this transaction, DO NOT enter the OTP.\n" +
            "The transaction will remain blocked and expire automatically.\n\n" +
            "— TwinShield Security System\n" +
            "  KL University ECE Department",
            name, txId, amount, otp
        );
    }

    // ── Result wrapper ─────────────────────────────────────────────

    public static class OtpResult {
        private final boolean success;
        private final String message;
        private final boolean isBlocked;

        public OtpResult(boolean success, String message, boolean isBlocked) {
            this.success   = success;
            this.message   = message;
            this.isBlocked = isBlocked;
        }

        public boolean isSuccess()   { return success; }
        public String getMessage()   { return message; }
        public boolean isBlocked()   { return isBlocked; }
    }
}
