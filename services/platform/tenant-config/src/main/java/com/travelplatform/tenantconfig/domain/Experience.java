package com.travelplatform.tenantconfig.domain;

/** Everything the customer front end needs to render a bank's home screen. */
public record Experience(Tenant tenant, Branding branding, LayoutVersion layout) {}
