package com.twinshield.service.impl;

import com.twinshield.dto.*;
import com.twinshield.entity.*;
import com.twinshield.entity.TransactionStatus;
import com.twinshield.exception.ResourceNotFoundException;
import com.twinshield.repository.*;
import com.twinshield.service.NotificationService;
import com.twinshield.service.OtpService;
import com.twinshield.service.TransactionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * TransactionServiceImpl — Digital Twin anomaly engine with DYNAMIC thresholds.
 *
 * ALL thresholds are learned from each user's real behavior:
 *
 *  [1] AMOUNT    → flags if > mean + 2×stdDev (personal) not a fixed multiplier
 *  [2] FREQUENCY → flags if > 2× their personal max per hour/day (not hardcoded 3/10)
 *  [3] IP        → unknown IP check (same as before)
 *  [4] DEVICE    → unknown device check
 *  [5] HOUR      → outside personal normal hours
 *
 * LEARNING MODE: first 5 transactions build the profile, no flagging.
 * After 5+: dynamic thresholds kick in based on real data.
 */
@Service
@Transactional
public class TransactionServiceImpl implements TransactionService {

    private static final Logger logger = LoggerFactory.getLogger(TransactionServiceImpl.class);

    // Minimum transactions before dynamic thresholds activate
    private static final int LEARNING_THRESHOLD = 5;

    // Max IPs/devices stored in profile
    private static final int MAX_KNOWN_IPS     = 20;
    private static final int MAX_KNOWN_DEVICES = 10;

    @Autowired private TransactionRepository        transactionRepository;
    @Autowired private UserRepository               userRepository;
    @Autowired private DigitalTwinProfileRepository profileRepository;
    @Autowired private NotificationService          notificationService;
    @Autowired private OtpService                  otpService;
    @Autowired private RestTemplate                 restTemplate;

    @Value("${python.flask.url}")
    private String flaskBaseUrl;

    // ════════════════════════════════════════════════════════════
    //  MAIN PIPELINE
    // ════════════════════════════════════════════════════════════

    @Override
    public TransactionResponseDTO processTransaction(TransactionRequestDTO request) {

        logger.info("[TwinShield] ── Transaction ─ userId={} amount={} ip={}",
                request.getUserId(), request.getAmount(), request.getLocation());

        // 1. Validate user
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found: " + request.getUserId()));

        // 2. Load or create Digital Twin Profile
        DigitalTwinProfile profile = profileRepository
                .findByUserId(request.getUserId())
                .orElseGet(() -> createDefaultProfile(
                        request.getUserId(), request.getAmount(),
                        request.getDevice(), request.getLocation()));

        // 3. Save transaction (default LOW)
        Transaction tx = new Transaction();
        tx.setUserId(request.getUserId());
        tx.setAmount(request.getAmount());
        tx.setDevice(request.getDevice());
        tx.setLocation(request.getLocation());
        tx.setTimestamp(LocalDateTime.now());
        tx.setAnomaly(false);
        tx.setRiskLevel(RiskLevel.LOW);
        tx = transactionRepository.save(tx);

        // 4. Run anomaly engine (dynamic thresholds)
        AnomalyResult result = runDynamicAnomalyEngine(tx, profile);

        // 5. Also call Flask for extra intelligence
        AnomalyResult flaskResult = callFlask(tx, profile);
        if (flaskResult.score > result.score) result = flaskResult;

        // 6. Update transaction
        tx.setAnomaly(result.isAnomaly);
        tx.setRiskLevel(result.riskLevel);
        tx.setAnomalyReasons(result.reasons.isEmpty() ? null :
                String.join("; ", result.reasons));
        tx = transactionRepository.save(tx);

        logger.info("[TwinShield] Result → risk={} anomaly={} reasons={}",
                result.riskLevel, result.isAnomaly, result.reasons);

        // 7. Update profile (it learns from this transaction)
        updateProfile(profile, tx);

        // 8. Send notification if anomaly detected
        if (result.isAnomaly) {
            notificationService.createAndSend(user, tx, result.riskLevel,
                    String.join("; ", result.reasons));
        }

        return toResponseDTO(tx, user.getName());
    }

