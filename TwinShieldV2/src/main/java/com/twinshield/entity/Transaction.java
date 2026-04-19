package com.twinshield.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Double amount;

    @Column(nullable = false)
    private LocalDateTime timestamp;

    @Column(nullable = false, length = 100)
    private String device;

    @Column(nullable = false, length = 60)
    private String location;

    @Column(nullable = false)
    private Boolean anomaly;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", nullable = false, length = 10)
    private RiskLevel riskLevel;

    @Column(name = "anomaly_reasons", length = 500)
    private String anomalyReasons;

    /**
     * Transaction processing status:
     *   APPROVED     — transaction processed normally
     *   PENDING_OTP  — HIGH risk: blocked, awaiting OTP
     *   BLOCKED      — OTP failed or expired, permanently blocked
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "tx_status", nullable = false, length = 20)
    private TransactionStatus txStatus;

    public Transaction() {
        this.anomaly   = false;
        this.riskLevel = RiskLevel.LOW;
        this.timestamp = LocalDateTime.now();
        this.txStatus  = TransactionStatus.APPROVED;
    }

    @PrePersist
    protected void onCreate() {
        if (this.timestamp == null)  this.timestamp = LocalDateTime.now();
        if (this.anomaly == null)    this.anomaly   = false;
        if (this.riskLevel == null)  this.riskLevel = RiskLevel.LOW;
        if (this.txStatus == null)   this.txStatus  = TransactionStatus.APPROVED;
    }

    public Long getId()                             { return id; }
    public void setId(Long id)                      { this.id = id; }
    public Long getUserId()                         { return userId; }
    public void setUserId(Long userId)              { this.userId = userId; }
    public Double getAmount()                       { return amount; }
    public void setAmount(Double amount)            { this.amount = amount; }
    public LocalDateTime getTimestamp()             { return timestamp; }
    public void setTimestamp(LocalDateTime t)       { this.timestamp = t; }
    public String getDevice()                       { return device; }
    public void setDevice(String device)            { this.device = device; }
    public String getLocation()                     { return location; }
    public void setLocation(String location)        { this.location = location; }
    public Boolean getAnomaly()                     { return anomaly; }
    public void setAnomaly(Boolean anomaly)         { this.anomaly = anomaly; }
    public RiskLevel getRiskLevel()                 { return riskLevel; }
    public void setRiskLevel(RiskLevel r)           { this.riskLevel = r; }
    public String getAnomalyReasons()               { return anomalyReasons; }
    public void setAnomalyReasons(String r)         { this.anomalyReasons = r; }
    public TransactionStatus getTxStatus()          { return txStatus; }
    public void setTxStatus(TransactionStatus s)    { this.txStatus = s; }
}
