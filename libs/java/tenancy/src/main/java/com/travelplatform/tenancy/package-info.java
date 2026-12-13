/**
 * Multi-tenancy for a platform where every bank has its own physically separate database.
 *
 * <p>Rules this package enforces:
 * <ul>
 *   <li>Every unit of work runs for exactly one tenant, held in {@link com.travelplatform.tenancy.TenantContext}.</li>
 *   <li>Connections come only from {@link com.travelplatform.tenancy.jdbc.TenantRoutingDataSource}, which picks the
 *       current tenant's database and <b>fails closed</b>: no tenant, an unknown tenant, a suspended tenant or a
 *       database that belongs to someone else all throw instead of falling back to a default.</li>
 *   <li>Each tenant database carries a marker row naming its owner, checked before its pool is first used, so a
 *       configuration mistake cannot point one bank at another bank's data.</li>
 * </ul>
 */
package com.travelplatform.tenancy;
