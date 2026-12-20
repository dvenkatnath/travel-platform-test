package com.travelplatform.supply;

import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.connector.elkanio.ElkanioConnector;
import com.travelplatform.connector.elkanio.ElkanioSettings;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The ELKANIO flight connector, deployed only when the server holds an ELKANIO refresh token
 * (environment variable {@code ELKANIO_REFRESH_TOKEN}). Once deployed, each bank still switches it
 * on in the console's Suppliers page, like any other supplier.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnExpression("!'${ELKANIO_REFRESH_TOKEN:}'.isBlank()")
class ElkanioConfig {

    @Bean
    SupplierConnector elkanio(@Value("${ELKANIO_REFRESH_TOKEN}") String refreshToken,
                              @Value("${ELKANIO_BASE_URL:https://dev-booking.elkanio.com/api}") String baseUrl,
                              @Value("${ELKANIO_FARE_TYPE:Regular}") String fareType,
                              @Value("${ELKANIO_PAYMENT_MODE:Wallet}") String paymentMode) {
        return new ElkanioConnector(new ElkanioSettings(URI.create(baseUrl.strip()), refreshToken, fareType, "IN",
                Duration.ofMillis(800), paymentMode));
    }
}
