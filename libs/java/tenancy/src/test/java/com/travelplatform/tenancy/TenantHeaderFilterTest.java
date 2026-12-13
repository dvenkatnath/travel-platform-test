package com.travelplatform.tenancy;

import static com.travelplatform.tenancy.DemoBanks.AURORA;
import static com.travelplatform.tenancy.DemoBanks.SAFFRON;
import static com.travelplatform.tenancy.DemoBanks.registration;
import static org.assertj.core.api.Assertions.assertThat;

import com.travelplatform.tenancy.web.TenantHeaderFilter;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class TenantHeaderFilterTest {

    private final TenantDirectory directory = new InMemoryTenantDirectory(List.of(
            registration(AURORA, "jdbc:h2:mem:unused", TenantStatus.ACTIVE),
            registration(SAFFRON, "jdbc:h2:mem:unused", TenantStatus.SUSPENDED)));
    private final TenantHeaderFilter filter = new TenantHeaderFilter(directory, List.of("/actuator"));

    @Test
    void setsTheTenantForTheRequestAndClearsItAfter() throws Exception {
        AtomicReference<TenantId> seen = new AtomicReference<>();
        MockHttpServletResponse response = run("/api/trips", "aurora", seen);
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(seen.get()).isEqualTo(AURORA);
        assertThat(TenantContext.current()).isEmpty();
    }

    @Test
    void rejectsMissingUnknownAndSuspendedTenants() throws Exception {
        assertThat(run("/api/trips", null, new AtomicReference<>()).getStatus()).isEqualTo(400);
        assertThat(run("/api/trips", "nobank", new AtomicReference<>()).getStatus()).isEqualTo(403);
        assertThat(run("/api/trips", "saffron", new AtomicReference<>()).getStatus()).isEqualTo(403);
        assertThat(run("/api/trips", "AURORA; DROP", new AtomicReference<>()).getStatus()).isEqualTo(403);
    }

    @Test
    void openPathsNeedNoTenant() throws Exception {
        assertThat(run("/actuator/health", null, new AtomicReference<>()).getStatus()).isEqualTo(200);
    }

    private MockHttpServletResponse run(String path, String tenant, AtomicReference<TenantId> seen) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        if (tenant != null) {
            request.addHeader(TenantHeaderFilter.HEADER, tenant);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain(new jakarta.servlet.http.HttpServlet() {
            private static final long serialVersionUID = 1L;
            @Override
            protected void service(jakarta.servlet.http.HttpServletRequest req, jakarta.servlet.http.HttpServletResponse res) {
                seen.set(TenantContext.current().orElse(null));
                res.setStatus(200);
            }
        }));
        return response;
    }
}
