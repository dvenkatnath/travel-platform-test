package com.travelplatform.tenantconfig.api;

import com.travelplatform.tenantconfig.api.Requests.BrandingRequest;
import com.travelplatform.tenantconfig.api.Requests.LayoutRequest;
import com.travelplatform.tenantconfig.api.Requests.ThemeRequest;
import com.travelplatform.tenantconfig.api.Views.BrandingView;
import com.travelplatform.tenantconfig.api.Views.ExperienceView;
import com.travelplatform.tenantconfig.api.Views.LayoutView;
import com.travelplatform.tenantconfig.api.Views.TenantView;
import com.travelplatform.tenantconfig.domain.Layout;
import com.travelplatform.tenantconfig.domain.TenantConfigService;
import com.travelplatform.tenantconfig.domain.TenantKey;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tenant configuration API.
 *
 * <p>{@code GET .../experience} is read by the customer BFF on every app open (cached by ETag).
 * The write endpoints are called by the console BFF, which adds staff authentication and
 * per-bank roles in M6; this service is never exposed to the internet directly.
 */
@RestController
@RequestMapping("/api/v1/tenants")
class TenantConfigController {

    private final TenantConfigService service;

    TenantConfigController(TenantConfigService service) {
        this.service = service;
    }

    @GetMapping
    List<TenantView> tenants() {
        return service.tenants().stream().map(TenantView::of).toList();
    }

    @GetMapping("/{tenantId}")
    TenantView tenant(@PathVariable String tenantId) {
        return TenantView.of(service.tenant(new TenantKey(tenantId)));
    }

    @GetMapping("/{tenantId}/experience")
    ExperienceView experience(@PathVariable String tenantId) {
        return ExperienceView.of(service.experience(new TenantKey(tenantId)));
    }

    @GetMapping("/{tenantId}/branding")
    BrandingView branding(@PathVariable String tenantId) {
        return BrandingView.of(service.branding(new TenantKey(tenantId)));
    }

    @PutMapping("/{tenantId}/branding")
    BrandingView updateBranding(@PathVariable String tenantId, @Valid @RequestBody BrandingRequest request) {
        return BrandingView.of(service.updateBranding(new TenantKey(tenantId), request.toDomain()));
    }

    @PutMapping("/{tenantId}/theme")
    ExperienceView switchTheme(@PathVariable String tenantId, @Valid @RequestBody ThemeRequest request) {
        return ExperienceView.of(service.switchTheme(new TenantKey(tenantId), request.theme(), request.applyPresetLayout()));
    }

    @GetMapping("/{tenantId}/layouts")
    List<LayoutView> layouts(@PathVariable String tenantId) {
        return service.layouts(new TenantKey(tenantId)).stream().map(LayoutView::of).toList();
    }

    @PostMapping("/{tenantId}/layouts")
    @ResponseStatus(HttpStatus.CREATED)
    LayoutView publishLayout(@PathVariable String tenantId, @Valid @RequestBody LayoutRequest request) {
        return LayoutView.of(service.publishLayout(new TenantKey(tenantId), new Layout(request.widgets()),
                request.note(), request.activateOrDefault()));
    }

    @PostMapping("/{tenantId}/layouts/{version}/activate")
    LayoutView activateLayout(@PathVariable String tenantId, @PathVariable int version) {
        return LayoutView.of(service.activateLayout(new TenantKey(tenantId), version));
    }
}
