package com.travelplatform.supply;

import com.travelplatform.connector.IdempotencyStore;
import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.connector.aerticket.AerTicketConnector;
import com.travelplatform.connector.aerticket.AerTicketSettings;
import com.travelplatform.model.FareType;
import java.net.URI;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The AerTicket connector, deployed only when {@code tp.suppliers.aerticket.enabled} is true.
 * Deploying it does not sell anything yet: each bank switches it on in the console.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "tp.suppliers.aerticket.enabled", havingValue = "true")
@EnableConfigurationProperties(AerTicketConfig.Properties.class)
class AerTicketConfig {

    /**
     * @param baseUrl      AerTicket API root, ending in {@code /api}
     * @param refreshToken the platform's AerTicket refresh token (a secret; from the environment)
     * @param fareTypes    which of our fare types to search AerTicket for; each is one more search
     * @param pollInterval pause between polls of search results and ticketing status
     */
    @ConfigurationProperties(prefix = "tp.suppliers.aerticket")
    record Properties(URI baseUrl, String refreshToken, List<FareType> fareTypes, Duration pollInterval) {

        Properties {
            if (baseUrl == null) baseUrl = URI.create("https://dev-booking.elkanio.com/api");
            if (fareTypes == null || fareTypes.isEmpty()) fareTypes = List.of(FareType.PUBLISHED);
            if (pollInterval == null) pollInterval = Duration.ofMillis(700);
        }

        @Override
        public String toString() {
            return "Properties[baseUrl=" + baseUrl + ", fareTypes=" + fareTypes + "]";
        }
    }

    @Bean
    SupplierConnector aerTicket(Properties properties, IdempotencyStore idempotency) {
        Map<FareType, String> standard = AerTicketSettings.standardFareTypes();
        Map<FareType, String> chosen = new EnumMap<>(FareType.class);
        chosen.put(FareType.PUBLISHED, standard.get(FareType.PUBLISHED));
        for (FareType type : properties.fareTypes()) {
            String name = standard.get(type);
            if (name == null) {
                throw new IllegalArgumentException("AerTicket does not sell " + type + " fares");
            }
            chosen.put(type, name);
        }
        return new AerTicketConnector(new AerTicketSettings(AerTicketSettings.DEFAULT_ID, properties.baseUrl(),
                properties.refreshToken(), chosen, properties.pollInterval()), idempotency);
    }
}
