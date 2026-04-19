package com.twinshield.dto;
public class PythonResponseDTO {
    private Boolean anomaly;
    private String riskLevel;
    private String reasons;

    public PythonResponseDTO() {}
    public PythonResponseDTO(Boolean anomaly, String riskLevel, String reasons) {
        this.anomaly = anomaly; this.riskLevel = riskLevel; this.reasons = reasons;
    }
    public Boolean getAnomaly()                 { return anomaly; }
    public void setAnomaly(Boolean anomaly)     { this.anomaly = anomaly; }
    public String getRiskLevel()                { return riskLevel; }
    public void setRiskLevel(String riskLevel)  { this.riskLevel = riskLevel; }
    public String getReasons()                  { return reasons; }
    public void setReasons(String reasons)      { this.reasons = reasons; }
}
