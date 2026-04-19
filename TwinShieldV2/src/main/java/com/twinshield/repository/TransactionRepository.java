package com.twinshield.repository;

import com.twinshield.entity.RiskLevel;
import com.twinshield.entity.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    /** All transactions for a specific user */
    List<Transaction> findByUserIdOrderByTimestampDesc(Long userId);

    /** HIGH and MEDIUM risk transactions only */
    List<Transaction> findByRiskLevelIn(List<RiskLevel> riskLevels);

    /** All anomalous transactions */
    List<Transaction> findByAnomalyTrue();

    /** Count transactions for a user after a given time — used for frequency check */
    @Query("SELECT COUNT(t) FROM Transaction t WHERE t.userId = :userId AND t.timestamp >= :since")
    int countByUserIdSince(@Param("userId") Long userId, @Param("since") LocalDateTime since);

    /** Check if this IP has been used before by this user */
    @Query("SELECT COUNT(t) FROM Transaction t WHERE t.userId = :userId AND t.location = :ip")
    int countByUserIdAndIp(@Param("userId") Long userId, @Param("ip") String ip);

    /** Check if this device has been used before by this user */
    @Query("SELECT COUNT(t) FROM Transaction t WHERE t.userId = :userId AND t.device = :device")
    int countByUserIdAndDevice(@Param("userId") Long userId, @Param("device") String device);

    /** Get all transactions by userId and risk level */
    List<Transaction> findByUserIdAndRiskLevel(Long userId, RiskLevel riskLevel);

    /** Get recent transactions for a user (last N) */
    @Query("SELECT t FROM Transaction t WHERE t.userId = :userId ORDER BY t.timestamp DESC")
    List<Transaction> findRecentByUserId(@Param("userId") Long userId);
}
