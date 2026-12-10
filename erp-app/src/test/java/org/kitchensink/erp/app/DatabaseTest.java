// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Verifies the real migration and database transaction integration.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:database_test;DB_CLOSE_DELAY=-1"
})
class DatabaseTest {
    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    @Autowired
    PlatformService platform;

    /**
     * The migration creates the fictional organization, and rolled-back inserts do not persist.
     */
    @Test
    void migrationAndRollback() {
        assertTrue(KitchenSinkApplication.class.getModule().isNamed());
        assertEquals("Everything But the Kitchen Sink Ltd.",
                jdbc.queryForObject("SELECT name FROM organization WHERE id = 1", String.class));

        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            jdbc.update("INSERT INTO organization (id, name) VALUES (?, ?)", 2, "Temporary");
            status.setRollbackOnly();
        });

        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM organization WHERE id = 2", Integer.class));
    }

    /**
     * The proxied use case participates in the caller's transaction, including audit.
     */
    @Test
    void transactionalRenameRollsBackBothEffects() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        String original = platform.organizationName();
        int auditCount = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.rename(admin, "Temporary name");
            assertEquals("Temporary name", platform.organizationName());
            assertEquals(auditCount + 1, platform.audit(admin).size());
            status.setRollbackOnly();
        });
        assertEquals(original, platform.organizationName());
        assertEquals(auditCount, platform.audit(admin).size());
    }

    /**
     * Viewers cannot change the organization or read audit entries.
     */
    @Test
    void authorizationAndValidation() {
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        String original = platform.organizationName();
        assertThrows(SecurityException.class, () -> platform.rename(viewer, "Changed"));
        assertThrows(SecurityException.class, () -> platform.audit(viewer));
        assertThrows(SecurityException.class, () -> platform.audit(null));
        assertThrows(SecurityException.class, () -> platform.rename(new Actor("intruder", Actor.Role.ADMIN), "Changed"));
        assertThrows(IllegalArgumentException.class, () -> platform.rename(admin, null));
        assertThrows(IllegalArgumentException.class, () -> platform.rename(admin, "  "));
        assertThrows(IllegalArgumentException.class, () -> platform.rename(admin, "x".repeat(201)));
        assertEquals(original, platform.organizationName());
    }

    /**
     * The maximum-length name is accepted and surrounding whitespace is removed.
     */
    @Test
    void acceptsAndTrimsMaximumLengthName() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        String name = "x".repeat(200);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.rename(admin, " " + name + " ");
            assertEquals(name, platform.organizationName());
            assertTrue(platform.audit(admin).getFirst().description().endsWith(name));
            status.setRollbackOnly();
        });
    }
}
