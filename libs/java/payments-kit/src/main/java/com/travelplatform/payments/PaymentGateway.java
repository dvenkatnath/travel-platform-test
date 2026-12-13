package com.travelplatform.payments;

/**
 * One bank's payment gateway (usually the bank's own, else a licensed payment aggregator).
 * All methods are idempotent: the saga retries with the same idempotency key or id.
 */
public interface PaymentGateway {

    /** Reserves the amount on the method. A decline is an answer, not an exception. */
    Authorization authorize(AuthorizeRequest request);

    /** Takes the authorised money. Capturing a captured authorisation is not an error. */
    Authorization capture(String authorizationId);

    /** Lets the authorisation go, as compensation. Voiding a voided or declined one is not an error. */
    Authorization voidAuthorization(String authorizationId);
}
