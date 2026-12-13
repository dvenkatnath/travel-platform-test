package com.travelplatform.tenantconfig.domain;

/** A configuration change that breaks a rule; reported to the console as a 400 with this message. */
public class InvalidConfigException extends RuntimeException {

    public InvalidConfigException(String message) {
        super(message);
    }
}
