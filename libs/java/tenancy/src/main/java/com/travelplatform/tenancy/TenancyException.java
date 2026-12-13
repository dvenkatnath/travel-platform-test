package com.travelplatform.tenancy;

/** Base type for every refusal to serve a request because of its tenant. */
public abstract class TenancyException extends RuntimeException {

    protected TenancyException(String message) {
        super(message);
    }
}
