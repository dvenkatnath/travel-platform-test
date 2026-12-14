package com.travelplatform.connector.aerticket;

import com.travelplatform.model.FareType;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everything needed to find an AerTicket fare again, packed into our offer id.
 *
 * <p>AerTicket fares only live inside a search session (15 minutes). The ref therefore also
 * carries the flights themselves, so that once the session has expired the connector can search
 * again and pick the same flights out of the new results.
 *
 * <p>AerTicket ids are long (a segment id is two prefixed UUIDs), and our offer ids travel in
 * URLs and database columns, so UUIDs are packed to 22 characters each when they have the
 * documented shape, and kept whole otherwise.
 *
 * @param fareId         AerTicket's fare id once a fare was chosen; null straight from search
 * @param expectedAmount the net price this offer was last quoted at; null straight from search
 * @param flights        flight designators in flying order, e.g. ["6E6269", "6E512"]
 */
record OfferRef(FareType fareType, String sessionId, Instant sessionExpiresAt, String segmentId, String fareId,
                BigDecimal expectedAmount, List<String> flights) {

    private static final String VERSION = "a1";
    private static final String SEP = "~";
    private static final Pattern UUID_SHAPE = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern SEGMENT_SHAPE = Pattern.compile("VEN-(" + UUID_SHAPE + ")_\\$_SEG-(" + UUID_SHAPE + ")");
    private static final Pattern FARE_SHAPE = Pattern.compile("FARE-(" + UUID_SHAPE + ")");
    private static final Pattern FLIGHT = Pattern.compile("[A-Z0-9]{2}[0-9]{1,4}[A-Z]?");

    OfferRef {
        Objects.requireNonNull(fareType, "fareType");
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(sessionExpiresAt, "sessionExpiresAt");
        Objects.requireNonNull(segmentId, "segmentId");
        flights = List.copyOf(flights);
        if (flights.isEmpty() || !flights.stream().allMatch(f -> FLIGHT.matcher(f).matches())) {
            throw new IllegalArgumentException("flights must be designators like 6E6269");
        }
    }

    OfferRef withFare(String newFareId, BigDecimal amount) {
        return new OfferRef(fareType, sessionId, sessionExpiresAt, segmentId, newFareId, amount, flights);
    }

    OfferRef inSession(String newSessionId, Instant expiresAt, String newSegmentId) {
        return new OfferRef(fareType, newSessionId, expiresAt, newSegmentId, null, expectedAmount, flights);
    }

    String encode() {
        return String.join(SEP, VERSION, fareType.name(), Long.toString(sessionExpiresAt.getEpochSecond(), 36),
                String.join(".", flights), packUuid(sessionId), packSegment(segmentId),
                fareId == null ? "-" : packFare(fareId),
                expectedAmount == null ? "-" : expectedAmount.movePointRight(2).toBigInteger().toString(36));
    }

    static Optional<OfferRef> decode(String offerId) {
        if (offerId == null) {
            return Optional.empty();
        }
        String[] p = offerId.split(SEP, -1);
        if (p.length != 8 || !VERSION.equals(p[0])) {
            return Optional.empty();
        }
        try {
            return Optional.of(new OfferRef(FareType.valueOf(p[1]), unpackUuid(p[4]), Instant.ofEpochSecond(Long.parseLong(p[2], 36)),
                    unpackSegment(p[5]), "-".equals(p[6]) ? null : unpackFare(p[6]),
                    "-".equals(p[7]) ? null : new BigDecimal(new BigInteger(p[7], 36)).movePointLeft(2),
                    List.of(p[3].split("\\."))));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private static String packSegment(String segmentId) {
        Matcher m = SEGMENT_SHAPE.matcher(segmentId);
        return m.matches() ? "s" + uuid(m.group(1)) + uuid(m.group(2)) : "x" + raw(segmentId);
    }

    private static String unpackSegment(String packed) {
        if (packed.startsWith("s") && packed.length() == 45) {
            return "VEN-" + uuid(packed.substring(1, 23)) + "_$_SEG-" + uuid(packed.substring(23));
        }
        return unraw(packed);
    }

    private static String packFare(String fareId) {
        Matcher m = FARE_SHAPE.matcher(fareId);
        return m.matches() ? "f" + uuid(m.group(1)) : "x" + raw(fareId);
    }

    private static String unpackFare(String packed) {
        if (packed.startsWith("f") && packed.length() == 23) {
            return "FARE-" + uuid(packed.substring(1));
        }
        return unraw(packed);
    }

    private static String packUuid(String id) {
        return UUID_SHAPE.matcher(id).matches() ? "u" + uuid(id) : "x" + raw(id);
    }

    private static String unpackUuid(String packed) {
        return packed.startsWith("u") && packed.length() == 23 ? uuid(packed.substring(1)) : unraw(packed);
    }

    /** A UUID as 22 url-safe characters, or back. Lower case, as AerTicket sends them. */
    private static String uuid(String value) {
        if (value.length() == 22) {
            ByteBuffer b = ByteBuffer.wrap(Base64.getUrlDecoder().decode(value));
            return new UUID(b.getLong(), b.getLong()).toString();
        }
        UUID u = UUID.fromString(value);
        ByteBuffer b = ByteBuffer.allocate(16).putLong(u.getMostSignificantBits()).putLong(u.getLeastSignificantBits());
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b.array());
    }

    private static String raw(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String unraw(String packed) {
        if (!packed.startsWith("x")) {
            throw new IllegalArgumentException("Unknown packing");
        }
        return new String(Base64.getUrlDecoder().decode(packed.substring(1)), StandardCharsets.UTF_8);
    }
}
