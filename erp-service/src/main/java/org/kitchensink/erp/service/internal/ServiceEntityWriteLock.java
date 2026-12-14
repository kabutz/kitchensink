// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import java.util.Objects;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Serializes same-entity Service writes using the Service-owned persistent lock row.
 *
 * <p>The caller must hold an active {@code READ_COMMITTED} transaction for the row lock to be effective.</p>
 */
public final class ServiceEntityWriteLock {
    private final JdbcTemplate jdbc;

    /** Creates the lock helper over Service-owned persistence.
     * @param jdbc transaction-aware JDBC template
     */
    public ServiceEntityWriteLock(JdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    }

    /** Creates or locks the entity's serialization row until the current transaction ends.
     * @param entityId owning legal entity
     * @throws IllegalArgumentException when entity ID is not positive
     */
    public void lock(long entityId) {
        if (entityId < 1) {
            throw new IllegalArgumentException("Service write lock requires a positive entity identifier");
        }
        try {
            jdbc.update("INSERT INTO service_asset_entity_write_lock (entity_id) VALUES (?)", entityId);
        } catch (DuplicateKeyException ignored) {
            // The persistent entity row is the serialization point for all Service writes in this entity.
        }
        jdbc.queryForObject("SELECT 1 FROM service_asset_entity_write_lock"
                + " WHERE entity_id = ? FOR UPDATE", Integer.class, entityId);
    }
}