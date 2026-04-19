package com.twinshield.entity;

/**
 * UserRole — defines access level for each user.
 *
 *  ADMIN → can see ALL users' transactions, manage users,
 *           view system-wide analytics, block/unblock accounts.
 *
 *  USER  → can only see their own transactions, alerts,
 *           notifications, and OTP verification flow.
 */
public enum UserRole {
    ADMIN,
    USER
}
