package com.twinshield.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * OtpVerification — when TwinShield detects a HIGH risk transaction,
 * it BLOCKS the transaction and generates a 6-digit OTP.
 *
 * The OTP is sent to the user's registered email.
 * The transaction is only APPROVED after the user submits the correct OTP.
 * OTPs expire after 5 minutes.
 */
@Entity
@Table(name = "otp_verifications")
public class OtpVerification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** The transaction ID that is being held pending OTP verification */
    @Column(name = "transaction_id", nullable = false)
    private Long transactionId;

    /** 6-digit OTP code */
    @Column(nullable = false, length = 6)
    private String otpCode;

    /** PENDING → VERIFIED → EXPIRED */
    @Column(nullable = false, length = 20)
    private String status;

    /** OTP expires 5 minutes after creation */
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    /** Number of wrong attempts (max 3) */
    @Column(name = "attempt_count", nullable = false)
    private Integer attemptCount;

    public OtpVerification() {
        this.status       = "PENDING";
        this.attemptCount = 0;
        this.createdAt    = LocalDateTime.now();
        this.expiresAt    = LocalDateTime.now().plusMinutes(5);
    }

    public OtpVerification(Long userId, Long transactionId, String otpCode) {
        this.userId        = userId;
        this.transactionId = transactionId;
        this.otpCode       = otpCode;
        this.status        = "PENDING";
        this.attemptCount  = 0;
        this.createdAt     = LocalDateTime.now();
        this.expiresAt     = LocalDateTime.now().plusMinutes(5);
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) this.createdAt = LocalDateTime.now();
        if (this.expiresAt == null) this.expiresAt = LocalDateTime.now().plusMinutes(5);
        if (this.status == null)    this.status    = "PENDING";
        if (this.attemptCount == null) this.attemptCount = 0;
    }

    public boolean isExpired() {
        return LocalDateTime.now().isAfter(this.expiresAt);
    }

    public boolean isMaxAttemptsReached() {
        return this.attemptCount >= 3;
    }

    // ─── Getters & Setters ───────────────────────────────────────
    public Long getId()                              { return id; }
    public void setId(Long id)                       { this.id = id; }
    public Long getUserId()                          { return userId; }
    public void setUserId(Long u)                    { this.userId = u; }
    public Long getTransactionId()                   { return transactionId; }
    public void setTransactionId(Long t)             { this.transactionId = t; }
    public String getOtpCode()                       { return otpCode; }
    public void setOtpCode(String otpCode)           { this.otpCode = otpCode; }
    public String getStatus()                        { return status; }
    public void setStatus(String status)             { this.status = status; }
    public LocalDateTime getExpiresAt()              { return expiresAt; }
    public void setExpiresAt(LocalDateTime e)        { this.expiresAt = e; }
    public LocalDateTime getCreatedAt()              { return createdAt; }
    public void setCreatedAt(LocalDateTime c)        { this.createdAt = c; }
    public LocalDateTime getVerifiedAt()             { return verifiedAt; }
    public void setVerifiedAt(LocalDateTime v)       { this.verifiedAt = v; }
    public Integer getAttemptCount()                 { return attemptCount; }
    public void setAttemptCount(Integer a)           { this.attemptCount = a; }
}
