package com.twinshield.service.impl;

import com.twinshield.dto.NotificationDTO;
import com.twinshield.entity.*;
import com.twinshield.repository.NotificationRepository;
import com.twinshield.service.EmailService;
import com.twinshield.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional
public class NotificationServiceImpl implements NotificationService {

    private static final Logger logger = LoggerFactory.getLogger(NotificationServiceImpl.class);

    @Autowired private NotificationRepository notificationRepository;
    @Autowired private EmailService emailService;

    // ── Create notification + send email ──────────────────────
    @Override
    public void createAndSend(User user, Transaction tx, RiskLevel riskLevel, String reasons) {

        String title = riskLevel == RiskLevel.HIGH
                ? "⚠ HIGH RISK Transaction Detected on Your Account"
                : "⚡ Suspicious Transaction Detected on Your Account";

        String message = buildMessage(user.getName(), tx, riskLevel, reasons);

        // Save to DB (user sees this in their dashboard)
        Notification n = new Notification(
                user.getId(), tx.getId(), title, message, "ALERT", riskLevel);
        notificationRepository.save(n);
        logger.info("[TwinShield][Notify] Saved notification for userId={} | {}",
                user.getId(), riskLevel);

        // Send email
        emailService.sendAlert(user.getEmail(), user.getName(), title, message);
    }

    // ── Get all notifications for user ────────────────────────
    @Override
    @Transactional(readOnly = true)
    public List<NotificationDTO> getByUser(Long userId) {
        return notificationRepository
                .findByUserIdOrderByCreatedAtDesc(userId)
                .stream().map(this::toDTO).collect(Collectors.toList());
    }

    // ── Get unread notifications ───────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public List<NotificationDTO> getUnreadByUser(Long userId) {
        return notificationRepository
                .findByUserIdAndIsReadFalseOrderByCreatedAtDesc(userId)
                .stream().map(this::toDTO).collect(Collectors.toList());
    }

    // ── Count unread ──────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public int countUnread(Long userId) {
        return notificationRepository.countByUserIdAndIsReadFalse(userId);
    }

    // ── Mark all read ─────────────────────────────────────────
    @Override
    public void markAllRead(Long userId) {
        List<Notification> unread = notificationRepository
                .findByUserIdAndIsReadFalseOrderByCreatedAtDesc(userId);
        unread.forEach(n -> n.setIsRead(true));
        notificationRepository.saveAll(unread);
        logger.info("[TwinShield][Notify] Marked {} notifications read for userId={}",
                unread.size(), userId);
    }

    // ── Mark single notification read ─────────────────────────
    @Override
    public void markOneRead(Long notificationId) {
        notificationRepository.findById(notificationId).ifPresent(n -> {
            n.setIsRead(true);
            notificationRepository.save(n);
        });
    }

    // ── Build email/notification message ──────────────────────
    private String buildMessage(String name, Transaction tx,
                                 RiskLevel riskLevel, String reasons) {
        return String.format(
            "Dear %s,\n\n" +
            "TwinShield has detected a %s risk transaction on your account.\n\n" +
            "Transaction Details:\n" +
            "  Amount    : ₹%.2f\n" +
            "  Device    : %s\n" +
            "  IP Address: %s\n" +
            "  Time      : %s\n\n" +
            "Why this was flagged:\n  %s\n\n" +
            "If this was you, no action is needed.\n" +
            "If this was NOT you, please contact your bank immediately.\n\n" +
            "— TwinShield Security System",
            name,
            riskLevel.name(),
            tx.getAmount(),
            tx.getDevice(),
            tx.getLocation(),
            tx.getTimestamp().toString().replace("T", " "),
            reasons.replace("; ", "\n  ")
        );
    }

    private NotificationDTO toDTO(Notification n) {
        NotificationDTO dto = new NotificationDTO();
        dto.setId(n.getId());
        dto.setUserId(n.getUserId());
        dto.setTransactionId(n.getTransactionId());
        dto.setTitle(n.getTitle());
        dto.setMessage(n.getMessage());
        dto.setType(n.getType());
        dto.setRiskLevel(n.getRiskLevel());
        dto.setIsRead(n.getIsRead());
        dto.setCreatedAt(n.getCreatedAt());
        return dto;
    }
}