    // ════════════════════════════════════════════════════════════
    //  DYNAMIC ANOMALY ENGINE
    // ════════════════════════════════════════════════════════════

    private AnomalyResult runDynamicAnomalyEngine(Transaction tx,
                                                   DigitalTwinProfile profile) {
        int          score   = 0;
        List<String> reasons = new ArrayList<>();
        int          count   = profile.getTransactionCount();
        int          hour    = tx.getTimestamp().getHour();

        // ── LEARNING MODE ─────────────────────────────────────────
        // First N transactions: build the profile, do not flag anything
        if (count < LEARNING_THRESHOLD) {
            logger.info("[TwinShield][Engine] Learning mode ({}/{} txns) — no flags yet",
                    count, LEARNING_THRESHOLD);
            return new AnomalyResult(false, RiskLevel.LOW, 0, List.of());
        }

        // ────────────────────────────────────────────────────────
        // CHECK 1 — AMOUNT (dynamic: mean ± stdDev)
        // ────────────────────────────────────────────────────────
        double highThreshold   = profile.getDynamicHighThreshold();
        double mediumThreshold = profile.getDynamicMediumThreshold();
        double mean            = profile.getAverageTransaction();
        double stdDev          = profile.getStdDevAmount();
        double amount          = tx.getAmount();

        logger.debug("[TwinShield][Amount] ₹{} | mean=₹{} stdDev=₹{} | HIGH>₹{} MEDIUM>₹{}",
                String.format("%.0f", amount),
                String.format("%.0f", mean),
                String.format("%.0f", stdDev),
                String.format("%.0f", highThreshold),
                String.format("%.0f", mediumThreshold));

        if (amount > highThreshold) {
            score += 3;
            reasons.add(String.format(
                "💰 Amount ₹%.0f exceeds your HIGH threshold ₹%.0f (your avg ₹%.0f ± ₹%.0f stdDev)",
                amount, highThreshold, mean, stdDev));
        } else if (amount > mediumThreshold) {
            score += 2;
            reasons.add(String.format(
                "💰 Amount ₹%.0f exceeds your MEDIUM threshold ₹%.0f (your avg ₹%.0f ± ₹%.0f stdDev)",
                amount, mediumThreshold, mean, stdDev));
        }

        // ────────────────────────────────────────────────────────
        // CHECK 2 — FREQUENCY (dynamic: based on personal max)
        // ────────────────────────────────────────────────────────
        LocalDateTime now         = tx.getTimestamp();
        int txLastHour = transactionRepository.countByUserIdSince(
                tx.getUserId(), now.minusHours(1));
        int txLastDay  = transactionRepository.countByUserIdSince(
                tx.getUserId(), now.minusDays(1));

        int hourlyLimit = profile.getDynamicHourlyLimit();
        int dailyLimit  = profile.getDynamicDailyLimit();

        logger.debug("[TwinShield][Freq] lastHour={} (limit={}) lastDay={} (limit={})",
                txLastHour, hourlyLimit, txLastDay, dailyLimit);

        if (txLastHour >= hourlyLimit) {
            score += 3;
            reasons.add(String.format(
                "⚡ %d transactions in last hour — exceeds your personal limit of %d (your max ever: %d)",
                txLastHour, hourlyLimit, profile.getMaxObservedPerHour()));
        }
        if (txLastDay >= dailyLimit) {
            score += 2;
            reasons.add(String.format(
                "📊 %d transactions in last 24h — exceeds your personal limit of %d (your max ever: %d)",
                txLastDay, dailyLimit, profile.getMaxObservedPerDay()));
        }

        // ────────────────────────────────────────────────────────
        // CHECK 3 — IP ADDRESS
        // ────────────────────────────────────────────────────────
        List<String> knownIps = parseList(profile.getKnownIps());
        if (!knownIps.isEmpty() && !knownIps.contains(tx.getLocation())) {
            score += 3;
            reasons.add("🌐 New/unknown IP: " + tx.getLocation()
                    + " (you normally use " + knownIps.size() + " known IPs)");
        }

        // ────────────────────────────────────────────────────────
        // CHECK 4 — DEVICE
        // ────────────────────────────────────────────────────────
        List<String> knownDevices = parseList(profile.getKnownDevices());
        if (!knownDevices.isEmpty() && !knownDevices.contains(tx.getDevice())) {
            score += 2;
            reasons.add("📱 Unknown device: '" + tx.getDevice()
                    + "' not in your registered devices");
        }

        // ────────────────────────────────────────────────────────
        // CHECK 5 — TRANSACTION HOUR
        // ────────────────────────────────────────────────────────
        List<Integer> normalHours = parseHours(profile.getNormalLoginHours());
        if (!normalHours.isEmpty() && !normalHours.contains(hour)) {
            score += 1;
            reasons.add("🕐 Unusual hour: " + hour
                    + ":00 is outside your normal transaction hours (" 
                    + profile.getNormalLoginHours() + ")");
        }

        // After-hours penalty (midnight window 0–4 AM)
        if (hour >= 0 && hour <= 4) {
            score += 1;
            reasons.add("🌙 Midnight-window transaction at " + hour + ":00");
        }

        // ── Score → Risk Level ────────────────────────────────────
        logger.info("[TwinShield][Engine] Score={} | Reasons={}", score, reasons);

        RiskLevel risk;
        boolean   isAnomaly;
        if (score >= 5) {
            risk = RiskLevel.HIGH; isAnomaly = true;
        } else if (score >= 2) {
            risk = RiskLevel.MEDIUM; isAnomaly = true;
        } else {
            risk = RiskLevel.LOW; isAnomaly = false;
        }

        return new AnomalyResult(isAnomaly, risk, score, reasons);
    }

