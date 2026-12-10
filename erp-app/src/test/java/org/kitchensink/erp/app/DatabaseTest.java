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
import org.kitchensink.erp.platform.api.AuditPage;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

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

    /**
     * Search is literal, case-insensitive, ordered, bounded, and administrator-only.
     */
    @Test
    void auditSearchFiltersAndPaginates() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.rename(admin, "Audit Alpha");
            platform.rename(admin, "Audit 100%_");
            platform.rename(admin, "Audit Omega");

            AuditPage first = platform.searchAudit(admin, "aUdIt", 0, 2);
            assertEquals(2, first.entries().size());
            assertTrue(first.hasNext());
            assertTrue(first.entries().get(0).description().endsWith("Audit Omega"));
            assertTrue(first.entries().get(1).description().endsWith("Audit 100%_"));
            AuditPage second = platform.searchAudit(admin, "audit", 1, 2);
            assertEquals(1, second.entries().size());
            assertTrue(second.entries().getFirst().description().endsWith("Audit Alpha"));
            assertEquals(false, second.hasNext());
            assertEquals(1, platform.searchAudit(admin, "%_", 0, 10).entries().size());
            assertEquals(0, platform.searchAudit(admin, "no matching description", 0, 10).entries().size());
            assertEquals(3, platform.searchAudit(admin, "", 0, 100).entries().size());
            assertEquals(0, platform.searchAudit(admin, "", 1000, 100).entries().size());
            assertThrows(UnsupportedOperationException.class, () -> first.entries().clear());
            status.setRollbackOnly();
        });
        assertThrows(SecurityException.class, () -> platform.searchAudit(viewer, "", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, "x".repeat(101), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, "", -1, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, "", 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, "", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, "", 0, 101));
    }

    /**
     * Configuration snapshots are entity-scoped historical results, audited and transactional.
     */
    @Test
    void configurationSnapshotHistoryAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditCount = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-JOBS", "Jobs entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-JOBS"))
                    .findFirst().orElseThrow().id();
            platform.createFiscalPeriod(admin, other, "FY", LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31));
            platform.createLocation(admin, other, "ACTIVE", "Active");
            platform.createLocation(admin, other, "INACTIVE", "Inactive");
            long inactiveLocation = platform.locations(admin, other).stream().filter(l -> l.code().equals("INACTIVE"))
                    .findFirst().orElseThrow().id();
            platform.setLocationActive(admin, other, inactiveLocation, false);
            platform.createOrganizationUnit(admin, other, "ACTIVE", "Active", null);
            platform.createOrganizationUnit(admin, other, "INACTIVE", "Inactive", null);
            long inactiveUnit = platform.organizationUnits(admin, other).stream().filter(u -> u.code().equals("INACTIVE"))
                    .findFirst().orElseThrow().id();
            platform.setOrganizationUnitActive(admin, other, inactiveUnit, false);
            int beforeRun = platform.audit(admin).size();
            platform.runConfigurationSnapshot(admin, other);
            var first = platform.configurationSnapshots(admin, other, 0, 1);
            var snapshot = first.entries().getFirst();
            assertEquals("admin", snapshot.actorId());
            assertTrue(snapshot.completedAt() != null);
            assertEquals(1, snapshot.openPeriods());
            assertEquals(1, snapshot.activeLocations());
            assertEquals(1, snapshot.inactiveLocations());
            assertEquals(1, snapshot.activeUnits());
            assertEquals(1, snapshot.inactiveUnits());
            assertEquals(false, first.hasNext());
            assertThrows(UnsupportedOperationException.class, () -> first.entries().clear());
            assertEquals(beforeRun + 1, platform.audit(admin).size());
            assertTrue(platform.audit(admin).getFirst().description().contains("Configuration snapshot completed"));
            assertTrue(platform.configurationSnapshots(admin, 1, 0, 10).entries().isEmpty());
            platform.setLocationActive(admin, other, inactiveLocation, true);
            platform.runConfigurationSnapshot(admin, other);
            assertEquals(2, platform.configurationSnapshots(admin, other, 0, 1).entries().getFirst().activeLocations());
            assertTrue(platform.configurationSnapshots(admin, other, 0, 1).hasNext());
            assertEquals(snapshot, platform.configurationSnapshots(admin, other, 1, 1).entries().getFirst());
            assertEquals(false, platform.configurationSnapshots(admin, other, 1, 1).hasNext());
            assertTrue(platform.configurationSnapshots(admin, other, 1000, 100).entries().isEmpty());
            status.setRollbackOnly();
        });
        assertEquals(auditCount, platform.audit(admin).size());
        assertTrue(platform.configurationSnapshots(admin, 1, 0, 10).entries().isEmpty());
        assertThrows(SecurityException.class, () -> platform.runConfigurationSnapshot(viewer, 1));
        assertThrows(SecurityException.class, () -> platform.configurationSnapshots(viewer, 1, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.runConfigurationSnapshot(admin, -1));
        assertThrows(IllegalArgumentException.class, () -> platform.configurationSnapshots(admin, -1, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.configurationSnapshots(admin, 1, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.configurationSnapshots(admin, 1, 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.configurationSnapshots(admin, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> platform.configurationSnapshots(admin, 1, 0, 101));
    }

    /**
     * A failed outer transaction leaves no snapshot or audit for an existing entity.
     */
    @Test
    void configurationSnapshotRollsBackForExistingEntity() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        int auditCount = platform.audit(admin).size();
        int historyCount = platform.configurationSnapshots(admin, 1, 0, 100).entries().size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.runConfigurationSnapshot(admin, 1);
            assertEquals(historyCount + 1, platform.configurationSnapshots(admin, 1, 0, 100).entries().size());
            assertEquals(auditCount + 1, platform.audit(admin).size());
            status.setRollbackOnly();
        });
        assertEquals(historyCount, platform.configurationSnapshots(admin, 1, 0, 100).entries().size());
        assertEquals(auditCount, platform.audit(admin).size());
    }

    /**
     * Attachments reject paths, enforce size and entity access, and roll back with audit.
     */
    @Test
    void attachmentValidationOwnershipAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditCount = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-FILES", "File entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-FILES"))
                    .findFirst().orElseThrow().id();
            byte[] data = {0, 1, -1, 42};
            platform.addAttachment(admin, other, "invoice-1.txt", data);
            data[0] = 9;
            var file = platform.attachments(viewer, other, 0, 1).entries().getFirst();
            assertEquals(4, file.byteCount());
            assertEquals("admin", file.actorId());
            var content = platform.attachment(viewer, other, file.id());
            assertEquals("invoice-1.txt", content.filename());
            assertArrayEquals(new byte[]{0, 1, -1, 42}, content.bytes());
            byte[] firstRead = content.bytes();
            firstRead[0] = 9;
            assertEquals(0, content.bytes()[0]);
            assertThrows(IllegalArgumentException.class, () -> platform.attachment(viewer, 1, file.id()));
            platform.addAttachment(admin, other, "boundary.bin", new byte[1048576]);
            assertTrue(platform.attachments(viewer, other, 0, 1).hasNext());
            assertEquals(file.id(), platform.attachments(viewer, other, 1, 1).entries().getFirst().id());
            assertEquals(file.id(), platform.searchAttachments(viewer, other, "VOICE-1", 0, 10).entries().getFirst().id());
            assertTrue(platform.searchAttachments(viewer, other, "%", 0, 10).entries().isEmpty());
            assertTrue(platform.searchAttachments(viewer, 1, "invoice", 0, 10).entries().isEmpty());
            assertEquals(false, file.archived());
            assertThrows(IllegalArgumentException.class, () -> platform.setAttachmentArchived(admin, 1, file.id(), true));
            int beforeArchive = platform.audit(admin).size();
            platform.setAttachmentArchived(admin, other, file.id(), true);
            assertTrue(platform.searchAttachments(viewer, other, "invoice", 0, 10).entries().getFirst().archived());
            assertThrows(IllegalArgumentException.class, () -> platform.attachment(viewer, other, file.id()));
            platform.setAttachmentArchived(admin, other, file.id(), true);
            assertEquals(beforeArchive + 1, platform.audit(admin).size());
            platform.setAttachmentArchived(admin, other, file.id(), false);
            assertArrayEquals(new byte[]{0, 1, -1, 42}, platform.attachment(viewer, other, file.id()).bytes());
            assertThrows(UnsupportedOperationException.class, () -> platform.attachments(viewer, other, 0, 1).entries().clear());
            assertTrue(platform.attachments(viewer, 1, 0, 10).entries().isEmpty());
            platform.setViewerEntityAccess(admin, other, false);
            assertThrows(SecurityException.class, () -> platform.attachments(viewer, other, 0, 10));
            assertThrows(SecurityException.class, () -> platform.searchAttachments(viewer, other, "", 0, 10));
            assertThrows(SecurityException.class, () -> platform.attachment(viewer, other, file.id()));
            status.setRollbackOnly();
        });
        assertEquals(auditCount, platform.audit(admin).size());
        assertTrue(platform.attachments(viewer, 1, 0, 10).entries().isEmpty());
        assertThrows(SecurityException.class, () -> platform.addAttachment(viewer, 1, "x", new byte[]{1}));
        assertThrows(SecurityException.class, () -> platform.setAttachmentArchived(viewer, 1, 1, true));
        assertThrows(IllegalArgumentException.class, () -> platform.setAttachmentArchived(admin, 1, -1, true));
        assertThrows(IllegalArgumentException.class, () -> platform.addAttachment(admin, -1, "x", new byte[]{1}));
        for (String invalid : new String[]{"../secret", "a/b", "a\\b", "/tmp/file", ".", "a..b", "bad name", "x".repeat(121)}) {
            assertThrows(IllegalArgumentException.class, () -> platform.addAttachment(admin, 1, invalid, new byte[]{1}));
        }
        assertThrows(IllegalArgumentException.class, () -> platform.addAttachment(admin, 1, null, new byte[]{1}));
        assertThrows(IllegalArgumentException.class, () -> platform.addAttachment(admin, 1, "x", null));
        assertThrows(IllegalArgumentException.class, () -> platform.addAttachment(admin, 1, "x", new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> platform.addAttachment(admin, 1, "x", new byte[1048577]));
        assertThrows(IllegalArgumentException.class, () -> platform.attachment(admin, 1, -1));
        assertThrows(IllegalArgumentException.class, () -> platform.attachments(admin, 1, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.attachments(admin, 1, 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.attachments(admin, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> platform.attachments(admin, 1, 0, 101));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAttachments(admin, 1, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAttachments(admin, 1, "x".repeat(101), 0, 10));
    }

    /**
     * An upload against an existing entity rolls back with its audit event.
     */
    @Test
    void attachmentUploadRollsBackForExistingEntity() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        int auditCount = platform.audit(admin).size();
        int historyCount = platform.attachments(admin, 1, 0, 100).entries().size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.addAttachment(admin, 1, "rollback.txt", new byte[]{1});
            assertEquals(historyCount + 1, platform.attachments(admin, 1, 0, 100).entries().size());
            assertEquals(auditCount + 1, platform.audit(admin).size());
            long id = platform.attachments(admin, 1, 0, 100).entries().getFirst().id();
            TransactionTemplate nested = new TransactionTemplate(transactions);
            nested.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NESTED);
            nested.executeWithoutResult(savepoint -> {
                platform.setAttachmentArchived(admin, 1, id, true);
                assertThrows(IllegalArgumentException.class, () -> platform.attachment(admin, 1, id));
                savepoint.setRollbackOnly();
            });
            assertArrayEquals(new byte[]{1}, platform.attachment(admin, 1, id).bytes());
            assertEquals(auditCount + 1, platform.audit(admin).size());
            status.setRollbackOnly();
        });
        assertEquals(historyCount, platform.attachments(admin, 1, 0, 100).entries().size());
        assertEquals(auditCount, platform.audit(admin).size());
    }

    /**
     * Entity creation is validated, audited and rolled back together.
     */
    @Test
    void legalEntityCreationAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        assertEquals("KS-EUR", platform.legalEntity(viewer, 1).code());
        int existing = platform.legalEntities(viewer).size();
        int audits = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-TEST", " Test Company ", "GBP");
            var entity = platform.legalEntities(viewer).stream().filter(e -> e.code().equals("KS-TEST")).findFirst().orElseThrow();
            assertEquals("Test Company", platform.legalEntity(admin, entity.id()).name());
            assertEquals("GBP", entity.currency());
            assertEquals(audits + 1, platform.audit(admin).size());
            assertTrue(platform.audit(admin).getFirst().description().contains("KS-TEST"));
            status.setRollbackOnly();
        });
        assertEquals(existing, platform.legalEntities(viewer).size());
        assertEquals(audits, platform.audit(admin).size());
        assertThrows(IllegalArgumentException.class, () -> platform.legalEntity(admin, -1));
        assertThrows(SecurityException.class, () -> platform.legalEntities(null));
        assertThrows(SecurityException.class, () -> platform.legalEntity(new Actor("viewer", Actor.Role.ADMIN), 1));
        assertThrows(SecurityException.class, () -> platform.createLegalEntity(viewer, "TEST", "Test", "EUR"));
        assertThrows(IllegalArgumentException.class, () -> platform.createLegalEntity(admin, null, "Test", "EUR"));
        assertThrows(IllegalArgumentException.class, () -> platform.createLegalEntity(admin, "invalid", "Test", "EUR"));
        assertThrows(IllegalArgumentException.class, () -> platform.createLegalEntity(admin, "A".repeat(21), "Test", "EUR"));
        assertThrows(IllegalArgumentException.class, () -> platform.createLegalEntity(admin, "VALID", null, "EUR"));
        assertThrows(IllegalArgumentException.class, () -> platform.createLegalEntity(admin, "VALID", " ", "EUR"));
        assertThrows(IllegalArgumentException.class, () -> platform.createLegalEntity(admin, "VALID", "a".repeat(121), "EUR"));
        assertThrows(IllegalArgumentException.class, () -> platform.createLegalEntity(admin, "VALID", "Test", null));
        assertThrows(IllegalArgumentException.class, () -> platform.createLegalEntity(admin, "VALID", "Test", "XXX"));
        assertThrows(IllegalArgumentException.class, () -> platform.createLegalEntity(admin, "KS-EUR", "Test", "EUR"));
        assertEquals(existing, platform.legalEntities(viewer).size());
        assertEquals(audits, platform.audit(admin).size());
    }

    /**
     * Renaming preserves identity and currency and joins the audit transaction.
     */
    @Test
    void legalEntityRenameAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        var original = platform.legalEntity(viewer, 1);
        int auditCount = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            String name = "x".repeat(120);
            platform.renameLegalEntity(admin, 1, " " + name + " ");
            var renamed = platform.legalEntity(viewer, 1);
            assertEquals(name, renamed.name());
            assertEquals(original.code(), renamed.code());
            assertEquals(original.currency(), renamed.currency());
            assertEquals(auditCount + 1, platform.audit(admin).size());
            assertTrue(platform.audit(admin).getFirst().description().contains(name));
            platform.renameLegalEntity(admin, 1, name);
            assertEquals(auditCount + 1, platform.audit(admin).size());
            status.setRollbackOnly();
        });
        assertEquals(original, platform.legalEntity(viewer, 1));
        assertEquals(auditCount, platform.audit(admin).size());
        assertThrows(SecurityException.class, () -> platform.renameLegalEntity(viewer, 1, "Denied"));
        assertThrows(IllegalArgumentException.class, () -> platform.renameLegalEntity(admin, -1, "Missing"));
        assertThrows(IllegalArgumentException.class, () -> platform.renameLegalEntity(admin, 1, null));
        assertThrows(IllegalArgumentException.class, () -> platform.renameLegalEntity(admin, 1, " "));
        assertThrows(IllegalArgumentException.class, () -> platform.renameLegalEntity(admin, 1, "x".repeat(121)));
        assertEquals(auditCount, platform.audit(admin).size());
    }

    /**
     * Time zones are entity-scoped, validated, and audited in the caller's transaction.
     */
    @Test
    void entityTimeZoneValidationAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditCount = platform.audit(admin).size();
        assertEquals("UTC", platform.entityTimeZone(viewer, 1));
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-ZONE", "Zone entity", "GBP");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-ZONE"))
                    .findFirst().orElseThrow().id();
            assertEquals("UTC", platform.entityTimeZone(viewer, other));
            platform.setEntityTimeZone(admin, other, "Europe/London");
            platform.setEntityTimeZone(admin, 1, "America/New_York");
            assertEquals("Europe/London", platform.entityTimeZone(viewer, other));
            assertEquals("America/New_York", platform.entityTimeZone(viewer, 1));
            assertTrue(platform.audit(admin).getFirst().description().contains("from UTC to America/New_York"));
            int afterChange = platform.audit(admin).size();
            platform.setEntityTimeZone(admin, other, "Europe/London");
            assertEquals(afterChange, platform.audit(admin).size());
            status.setRollbackOnly();
        });
        assertEquals("UTC", platform.entityTimeZone(viewer, 1));
        assertEquals(auditCount, platform.audit(admin).size());
        assertThrows(SecurityException.class, () -> platform.entityTimeZone(null, 1));
        assertThrows(SecurityException.class, () -> platform.setEntityTimeZone(viewer, 1, "UTC"));
        assertThrows(IllegalArgumentException.class, () -> platform.entityTimeZone(viewer, -1));
        assertThrows(IllegalArgumentException.class, () -> platform.setEntityTimeZone(admin, -1, "UTC"));
        assertThrows(IllegalArgumentException.class, () -> platform.setEntityTimeZone(admin, 1, null));
        assertThrows(IllegalArgumentException.class, () -> platform.setEntityTimeZone(admin, 1, ""));
        assertThrows(IllegalArgumentException.class, () -> platform.setEntityTimeZone(admin, 1, "+01:00"));
        assertThrows(IllegalArgumentException.class, () -> platform.setEntityTimeZone(admin, 1, "x".repeat(101)));
    }

    /**
     * Viewer membership controls every entity-scoped query and persists transactionally.
     */
    @Test
    void viewerMembershipControlsEntityScope() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditCount = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-ACCESS", "Access entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-ACCESS"))
                    .findFirst().orElseThrow().id();
            platform.sendNotification(admin, other, "viewer", "Private");
            long notification = platform.inbox(viewer, other).getFirst().id();
            assertTrue(platform.viewerHasEntityAccess(admin, other));
            platform.setViewerEntityAccess(admin, other, false);
            assertEquals(false, platform.viewerHasEntityAccess(admin, other));
            assertTrue(platform.legalEntities(viewer).stream().noneMatch(e -> e.id() == other));
            assertThrows(SecurityException.class, () -> platform.legalEntity(viewer, other));
            assertThrows(SecurityException.class, () -> platform.locations(viewer, other));
            assertThrows(SecurityException.class, () -> platform.fiscalPeriods(viewer, other));
            assertThrows(SecurityException.class, () -> platform.entityTimeZone(viewer, other));
            assertThrows(SecurityException.class, () -> platform.inbox(viewer, other));
            assertThrows(SecurityException.class, () -> platform.searchNotifications(viewer, other, "", 0, 10));
            assertThrows(SecurityException.class, () -> platform.markNotificationRead(viewer, other, notification));
            int afterRevoke = platform.audit(admin).size();
            platform.setViewerEntityAccess(admin, other, false);
            assertEquals(afterRevoke, platform.audit(admin).size());
            assertEquals("Access entity", platform.legalEntity(admin, other).name());
            platform.setViewerEntityAccess(admin, other, true);
            assertEquals("Private", platform.inbox(viewer, other).getFirst().message());
            assertTrue(platform.audit(admin).getFirst().description().contains("Viewer entity access granted"));
            status.setRollbackOnly();
        });
        assertEquals(auditCount, platform.audit(admin).size());
        assertTrue(platform.viewerHasEntityAccess(admin, 1));
        assertThrows(IllegalArgumentException.class, () -> platform.setViewerEntityAccess(admin, 1, false));
        assertThrows(IllegalArgumentException.class, () -> platform.setViewerEntityAccess(admin, -1, true));
        assertThrows(IllegalArgumentException.class, () -> platform.viewerHasEntityAccess(admin, -1));
        assertThrows(SecurityException.class, () -> platform.viewerHasEntityAccess(viewer, 1));
        assertThrows(SecurityException.class, () -> platform.setViewerEntityAccess(viewer, 1, true));
    }

    /**
     * Organization units enforce entity ownership, parent validity and rollback.
     */
    @Test
    void organizationHierarchyValidationAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditCount = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-UNITS", "Units entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-UNITS"))
                    .findFirst().orElseThrow().id();
            platform.createOrganizationUnit(admin, 1, "ROOT", " Root ", null);
            long root = platform.organizationUnits(viewer, 1).getFirst().id();
            platform.createOrganizationUnit(admin, 1, "CHILD", "Child", root);
            long child = platform.organizationUnits(viewer, 1).stream()
                    .filter(u -> u.code().equals("CHILD")).findFirst().orElseThrow().id();
            platform.createOrganizationUnit(admin, 1, "LEAF", "Leaf", child);
            long leaf = platform.organizationUnits(viewer, 1).stream()
                    .filter(u -> u.code().equals("LEAF")).findFirst().orElseThrow().id();
            platform.createOrganizationUnit(admin, other, "ROOT", "Other root", null);
            assertEquals("Root", platform.organizationUnits(viewer, 1).stream()
                    .filter(u -> u.id() == root).findFirst().orElseThrow().name());
            assertThrows(IllegalArgumentException.class, () -> platform.createOrganizationUnit(admin, other, "C", "Cross", root));
            assertThrows(IllegalArgumentException.class, () -> platform.createOrganizationUnit(admin, 1, "ROOT", "Duplicate", null));
            assertThrows(IllegalArgumentException.class, () -> platform.moveOrganizationUnit(admin, 1, root, root));
            assertThrows(IllegalArgumentException.class, () -> platform.moveOrganizationUnit(admin, 1, root, leaf));
            assertThrows(IllegalArgumentException.class, () -> platform.moveOrganizationUnit(admin, other, root, null));
            assertThrows(IllegalArgumentException.class, () -> platform.moveOrganizationUnit(admin, 1, leaf, -1L));
            int beforeMove = platform.audit(admin).size();
            platform.moveOrganizationUnit(admin, 1, child, null);
            assertEquals(null, platform.organizationUnits(viewer, 1).stream()
                    .filter(u -> u.id() == child).findFirst().orElseThrow().parentId());
            platform.moveOrganizationUnit(admin, 1, child, null);
            assertEquals(beforeMove + 1, platform.audit(admin).size());
            platform.moveOrganizationUnit(admin, 1, child, root);
            assertEquals(root, platform.organizationUnits(viewer, 1).stream()
                    .filter(u -> u.id() == child).findFirst().orElseThrow().parentId());
            assertThrows(IllegalArgumentException.class, () -> platform.renameOrganizationUnit(admin, other, child, "Wrong"));
            int beforeRename = platform.audit(admin).size();
            platform.renameOrganizationUnit(admin, 1, child, " Renamed ");
            var renamed = platform.organizationUnits(viewer, 1).stream()
                    .filter(u -> u.id() == child).findFirst().orElseThrow();
            assertEquals("Renamed", renamed.name());
            assertEquals("CHILD", renamed.code());
            assertEquals(root, renamed.parentId());
            platform.renameOrganizationUnit(admin, 1, child, "Renamed");
            assertEquals(beforeRename + 1, platform.audit(admin).size());
            platform.renameOrganizationUnit(admin, 1, child, "x".repeat(120));
            platform.renameOrganizationUnit(admin, 1, child, "y".repeat(120));
            assertTrue(platform.audit(admin).getFirst().description().contains("x".repeat(120) + " to " + "y".repeat(120)));
            assertThrows(IllegalArgumentException.class, () -> platform.setOrganizationUnitActive(admin, other, child, false));
            int beforeStatus = platform.audit(admin).size();
            platform.setOrganizationUnitActive(admin, 1, root, false);
            assertEquals(false, platform.organizationUnits(viewer, 1).stream()
                    .filter(u -> u.id() == root).findFirst().orElseThrow().active());
            assertTrue(platform.organizationUnits(viewer, 1).stream()
                    .filter(u -> u.id() == child).findFirst().orElseThrow().active());
            platform.setOrganizationUnitActive(admin, 1, root, false);
            assertEquals(beforeStatus + 1, platform.audit(admin).size());
            platform.setOrganizationUnitActive(admin, 1, root, true);
            assertTrue(platform.organizationUnits(viewer, 1).stream()
                    .filter(u -> u.id() == root).findFirst().orElseThrow().active());
            platform.setViewerEntityAccess(admin, other, false);
            assertThrows(SecurityException.class, () -> platform.organizationUnits(viewer, other));
            status.setRollbackOnly();
        });
        assertTrue(platform.organizationUnits(viewer, 1).isEmpty());
        assertEquals(auditCount, platform.audit(admin).size());
        assertThrows(SecurityException.class, () -> platform.organizationUnits(null, 1));
        assertThrows(SecurityException.class, () -> platform.createOrganizationUnit(viewer, 1, "A", "A", null));
        assertThrows(SecurityException.class, () -> platform.moveOrganizationUnit(viewer, 1, 1, null));
        assertThrows(SecurityException.class, () -> platform.renameOrganizationUnit(viewer, 1, 1, "Denied"));
        assertThrows(SecurityException.class, () -> platform.setOrganizationUnitActive(viewer, 1, 1, false));
        assertThrows(IllegalArgumentException.class, () -> platform.organizationUnits(viewer, -1));
        assertThrows(IllegalArgumentException.class, () -> platform.createOrganizationUnit(admin, -1, "A", "A", null));
        assertThrows(IllegalArgumentException.class, () -> platform.createOrganizationUnit(admin, 1, null, "A", null));
        assertThrows(IllegalArgumentException.class, () -> platform.createOrganizationUnit(admin, 1, "bad", "A", null));
        assertThrows(IllegalArgumentException.class, () -> platform.createOrganizationUnit(admin, 1, "X".repeat(21), "A", null));
        assertThrows(IllegalArgumentException.class, () -> platform.createOrganizationUnit(admin, 1, "A", null, null));
        assertThrows(IllegalArgumentException.class, () -> platform.createOrganizationUnit(admin, 1, "A", " ", null));
        assertThrows(IllegalArgumentException.class, () -> platform.createOrganizationUnit(admin, 1, "A", "x".repeat(121), null));
        assertThrows(IllegalArgumentException.class, () -> platform.moveOrganizationUnit(admin, -1, 1, null));
        assertThrows(IllegalArgumentException.class, () -> platform.renameOrganizationUnit(admin, 1, -1, "Missing"));
        assertThrows(IllegalArgumentException.class, () -> platform.renameOrganizationUnit(admin, 1, -1, null));
        assertThrows(IllegalArgumentException.class, () -> platform.renameOrganizationUnit(admin, 1, -1, " "));
        assertThrows(IllegalArgumentException.class, () -> platform.renameOrganizationUnit(admin, 1, -1, "x".repeat(121)));
        assertThrows(IllegalArgumentException.class, () -> platform.setOrganizationUnitActive(admin, 1, -1, false));
    }

    /**
     * Location references are unique per entity and creation is audited atomically.
     */
    @Test
    void locationOwnershipValidationAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditCount = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-LOCATION", "Location entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-LOCATION"))
                    .findFirst().orElseThrow().id();
            platform.createLocation(admin, 1, "MAIN", " Main site ");
            platform.createLocation(admin, other, "MAIN", "Other site");
            assertEquals("Main site", platform.locations(viewer, 1).getFirst().name());
            assertEquals("Other site", platform.locations(viewer, other).getFirst().name());
            assertThrows(IllegalArgumentException.class, () -> platform.createLocation(admin, 1, "MAIN", "Duplicate"));
            assertEquals(auditCount + 3, platform.audit(admin).size());
            status.setRollbackOnly();
        });
        assertTrue(platform.locations(viewer, 1).isEmpty());
        assertEquals(auditCount, platform.audit(admin).size());
        assertThrows(SecurityException.class, () -> platform.locations(null, 1));
        assertThrows(SecurityException.class, () -> platform.createLocation(viewer, 1, "A", "A"));
        assertThrows(IllegalArgumentException.class, () -> platform.locations(viewer, -1));
        assertThrows(IllegalArgumentException.class, () -> platform.createLocation(admin, -1, "A", "A"));
        assertThrows(IllegalArgumentException.class, () -> platform.createLocation(admin, 1, null, "A"));
        assertThrows(IllegalArgumentException.class, () -> platform.createLocation(admin, 1, "bad", "A"));
        assertThrows(IllegalArgumentException.class, () -> platform.createLocation(admin, 1, "X".repeat(21), "A"));
        assertThrows(IllegalArgumentException.class, () -> platform.createLocation(admin, 1, "A", null));
        assertThrows(IllegalArgumentException.class, () -> platform.createLocation(admin, 1, "A", " "));
        assertThrows(IllegalArgumentException.class, () -> platform.createLocation(admin, 1, "A", "x".repeat(121)));
    }

    /**
     * Location edits and status transitions are scoped, audited and reversible.
     */
    @Test
    void locationLifecycleAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditCount = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-LIFE", "Lifecycle entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-LIFE"))
                    .findFirst().orElseThrow().id();
            platform.createLocation(admin, 1, "MAIN", "Original");
            var location = platform.locations(viewer, 1).getFirst();
            assertEquals("", location.address());
            assertThrows(IllegalArgumentException.class, () -> platform.setLocationAddress(admin, other, location.id(), "Wrong entity"));
            int beforeAddress = platform.audit(admin).size();
            platform.setLocationAddress(admin, 1, location.id(), "  " + "x".repeat(240) + "  ");
            assertEquals("x".repeat(240), platform.locations(viewer, 1).getFirst().address());
            platform.setLocationAddress(admin, 1, location.id(), "x".repeat(240));
            assertEquals(beforeAddress + 1, platform.audit(admin).size());
            platform.setLocationAddress(admin, 1, location.id(), " ");
            assertEquals("", platform.locations(viewer, 1).getFirst().address());
            platform.createOrganizationUnit(admin, 1, "UNIT", "Unit", null);
            long unit = platform.organizationUnits(admin, 1).getFirst().id();
            platform.createOrganizationUnit(admin, other, "OTHER", "Other unit", null);
            long foreignUnit = platform.organizationUnits(admin, other).getFirst().id();
            assertEquals(null, location.unitId());
            assertThrows(IllegalArgumentException.class, () -> platform.assignLocationUnit(admin, 1, location.id(), foreignUnit));
            assertThrows(IllegalArgumentException.class, () -> platform.assignLocationUnit(admin, other, location.id(), null));
            platform.setOrganizationUnitActive(admin, 1, unit, false);
            int beforeAssign = platform.audit(admin).size();
            platform.assignLocationUnit(admin, 1, location.id(), unit);
            assertEquals(unit, platform.locations(viewer, 1).getFirst().unitId());
            platform.assignLocationUnit(admin, 1, location.id(), unit);
            assertEquals(beforeAssign + 1, platform.audit(admin).size());
            platform.assignLocationUnit(admin, 1, location.id(), null);
            assertEquals(null, platform.locations(viewer, 1).getFirst().unitId());
            assertTrue(location.active());
            assertThrows(IllegalArgumentException.class, () -> platform.renameLocation(admin, other, location.id(), "Wrong entity"));
            assertThrows(IllegalArgumentException.class, () -> platform.setLocationActive(admin, other, location.id(), false));
            platform.renameLocation(admin, 1, location.id(), " New name ");
            assertEquals("New name", platform.locations(viewer, 1).getFirst().name());
            platform.setLocationActive(admin, 1, location.id(), false);
            assertEquals(false, platform.locations(viewer, 1).getFirst().active());
            int afterChange = platform.audit(admin).size();
            platform.setLocationActive(admin, 1, location.id(), false);
            platform.renameLocation(admin, 1, location.id(), "New name");
            assertEquals(afterChange, platform.audit(admin).size());
            platform.setLocationActive(admin, 1, location.id(), true);
            assertTrue(platform.locations(viewer, 1).getFirst().active());
            assertTrue(platform.audit(admin).getFirst().description().contains("Location activated: MAIN"));
            platform.createLocation(admin, 1, "X".repeat(20), "a".repeat(120));
            long maximumLocation = platform.locations(viewer, 1).stream()
                    .filter(item -> item.code().equals("X".repeat(20))).findFirst().orElseThrow().id();
            platform.renameLocation(admin, 1, maximumLocation, "b".repeat(120));
            assertTrue(platform.audit(admin).getFirst().description().contains("a".repeat(120) + " to " + "b".repeat(120)));
            status.setRollbackOnly();
        });
        assertTrue(platform.locations(viewer, 1).isEmpty());
        assertEquals(auditCount, platform.audit(admin).size());
        assertThrows(SecurityException.class, () -> platform.renameLocation(viewer, 1, 1, "Denied"));
        assertThrows(SecurityException.class, () -> platform.setLocationActive(viewer, 1, 1, false));
        assertThrows(SecurityException.class, () -> platform.assignLocationUnit(viewer, 1, 1, null));
        assertThrows(SecurityException.class, () -> platform.setLocationAddress(viewer, 1, 1, "Denied"));
        assertThrows(IllegalArgumentException.class, () -> platform.renameLocation(admin, 1, -1, "Missing"));
        assertThrows(IllegalArgumentException.class, () -> platform.setLocationActive(admin, 1, -1, false));
        assertThrows(IllegalArgumentException.class, () -> platform.assignLocationUnit(admin, 1, -1, null));
        assertThrows(IllegalArgumentException.class, () -> platform.setLocationAddress(admin, 1, -1, "Missing"));
        assertThrows(IllegalArgumentException.class, () -> platform.setLocationAddress(admin, 1, -1, null));
        assertThrows(IllegalArgumentException.class, () -> platform.setLocationAddress(admin, 1, -1, "x".repeat(241)));
        assertThrows(IllegalArgumentException.class, () -> platform.renameLocation(admin, 1, -1, null));
        assertThrows(IllegalArgumentException.class, () -> platform.renameLocation(admin, 1, -1, " "));
        assertThrows(IllegalArgumentException.class, () -> platform.renameLocation(admin, 1, -1, "x".repeat(121)));
    }

    /**
     * Changes to pre-existing hierarchy and locations roll back with their audit entries.
     */
    @Test
    void hierarchyAndLocationChangesRollBackOnExistingRecords() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        new TransactionTemplate(transactions).executeWithoutResult(outer -> {
            platform.createOrganizationUnit(admin, 1, "ROLLBACK-A", "First", null);
            platform.createOrganizationUnit(admin, 1, "ROLLBACK-B", "Second", null);
            var units = platform.organizationUnits(admin, 1);
            long first = units.stream().filter(u -> u.code().equals("ROLLBACK-A")).findFirst().orElseThrow().id();
            long second = units.stream().filter(u -> u.code().equals("ROLLBACK-B")).findFirst().orElseThrow().id();
            platform.createLocation(admin, 1, "ROLLBACK", "Location");
            long location = platform.locations(admin, 1).getFirst().id();
            int beforeChanges = platform.audit(admin).size();
            TransactionTemplate nested = new TransactionTemplate(transactions);
            nested.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NESTED);
            nested.executeWithoutResult(inner -> {
                platform.moveOrganizationUnit(admin, 1, second, first);
                platform.renameOrganizationUnit(admin, 1, first, "Changed");
                platform.setOrganizationUnitActive(admin, 1, first, false);
                platform.assignLocationUnit(admin, 1, location, first);
                platform.setLocationAddress(admin, 1, location, "Changed address");
                inner.setRollbackOnly();
            });
            assertEquals(beforeChanges, platform.audit(admin).size());
            assertEquals(null, platform.organizationUnits(admin, 1).stream()
                    .filter(u -> u.id() == second).findFirst().orElseThrow().parentId());
            var original = platform.organizationUnits(admin, 1).stream()
                    .filter(u -> u.id() == first).findFirst().orElseThrow();
            assertEquals("First", original.name());
            assertTrue(original.active());
            assertEquals(null, platform.locations(admin, 1).getFirst().unitId());
            assertEquals("", platform.locations(admin, 1).getFirst().address());
            outer.setRollbackOnly();
        });
        assertTrue(platform.organizationUnits(admin, 1).isEmpty());
        assertTrue(platform.locations(admin, 1).isEmpty());
    }

    /**
     * Inbox access is restricted by recipient and entity, and read is idempotent.
     */
    @Test
    void notificationOwnershipAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditCount = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-NOTICE", "Notice entity", "USD");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-NOTICE"))
                    .findFirst().orElseThrow().id();
            platform.sendNotification(admin, other, "viewer", "  Stock received  ");
            var notification = platform.inbox(viewer, other).getFirst();
            assertEquals("Stock received", notification.message());
            assertEquals(null, notification.readAt());
            assertTrue(platform.inbox(viewer, 1).isEmpty());
            assertTrue(platform.inbox(admin, other).isEmpty());
            assertThrows(IllegalArgumentException.class, () -> platform.markNotificationRead(viewer, 1, notification.id()));
            assertThrows(IllegalArgumentException.class, () -> platform.markNotificationRead(admin, other, notification.id()));
            platform.markNotificationRead(viewer, other, notification.id());
            var read = platform.inbox(viewer, other).getFirst().readAt();
            assertTrue(read != null);
            int afterRead = platform.audit(admin).size();
            platform.markNotificationRead(viewer, other, notification.id());
            assertEquals(read, platform.inbox(viewer, other).getFirst().readAt());
            assertEquals(afterRead, platform.audit(admin).size());
            status.setRollbackOnly();
        });
        assertEquals(auditCount, platform.audit(admin).size());
        assertTrue(platform.inbox(viewer, 1).isEmpty());
        assertThrows(SecurityException.class, () -> platform.sendNotification(viewer, 1, "viewer", "x"));
        assertThrows(IllegalArgumentException.class, () -> platform.sendNotification(admin, -1, "viewer", "x"));
        assertThrows(IllegalArgumentException.class, () -> platform.sendNotification(admin, 1, null, "x"));
        assertThrows(IllegalArgumentException.class, () -> platform.sendNotification(admin, 1, "other", "x"));
        assertThrows(IllegalArgumentException.class, () -> platform.sendNotification(admin, 1, "viewer", null));
        assertThrows(IllegalArgumentException.class, () -> platform.sendNotification(admin, 1, "viewer", " "));
        assertThrows(IllegalArgumentException.class, () -> platform.sendNotification(admin, 1, "viewer", "x".repeat(241)));
    }

    /**
     * Search is literal, paginated and constrained to the recipient and entity.
     */
    @Test
    void notificationSearchFiltersAndPaginates() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-SEARCH", "Search entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-SEARCH"))
                    .findFirst().orElseThrow().id();
            platform.sendNotification(admin, 1, "viewer", "Search Alpha");
            platform.sendNotification(admin, 1, "viewer", "Search 100%_");
            platform.sendNotification(admin, 1, "viewer", "Search Omega");
            platform.sendNotification(admin, 1, "admin", "Search private");
            platform.sendNotification(admin, other, "viewer", "Search other");
            var first = platform.searchNotifications(viewer, 1, "sEaRcH", 0, 2);
            assertEquals(2, first.entries().size());
            assertEquals("Search Omega", first.entries().get(0).message());
            assertEquals("Search 100%_", first.entries().get(1).message());
            assertTrue(first.hasNext());
            var second = platform.searchNotifications(viewer, 1, "search", 1, 2);
            assertEquals("Search Alpha", second.entries().getFirst().message());
            assertEquals(false, second.hasNext());
            assertEquals(1, platform.searchNotifications(viewer, 1, "%_", 0, 100).entries().size());
            assertEquals(0, platform.searchNotifications(viewer, 1, "private", 0, 10).entries().size());
            assertEquals(0, platform.searchNotifications(viewer, 1, "other", 0, 10).entries().size());
            assertEquals(1, platform.searchNotifications(admin, 1, "", 0, 10).entries().size());
            assertEquals(1, platform.searchNotifications(viewer, other, "", 0, 10).entries().size());
            assertEquals(0, platform.searchNotifications(viewer, 1, "", 1000, 100).entries().size());
            assertThrows(UnsupportedOperationException.class, () -> first.entries().clear());
            status.setRollbackOnly();
        });
        assertThrows(SecurityException.class, () -> platform.searchNotifications(null, 1, "", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchNotifications(viewer, -1, "", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchNotifications(viewer, 1, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchNotifications(viewer, 1, "x".repeat(101), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchNotifications(viewer, 1, "", -1, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchNotifications(viewer, 1, "", 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchNotifications(viewer, 1, "", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> platform.searchNotifications(viewer, 1, "", 0, 101));
    }

    /**
     * Series allocations are scoped, retry-safe, and participate in the enclosing transaction.
     */
    @Test
    void numberSeriesValidationAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditCount = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-SERIES", "Series entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-SERIES"))
                    .findFirst().orElseThrow().id();
            platform.createNumberSeries(admin, 1, "ORDER", "ORD-");
            platform.createNumberSeries(admin, other, "ORDER", "OTHER-");
            assertEquals("ORD-1", platform.allocateNumber(admin, 1, "ORDER", "request_1"));
            int afterFirst = platform.audit(admin).size();
            assertEquals("ORD-1", platform.allocateNumber(admin, 1, "ORDER", "request_1"));
            assertEquals(afterFirst, platform.audit(admin).size());
            assertEquals("ORD-2", platform.allocateNumber(admin, 1, "ORDER", "request_2"));
            assertEquals("OTHER-1", platform.allocateNumber(admin, other, "ORDER", "request_1"));
            assertEquals(3L, platform.numberSeries(admin, 1).getFirst().nextValue());
            assertThrows(IllegalArgumentException.class, () -> platform.createNumberSeries(admin, 1, "ORDER", "X"));
            assertThrows(IllegalArgumentException.class, () -> platform.allocateNumber(admin, 1, "MISSING", "key"));
            jdbc.update("UPDATE number_series SET next_value = 1000000000 WHERE entity_id = ? AND code = ?", other, "ORDER");
            assertEquals("OTHER-1", platform.allocateNumber(admin, other, "ORDER", "request_1"));
            assertThrows(IllegalArgumentException.class, () -> platform.allocateNumber(admin, other, "ORDER", "new"));
            status.setRollbackOnly();
        });
        assertTrue(platform.numberSeries(admin, 1).isEmpty());
        assertEquals(auditCount, platform.audit(admin).size());
        assertThrows(SecurityException.class, () -> platform.numberSeries(viewer, 1));
        assertThrows(SecurityException.class, () -> platform.createNumberSeries(viewer, 1, "X", "X"));
        assertThrows(SecurityException.class, () -> platform.allocateNumber(viewer, 1, "X", "key"));
        assertThrows(IllegalArgumentException.class, () -> platform.createNumberSeries(admin, -1, "X", "X"));
        assertThrows(IllegalArgumentException.class, () -> platform.createNumberSeries(admin, 1, null, "X"));
        assertThrows(IllegalArgumentException.class, () -> platform.createNumberSeries(admin, 1, "bad", "X"));
        assertThrows(IllegalArgumentException.class, () -> platform.createNumberSeries(admin, 1, "X", null));
        assertThrows(IllegalArgumentException.class, () -> platform.createNumberSeries(admin, 1, "X", "x".repeat(21)));
        assertThrows(IllegalArgumentException.class, () -> platform.allocateNumber(admin, 1, "X", null));
        assertThrows(IllegalArgumentException.class, () -> platform.allocateNumber(admin, 1, "X", "not valid"));
        assertThrows(IllegalArgumentException.class, () -> platform.allocateNumber(admin, 1, "X", "a".repeat(65)));
    }

    /**
     * Fiscal ranges have inclusive boundaries and close only in the owning entity.
     */
    @Test
    void fiscalPeriodValidationAndLifecycle() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        LocalDate start = LocalDate.of(2028, 2, 1);
        LocalDate end = LocalDate.of(2028, 2, 29);
        int auditCount = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-PERIOD", "Period entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-PERIOD"))
                    .findFirst().orElseThrow().id();
            platform.createFiscalPeriod(admin, 1, " February ", start, end);
            platform.createFiscalPeriod(admin, 1, "March", end.plusDays(1), end.plusMonths(1));
            platform.createFiscalPeriod(admin, other, "February", start, end);
            platform.createFiscalPeriod(admin, 1, "Single day", start.minusDays(1), start.minusDays(1));
            var first = platform.fiscalPeriods(viewer, 1).get(1);
            assertEquals("February", first.name());
            assertEquals(start, first.startsOn());
            assertEquals(end, first.endsOn());
            assertEquals(false, first.closed());
            assertThrows(IllegalArgumentException.class, () -> platform.createFiscalPeriod(admin, 1, "Overlap", end, end));
            assertThrows(IllegalArgumentException.class, () -> platform.createFiscalPeriod(admin, 1, "February", end.plusMonths(2), end.plusMonths(2)));
            assertThrows(IllegalArgumentException.class, () -> platform.closeFiscalPeriod(admin, other, first.id()));
            platform.closeFiscalPeriod(admin, 1, first.id());
            assertTrue(platform.fiscalPeriods(viewer, 1).get(1).closed());
            assertThrows(IllegalArgumentException.class, () -> platform.closeFiscalPeriod(admin, 1, first.id()));
            assertThrows(IllegalArgumentException.class, () -> platform.createFiscalPeriod(admin, 1, "Closed overlap", start, end));
            status.setRollbackOnly();
        });
        assertTrue(platform.fiscalPeriods(viewer, 1).isEmpty());
        assertEquals(auditCount, platform.audit(admin).size());
        assertThrows(SecurityException.class, () -> platform.createFiscalPeriod(viewer, 1, "X", start, end));
        assertThrows(SecurityException.class, () -> platform.closeFiscalPeriod(viewer, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> platform.createFiscalPeriod(admin, 1, null, start, end));
        assertThrows(IllegalArgumentException.class, () -> platform.createFiscalPeriod(admin, 1, " ", start, end));
        assertThrows(IllegalArgumentException.class, () -> platform.createFiscalPeriod(admin, 1, "x".repeat(41), start, end));
        assertThrows(IllegalArgumentException.class, () -> platform.createFiscalPeriod(admin, 1, "X", null, end));
        assertThrows(IllegalArgumentException.class, () -> platform.createFiscalPeriod(admin, 1, "X", start, null));
        assertThrows(IllegalArgumentException.class, () -> platform.createFiscalPeriod(admin, 1, "X", end, start));
        assertThrows(IllegalArgumentException.class, () -> platform.createFiscalPeriod(admin, -1, "X", start, end));
    }
}
