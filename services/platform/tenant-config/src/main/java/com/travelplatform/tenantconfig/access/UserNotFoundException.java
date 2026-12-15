package com.travelplatform.tenantconfig.access;

/** No such console user at this bank: a 404. */
public class UserNotFoundException extends RuntimeException {

    public UserNotFoundException(String message) {
        super(message);
    }
}
