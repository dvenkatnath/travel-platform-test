package com.travelplatform.tenancy.web;

import com.travelplatform.tenancy.TenancyException;
import com.travelplatform.tenancy.TenantContext;
import com.travelplatform.tenancy.TenantDirectory;
import com.travelplatform.tenancy.TenantId;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Puts the request's tenant into {@link TenantContext} for the duration of the request.
 *
 * <p>The tenant arrives in the {@value #HEADER} header, which only the edge gateway may set: it
 * derives the tenant from the bank's signed SSO token and strips any value the client sent.
 * Requests to tenant-scoped paths without a valid, active tenant are rejected here, before any
 * application code runs.
 */
public final class TenantHeaderFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Tenant-Id";

    private final TenantDirectory directory;
    private final List<String> openPathPrefixes;

    public TenantHeaderFilter(TenantDirectory directory, List<String> openPathPrefixes) {
        this.directory = directory;
        this.openPathPrefixes = List.copyOf(openPathPrefixes);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return openPathPrefixes.stream().anyMatch(path::startsWith);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String raw = request.getHeader(HEADER);
        if (raw == null || raw.isBlank()) {
            reject(response, HttpServletResponse.SC_BAD_REQUEST, "tenant-missing", "Missing " + HEADER + " header");
            return;
        }
        TenantId tenant;
        try {
            tenant = TenantId.of(raw.trim());
            directory.requireActive(tenant);
        } catch (IllegalArgumentException | TenancyException e) {
            reject(response, HttpServletResponse.SC_FORBIDDEN, "tenant-unknown", "Tenant cannot be served");
            return;
        }
        try (TenantContext.Scope ignored = TenantContext.open(tenant)) {
            chain.doFilter(request, response);
        }
    }

    private static void reject(HttpServletResponse response, int status, String code, String detail) throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.getWriter().write("{\"type\":\"urn:tp:problem:" + code + "\",\"status\":" + status
                + ",\"detail\":\"" + detail + "\"}");
    }
}