    // ════════════════════════════════════════════════════════════
    //  UPDATE PROFILE — Profile Learns After Every Transaction
    // ════════════════════════════════════════════════════════════

    private void updateProfile(DigitalTwinProfile profile, Transaction tx) {

        int    oldCount = profile.getTransactionCount();
        double oldMean  = profile.getAverageTransaction();
        double amount   = tx.getAmount();
        int    newCount = oldCount + 1;

        // ── Update running mean ───────────────────────────────────
        double newMean = ((oldMean * oldCount) + amount) / newCount;
        profile.setAverageTransaction(newMean);
        profile.setTransactionCount(newCount);

        // ── Update sum of squares (for stdDev via online algorithm)
        double oldSum = profile.getSumSquaredAmounts() != null
                ? profile.getSumSquaredAmounts() : (oldMean * oldMean * oldCount);
        profile.setSumSquaredAmounts(oldSum + (amount * amount));

        // ── Update min/max ────────────────────────────────────────
        if (profile.getMinAmount() == null || amount < profile.getMinAmount())
            profile.setMinAmount(amount);
        if (profile.getMaxAmount() == null || amount > profile.getMaxAmount())
            profile.setMaxAmount(amount);

        // ── Update IP history ─────────────────────────────────────
        List<String> ips = parseList(profile.getKnownIps());
        if (!ips.contains(tx.getLocation())) {
            if (ips.size() >= MAX_KNOWN_IPS) ips.remove(0);
            ips.add(tx.getLocation());
            profile.setKnownIps(String.join(",", ips));
        }

        // ── Update device history ─────────────────────────────────
        List<String> devices = parseList(profile.getKnownDevices());
        if (!devices.contains(tx.getDevice())) {
            if (devices.size() >= MAX_KNOWN_DEVICES) devices.remove(0);
            devices.add(tx.getDevice());
            profile.setKnownDevices(String.join(",", devices));
        }

        // ── Update normal hours ───────────────────────────────────
        int hour = tx.getTimestamp().getHour();
        List<Integer> hours = parseHours(profile.getNormalLoginHours());
        if (!hours.contains(hour)) {
            hours.add(hour);
            Collections.sort(hours);
            profile.setNormalLoginHours(
                    hours.stream().map(String::valueOf).collect(Collectors.joining(",")));
        }

        // ── Update frequency stats ────────────────────────────────
        LocalDateTime now = tx.getTimestamp();

        // Today's count (including current tx)
        int todayCount = transactionRepository.countByUserIdSince(
                tx.getUserId(), now.toLocalDate().atStartOfDay()) + 1;

        // This hour's count (including current tx)
        int thisHourCount = transactionRepository.countByUserIdSince(
                tx.getUserId(), now.minusHours(1)) + 1;

        // Update max observed per day/hour
        if (profile.getMaxObservedPerDay() == null
                || todayCount > profile.getMaxObservedPerDay()) {
            profile.setMaxObservedPerDay(todayCount);
        }
        if (profile.getMaxObservedPerHour() == null
                || thisHourCount > profile.getMaxObservedPerHour()) {
            profile.setMaxObservedPerHour(thisHourCount);
        }

        // Update active days (approximate: increment if new day vs last tx)
        int activeDays = profile.getActiveDays() != null ? profile.getActiveDays() : 1;
        // Only increment active days once per new calendar day
        // (simple approximation: activeDays grows slowly)
        if (newCount % 3 == 0) activeDays = Math.max(1, activeDays + 1);
        profile.setActiveDays(activeDays);

        // Update avg tx per day
        if (activeDays > 0) {
            profile.setAvgTxPerDay((double) newCount / activeDays);
        }

        profileRepository.save(profile);

        logger.debug("[TwinShield][Profile] Updated userId={} | mean=₹{} stdDev=₹{} " +
                     "| hourLimit={} dayLimit={} | ips={} devices={}",
                profile.getUserId(),
                String.format("%.0f", newMean),
                String.format("%.0f", profile.getStdDevAmount()),
                profile.getDynamicHourlyLimit(),
                profile.getDynamicDailyLimit(),
                profile.getKnownIps(),
                profile.getKnownDevices());
    }

