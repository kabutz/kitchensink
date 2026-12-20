// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Verifies exact unread totals and actor/entity isolation against H2. */
class JdbcPlatformServiceUnreadNotificationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);

    private JdbcTemplate jdbc;
    private JdbcPlatformService platform;

    /** Creates isolated tables containing only the platform reads needed for this test. */
    @BeforeEach
    void setUp() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.h2.Driver");
        dataSource.setUrl("jdbc:h2:mem:platform_unread_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE local_persona (id VARCHAR(40) PRIMARY KEY, role VARCHAR(16), active BOOLEAN)");
        jdbc.execute("CREATE TABLE legal_entity (id BIGINT PRIMARY KEY, code VARCHAR(20), name VARCHAR(100), currency VARCHAR(3))");
        jdbc.execute("CREATE TABLE persona_entity_membership (persona_id VARCHAR(40), entity_id BIGINT, PRIMARY KEY (persona_id, entity_id))");
        jdbc.execute("CREATE TABLE local_notification (id BIGINT PRIMARY KEY, entity_id BIGINT NOT NULL, recipient VARCHAR(40) NOT NULL, "
                + "message VARCHAR(240), created_at TIMESTAMP, read_at TIMESTAMP)");
        jdbc.update("INSERT INTO local_persona (id, role, active) VALUES ('admin', 'ADMIN', TRUE), ('viewer', 'VIEWER', TRUE)");
        jdbc.update("INSERT INTO legal_entity (id, code, name, currency) VALUES "
                + "(1, 'ONE', 'Entity One', 'EUR'), (2, 'TWO', 'Entity Two', 'EUR'), (3, 'THREE', 'Entity Three', 'EUR')");
        jdbc.update("INSERT INTO persona_entity_membership (persona_id, entity_id) VALUES ('viewer', 1), ('viewer', 2)");
        platform = new JdbcPlatformService(jdbc);
    }

    /** Counts every unread row while keeping totals scoped to the recognized actor and accessible entity. */
    @Test
    void countsBeyondInboxLimitAndIsolatesActorAndEntity() {
        long id = 1;
        id = addNotifications(id, 1, "viewer", 103, false);
        id = addNotifications(id, 1, "viewer", 4, true);
        id = addNotifications(id, 1, "admin", 7, false);
        addNotifications(id, 2, "viewer", 2, false);

        assertEquals(100, platform.inbox(VIEWER, 1).size());
        assertEquals(103, platform.unreadNotificationCount(VIEWER, 1));
        assertEquals(7, platform.unreadNotificationCount(ADMIN, 1));
        assertEquals(2, platform.unreadNotificationCount(VIEWER, 2));
        assertThrows(SecurityException.class, () -> platform.unreadNotificationCount(VIEWER, 3));
        assertThrows(IllegalArgumentException.class, () -> platform.unreadNotificationCount(VIEWER, 4));
        assertThrows(SecurityException.class,
                () -> platform.unreadNotificationCount(new Actor("unknown", Actor.Role.VIEWER), 1));
    }

    private long addNotifications(long firstId, long entityId, String recipient, int count, boolean read) {
        for (long id = firstId; id < firstId + count; id++) {
            jdbc.update("INSERT INTO local_notification (id, entity_id, recipient, message, created_at, read_at) "
                            + "VALUES (?, ?, ?, 'notice', CURRENT_TIMESTAMP, ?)",
                    id, entityId, recipient, read ? java.sql.Timestamp.valueOf("2026-01-01 00:00:00") : null);
        }
        return firstId + count;
    }
}