package com.twinshield.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class TransactionRequestDTO {

    @NotNull(message = "User ID is required")
    private Long userId;

    @NotNull(message = "Amount is required")
    @Min(value = 1, message = "Amount must be at least 1")
    private Double amount;

    @NotBlank(message = "Device is required")
    private String device;

    private String location;

    /**
     * Set to TRUE for bank statement CSV/XLS uploads.
     * Skips frequency check — historical data is not real-time.
     */
    private boolean isHistorical = false;

    public Long getUserId()                         { return userId; }
    public void setUserId(Long userId)              { this.userId = userId; }
    public Double getAmount()                       { return amount; }
    public void setAmount(Double amount)            { this.amount = amount; }
    public String getDevice()                       { return device; }
    public void setDevice(String device)            { this.device = device; }
    public String getLocation()                     { return location; }
    public void setLocation(String location)        { this.location = location; }
    public boolean isHistorical()                   { return isHistorical; }
    public void setHistorical(boolean historical)   { isHistorical = historical; }
}
