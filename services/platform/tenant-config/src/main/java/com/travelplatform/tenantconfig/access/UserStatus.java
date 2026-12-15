package com.travelplatform.tenantconfig.access;

/** INVITED becomes ACTIVE at first sign-in. DISABLED users cannot sign in or change anything. */
public enum UserStatus {
    INVITED, ACTIVE, DISABLED
}
