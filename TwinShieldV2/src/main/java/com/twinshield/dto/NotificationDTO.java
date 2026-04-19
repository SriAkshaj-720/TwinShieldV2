package com.twinshield.dto;
import com.twinshield.entity.RiskLevel;
import java.time.LocalDateTime;

public class NotificationDTO {
    private Long id;
    private Long userId;
    private Long transactionId;
    private String title;
    private String message;
    private String type;
    private RiskLevel riskLevel;
    private Boolean isRead;
    private LocalDateTime createdAt;

    public Long getId()                            { return id; }
    public void setId(Long id)                     { this.id = id; }
    public Long getUserId()                        { return userId; }
    public void setUserId(Long u)                  { this.userId = u; }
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
