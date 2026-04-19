package com.twinshield.entity;

/**
 * TransactionStatus — tracks whether a transaction is
 * awaiting OTP verification, approved, or blocked.
 */
public enum TransactionStatus {
    /** Transaction processed normally — LOW/MEDIUM risk */
    APPROVED,

    /** HIGH risk transaction held — waiting for user OTP verification */
    PENDING_OTP,

    /** Transaction blocked — OTP failed 3 times or expired */
    BLOCKED
}
