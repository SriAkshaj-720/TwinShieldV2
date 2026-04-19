package com.twinshield.repository;

import com.twinshield.entity.OtpVerification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface OtpVerificationRepository extends JpaRepository<OtpVerification, Long> {

    /** Find the latest PENDING OTP for a given transaction */
    Optional<OtpVerification> findByTransactionIdAndStatus(Long transactionId, String status);

    /** Find the latest PENDING OTP for a user */
    Optional<OtpVerification> findByUserIdAndStatus(Long userId, String status);

    /** Check if any PENDING OTP exists for this transaction */
    boolean existsByTransactionIdAndStatus(Long transactionId, String status);
}
