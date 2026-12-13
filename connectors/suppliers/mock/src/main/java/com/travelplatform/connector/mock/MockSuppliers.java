package com.travelplatform.connector.mock;

import com.travelplatform.connector.SupplierConnector;
import java.util.List;

/** The three demo suppliers. */
public final class MockSuppliers {

    public static List<SupplierConnector> all() {
        return List.of(
                new MockSupplierConnector(MockSupplierProfile.skyline()),
                new MockSupplierConnector(MockSupplierProfile.airhub()),
                new MockSupplierConnector(MockSupplierProfile.farebox()));
    }

    private MockSuppliers() {}
}
