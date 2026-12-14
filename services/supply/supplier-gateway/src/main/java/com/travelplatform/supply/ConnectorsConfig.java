package com.travelplatform.supply;

import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.connector.mock.MockSupplierConnector;
import com.travelplatform.connector.mock.MockSupplierProfile;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The connectors this gateway can use. Each is a bean; the registry picks up every
 * {@link SupplierConnector} in the context. Real suppliers have their own config (see {@link AerTicketConfig}).
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "tp.suppliers.mock.enabled", havingValue = "true", matchIfMissing = true)
class ConnectorsConfig {

    @Bean
    SupplierConnector mockSkyline() {
        return new MockSupplierConnector(MockSupplierProfile.skyline());
    }

    @Bean
    SupplierConnector mockAirhub() {
        return new MockSupplierConnector(MockSupplierProfile.airhub());
    }

    @Bean
    SupplierConnector mockFarebox() {
        return new MockSupplierConnector(MockSupplierProfile.farebox());
    }
}
