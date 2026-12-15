package com.travelplatform.tenantconfig.access;

/** Sign-in refused (for example a disabled user): a 403. */
public class AccessRefusedException extends RuntimeException {

    public AccessRefusedException(String message) {
        super(message);
    }
}
