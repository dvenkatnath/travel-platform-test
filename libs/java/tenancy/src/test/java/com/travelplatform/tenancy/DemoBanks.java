package com.travelplatform.tenancy;

import com.travelplatform.tenancy.jdbc.TenantMarker;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

/** Creates separate in-memory databases, one per demo bank, each marked with its owner. */
final class DemoBanks {

    static final TenantId AURORA = TenantId.of("aurora");
    static final TenantId MERIDIAN = TenantId.of("meridian");
    static final TenantId SAFFRON = TenantId.of("saffron");

    /** A fresh, uniquely named H2 database marked as owned by {@code owner}, with a bookings table. */
    static String database(TenantId owner) {
        String url = "jdbc:h2:mem:" + owner + "-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
        try (Connection c = DriverManager.getConnection(url, "sa", "");
                Statement s = c.createStatement()) {
            s.execute(TenantMarker.CREATE_SQL);
            s.execute("INSERT INTO " + TenantMarker.TABLE + " (tenant_id) VALUES ('" + owner + "')");
            s.execute("CREATE TABLE booking (ref VARCHAR(20) PRIMARY KEY, customer VARCHAR(50))");
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        return url;
    }

    static TenantRegistration registration(TenantId id, String url, TenantStatus status) {
        return new TenantRegistration(id, id.value(), status, new TenantDatabase(url, "sa", "", 3));
    }

    private DemoBanks() {}
}
