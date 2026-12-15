package com.travelplatform.tenantconfig.access;

/**
 * Rights in a bank's console. Everyone signed in may read their bank's settings; each role adds
 * the right to change one area. REPORTS also shows margins, so it is a right of its own.
 */
public enum ConsoleRole {
    BRANDING, RULES, SUPPLIERS, USERS, REPORTS
}
