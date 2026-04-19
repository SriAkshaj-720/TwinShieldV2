package com.twinshield.entity;

import jakarta.persistence.*;

/**
 * DigitalTwinProfile — behavioral fingerprint of each user.
 *
 * All thresholds are LEARNED from real transaction history.
 * Nothing is hardcoded — every field updates after each transaction.
 *
 * LEARNING FIELDS:
 *   averageTransaction  → running mean of all amounts
 *   sumSquaredAmounts   → for computing standard deviation (Welford method)
 *   transactionCount    → total transactions processed
 *   avgTxPerDay         → average daily transaction count
 *   maxObservedPerDay   → highest single-day transaction count observed
 *   maxObservedPerHour  → highest single-hour transaction count observed
 *   knownIps            → all IPs this user has transacted from
 *   knownDevices        → all devices this user has used
 *   normalLoginHours    → hours this user normally transacts
 */
@Entity
@Table(name = "digital_twin_profiles")
public class DigitalTwinProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    // ── Amount Behavior ───────────────────────────────────────────

    /** Running mean of all transaction amounts */
    @Column(name = "average_transaction", nullable = false)
    private Double averageTransaction;

    /**
     * Sum of squared amounts — used with Welford's algorithm
     * to compute running standard deviation without storing all values.
     * stdDev = sqrt(sumSquaredAmounts/n - mean²)
     */
    @Column(name = "sum_squared_amounts")
    private Double sumSquaredAmounts;

    /** Total transactions processed (used for average calculation) */
    @Column(name = "transaction_count", nullable = false)
    private Integer transactionCount;

    @Column(name = "min_amount")
    private Double minAmount;

    @Column(name = "max_amount")
    private Double maxAmount;

    // ── Frequency Behavior ────────────────────────────────────────

    /**
     * Average transactions per calendar day.
     * Updated as: avgPerDay = transactionCount / activeDays
     */
    @Column(name = "avg_tx_per_day")
    private Double avgTxPerDay;

    /**
     * Highest number of transactions observed in a single day.
     * Dynamic hourly limit = maxObservedPerDay * 1.5
     */
    @Column(name = "max_observed_per_day")
    private Integer maxObservedPerDay;

    /**
     * Highest number of transactions observed in a single hour.
     * Dynamic hourly limit = maxObservedPerHour * 2
     */
    @Column(name = "max_observed_per_hour")
    private Integer maxObservedPerHour;

    /**
     * Number of distinct calendar days this user has transacted.
     * Used to compute avgTxPerDay.
     */
    @Column(name = "active_days")
    private Integer activeDays;

    // ── IP / Device / Hour History ────────────────────────────────

    /** Comma-separated known IPs (max 20) */
    @Column(name = "known_ips", length = 1000)
    private String knownIps;

    /** Comma-separated known devices (max 10) */
    @Column(name = "known_devices", length = 500)
    private String knownDevices;

    /**
     * Comma-separated hours (0-23) this user normally transacts.
     * Built from real transaction history.
     */
    @Column(name = "normal_login_hours", length = 100)
    private String normalLoginHours;

    // ── Constructors ──────────────────────────────────────────────

    public DigitalTwinProfile() {}

    public DigitalTwinProfile(Long userId, Double initialAmount,
                               String normalLoginHours, String knownDevices,
                               String knownIps) {
        this.userId              = userId;
        this.averageTransaction  = initialAmount;
        this.sumSquaredAmounts   = initialAmount * initialAmount;
        this.transactionCount    = 0;
        this.avgTxPerDay         = 1.0;
        this.maxObservedPerDay   = 1;
        this.maxObservedPerHour  = 1;
        this.activeDays          = 1;
        this.normalLoginHours    = normalLoginHours;
        this.knownDevices        = knownDevices;
        this.knownIps            = knownIps;
        this.minAmount           = initialAmount;
        this.maxAmount           = initialAmount;
    }

    /**
     * Compute standard deviation from stored sum of squares.
     * Returns 0 if not enough data.
     */
    public double getStdDevAmount() {
        if (transactionCount < 2 || sumSquaredAmounts == null) return 0.0;
        double mean     = averageTransaction;
        double variance = (sumSquaredAmounts / transactionCount) - (mean * mean);
        return variance > 0 ? Math.sqrt(variance) : 0.0;
    }

    /**
     * Dynamic HIGH amount threshold.
     * Uses mean + 3×stdDev when enough data, else 4× mean.
     */
    public double getDynamicHighThreshold() {
        if (transactionCount < 5) return averageTransaction * 5.0;
        double stdDev = getStdDevAmount();
        if (stdDev > 0) return averageTransaction + (3.0 * stdDev);
        return averageTransaction * 3.0;
    }

    /**
     * Dynamic MEDIUM amount threshold.
     * Uses mean + 2×stdDev when enough data, else 2.5× mean.
     */
    public double getDynamicMediumThreshold() {
        if (transactionCount < 5) return averageTransaction * 3.0;
        double stdDev = getStdDevAmount();
        if (stdDev > 0) return averageTransaction + (2.0 * stdDev);
        return averageTransaction * 2.0;
    }

    /**
     * Dynamic per-hour transaction limit.
     * Allows 2× their personal observed maximum, minimum 3.
     */
    public int getDynamicHourlyLimit() {
        if (maxObservedPerHour == null || maxObservedPerHour < 1) return 3;
        return Math.max(3, maxObservedPerHour * 2);
    }

    /**
     * Dynamic per-day transaction limit.
     * Allows 2× their personal observed maximum, minimum 5.
     */
    public int getDynamicDailyLimit() {
        if (maxObservedPerDay == null || maxObservedPerDay < 1) return 5;
        return Math.max(5, maxObservedPerDay * 2);
    }

    // ─── Getters & Setters ────────────────────────────────────────

    public Long getId()                              { return id; }
    public void setId(Long id)                       { this.id = id; }
    public Long getUserId()                          { return userId; }
    public void setUserId(Long userId)               { this.userId = userId; }
    public Double getAverageTransaction()            { return averageTransaction; }
    public void setAverageTransaction(Double a)      { this.averageTransaction = a; }
    public Double getSumSquaredAmounts()             { return sumSquaredAmounts; }
    public void setSumSquaredAmounts(Double s)       { this.sumSquaredAmounts = s; }
    public Integer getTransactionCount()             { return transactionCount; }
    public void setTransactionCount(Integer c)       { this.transactionCount = c; }
    public Double getMinAmount()                     { return minAmount; }
    public void setMinAmount(Double m)               { this.minAmount = m; }
    public Double getMaxAmount()                     { return maxAmount; }
    public void setMaxAmount(Double m)               { this.maxAmount = m; }
    public Double getAvgTxPerDay()                   { return avgTxPerDay; }
    public void setAvgTxPerDay(Double a)             { this.avgTxPerDay = a; }
    public Integer getMaxObservedPerDay()            { return maxObservedPerDay; }
    public void setMaxObservedPerDay(Integer m)      { this.maxObservedPerDay = m; }
    public Integer getMaxObservedPerHour()           { return maxObservedPerHour; }
    public void setMaxObservedPerHour(Integer m)     { this.maxObservedPerHour = m; }
    public Integer getActiveDays()                   { return activeDays; }
    public void setActiveDays(Integer a)             { this.activeDays = a; }
    public String getKnownIps()                      { return knownIps; }
    public void setKnownIps(String knownIps)         { this.knownIps = knownIps; }
    public String getKnownDevices()                  { return knownDevices; }
    public void setKnownDevices(String d)            { this.knownDevices = d; }
    public String getNormalLoginHours()              { return normalLoginHours; }
    public void setNormalLoginHours(String h)        { this.normalLoginHours = h; }
}
