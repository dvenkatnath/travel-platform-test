package com.travelplatform.tenantconfig.domain;

public class TenantNotFoundException extends RuntimeException {

    public TenantNotFoundException(String what) {
        super(what + " not found");
    }
}
