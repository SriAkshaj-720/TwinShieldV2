package com.twinshield.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Notification — stores every alert/message sent to a user by TwinShield.
 *
 * When an anomaly is detected on a user's transaction, a Notification
 * is created and saved here. The user can then see it in their
 * personal dashboard under "Messages from TwinShield".
 *
 * Also triggers an email to the user's registered email address.
 */
@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "transaction_id")
    private Long transactionId;

    /** Short title e.g. "HIGH RISK Transaction Detected" */
    @Column(nullable = false, length = 200)
    private String title;

    /** Full message with all anomaly reasons */
    @Column(nullable = false, length = 1000)
    private String message;

    /** ALERT / INFO */
    @Column(nullable = false, length = 20)
    private String type;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", length = 10)
    private RiskLevel riskLevel;

    /** Has the user read this notification? */
    @Column(name = "is_read", nullable = false)
    private Boolean isRead;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public Notification() {
        this.isRead    = false;
        this.createdAt = LocalDateTime.now();
    }

    public Notification(Long userId, Long transactionId, String title,
                         String message, String type, RiskLevel riskLevel) {
        this.userId        = userId;
        this.transactionId = transactionId;
        this.title         = title;
        this.message       = message;
        this.type          = type;
        this.riskLevel     = riskLevel;
        this.isRead        = false;
        this.createdAt     = LocalDateTime.now();
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) this.createdAt = LocalDateTime.now();
        if (this.isRead == null)    this.isRead    = false;
    }

    public Long getId()                            { return id; }
    public void setId(Long id)                     { this.id = id; }
    public Long getUserId()                        { return userId; }
    public void setUserId(Long userId)             { this.userId = userId; }
    public Long getTransactionId()                 { return transactionId; }
    public void setTransactionId(Long t)           { this.transactionId = t; }
    public String getTitle()                       { return title; }
    public void setTitle(String title)             { this.title = title; }
    public String getMessage()                     { return message; }
    public void setMessage(String message)         { this.message = message; }
    public String getType()                        { return type; }
    public void setType(String type)               { this.type = type; }
    public RiskLevel getRiskLevel()                { return riskLevel; }
    public void setRiskLevel(RiskLevel r)          { this.riskLevel = r; }
    public Boolean getIsRead()                     { return isRead; }
    public void setIsRead(Boolean isRead)          { this.isRead = isRead; }
    public LocalDateTime getCreatedAt()            { return createdAt; }
    public void setCreatedAt(LocalDateTime c)      { this.createdAt = c; }
}
