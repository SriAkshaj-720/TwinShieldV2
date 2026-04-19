package com.twinshield.dto;
import com.twinshield.entity.RiskLevel;
import java.time.LocalDateTime;

public class AlertDTO {
    private Long transactionId;
    private Long userId;
    private String userName;
    private Double amount;
    private LocalDateTime timestamp;
    private String device;
    private String location;
    private Boolean anomaly;
    private RiskLevel riskLevel;
    private String alertMessage;
    private String anomalyReasons;

    public Long getTransactionId()                  { return transactionId; }
    public void setTransactionId(Long t)            { this.transactionId = t; }
    public Long getUserId()                         { return userId; }
    public void setUserId(Long u)                   { this.userId = u; }
    public String getUserName()                     { return userName; }
    public void setUserName(String u)               { this.userName = u; }
    public Double getAmount()                       { return amount; }
    public void setAmount(Double a)                 { this.amount = a; }
    public LocalDateTime getTimestamp()             { return timestamp; }
    public void setTimestamp(LocalDateTime t)       { this.timestamp = t; }
    public String getDevice()                       { return device; }
    public void setDevice(String d)                 { this.device = d; }
    public String getLocation()                     { return location; }
    public void setLocation(String l)               { this.location = l; }
    public Boolean getAnomaly()                     { return anomaly; }
    public void setAnomaly(Boolean a)               { this.anomaly = a; }
    public RiskLevel getRiskLevel()                 { return riskLevel; }
    public void setRiskLevel(RiskLevel r)           { this.riskLevel = r; }
    public String getAlertMessage()                 { return alertMessage; }
    public void setAlertMessage(String m)           { this.alertMessage = m; }
    public String getAnomalyReasons()               { return anomalyReasons; }
    public void setAnomalyReasons(String r)         { this.anomalyReasons = r; }
}
