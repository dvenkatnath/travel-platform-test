/**
 * Supplier connector contract.
 *
 * <p>A connector translates one supplier's API (TripJack, another aggregator, a GDS, a mock) into
 * the canonical model. It is stateless with respect to tenants: the gateway decides which banks
 * may use which suppliers, and passes the per-bank credentials in {@link com.travelplatform.connector.SupplierCall}.
 * Every connector must pass {@code ConnectorCertificationSuite} before it can be enabled.
 */
package com.travelplatform.connector;
