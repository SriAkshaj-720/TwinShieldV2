package com.twinshield.dto;
public class PythonRequestDTO {
    private Double amount;
    private Integer hour;
    private String device;
    private String ip;
    private Double avgAmount;
    private Integer txLastHour;
    private Integer txLastDay;
    private Long userId;

    public PythonRequestDTO() {}
    public Double getAmount()                       { return amount; }
    public void setAmount(Double amount)            { this.amount = amount; }
    public Integer getHour()                        { return hour; }
    public void setHour(Integer hour)               { this.hour = hour; }
    public String getDevice()                       { return device; }
    public void setDevice(String device)            { this.device = device; }
    public String getIp()                           { return ip; }
    public void setIp(String ip)                    { this.ip = ip; }
    public Double getAvgAmount()                    { return avgAmount; }
    public void setAvgAmount(Double a)              { this.avgAmount = a; }
    public Integer getTxLastHour()                  { return txLastHour; }
    public void setTxLastHour(Integer t)            { this.txLastHour = t; }
    public Integer getTxLastDay()                   { return txLastDay; }
    public void setTxLastDay(Integer t)             { this.txLastDay = t; }
}
