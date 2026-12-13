package com.travelplatform.payments.mock;

import com.travelplatform.payments.AuthorizeRequest;
import com.travelplatform.payments.Authorization;
import com.travelplatform.payments.PaymentGateway;
import com.travelplatform.payments.PaymentMethod;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory payment gateway. Test methods:
 * <ul>
 *   <li>card token {@value #DECLINED_CARD}: declined for insufficient funds</li>
 *   <li>UPI id {@value #DECLINED_UPI}: declined by the customer's bank</li>
 *   <li>anything else: approved</li>
 * </ul>
 */
public final class MockPaymentGateway implements PaymentGateway {

    public static final String APPROVED_CARD = "tok_visa_4242";
    public static final String DECLINED_CARD = "tok_visa_0002_declined";
    public static final String DECLINED_UPI = "fail@upi";

    private final Map<String, Authorization> byId = new ConcurrentHashMap<>();
    private final Map<String, String> idByKey = new ConcurrentHashMap<>();

    @Override
    public synchronized Authorization authorize(AuthorizeRequest request) {
        String existing = idByKey.get(request.idempotencyKey());
        if (existing != null) {
            return byId.get(existing);
        }
        PaymentMethod method = request.method();
        String label = method.type() == PaymentMethod.Type.UPI ? method.token() : cardLabel(method.token());
        String decline = switch (method.type()) {
            case CARD -> DECLINED_CARD.equals(method.token()) ? "Card declined: insufficient funds" : null;
            case UPI -> DECLINED_UPI.equalsIgnoreCase(method.token()) ? "Payment declined by your bank" : null;
        };
        Authorization auth = new Authorization("pay_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16),
                decline == null ? Authorization.Status.AUTHORIZED : Authorization.Status.DECLINED, request.amount(), label, decline);
        byId.put(auth.id(), auth);
        idByKey.put(request.idempotencyKey(), auth.id());
        return auth;
    }

    @Override
    public synchronized Authorization capture(String authorizationId) {
        Authorization auth = find(authorizationId);
        return switch (auth.status()) {
            case AUTHORIZED -> store(auth.with(Authorization.Status.CAPTURED));
            case CAPTURED -> auth;
            default -> throw new IllegalStateException("Cannot capture a " + auth.status() + " payment");
        };
    }

    @Override
    public synchronized Authorization voidAuthorization(String authorizationId) {
        Authorization auth = find(authorizationId);
        return switch (auth.status()) {
            case AUTHORIZED -> store(auth.with(Authorization.Status.VOIDED));
            case CAPTURED -> throw new IllegalStateException("Captured payments are refunded, not voided");
            default -> auth;
        };
    }

    public Authorization find(String authorizationId) {
        Authorization auth = byId.get(authorizationId);
        if (auth == null) {
            throw new IllegalArgumentException("Unknown payment");
        }
        return auth;
    }

    private Authorization store(Authorization auth) {
        byId.put(auth.id(), auth);
        return auth;
    }

    private static String cardLabel(String token) {
        String digits = token.replaceAll("\\D", "");
        return "Visa ending " + (digits.length() >= 4 ? digits.substring(0, 4) : "0000");
    }
}
