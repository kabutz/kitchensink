// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.internal;

import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.AuditEntry;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Objects;

/** JDBC implementation of the organization use cases. */
public class JdbcPlatformService implements PlatformService {
    private final JdbcTemplate jdbc;

    /**
     * Constructs the service.
     * @param jdbc transaction-aware JDBC access
     */
    public JdbcPlatformService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String organizationName() {
        return jdbc.queryForObject("SELECT name FROM organization WHERE id = 1", String.class);
    }

    @Override
    @Transactional
    public void rename(Actor actor, String name) {
        requireAdmin(actor);
        if (name == null || name.isBlank() || name.strip().length() > 200) {
            throw new IllegalArgumentException("Enter a name between 1 and 200 characters.");
        }
        String normalized = name.strip();
        jdbc.update("UPDATE organization SET name = ? WHERE id = 1", normalized);
        jdbc.update("INSERT INTO organization_audit (actor_id, description, occurred_at) VALUES (?, ?, CURRENT_TIMESTAMP)",
                actor.id(), "Organization renamed to " + normalized);
    }

    @Override
    public List<AuditEntry> audit(Actor actor) {
        requireAdmin(actor);
        return jdbc.query("SELECT id, actor_id, description, occurred_at FROM organization_audit ORDER BY id DESC",
                (rs, row) -> new AuditEntry(rs.getLong("id"), rs.getString("actor_id"),
                        rs.getString("description"), rs.getTimestamp("occurred_at").toInstant()));
    }

    private static void requireAdmin(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN || !Objects.equals(actor.id(), "admin")) {
            throw new SecurityException("Administrator role required.");
        }
    }
}
