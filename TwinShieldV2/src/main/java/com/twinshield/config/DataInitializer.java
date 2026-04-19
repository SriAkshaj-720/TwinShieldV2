package com.twinshield.config;

import com.twinshield.entity.*;
import com.twinshield.entity.UserRole;
import com.twinshield.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * DataInitializer — seeds realistic transaction history so the
 * Digital Twin profile starts with a well-calibrated behavioral baseline.
 *
 * Arjun's history reflects real HDFC UPI patterns:
 *   - Small UPI payments (₹50–₹5000) spread across multiple days
 *   - Max 3–4 per day normally
 *   - Transacts 9 AM–9 PM
 *   This means dynamic thresholds will be set appropriately.
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(DataInitializer.class);

    @Autowired private UserRepository               userRepository;
    @Autowired private TransactionRepository        transactionRepository;
    @Autowired private DigitalTwinProfileRepository profileRepository;

    @Override
    public void run(String... args) throws Exception {
        if (userRepository.count() > 0) {
            logger.info("[TwinShield] DB already seeded — skipping.");
            return;
        }

        logger.info("[TwinShield] ═══ Seeding Data ═══");

        // ── Users ──────────────────────────────────────────────────
        User arjun   = userRepository.save(new User(
                "Arjun Sharma",  "arjun.sharma@kluniv.ac.in",  "twinshield123", "9876543210"));
        User priya   = userRepository.save(new User(
                "Priya Reddy",   "priya.reddy@kluniv.ac.in",   "twinshield123", "9876543211"));
        User sukriti = userRepository.save(new User(
                "Sukriti Ganti", "sukriti.ganti@kluniv.ac.in", "twinshield123", "9876543212"));

        // ── Arjun's realistic UPI transaction history ──────────────
        // Small daily payments: food, transport, groceries
        // This builds the Digital Twin's behavioral baseline
        double[] arjunAmounts = {
            125, 344, 560, 500, 520, 1000, 350, 140, 200, 300,
            50, 200, 500, 110, 170, 902, 4660, 5000, 1300, 600
        };
        // All from college IP (103.255.144.74), mobile-upi device
        // Hours: 9–21 (daytime pattern)
        int[] arjunHours = {9,10,14,11,15,16,9,13,14,15,10,11,14,9,10,14,11,9,15,13};

        double sumSq = 0, sum = 0;
        int count = 0;
        for (int i = 0; i < arjunAmounts.length; i++) {
            double amt = arjunAmounts[i];
            sum += amt;
            sumSq += amt * amt;
            count++;
            tx(arjun.getId(), amt, "mobile-upi", "103.255.144.74",
               false, RiskLevel.LOW, null,
               -(arjunAmounts.length - i) * 24 + arjunHours[i] - 12);
        }

        // Build Arjun's Digital Twin Profile from real history
        double mean   = sum / count;
        double stdDev = Math.sqrt(sumSq / count - mean * mean);
        DigitalTwinProfile p1 = new DigitalTwinProfile(
                arjun.getId(), mean,
                "9,10,11,12,13,14,15,16",
                "mobile-upi,trusted",
                "103.255.144.74,10.231.22.71");
        p1.setTransactionCount(count);
        p1.setSumSquaredAmounts(sumSq);
        p1.setMinAmount(50.0);
        p1.setMaxAmount(5000.0);
        p1.setMaxObservedPerDay(4);   // max 4 transactions in one day
        p1.setMaxObservedPerHour(2);  // max 2 transactions in one hour
        p1.setAvgTxPerDay(2.5);
        p1.setActiveDays(8);
        profileRepository.save(p1);

        logger.info("[TwinShield] Arjun's profile → mean=₹{} stdDev=₹{} HIGH>₹{} MEDIUM>₹{} hourLimit={} dayLimit={}",
                String.format("%.0f", mean),
                String.format("%.0f", stdDev),
                String.format("%.0f", mean + 3 * stdDev),
                String.format("%.0f", mean + 2 * stdDev),
                p1.getDynamicHourlyLimit(),
                p1.getDynamicDailyLimit());

        // ── Priya's profile (slightly higher spender) ──────────────
        double[] priyaAmts = {11000, 8000, 12000, 5000, 15000, 9000, 11000, 13000};
        double priyaSum = 0, priyaSumSq = 0;
        for (double a : priyaAmts) { priyaSum += a; priyaSumSq += a * a; }
        double priyaMean = priyaSum / priyaAmts.length;

        for (int i = 0; i < priyaAmts.length; i++) {
            tx(priya.getId(), priyaAmts[i], "trusted", "103.255.144.74",
               false, RiskLevel.LOW, null, -(priyaAmts.length - i) * 24);
        }
        DigitalTwinProfile p2 = new DigitalTwinProfile(
                priya.getId(), priyaMean,
                "8,9,10,11,12,15,16",
                "trusted,laptop-trusted",
                "103.255.144.74,10.231.22.71");
        p2.setTransactionCount(priyaAmts.length);
        p2.setSumSquaredAmounts(priyaSumSq);
        p2.setMaxObservedPerDay(3);
        p2.setMaxObservedPerHour(1);
        p2.setAvgTxPerDay(1.5);
        p2.setActiveDays(6);
        profileRepository.save(p2);

        // ── Sukriti's profile ──────────────────────────────────────
        double[] sukritiAmts = {7200, 8000, 9000, 6500, 8500, 10000, 7500, 8200};
        double sukritiSum = 0, sukritiSumSq = 0;
        for (double a : sukritiAmts) { sukritiSum += a; sukritiSumSq += a * a; }
        double sukritiMean = sukritiSum / sukritiAmts.length;

        for (int i = 0; i < sukritiAmts.length; i++) {
            tx(sukriti.getId(), sukritiAmts[i], "trusted", "103.255.144.74",
               false, RiskLevel.LOW, null, -(sukritiAmts.length - i) * 24);
        }
        DigitalTwinProfile p3 = new DigitalTwinProfile(
                sukriti.getId(), sukritiMean,
                "10,11,14,15,16,17,18",
                "trusted,laptop-trusted",
                "103.255.144.74");
        p3.setTransactionCount(sukritiAmts.length);
        p3.setSumSquaredAmounts(sukritiSumSq);
        p3.setMaxObservedPerDay(3);
        p3.setMaxObservedPerHour(1);
        p3.setAvgTxPerDay(1.5);
        p3.setActiveDays(6);
        profileRepository.save(p3);

        // ── A few pre-seeded anomalous transactions for demo ───────
        // These won't trigger notifications (seeded directly, not through engine)
        tx(arjun.getId(), 85000.0, "untrusted", "45.33.21.100", true,
           RiskLevel.HIGH,
           "💰 Amount ₹85000 exceeds personal HIGH threshold; 🌐 Unknown IP: 45.33.21.100; 📱 Unknown device",
           -3);
        tx(priya.getId(), 65000.0, "untrusted", "203.14.5.78", true,
           RiskLevel.HIGH,
           "💰 Amount ₹65000 exceeds personal HIGH threshold; 🌐 Unknown IP; 🌙 Midnight transaction",
           -6);

        logger.info("[TwinShield] ═══ Seed complete ═══");
        logger.info("[TwinShield] 3 users | profiles calibrated | 2 demo alerts");
        logger.info("[TwinShield] Login: arjun.sharma@kluniv.ac.in / twinshield123");
    }

    private void tx(Long userId, Double amount, String device, String ip,
                    boolean anomaly, RiskLevel risk, String reasons, int hoursFromNow) {
        Transaction t = new Transaction();
        t.setUserId(userId);
        t.setAmount(amount);
        t.setDevice(device);
        t.setLocation(ip);
        t.setTimestamp(LocalDateTime.now().plusHours(hoursFromNow));
        t.setAnomaly(anomaly);
        t.setRiskLevel(risk);
        t.setAnomalyReasons(reasons);
        transactionRepository.save(t);
    }
}
