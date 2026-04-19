package com.twinshield.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * EmailService — sends plain-text alert emails to users
 * via Gmail SMTP when an anomaly is detected.
 *
 * If email is not configured, the error is caught and
 * logged — the app continues running normally.
 */
@Service
public class EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${twinshield.mail.from:noreply@twinshield.com}")
    private String fromEmail;

    public void sendAlert(String toEmail, String userName,
                          String subject, String body) {

        if (mailSender == null) {
            logger.warn("[TwinShield][Email] Mail sender not configured. Skipping email to {}",
                    toEmail);
            return;
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(toEmail);
            message.setSubject("[TwinShield Alert] " + subject);
            message.setText(body);
            mailSender.send(message);
            logger.info("[TwinShield][Email] Alert sent to {}", toEmail);
        } catch (Exception e) {
            // Email failure must NOT crash the transaction flow
            logger.error("[TwinShield][Email] Failed to send email to {}: {}",
                    toEmail, e.getMessage());
        }
    }
}
