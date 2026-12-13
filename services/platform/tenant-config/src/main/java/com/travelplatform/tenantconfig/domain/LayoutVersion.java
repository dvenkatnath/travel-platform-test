package com.travelplatform.tenantconfig.domain;

import java.time.Instant;

/** One published layout. Versions are never edited; rolling back re-activates an older one. */
public record LayoutVersion(int version, Layout layout, boolean active, String note, Instant createdAt) {}