    // ════════════════════════════════════════════════════════════
    //  OTHER SERVICE METHODS
    // ════════════════════════════════════════════════════════════

    @Override
    @Transactional(readOnly = true)
    public List<TransactionResponseDTO> getAllTransactions() {
        return transactionRepository.findAll().stream()
                .map(t -> toResponseDTO(t,
                        userRepository.findById(t.getUserId())
                                .map(User::getName).orElse("Unknown")))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransactionResponseDTO> getTransactionsByUser(Long userId) {
        return transactionRepository.findByUserIdOrderByTimestampDesc(userId).stream()
                .map(t -> toResponseDTO(t,
                        userRepository.findById(userId)
                                .map(User::getName).orElse("Unknown")))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<AlertDTO> getAlerts() {
        List<RiskLevel> levels = Arrays.asList(RiskLevel.HIGH, RiskLevel.MEDIUM);
        return transactionRepository.findByRiskLevelIn(levels).stream()
                .map(t -> toAlertDTO(t,
                        userRepository.findById(t.getUserId())
                                .map(User::getName).orElse("Unknown")))
                .collect(Collectors.toList());
    }

    // ════════════════════════════════════════════════════════════
    //  FLASK INTEGRATION
    // ════════════════════════════════════════════════════════════

    private AnomalyResult callFlask(Transaction tx, DigitalTwinProfile profile) {
        try {
            String url  = flaskBaseUrl + "/analyze";
            int    hour = tx.getTimestamp().getHour();
            int txLastHour = transactionRepository.countByUserIdSince(
                    tx.getUserId(), tx.getTimestamp().minusHours(1));
            int txLastDay = transactionRepository.countByUserIdSince(
                    tx.getUserId(), tx.getTimestamp().minusDays(1));

            PythonRequestDTO req = new PythonRequestDTO();
            req.setAmount(tx.getAmount());
            req.setHour(hour);
            req.setDevice(tx.getDevice());
            req.setIp(tx.getLocation());
            req.setAvgAmount(profile.getAverageTransaction());
            req.setTxLastHour(txLastHour);
            req.setTxLastDay(txLastDay);
            req.setUserId(tx.getUserId());

            PythonResponseDTO resp = restTemplate.postForObject(
                    url, req, PythonResponseDTO.class);

            if (resp != null) {
                List<String> reasons = new ArrayList<>();
                if (resp.getReasons() != null && !resp.getReasons().isBlank())
                    reasons.add("[Flask] " + resp.getReasons());
                RiskLevel rl = parseRiskLevel(resp.getRiskLevel());
                int score = rl == RiskLevel.HIGH ? 5 :
                            rl == RiskLevel.MEDIUM ? 2 : 0;
                return new AnomalyResult(resp.getAnomaly(), rl, score, reasons);
            }
        } catch (RestClientException e) {
            logger.warn("[TwinShield][Flask] Unreachable — using Java engine only");
        }
        return new AnomalyResult(false, RiskLevel.LOW, 0, new ArrayList<>());
    }

    // ════════════════════════════════════════════════════════════
    //  HELPERS
    // ════════════════════════════════════════════════════════════

    private DigitalTwinProfile createDefaultProfile(Long userId, Double initialAmount,
                                                     String device, String ip) {
        logger.info("[TwinShield] Creating Digital Twin Profile for userId={}", userId);
        DigitalTwinProfile p = new DigitalTwinProfile();
        p.setUserId(userId);
        p.setAverageTransaction(initialAmount != null ? initialAmount : 0.0);
        p.setSumSquaredAmounts(initialAmount != null ? initialAmount * initialAmount : 0.0);
        p.setTransactionCount(0);
        p.setMinAmount(initialAmount);
        p.setMaxAmount(initialAmount);
        p.setAvgTxPerDay(1.0);
        p.setMaxObservedPerDay(1);
        p.setMaxObservedPerHour(1);
        p.setActiveDays(1);
        p.setKnownIps(ip != null ? ip : "");
        p.setKnownDevices(device != null ? device : "");
        int hour = LocalDateTime.now().getHour();
        p.setNormalLoginHours(String.valueOf(hour));
        return profileRepository.save(p);
    }

    private List<String> parseList(String csv) {
        if (csv == null || csv.isBlank()) return new ArrayList<>();
        return new ArrayList<>(Arrays.asList(csv.split(",")));
    }

    private List<Integer> parseHours(String csv) {
        if (csv == null || csv.isBlank()) return new ArrayList<>();
        List<Integer> hours = new ArrayList<>();
        for (String s : csv.split(",")) {
            try { hours.add(Integer.parseInt(s.trim())); }
            catch (NumberFormatException ignored) {}
        }
        return hours;
    }

    private RiskLevel parseRiskLevel(String level) {
        if (level == null) return RiskLevel.LOW;
        try { return RiskLevel.valueOf(level.toUpperCase()); }
        catch (IllegalArgumentException e) { return RiskLevel.LOW; }
    }

    private TransactionResponseDTO toResponseDTO(Transaction t, String userName) {
        TransactionResponseDTO dto = new TransactionResponseDTO();
        dto.setId(t.getId());
        dto.setUserId(t.getUserId());
        dto.setUserName(userName);
        dto.setAmount(t.getAmount());
        dto.setTimestamp(t.getTimestamp());
        dto.setDevice(t.getDevice());
        dto.setLocation(t.getLocation());
        dto.setAnomaly(t.getAnomaly());
        dto.setRiskLevel(t.getRiskLevel());
        dto.setAnomalyReasons(t.getAnomalyReasons());
        return dto;
    }

    private AlertDTO toAlertDTO(Transaction t, String userName) {
        AlertDTO dto = new AlertDTO();
        dto.setTransactionId(t.getId());
        dto.setUserId(t.getUserId());
        dto.setUserName(userName);
        dto.setAmount(t.getAmount());
        dto.setTimestamp(t.getTimestamp());
        dto.setDevice(t.getDevice());
        dto.setLocation(t.getLocation());
        dto.setAnomaly(t.getAnomaly());
        dto.setRiskLevel(t.getRiskLevel());
        dto.setAnomalyReasons(t.getAnomalyReasons());
        dto.setAlertMessage(t.getRiskLevel() == RiskLevel.HIGH
                ? "⚠ HIGH RISK: ₹" + String.format("%.0f", t.getAmount())
                  + " from " + t.getLocation()
                : "⚡ MEDIUM RISK: ₹" + String.format("%.0f", t.getAmount())
                  + " from " + t.getLocation());
        return dto;
    }

    private static class AnomalyResult {
        boolean isAnomaly; RiskLevel riskLevel; int score; List<String> reasons;
        AnomalyResult(boolean a, RiskLevel r, int s, List<String> rs) {
            isAnomaly = a; riskLevel = r; score = s; reasons = rs;
        }
    }
}
