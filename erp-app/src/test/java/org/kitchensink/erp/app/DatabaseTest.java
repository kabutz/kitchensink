// SPDX-License-Identifier: AGPL-3.0-or-later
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
import org.kitchensink.erp.platform.api.AttachmentStatus;
import org.kitchensink.erp.platform.api.ReadinessStatus;
import org.kitchensink.erp.platform.api.AuditPage;
import org.kitchensink.erp.platform.api.NotificationReadStatus;
import org.kitchensink.erp.platform.api.LocationStatus;
import org.kitchensink.erp.platform.api.OrganizationUnitStatus;
import org.kitchensink.erp.platform.api.FiscalPeriodStatus;
import org.kitchensink.erp.platform.api.LocalPersonaStatus;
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

    /** Persona search is administrator-only and combines literal and status filters. */
    @Test
    void localPersonaSearchFiltersAndPaginates() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            platform.createLocalPersona(admin, "search-a", "Search 100% North", Actor.Role.VIEWER);
            platform.createLocalPersona(admin, "search-b", "Search_South", Actor.Role.VIEWER);
            platform.createLocalPersona(admin, "search-c", "Search Manager", Actor.Role.ADMIN);
            platform.setLocalPersonaActive(admin, "search-b", false);
            var first = platform.searchLocalPersonas(admin, "search", LocalPersonaStatus.ALL, 0, 2);
            assertEquals(java.util.List.of("search-a", "search-b"), first.entries().stream().map(p -> p.id()).toList());
            assertTrue(first.hasNext());
            var second = platform.searchLocalPersonas(admin, "search", LocalPersonaStatus.ALL, 1, 2);
            assertEquals(java.util.List.of("search-c"), second.entries().stream().map(p -> p.id()).toList());
            assertEquals(Actor.Role.ADMIN, second.entries().getFirst().role());
            assertTrue(!second.hasNext());
            assertEquals("search-b", platform.searchLocalPersonas(admin, "search", LocalPersonaStatus.INACTIVE, 0, 10).entries().getFirst().id());
            assertEquals(2, platform.searchLocalPersonas(admin, "search", LocalPersonaStatus.ACTIVE, 0, 10).entries().size());
            assertEquals("search-a", platform.searchLocalPersonas(admin, "%", LocalPersonaStatus.ALL, 0, 10).entries().getFirst().id());
            assertEquals("search-b", platform.searchLocalPersonas(admin, "_", LocalPersonaStatus.ALL, 0, 10).entries().getFirst().id());
            assertEquals(java.util.List.of("admin", "search-c"), platform.searchLocalPersonas(admin, "ADMIN", LocalPersonaStatus.ALL, 0, 10)
                    .entries().stream().map(p -> p.id()).toList());
            var selectable = platform.searchSelectablePersonas("search", 0, 1);
            assertEquals("search-a", selectable.entries().getFirst().id());
            assertTrue(selectable.hasNext());
            assertEquals("search-c", platform.searchSelectablePersonas("search", 1, 1).entries().getFirst().id());
            assertTrue(platform.searchSelectablePersonas("_", 0, 10).entries().isEmpty());
            assertEquals(Actor.Role.ADMIN, platform.selectablePersona("search-c").role());
            assertThrows(IllegalArgumentException.class, () -> platform.selectablePersona("search-b"));
            assertThrows(IllegalArgumentException.class, () -> platform.selectablePersona("missing"));
            assertThrows(IllegalArgumentException.class, () -> platform.searchSelectablePersonas(null, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchSelectablePersonas("x".repeat(101), 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchSelectablePersonas("", 1001, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchSelectablePersonas("", 0, 0));
            assertTrue(platform.searchLocalPersonas(admin, "", LocalPersonaStatus.ALL, 1000, 100).entries().isEmpty());
            assertThrows(SecurityException.class, () -> platform.searchLocalPersonas(viewer, "", LocalPersonaStatus.ALL, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocalPersonas(admin, null, LocalPersonaStatus.ALL, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocalPersonas(admin, "x".repeat(101), LocalPersonaStatus.ALL, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocalPersonas(admin, "", null, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocalPersonas(admin, "", LocalPersonaStatus.ALL, 1001, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocalPersonas(admin, "", LocalPersonaStatus.ALL, 0, 0));
            transaction.setRollbackOnly();
        });
    }

    /** Entity searches filter membership before paging and treat punctuation literally. */
    @Test
    void legalEntitySearchFiltersBeforePaging() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            platform.createLegalEntity(admin, "KS-SEARCH-A", "Search 100% North", "EUR");
            platform.createLegalEntity(admin, "KS-SEARCH-B", "Search Hidden", "GBP");
            platform.createLegalEntity(admin, "KS-SEARCH-C", "Search_South", "USD");
            long hidden = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-SEARCH-B"))
                    .findFirst().orElseThrow().id();
            platform.setViewerEntityAccess(admin, hidden, false);
            var adminPage = platform.searchLegalEntities(admin, "search", 0, 2);
            assertEquals(java.util.List.of("KS-SEARCH-A", "KS-SEARCH-B"),
                    adminPage.entries().stream().map(e -> e.code()).toList());
            assertTrue(adminPage.hasNext());
            var viewerPage = platform.searchLegalEntities(viewer, "search", 0, 2);
            assertEquals(java.util.List.of("KS-SEARCH-A", "KS-SEARCH-C"),
                    viewerPage.entries().stream().map(e -> e.code()).toList());
            assertTrue(!viewerPage.hasNext());
            assertEquals("KS-SEARCH-C", platform.searchLegalEntities(viewer, "search", 1, 1).entries().getFirst().code());
            assertEquals("KS-SEARCH-A", platform.searchLegalEntities(viewer, "%", 0, 10).entries().getFirst().code());
            assertEquals("KS-SEARCH-C", platform.searchLegalEntities(viewer, "_", 0, 10).entries().getFirst().code());
            assertEquals("KS-SEARCH-C", platform.searchLegalEntities(viewer, "usd", 0, 10).entries().getFirst().code());
            assertTrue(platform.searchLegalEntities(viewer, "GBP", 0, 10).entries().isEmpty());
            assertTrue(platform.searchLegalEntities(admin, "", 1000, 100).entries().isEmpty());
            assertThrows(SecurityException.class, () -> platform.searchLegalEntities(new Actor("viewer", Actor.Role.ADMIN), "", 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLegalEntities(admin, null, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLegalEntities(admin, "x".repeat(101), 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLegalEntities(admin, "", 1001, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLegalEntities(admin, "", 0, 0));
            transaction.setRollbackOnly();
        });
    }

    /** Series search enforces administrator scope and literal code/prefix paging. */
    @Test
    void numberSeriesSearchFiltersAndPaginates() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            platform.createLegalEntity(admin, "KS-SERSEARCH", "Series search", "EUR");
            long entity = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-SERSEARCH"))
                    .findFirst().orElseThrow().id();
            platform.createNumberSeries(admin, entity, "AAA", "NORTH-");
            platform.createNumberSeries(admin, entity, "BBB", "NORTH-");
            platform.createNumberSeries(admin, entity, "NORTH-CCC", "C-");
            assertEquals("NORTH-1", platform.allocateNumber(admin, entity, "AAA", "test"));
            var first = platform.searchNumberSeries(admin, entity, "north", 0, 2);
            assertEquals(java.util.List.of("AAA", "BBB"), first.entries().stream().map(s -> s.code()).toList());
            assertEquals(2, first.entries().getFirst().nextValue());
            assertTrue(first.hasNext());
            var second = platform.searchNumberSeries(admin, entity, "north", 1, 2);
            assertEquals(java.util.List.of("NORTH-CCC"), second.entries().stream().map(s -> s.code()).toList());
            assertTrue(!second.hasNext());
            assertTrue(platform.searchNumberSeries(admin, entity, "%", 0, 10).entries().isEmpty());
            assertTrue(platform.searchNumberSeries(admin, entity, "_", 0, 10).entries().isEmpty());
            assertTrue(platform.searchNumberSeries(admin, 1, "north", 0, 10).entries().isEmpty());
            assertTrue(platform.searchNumberSeries(admin, entity, "", 1000, 100).entries().isEmpty());
            assertThrows(SecurityException.class, () -> platform.searchNumberSeries(viewer, entity, "", 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchNumberSeries(admin, entity, null, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchNumberSeries(admin, entity, "x".repeat(101), 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchNumberSeries(admin, entity, "", 1001, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchNumberSeries(admin, entity, "", 0, 0));
            assertThrows(IllegalArgumentException.class, () -> platform.searchNumberSeries(admin, -1, "", 0, 10));
            transaction.setRollbackOnly();
        });
    }

    /** Fiscal searches retain date ordering, literal filters, scope and period status. */
    @Test
    void fiscalPeriodSearchFiltersAndPaginates() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            platform.createLegalEntity(admin, "KS-FISCSEARCH", "Fiscal search", "EUR");
            long entity = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-FISCSEARCH"))
                    .findFirst().orElseThrow().id();
            platform.createFiscalPeriod(admin, entity, "Year 100%", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 1, 1));
            platform.createFiscalPeriod(admin, entity, "Year_test", LocalDate.of(2031, 1, 1), LocalDate.of(2031, 1, 1));
            platform.createFiscalPeriod(admin, entity, "Year end", LocalDate.of(2032, 1, 1), LocalDate.of(2032, 1, 1));
            long closed = platform.fiscalPeriods(admin, entity).get(1).id();
            platform.closeFiscalPeriod(admin, entity, closed);
            var first = platform.searchFiscalPeriods(viewer, entity, "year", FiscalPeriodStatus.ALL, 0, 2);
            assertEquals(java.util.List.of("Year 100%", "Year_test"), first.entries().stream().map(p -> p.name()).toList());
            assertTrue(first.hasNext());
            var second = platform.searchFiscalPeriods(viewer, entity, "year", FiscalPeriodStatus.ALL, 1, 2);
            assertEquals(java.util.List.of("Year end"), second.entries().stream().map(p -> p.name()).toList());
            assertEquals(LocalDate.of(2032, 1, 1), second.entries().getFirst().startsOn());
            assertTrue(!second.hasNext());
            assertEquals("Year_test", platform.searchFiscalPeriods(viewer, entity, "", FiscalPeriodStatus.CLOSED, 0, 10).entries().getFirst().name());
            assertEquals(2, platform.searchFiscalPeriods(viewer, entity, "", FiscalPeriodStatus.OPEN, 0, 10).entries().size());
            assertEquals("Year 100%", platform.searchFiscalPeriods(viewer, entity, "%", FiscalPeriodStatus.ALL, 0, 10).entries().getFirst().name());
            assertEquals("Year_test", platform.searchFiscalPeriods(viewer, entity, "_", FiscalPeriodStatus.ALL, 0, 10).entries().getFirst().name());
            assertTrue(platform.searchFiscalPeriods(viewer, 1, "year", FiscalPeriodStatus.ALL, 0, 10).entries().isEmpty());
            assertTrue(platform.searchFiscalPeriods(viewer, entity, "", FiscalPeriodStatus.ALL, 1000, 100).entries().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> platform.searchFiscalPeriods(admin, entity, null, FiscalPeriodStatus.ALL, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchFiscalPeriods(admin, entity, "x".repeat(101), FiscalPeriodStatus.ALL, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchFiscalPeriods(admin, entity, "", null, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchFiscalPeriods(admin, entity, "", FiscalPeriodStatus.ALL, 1001, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchFiscalPeriods(admin, entity, "", FiscalPeriodStatus.ALL, 0, 0));
            assertThrows(IllegalArgumentException.class, () -> platform.searchFiscalPeriods(admin, -1, "", FiscalPeriodStatus.ALL, 0, 10));
            platform.setViewerEntityAccess(admin, entity, false);
            assertThrows(SecurityException.class, () -> platform.searchFiscalPeriods(viewer, entity, "", FiscalPeriodStatus.ALL, 0, 10));
            transaction.setRollbackOnly();
        });
    }

    /** Unit search combines literal filters, status, scope and reference ordering. */
    @Test
    void organizationUnitSearchFiltersAndPaginates() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            platform.createLegalEntity(admin, "KS-UNITSEARCH", "Unit search", "EUR");
            long entity = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-UNITSEARCH"))
                    .findFirst().orElseThrow().id();
            platform.createOrganizationUnit(admin, entity, "AAA", "North 100% Operations", null);
            long parent = platform.organizationUnits(admin, entity).getFirst().id();
            platform.createOrganizationUnit(admin, entity, "BBB", "North_warehouse", parent);
            platform.createOrganizationUnit(admin, entity, "CCC", "North service", parent);
            long inactive = platform.organizationUnits(admin, entity).getLast().id();
            platform.setOrganizationUnitActive(admin, entity, inactive, false);
            var first = platform.searchOrganizationUnits(viewer, entity, "north", OrganizationUnitStatus.ALL, 0, 2);
            assertEquals(java.util.List.of("AAA", "BBB"), first.entries().stream().map(u -> u.code()).toList());
            assertTrue(first.hasNext());
            var second = platform.searchOrganizationUnits(viewer, entity, "north", OrganizationUnitStatus.ALL, 1, 2);
            assertEquals(java.util.List.of("CCC"), second.entries().stream().map(u -> u.code()).toList());
            assertEquals(parent, second.entries().getFirst().parentId());
            assertTrue(!second.hasNext());
            assertEquals(java.util.List.of("CCC"), platform.searchOrganizationUnits(viewer, entity, "north", OrganizationUnitStatus.INACTIVE, 0, 10)
                    .entries().stream().map(u -> u.code()).toList());
            assertEquals(java.util.List.of("AAA", "BBB"), platform.searchOrganizationUnits(viewer, entity, "", OrganizationUnitStatus.ACTIVE, 0, 10)
                    .entries().stream().map(u -> u.code()).toList());
            assertEquals("AAA", platform.searchOrganizationUnits(viewer, entity, "%", OrganizationUnitStatus.ALL, 0, 10).entries().getFirst().code());
            assertEquals("BBB", platform.searchOrganizationUnits(viewer, entity, "_", OrganizationUnitStatus.ALL, 0, 10).entries().getFirst().code());
            assertEquals("CCC", platform.searchOrganizationUnits(viewer, entity, "ccc", OrganizationUnitStatus.ALL, 0, 10).entries().getFirst().code());
            assertTrue(platform.searchOrganizationUnits(viewer, 1, "north", OrganizationUnitStatus.ALL, 0, 10).entries().isEmpty());
            assertTrue(platform.searchOrganizationUnits(viewer, entity, "", OrganizationUnitStatus.ALL, 1000, 100).entries().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> platform.searchOrganizationUnits(admin, entity, null, OrganizationUnitStatus.ALL, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchOrganizationUnits(admin, entity, "x".repeat(101), OrganizationUnitStatus.ALL, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchOrganizationUnits(admin, entity, "", null, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchOrganizationUnits(admin, entity, "", OrganizationUnitStatus.ALL, 1001, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchOrganizationUnits(admin, entity, "", OrganizationUnitStatus.ALL, 0, 0));
            assertThrows(IllegalArgumentException.class, () -> platform.searchOrganizationUnits(admin, -1, "", OrganizationUnitStatus.ALL, 0, 10));
            platform.setViewerEntityAccess(admin, entity, false);
            assertThrows(SecurityException.class, () -> platform.searchOrganizationUnits(viewer, entity, "", OrganizationUnitStatus.ALL, 0, 10));
            transaction.setRollbackOnly();
        });
    }

    /** Location search combines literal filters, status, scope and stable reference ordering. */
    @Test
    void locationSearchFiltersAndPaginates() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            platform.createLegalEntity(admin, "KS-LOCSEARCH", "Location search", "EUR");
            long entity = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-LOCSEARCH"))
                    .findFirst().orElseThrow().id();
            platform.createLocation(admin, entity, "AAA", "North 100% Depot");
            platform.createLocation(admin, entity, "BBB", "South_depot");
            platform.createLocation(admin, entity, "CCC", "North service");
            var locations = platform.locations(admin, entity);
            platform.setLocationAddress(admin, entity, locations.get(1).id(), "15 North Road");
            platform.setLocationActive(admin, entity, locations.get(2).id(), false);
            var first = platform.searchLocations(viewer, entity, "north", LocationStatus.ALL, 0, 2);
            assertEquals(java.util.List.of("AAA", "BBB"), first.entries().stream().map(l -> l.code()).toList());
            assertTrue(first.hasNext());
            var second = platform.searchLocations(viewer, entity, "north", LocationStatus.ALL, 1, 2);
            assertEquals(java.util.List.of("CCC"), second.entries().stream().map(l -> l.code()).toList());
            assertTrue(!second.hasNext());
            assertEquals(java.util.List.of("CCC"), platform.searchLocations(viewer, entity, "north", LocationStatus.INACTIVE, 0, 10)
                    .entries().stream().map(l -> l.code()).toList());
            assertEquals(java.util.List.of("AAA", "BBB"), platform.searchLocations(viewer, entity, "", LocationStatus.ACTIVE, 0, 10)
                    .entries().stream().map(l -> l.code()).toList());
            assertEquals("AAA", platform.searchLocations(viewer, entity, "%", LocationStatus.ALL, 0, 10).entries().getFirst().code());
            assertEquals("BBB", platform.searchLocations(viewer, entity, "_", LocationStatus.ALL, 0, 10).entries().getFirst().code());
            assertEquals("CCC", platform.searchLocations(viewer, entity, "ccc", LocationStatus.ALL, 0, 10).entries().getFirst().code());
            assertTrue(platform.searchLocations(viewer, 1, "north", LocationStatus.ALL, 0, 10).entries().isEmpty());
            assertTrue(platform.searchLocations(viewer, entity, "", LocationStatus.ALL, 1000, 100).entries().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocations(admin, entity, null, LocationStatus.ALL, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocations(admin, entity, "x".repeat(101), LocationStatus.ALL, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocations(admin, entity, "", null, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocations(admin, entity, "", LocationStatus.ALL, 1001, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocations(admin, entity, "", LocationStatus.ALL, 0, 0));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocations(admin, -1, "", LocationStatus.ALL, 0, 10));
            platform.setViewerEntityAccess(admin, entity, false);
            assertThrows(SecurityException.class, () -> platform.searchLocations(viewer, entity, "", LocationStatus.ALL, 0, 10));
            transaction.setRollbackOnly();
        });
    }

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
     * Upgrading persisted legacy memberships and notifications preserves IDs and sequence allocation.
     * @throws Exception if a migration cannot be applied
     */
    @Test
    void personaMigrationPreservesLegacyData() throws Exception {
        var source = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:h2:mem:persona_upgrade;DB_CLOSE_DELAY=-1", "sa", "");
        var legacy = new JdbcTemplate(source);
        String root = "META-INF/kitchensink/db/migration/";
        try (var connection = source.getConnection()) {
            for (String file : new String[]{"V01001__create_organization.sql", "V01002__legal_entities.sql",
                    "V01003__local_notifications.sql", "V01009__viewer_entity_membership.sql"}) {
                org.springframework.jdbc.datasource.init.ScriptUtils.executeSqlScript(connection,
                        new org.springframework.core.io.ClassPathResource(root + file));
            }
            legacy.update("INSERT INTO legal_entity (id, code, name, currency) VALUES (10, 'OLD', 'Old entity', 'EUR')");
            legacy.update("INSERT INTO viewer_entity_membership (entity_id) VALUES (10)");
            legacy.update("INSERT INTO local_notification (id, entity_id, recipient, message, created_at, read_at) "
                    + "VALUES (42, 10, 'viewer', 'Existing', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
            org.springframework.jdbc.datasource.init.ScriptUtils.executeSqlScript(connection,
                    new org.springframework.core.io.ClassPathResource(root + "V01020__local_personas.sql"));
            assertEquals(2, legacy.queryForObject("SELECT COUNT(*) FROM persona_entity_membership WHERE persona_id = 'viewer'",
                    Integer.class));
            assertEquals("Existing", legacy.queryForObject("SELECT message FROM local_notification WHERE id = 42", String.class));
            assertTrue(legacy.queryForObject("SELECT read_at FROM local_notification WHERE id = 42", java.sql.Timestamp.class) != null);
            legacy.update("INSERT INTO local_notification (entity_id, recipient, message, created_at) "
                    + "VALUES (10, 'viewer', 'New', CURRENT_TIMESTAMP)");
            assertEquals(43L, legacy.queryForObject("SELECT id FROM local_notification WHERE message = 'New'", Long.class));
        }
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
     * Entity page-size settings are scoped, validated, idempotent and transactional.
     */
    @Test
    void entityPageSizeSetting() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditBefore = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-PAGE", "Page entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-PAGE"))
                    .findFirst().orElseThrow().id();
            assertEquals(10, platform.entityPageSize(viewer, other));
            int beforeChange = platform.audit(admin).size();
            TransactionTemplate nested = new TransactionTemplate(transactions);
            nested.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NESTED);
            nested.executeWithoutResult(savepoint -> {
                platform.setEntityPageSize(admin, other, 5);
                assertEquals(5, platform.entityPageSize(viewer, other));
                assertEquals(beforeChange + 1, platform.audit(admin).size());
                savepoint.setRollbackOnly();
            });
            assertEquals(10, platform.entityPageSize(viewer, other));
            assertEquals(beforeChange, platform.audit(admin).size());
            for (int size : new int[]{5, 20, 50, 10}) {
                platform.setEntityPageSize(admin, other, size);
                assertEquals(size, platform.entityPageSize(viewer, other));
            }
            int afterChange = platform.audit(admin).size();
            platform.setEntityPageSize(admin, other, 10);
            assertEquals(afterChange, platform.audit(admin).size());
            assertEquals(10, platform.entityPageSize(viewer, 1));
            platform.setViewerEntityAccess(admin, other, false);
            assertThrows(SecurityException.class, () -> platform.entityPageSize(viewer, other));
            assertThrows(SecurityException.class, () -> platform.setEntityPageSize(viewer, other, 5));
            assertThrows(IllegalArgumentException.class, () -> platform.setEntityPageSize(admin, other, 0));
            assertThrows(IllegalArgumentException.class, () -> platform.setEntityPageSize(admin, other, 11));
            assertThrows(IllegalArgumentException.class, () -> platform.setEntityPageSize(admin, -1, 5));
            status.setRollbackOnly();
        });
        assertEquals(auditBefore, platform.audit(admin).size());
        assertThrows(IllegalArgumentException.class, () -> platform.entityPageSize(admin, -1));
        assertThrows(SecurityException.class, () -> platform.entityPageSize(null, 1));
    }

    /**
     * The optional sample is atomic, retry-safe and does not reset user edits.
     */
    @Test
    void platformSampleIsTransactionalAndIdempotent() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditBefore = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            TransactionTemplate nested = new TransactionTemplate(transactions);
            nested.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NESTED);
            nested.executeWithoutResult(savepoint -> {
                long entity = platform.createPlatformSample(admin);
                assertEquals("KS-DEMO", platform.legalEntity(viewer, entity).code());
                assertEquals(2, platform.organizationUnits(viewer, entity).size());
                assertEquals(2, platform.locations(viewer, entity).size());
                assertEquals(2, platform.fiscalPeriods(viewer, entity).size());
                assertTrue(platform.fiscalPeriods(viewer, entity).getFirst().closed());
                assertEquals(false, platform.fiscalPeriods(viewer, entity).getLast().closed());
                assertEquals("DEMO-", platform.numberSeries(admin, entity).getFirst().prefix());
                assertEquals("Sample platform configuration is ready to explore.",
                        platform.inbox(viewer, entity).getFirst().message());
                assertTrue(platform.runConfigurationReadiness(admin, entity));
                savepoint.setRollbackOnly();
            });
            assertEquals(auditBefore, platform.audit(admin).size());
            assertTrue(platform.legalEntities(admin).stream().noneMatch(e -> e.code().equals("KS-DEMO")));
            long entity = platform.createPlatformSample(admin);
            platform.renameLegalEntity(admin, entity, "Edited sample");
            int afterEdit = platform.audit(admin).size();
            assertEquals(entity, platform.createPlatformSample(admin));
            assertEquals(afterEdit, platform.audit(admin).size());
            assertEquals("Edited sample", platform.legalEntity(viewer, entity).name());
            status.setRollbackOnly();
        });
        assertEquals(auditBefore, platform.audit(admin).size());
        assertThrows(SecurityException.class, () -> platform.createPlatformSample(viewer));
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-DEMO", "Existing unrelated entity", "EUR");
            int beforeCollision = platform.audit(admin).size();
            assertThrows(IllegalArgumentException.class, () -> platform.createPlatformSample(admin));
            assertEquals(beforeCollision, platform.audit(admin).size());
            assertTrue(platform.legalEntities(admin).stream().anyMatch(e -> e.name().equals("Existing unrelated entity")));
            status.setRollbackOnly();
        });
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
     * Registered personas enforce persisted roles, entity membership and inbox ownership.
     */
    @Test
    void localPersonasMembershipAndNotifications() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditBefore = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-PERSONA", "Persona entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-PERSONA"))
                    .findFirst().orElseThrow().id();
            platform.createLocalPersona(admin, "clerk-1", " Clerk One ", Actor.Role.VIEWER);
            platform.createLocalPersona(admin, "manager", "Manager", Actor.Role.ADMIN);
            Actor clerk = platform.localActor("clerk-1");
            Actor manager = platform.localActor("manager");
            assertEquals(Actor.Role.VIEWER, clerk.role());
            assertEquals(Actor.Role.ADMIN, manager.role());
            assertEquals("Clerk One", platform.localPersonas().stream().filter(p -> p.id().equals("clerk-1"))
                    .findFirst().orElseThrow().displayName());
            assertTrue(platform.personaHasEntityAccess(admin, 1, "clerk-1"));
            assertEquals(false, platform.personaHasEntityAccess(manager, other, "clerk-1"));
            assertEquals(1, platform.legalEntities(clerk).size());
            assertTrue(platform.legalEntities(manager).stream().anyMatch(e -> e.id() == other));
            assertThrows(SecurityException.class, () -> platform.legalEntity(clerk, other));
            assertThrows(SecurityException.class, () -> platform.legalEntities(new Actor("manager", Actor.Role.VIEWER)));
            int beforeGrant = platform.audit(admin).size();
            platform.setPersonaEntityAccess(manager, other, "clerk-1", true);
            platform.setPersonaEntityAccess(manager, other, "clerk-1", true);
            assertEquals(beforeGrant + 1, platform.audit(admin).size());
            assertEquals(other, platform.legalEntity(clerk, other).id());
            platform.sendNotification(manager, other, "clerk-1", "Clerk notice");
            assertEquals("Clerk notice", platform.inbox(clerk, other).getFirst().message());
            assertTrue(platform.inbox(viewer, other).isEmpty());
            long notification = platform.inbox(clerk, other).getFirst().id();
            platform.markNotificationRead(clerk, other, notification);
            assertTrue(platform.inbox(clerk, other).getFirst().readAt() != null);
            TransactionTemplate nested = new TransactionTemplate(transactions);
            nested.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NESTED);
            int beforeRollback = platform.audit(admin).size();
            nested.executeWithoutResult(savepoint -> {
                platform.setPersonaEntityAccess(manager, other, "clerk-1", false);
                assertEquals(false, platform.personaHasEntityAccess(admin, other, "clerk-1"));
                assertEquals(beforeRollback + 1, platform.audit(admin).size());
                savepoint.setRollbackOnly();
            });
            assertTrue(platform.personaHasEntityAccess(admin, other, "clerk-1"));
            assertEquals(beforeRollback, platform.audit(admin).size());
            platform.setPersonaEntityAccess(manager, other, "clerk-1", false);
            assertThrows(SecurityException.class, () -> platform.inbox(clerk, other));
            assertThrows(SecurityException.class, () -> platform.rename(new Actor("clerk-1", Actor.Role.ADMIN), "Denied"));
            assertThrows(IllegalArgumentException.class, () -> platform.personaHasEntityAccess(admin, other, "manager"));
            assertThrows(IllegalArgumentException.class, () -> platform.personaHasEntityAccess(admin, other, "missing"));
            assertThrows(IllegalArgumentException.class, () -> platform.setPersonaEntityAccess(admin, 1, "clerk-1", false));
            assertThrows(SecurityException.class, () -> platform.setPersonaEntityAccess(clerk, other, "clerk-1", true));
            assertThrows(IllegalArgumentException.class, () -> platform.createLocalPersona(admin, "clerk-1", "Duplicate", Actor.Role.VIEWER));
            status.setRollbackOnly();
        });
        assertEquals(auditBefore, platform.audit(admin).size());
        assertThrows(IllegalArgumentException.class, () -> platform.localActor("clerk-1"));
        assertThrows(SecurityException.class, () -> platform.createLocalPersona(viewer, "x", "X", Actor.Role.VIEWER));
        for (String id : new String[]{"", "Upper", "-bad", "x".repeat(41)}) {
            assertThrows(IllegalArgumentException.class, () -> platform.createLocalPersona(admin, id, "X", Actor.Role.VIEWER));
        }
        assertThrows(IllegalArgumentException.class, () -> platform.createLocalPersona(admin, null, "X", Actor.Role.VIEWER));
        assertThrows(IllegalArgumentException.class, () -> platform.createLocalPersona(admin, "x", null, Actor.Role.VIEWER));
        assertThrows(IllegalArgumentException.class, () -> platform.createLocalPersona(admin, "x", " ", Actor.Role.VIEWER));
        assertThrows(IllegalArgumentException.class, () -> platform.createLocalPersona(admin, "x", "x".repeat(81), Actor.Role.VIEWER));
        assertThrows(IllegalArgumentException.class, () -> platform.createLocalPersona(admin, "x", "X", null));
        assertThrows(IllegalArgumentException.class, () -> platform.personaHasEntityAccess(admin, -1, "viewer"));
        assertThrows(IllegalArgumentException.class, () -> platform.setPersonaEntityAccess(admin, -1, "viewer", true));
    }

    /**
     * Persona deactivation preserves memberships and history and invalidates role claims.
     */
    @Test
    void localPersonaActivationAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditBefore = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-ACTIVE", "Active entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-ACTIVE"))
                    .findFirst().orElseThrow().id();
            platform.createLocalPersona(admin, "staff", "Staff", Actor.Role.VIEWER);
            platform.createLocalPersona(admin, "operator", "Operator", Actor.Role.ADMIN);
            Actor staff = platform.localActor("staff");
            Actor operator = platform.localActor("operator");
            platform.setPersonaEntityAccess(admin, other, "staff", true);
            platform.sendNotification(admin, other, "staff", "Retained");
            int beforeStatus = platform.audit(admin).size();
            TransactionTemplate nested = new TransactionTemplate(transactions);
            nested.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NESTED);
            nested.executeWithoutResult(savepoint -> {
                platform.setLocalPersonaActive(admin, "staff", false);
                assertEquals(false, platform.localPersonas().stream().filter(p -> p.id().equals("staff"))
                        .findFirst().orElseThrow().active());
                assertEquals(beforeStatus + 1, platform.audit(admin).size());
                savepoint.setRollbackOnly();
            });
            assertEquals(beforeStatus, platform.audit(admin).size());
            assertEquals(staff, platform.localActor("staff"));
            platform.setLocalPersonaActive(admin, "staff", false);
            platform.setLocalPersonaActive(admin, "staff", false);
            assertEquals(beforeStatus + 1, platform.audit(admin).size());
            assertTrue(platform.personaHasEntityAccess(admin, other, "staff"));
            assertThrows(SecurityException.class, () -> platform.inbox(staff, other));
            assertThrows(IllegalArgumentException.class, () -> platform.localActor("staff"));
            assertThrows(IllegalArgumentException.class, () -> platform.sendNotification(admin, other, "staff", "Denied"));
            platform.setLocalPersonaActive(admin, "staff", true);
            assertEquals("Retained", platform.inbox(staff, other).getFirst().message());
            platform.setLocalPersonaActive(operator, "operator", false);
            assertThrows(SecurityException.class, () -> platform.audit(operator));
            platform.setLocalPersonaActive(admin, "operator", true);
            assertEquals(Actor.Role.ADMIN, platform.localActor("operator").role());
            assertThrows(IllegalArgumentException.class, () -> platform.setLocalPersonaActive(admin, "admin", false));
            assertThrows(IllegalArgumentException.class, () -> platform.setLocalPersonaActive(admin, "viewer", false));
            assertThrows(IllegalArgumentException.class, () -> platform.setLocalPersonaActive(admin, "missing", false));
            assertThrows(SecurityException.class, () -> platform.setLocalPersonaActive(viewer, "staff", false));
            status.setRollbackOnly();
        });
        assertEquals(auditBefore, platform.audit(admin).size());
    }

    /**
     * Role changes retain viewer grants, protect original personas and roll back atomically.
     */
    @Test
    void localPersonaRoleChangesAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditBefore = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-ROLE", "Role entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-ROLE"))
                    .findFirst().orElseThrow().id();
            platform.createLocalPersona(admin, "promoted", "Promoted", Actor.Role.VIEWER);
            platform.createLocalPersona(admin, "demoted", "Demoted", Actor.Role.ADMIN);
            platform.setPersonaEntityAccess(admin, other, "promoted", true);
            int beforePromotion = platform.audit(admin).size();
            TransactionTemplate nested = new TransactionTemplate(transactions);
            nested.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NESTED);
            nested.executeWithoutResult(savepoint -> {
                platform.setLocalPersonaRole(admin, "promoted", Actor.Role.ADMIN);
                assertEquals(Actor.Role.ADMIN, platform.localActor("promoted").role());
                assertEquals(beforePromotion + 1, platform.audit(admin).size());
                savepoint.setRollbackOnly();
            });
            assertEquals(Actor.Role.VIEWER, platform.localActor("promoted").role());
            assertEquals(beforePromotion, platform.audit(admin).size());
            platform.setLocalPersonaRole(admin, "promoted", Actor.Role.ADMIN);
            platform.setLocalPersonaRole(admin, "promoted", Actor.Role.ADMIN);
            assertEquals(beforePromotion + 1, platform.audit(admin).size());
            Actor promoted = platform.localActor("promoted");
            assertEquals(Actor.Role.ADMIN, promoted.role());
            assertTrue(platform.legalEntities(promoted).stream().anyMatch(e -> e.id() == other));
            platform.setLocalPersonaRole(admin, "promoted", Actor.Role.VIEWER);
            assertTrue(platform.personaHasEntityAccess(admin, other, "promoted"));
            assertTrue(platform.personaHasEntityAccess(admin, 1, "promoted"));
            platform.setLocalPersonaActive(admin, "demoted", false);
            platform.setLocalPersonaRole(admin, "demoted", Actor.Role.VIEWER);
            assertTrue(platform.personaHasEntityAccess(admin, 1, "demoted"));
            assertEquals(false, platform.personaHasEntityAccess(admin, other, "demoted"));
            platform.setLocalPersonaActive(admin, "demoted", true);
            assertEquals(Actor.Role.VIEWER, platform.localActor("demoted").role());
            assertThrows(SecurityException.class, () -> platform.audit(promoted));
            assertThrows(IllegalArgumentException.class, () -> platform.setLocalPersonaRole(admin, "admin", Actor.Role.VIEWER));
            assertThrows(IllegalArgumentException.class, () -> platform.setLocalPersonaRole(admin, "viewer", Actor.Role.ADMIN));
            assertThrows(IllegalArgumentException.class, () -> platform.setLocalPersonaRole(admin, "missing", Actor.Role.ADMIN));
            assertThrows(IllegalArgumentException.class, () -> platform.setLocalPersonaRole(admin, "demoted", null));
            assertThrows(SecurityException.class, () -> platform.setLocalPersonaRole(viewer, "demoted", Actor.Role.ADMIN));
            status.setRollbackOnly();
        });
        assertEquals(auditBefore, platform.audit(admin).size());
    }

    /**
     * Persona names are normalized, audited only on changes, and transactional.
     */
    @Test
    void localPersonaRenameAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditBefore = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLocalPersona(admin, "rename-user", "Original", Actor.Role.VIEWER);
            int beforeRename = platform.audit(admin).size();
            TransactionTemplate nested = new TransactionTemplate(transactions);
            nested.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NESTED);
            nested.executeWithoutResult(savepoint -> {
                platform.renameLocalPersona(admin, "rename-user", " Temporary ");
                assertEquals("Temporary", platform.localPersonas().stream().filter(p -> p.id().equals("rename-user"))
                        .findFirst().orElseThrow().displayName());
                assertEquals(beforeRename + 1, platform.audit(admin).size());
                savepoint.setRollbackOnly();
            });
            assertEquals(beforeRename, platform.audit(admin).size());
            assertEquals("Original", platform.localPersonas().stream().filter(p -> p.id().equals("rename-user"))
                    .findFirst().orElseThrow().displayName());
            platform.setLocalPersonaActive(admin, "rename-user", false);
            int beforeChange = platform.audit(admin).size();
            platform.renameLocalPersona(admin, "rename-user", " " + "x".repeat(80) + " ");
            platform.renameLocalPersona(admin, "rename-user", "x".repeat(80));
            assertEquals(beforeChange + 1, platform.audit(admin).size());
            assertTrue(platform.audit(admin).getFirst().description().contains("from Original to " + "x".repeat(80)));
            assertThrows(IllegalArgumentException.class, () -> platform.renameLocalPersona(admin, "missing", "Valid"));
            assertThrows(IllegalArgumentException.class, () -> platform.renameLocalPersona(admin, "rename-user", null));
            assertThrows(IllegalArgumentException.class, () -> platform.renameLocalPersona(admin, "rename-user", " "));
            assertThrows(IllegalArgumentException.class, () -> platform.renameLocalPersona(admin, "rename-user", "x".repeat(81)));
            assertThrows(SecurityException.class, () -> platform.renameLocalPersona(viewer, "rename-user", "Denied"));
            status.setRollbackOnly();
        });
        assertEquals(auditBefore, platform.audit(admin).size());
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
            platform.createLocalPersona(admin, "audit_admin", "Audit administrator", Actor.Role.ADMIN);
            Actor otherAdmin = new Actor("audit_admin", Actor.Role.ADMIN);
            platform.rename(otherAdmin, "Filtered one");
            platform.rename(admin, "Filtered different");
            platform.rename(otherAdmin, "Filtered two");
            platform.rename(otherAdmin, "Filtered three");
            int beforeSearch = platform.audit(admin).size();
            AuditPage actorFirst = platform.searchAudit(admin, "FILTERED", "AUDIT_", 0, 2);
            assertEquals(java.util.List.of("Organization renamed to Filtered three", "Organization renamed to Filtered two"),
                    actorFirst.entries().stream().map(e -> e.description()).toList());
            assertTrue(actorFirst.hasNext());
            var actorSecond = platform.searchAudit(admin, "filtered", "audit_", 1, 2);
            assertEquals("Organization renamed to Filtered one", actorSecond.entries().getFirst().description());
            assertEquals(false, actorSecond.hasNext());
            assertEquals(1, platform.searchAudit(admin, "filtered", "admin", 0, 100).entries().stream()
                    .filter(e -> e.actorId().equals("admin")).count());
            assertEquals(0, platform.searchAudit(admin, "filtered", "%", 0, 10).entries().size());
            assertEquals(beforeSearch, platform.audit(admin).size());
            platform.setLocalPersonaActive(admin, "audit_admin", false);
            assertEquals(3, platform.searchAudit(admin, "filtered", "audit_", 0, 10).entries().size());
            status.setRollbackOnly();
        });
        assertThrows(SecurityException.class, () -> platform.searchAudit(viewer, "", 0, 10));
        assertThrows(SecurityException.class, () -> platform.searchAudit(viewer, "", "admin", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, "", null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, "", "x".repeat(41), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, "x".repeat(101), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, "", -1, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, "", 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, "", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> platform.searchAudit(admin, "", 0, 101));
    }

    /** Existing audit events stay unchanged as platform commands append new events. */
    @Test
    void auditEntriesRemainUnchangedWhenCommandsAppend() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            platform.rename(admin, "Audit baseline");
            var baseline = platform.audit(admin).getFirst();
            platform.rename(admin, "Audit successor");
            platform.sendNotification(admin, 1, "viewer", "Local audit example");
            long notificationId = platform.inbox(viewer, 1).getFirst().id();
            platform.markNotificationRead(viewer, 1, notificationId);
            var history = platform.audit(admin);
            assertEquals(4, history.size());
            assertEquals(baseline, history.get(3));
            assertTrue(history.get(0).id() > history.get(1).id());
            assertTrue(history.get(1).id() > history.get(2).id());
            assertTrue(history.get(2).id() > baseline.id());
            assertEquals("admin", history.get(1).actorId());
            assertEquals("viewer", history.getFirst().actorId());
            platform.markNotificationRead(viewer, 1, notificationId);
            assertEquals(history, platform.audit(admin));
            assertThrows(SecurityException.class, () -> platform.audit(viewer));
            transaction.setRollbackOnly();
        });
        assertTrue(platform.searchAudit(admin, "Audit baseline", 0, 10).entries().isEmpty());
    }

    /**
     * Configuration snapshots remain entity-scoped, audited and transactional; comparison is read-only.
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
            var secondSnapshot = platform.configurationSnapshots(admin, other, 0, 1).entries().getFirst();
            assertEquals(2, secondSnapshot.activeLocations());
            assertTrue(platform.configurationSnapshots(admin, other, 0, 1).hasNext());
            assertEquals(snapshot, platform.configurationSnapshots(admin, other, 1, 1).entries().getFirst());
            assertEquals(false, platform.configurationSnapshots(admin, other, 1, 1).hasNext());
            assertTrue(platform.configurationSnapshots(admin, other, 1000, 100).entries().isEmpty());
            int auditBeforeComparison = platform.audit(admin).size();
            var comparison = platform.compareConfigurationSnapshots(admin, other, snapshot.id(), secondSnapshot.id());
            assertEquals(snapshot, comparison.olderSnapshot());
            assertEquals(secondSnapshot, comparison.newerSnapshot());
            assertEquals(0, comparison.openPeriodsDelta());
            assertEquals(1, comparison.activeLocationsDelta());
            assertEquals(-1, comparison.inactiveLocationsDelta());
            assertEquals(0, comparison.activeUnitsDelta());
            assertEquals(0, comparison.inactiveUnitsDelta());
            assertEquals(comparison,
                    platform.compareConfigurationSnapshots(admin, other, snapshot.id(), secondSnapshot.id()));
            var sameSnapshotComparison = platform.compareConfigurationSnapshots(admin, other,
                    snapshot.id(), snapshot.id());
            assertEquals(snapshot, sameSnapshotComparison.olderSnapshot());
            assertEquals(snapshot, sameSnapshotComparison.newerSnapshot());
            assertEquals(0, sameSnapshotComparison.openPeriodsDelta());
            assertEquals(0, sameSnapshotComparison.activeLocationsDelta());
            assertEquals(0, sameSnapshotComparison.inactiveLocationsDelta());
            assertEquals(0, sameSnapshotComparison.activeUnitsDelta());
            assertEquals(0, sameSnapshotComparison.inactiveUnitsDelta());
            assertEquals(2, platform.configurationSnapshots(admin, other, 0, 10).entries().size());
            assertEquals(auditBeforeComparison, platform.audit(admin).size());
            assertThrows(SecurityException.class,
                    () -> platform.compareConfigurationSnapshots(viewer, other, snapshot.id(), secondSnapshot.id()));
            assertThrows(IllegalArgumentException.class,
                    () -> platform.compareConfigurationSnapshots(admin, 1, snapshot.id(), secondSnapshot.id()));
            assertThrows(IllegalArgumentException.class,
                    () -> platform.compareConfigurationSnapshots(admin, other, snapshot.id(), Long.MAX_VALUE));
            assertThrows(IllegalArgumentException.class,
                    () -> platform.compareConfigurationSnapshots(admin, other, 0, secondSnapshot.id()));
            assertThrows(IllegalArgumentException.class,
                    () -> platform.compareConfigurationSnapshots(admin, -1, snapshot.id(), secondSnapshot.id()));
            assertEquals(auditBeforeComparison, platform.audit(admin).size());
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
     * Readiness retains both outcomes, independently scoped and rolled back with audit.
     */
    @Test
    void configurationReadinessOutcomesAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditBefore = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-READY", "Readiness entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-READY"))
                    .findFirst().orElseThrow().id();
            int beforeRun = platform.audit(admin).size();
            assertEquals(false, platform.runConfigurationReadiness(admin, other));
            var failure = platform.configurationReadinessHistory(admin, other, 0, 1).entries().getFirst();
            assertEquals(0, failure.openPeriods());
            assertEquals(0, failure.activeLocations());
            assertEquals(false, failure.passed());
            assertEquals("admin", failure.actorId());
            assertTrue(failure.completedAt() != null);
            assertEquals(beforeRun + 1, platform.audit(admin).size());
            assertTrue(platform.audit(admin).getFirst().description().contains("readiness FAILED"));
            platform.createFiscalPeriod(admin, other, "FY30", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
            assertEquals(false, platform.runConfigurationReadiness(admin, other));
            var periodsOnly = platform.configurationReadinessHistory(admin, other, 0, 1).entries().getFirst();
            assertEquals(1, periodsOnly.openPeriods());
            assertEquals(0, periodsOnly.activeLocations());
            platform.createLocation(admin, other, "SITE", "Site");
            assertTrue(platform.runConfigurationReadiness(admin, other));
            var first = platform.configurationReadinessHistory(admin, other, 0, 1);
            assertTrue(first.hasNext());
            assertTrue(first.entries().getFirst().passed());
            assertEquals(1, first.entries().getFirst().openPeriods());
            assertEquals(1, first.entries().getFirst().activeLocations());
            assertThrows(UnsupportedOperationException.class, () -> first.entries().clear());
            assertEquals(periodsOnly, platform.configurationReadinessHistory(admin, other, 1, 1).entries().getFirst());
            assertEquals(failure, platform.configurationReadinessHistory(admin, other, 2, 1).entries().getFirst());
            int auditAfterRuns = platform.audit(admin).size();
            var failedPage = platform.configurationReadinessHistory(admin, other, ReadinessStatus.FAILED, 0, 1);
            assertEquals(periodsOnly, failedPage.entries().getFirst());
            assertTrue(failedPage.hasNext());
            assertEquals(failure, platform.configurationReadinessHistory(admin, other, ReadinessStatus.FAILED, 1, 1).entries().getFirst());
            assertEquals(false, platform.configurationReadinessHistory(admin, other, ReadinessStatus.FAILED, 1, 1).hasNext());
            assertEquals(first.entries().getFirst(), platform.configurationReadinessHistory(admin, other, ReadinessStatus.PASSED, 0, 1).entries().getFirst());
            assertTrue(platform.configurationReadinessHistory(admin, 1, ReadinessStatus.FAILED, 0, 10).entries().isEmpty());
            assertEquals(auditAfterRuns, platform.audit(admin).size());
            assertEquals(false, platform.configurationReadinessHistory(admin, other, 2, 1).hasNext());
            assertTrue(platform.configurationReadinessHistory(admin, 1, 0, 10).entries().isEmpty());
            assertTrue(platform.configurationReadinessHistory(admin, other, 1000, 100).entries().isEmpty());
            int beforeRollback = platform.audit(admin).size();
            TransactionTemplate nested = new TransactionTemplate(transactions);
            nested.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NESTED);
            nested.executeWithoutResult(savepoint -> {
                assertTrue(platform.runConfigurationReadiness(admin, other));
                assertEquals(beforeRollback + 1, platform.audit(admin).size());
                savepoint.setRollbackOnly();
            });
            assertEquals(beforeRollback, platform.audit(admin).size());
            assertEquals(first.entries().getFirst(), platform.configurationReadinessHistory(admin, other, 0, 1).entries().getFirst());
            long period = platform.fiscalPeriods(admin, other).getFirst().id();
            platform.closeFiscalPeriod(admin, other, period);
            assertEquals(false, platform.runConfigurationReadiness(admin, other));
            var locationOnly = platform.configurationReadinessHistory(admin, other, 0, 1).entries().getFirst();
            assertEquals(0, locationOnly.openPeriods());
            assertEquals(1, locationOnly.activeLocations());
            status.setRollbackOnly();
        });
        assertEquals(auditBefore, platform.audit(admin).size());
        assertThrows(SecurityException.class, () -> platform.runConfigurationReadiness(viewer, 1));
        assertThrows(SecurityException.class, () -> platform.configurationReadinessHistory(viewer, 1, 0, 10));
        assertThrows(SecurityException.class, () -> platform.configurationReadinessHistory(viewer, 1, ReadinessStatus.FAILED, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.configurationReadinessHistory(admin, 1, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.configurationReadinessHistory(admin, 1, ReadinessStatus.PASSED, 1001, 1));
        assertThrows(IllegalArgumentException.class, () -> platform.runConfigurationReadiness(admin, -1));
        assertThrows(IllegalArgumentException.class, () -> platform.configurationReadinessHistory(admin, -1, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.configurationReadinessHistory(admin, 1, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.configurationReadinessHistory(admin, 1, 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.configurationReadinessHistory(admin, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> platform.configurationReadinessHistory(admin, 1, 0, 101));
    }

    /**
     * A failed readiness result for an existing entity rolls back with its audit.
     */
    @Test
    void failedReadinessRollsBackForExistingEntity() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        int auditBefore = platform.audit(admin).size();
        int historyBefore = jdbc.queryForObject(
                "SELECT COUNT(*) FROM configuration_readiness_job WHERE entity_id = 1", Integer.class);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            assertEquals(false, platform.runConfigurationReadiness(admin, 1));
            assertEquals(historyBefore + 1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM configuration_readiness_job WHERE entity_id = 1", Integer.class));
            assertEquals(auditBefore + 1, platform.audit(admin).size());
            status.setRollbackOnly();
        });
        assertEquals(historyBefore, jdbc.queryForObject(
                "SELECT COUNT(*) FROM configuration_readiness_job WHERE entity_id = 1", Integer.class));
        assertEquals(auditBefore, platform.audit(admin).size());
    }

    /**
     * Date lookup observes inclusive boundaries, status and entity access.
     */
    @Test
    void fiscalPeriodDateLookup() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        LocalDate first = LocalDate.of(2031, 1, 1);
        LocalDate last = LocalDate.of(2031, 1, 31);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-DATE", "Date entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-DATE"))
                    .findFirst().orElseThrow().id();
            platform.createFiscalPeriod(admin, other, "January", first, last);
            platform.createFiscalPeriod(admin, other, "February", last.plusDays(1), last.plusDays(28));
            assertTrue(platform.fiscalPeriodOn(viewer, other, first.minusDays(1)).isEmpty());
            assertEquals("January", platform.fiscalPeriodOn(viewer, other, first).orElseThrow().name());
            assertEquals("January", platform.fiscalPeriodOn(viewer, other, last).orElseThrow().name());
            assertEquals("February", platform.fiscalPeriodOn(viewer, other, last.plusDays(1)).orElseThrow().name());
            assertTrue(platform.fiscalPeriodOn(viewer, 1, first).isEmpty());
            long id = platform.fiscalPeriodOn(admin, other, first).orElseThrow().id();
            assertEquals(false, platform.fiscalPeriodOn(viewer, other, first).orElseThrow().closed());
            platform.closeFiscalPeriod(admin, other, id);
            assertTrue(platform.fiscalPeriodOn(viewer, other, first).orElseThrow().closed());
            platform.setViewerEntityAccess(admin, other, false);
            assertThrows(SecurityException.class, () -> platform.fiscalPeriodOn(viewer, other, first));
            status.setRollbackOnly();
        });
        assertThrows(IllegalArgumentException.class, () -> platform.fiscalPeriodOn(admin, 1, null));
        assertThrows(IllegalArgumentException.class, () -> platform.fiscalPeriodOn(admin, -1, first));
        assertThrows(SecurityException.class, () -> platform.fiscalPeriodOn(null, 1, first));
    }

    /**
     * The posting guard requires an existing transaction and an open inclusive period.
     */
    @Test
    void postingPeriodGuardRequiresOpenPeriodAndTransaction() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        LocalDate first = LocalDate.of(2032, 1, 1);
        LocalDate last = LocalDate.of(2032, 12, 31);
        assertThrows(org.springframework.transaction.IllegalTransactionStateException.class,
                () -> platform.requireOpenFiscalPeriodForPosting(admin, 1, first));
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-POST-GUARD", "Posting guard", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-POST-GUARD"))
                    .findFirst().orElseThrow().id();
            platform.createFiscalPeriod(admin, other, "FY32", first, last);
            long period = platform.requireOpenFiscalPeriodForPosting(admin, other, first).id();
            assertEquals(period, platform.requireOpenFiscalPeriodForPosting(admin, other, last).id());
            platform.closeFiscalPeriod(admin, other, period);
            assertThrows(IllegalArgumentException.class, () -> platform.requireOpenFiscalPeriodForPosting(admin, other, first));
            assertThrows(IllegalArgumentException.class, () -> platform.requireOpenFiscalPeriodForPosting(admin, other, first.minusDays(1)));
            assertThrows(IllegalArgumentException.class, () -> platform.requireOpenFiscalPeriodForPosting(admin, 1, first));
            assertThrows(IllegalArgumentException.class, () -> platform.requireOpenFiscalPeriodForPosting(admin, other, null));
            assertThrows(SecurityException.class, () -> platform.requireOpenFiscalPeriodForPosting(viewer, other, first));
            assertThrows(IllegalArgumentException.class, () -> platform.requireOpenFiscalPeriodForPosting(admin, -1, first));
            status.setRollbackOnly();
        });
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
     * Location assignments are scoped, paginated, idempotent and transactional.
     */
    @Test
    void attachmentLocationAssignmentAndRollback() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        int auditBefore = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createLegalEntity(admin, "KS-LINK", "Link entity", "EUR");
            long other = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-LINK"))
                    .findFirst().orElseThrow().id();
            platform.createLocation(admin, 1, "LOCAL", "Local");
            platform.createLocation(admin, other, "REMOTE", "Remote");
            platform.createLocation(admin, other, "SECOND", "Second");
            long local = platform.locations(admin, 1).getFirst().id();
            long remote = platform.locations(admin, other).stream().filter(l -> l.code().equals("REMOTE"))
                    .findFirst().orElseThrow().id();
            long second = platform.locations(admin, other).stream().filter(l -> l.code().equals("SECOND"))
                    .findFirst().orElseThrow().id();
            platform.setLocationActive(admin, other, remote, false);
            platform.addAttachment(admin, other, "first.txt", new byte[]{1});
            platform.addAttachment(admin, other, "second.txt", new byte[]{2});
            long first = platform.searchAttachments(admin, other, "first", 0, 10).entries().getFirst().id();
            long secondFile = platform.searchAttachments(admin, other, "second", 0, 10).entries().getFirst().id();
            assertEquals(null, platform.searchAttachments(viewer, other, "first", 0, 10).entries().getFirst().locationId());
            assertThrows(IllegalArgumentException.class, () -> platform.locationAttachments(viewer, other, local, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.locationAttachments(viewer, other, remote, -1, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.locationAttachments(viewer, other, remote, 1001, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.locationAttachments(viewer, other, remote, 0, 0));
            assertThrows(IllegalArgumentException.class, () -> platform.locationAttachments(viewer, other, remote, 0, 101));
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                    () -> jdbc.update("UPDATE local_attachment SET location_id = ? WHERE id = ?", local, first));
            int beforeAssignment = platform.audit(admin).size();
            platform.assignAttachmentLocation(admin, other, first, remote);
            platform.assignAttachmentLocation(admin, other, first, remote);
            assertEquals(beforeAssignment + 1, platform.audit(admin).size());
            assertTrue(platform.audit(admin).getFirst().description().contains("from unassigned to " + remote));
            platform.setAttachmentArchived(admin, other, first, true);
            platform.assignAttachmentLocation(admin, other, secondFile, remote);
            assertEquals(first, platform.searchAttachments(viewer, other, "FIRST", AttachmentStatus.ARCHIVED, 0, 1)
                    .entries().getFirst().id());
            assertTrue(platform.searchAttachments(viewer, other, "first", AttachmentStatus.AVAILABLE, 0, 1).entries().isEmpty());
            assertEquals(secondFile, platform.searchAttachments(viewer, other, "", AttachmentStatus.AVAILABLE, 0, 1)
                    .entries().getFirst().id());
            assertEquals(first, platform.locationAttachments(viewer, other, remote, AttachmentStatus.ARCHIVED, 0, 1)
                    .entries().getFirst().id());
            assertEquals(secondFile, platform.locationAttachments(viewer, other, remote, AttachmentStatus.AVAILABLE, 0, 1)
                    .entries().getFirst().id());
            assertTrue(!platform.locationAttachments(viewer, other, remote, AttachmentStatus.ARCHIVED, 0, 1).hasNext());
            assertTrue(platform.searchAttachments(viewer, 1, "", AttachmentStatus.ARCHIVED, 0, 10).entries().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> platform.searchAttachments(admin, other, "", null, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.locationAttachments(admin, other, remote, null, 0, 10));
            var firstPage = platform.locationAttachments(viewer, other, remote, 0, 1);
            assertTrue(firstPage.hasNext());
            assertEquals(secondFile, firstPage.entries().getFirst().id());
            var secondPage = platform.locationAttachments(viewer, other, remote, 1, 1);
            assertEquals(first, secondPage.entries().getFirst().id());
            assertTrue(secondPage.entries().getFirst().archived());
            assertEquals(false, secondPage.hasNext());
            assertThrows(UnsupportedOperationException.class, () -> firstPage.entries().clear());
            assertTrue(platform.locationAttachments(viewer, other, remote, 1000, 100).entries().isEmpty());
            platform.assignAttachmentLocation(admin, other, first, second);
            assertEquals(second, platform.searchAttachments(viewer, other, "first", 0, 10).entries().getFirst().locationId());
            TransactionTemplate nested = new TransactionTemplate(transactions);
            nested.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NESTED);
            int beforeRollback = platform.audit(admin).size();
            nested.executeWithoutResult(savepoint -> {
                platform.assignAttachmentLocation(admin, other, first, null);
                assertEquals(null, platform.searchAttachments(admin, other, "first", 0, 10).entries().getFirst().locationId());
                assertEquals(beforeRollback + 1, platform.audit(admin).size());
                savepoint.setRollbackOnly();
            });
            assertEquals(second, platform.searchAttachments(admin, other, "first", 0, 10).entries().getFirst().locationId());
            assertEquals(beforeRollback, platform.audit(admin).size());
            platform.assignAttachmentLocation(admin, other, first, null);
            assertTrue(platform.locationAttachments(viewer, other, second, 0, 10).entries().isEmpty());
            assertThrows(SecurityException.class, () -> platform.assignAttachmentLocation(viewer, other, first, remote));
            assertThrows(IllegalArgumentException.class, () -> platform.assignAttachmentLocation(admin, 1, first, local));
            assertThrows(IllegalArgumentException.class, () -> platform.assignAttachmentLocation(admin, other, first, local));
            assertThrows(IllegalArgumentException.class, () -> platform.assignAttachmentLocation(admin, other, first, -1L));
            platform.setViewerEntityAccess(admin, other, false);
            assertThrows(SecurityException.class, () -> platform.locationAttachments(viewer, other, remote, 0, 10));
            assertThrows(SecurityException.class, () -> platform.searchAttachments(viewer, other, "", AttachmentStatus.ARCHIVED, 0, 10));
            assertThrows(SecurityException.class, () -> platform.locationAttachments(viewer, other, remote, AttachmentStatus.ARCHIVED, 0, 10));
            status.setRollbackOnly();
        });
        assertEquals(auditBefore, platform.audit(admin).size());
    }

    /** Archive filtering is applied before pagination, without adding audit events. */
    @Test
    void attachmentStatusFilteringAndPaging() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        Actor viewer = new Actor("viewer", Actor.Role.VIEWER);
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            platform.createLegalEntity(admin, "KS-FILTER", "Filter entity", "EUR");
            long entity = platform.legalEntities(admin).stream().filter(e -> e.code().equals("KS-FILTER"))
                    .findFirst().orElseThrow().id();
            platform.createLocation(admin, entity, "FILTER", "Filter location");
            long location = platform.locations(admin, entity).getFirst().id();
            for (int i = 1; i <= 4; i++) {
                platform.addAttachment(admin, entity, "filter-" + i + ".txt", new byte[]{(byte) i});
                long id = platform.searchAttachments(admin, entity, "filter-" + i, 0, 10).entries().getFirst().id();
                platform.assignAttachmentLocation(admin, entity, id, location);
                if (i != 3) {
                    platform.setAttachmentArchived(admin, entity, id, true);
                }
            }
            int auditCount = platform.audit(admin).size();
            var first = platform.searchAttachments(viewer, entity, "filter", AttachmentStatus.ARCHIVED, 0, 2);
            assertEquals(java.util.List.of("filter-4.txt", "filter-2.txt"),
                    first.entries().stream().map(a -> a.filename()).toList());
            assertTrue(first.hasNext());
            var second = platform.searchAttachments(viewer, entity, "filter", AttachmentStatus.ARCHIVED, 1, 2);
            assertEquals(java.util.List.of("filter-1.txt"), second.entries().stream().map(a -> a.filename()).toList());
            assertTrue(!second.hasNext());
            assertEquals(first.entries(), platform.locationAttachments(viewer, entity, location, AttachmentStatus.ARCHIVED, 0, 2).entries());
            assertEquals(second.entries(), platform.locationAttachments(viewer, entity, location, AttachmentStatus.ARCHIVED, 1, 2).entries());
            assertEquals(java.util.List.of("filter-3.txt"), platform.locationAttachments(viewer, entity, location,
                    AttachmentStatus.AVAILABLE, 0, 2).entries().stream().map(a -> a.filename()).toList());
            assertEquals(first.entries(), platform.searchLocationAttachments(viewer, entity, location, "FILTER-",
                    AttachmentStatus.ARCHIVED, 0, 2).entries());
            assertEquals(second.entries(), platform.searchLocationAttachments(viewer, entity, location, "filter-",
                    AttachmentStatus.ARCHIVED, 1, 2).entries());
            assertTrue(platform.searchLocationAttachments(viewer, entity, location, "filter-3",
                    AttachmentStatus.ARCHIVED, 0, 10).entries().isEmpty());
            assertTrue(platform.searchLocationAttachments(viewer, entity, location, "%", AttachmentStatus.ALL, 0, 10).entries().isEmpty());
            assertTrue(platform.searchLocationAttachments(viewer, entity, location, "_", AttachmentStatus.ALL, 0, 10).entries().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocationAttachments(admin, entity, location, null, AttachmentStatus.ALL, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocationAttachments(admin, entity, location, "x".repeat(101), AttachmentStatus.ALL, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocationAttachments(admin, entity, location, "", null, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocationAttachments(admin, entity, -1, "", AttachmentStatus.ALL, 0, 10));
            assertThrows(IllegalArgumentException.class, () -> platform.searchLocationAttachments(admin, entity, location, "", AttachmentStatus.ALL, 1001, 10));
            assertEquals(auditCount, platform.audit(admin).size());
            platform.setViewerEntityAccess(admin, entity, false);
            assertThrows(SecurityException.class, () -> platform.searchLocationAttachments(viewer, entity, location, "", AttachmentStatus.ALL, 0, 10));
            transaction.setRollbackOnly();
        });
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
        assertThrows(IllegalArgumentException.class, () -> platform.sendNotification(admin, 1, "viewer@example.invalid", "x"));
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
            platform.markNotificationRead(viewer, 1, first.entries().getFirst().id());
            assertEquals("Search Omega", platform.searchNotifications(viewer, 1, "search",
                    NotificationReadStatus.READ, 0, 10).entries().getFirst().message());
            var unread = platform.searchNotifications(viewer, 1, "search", NotificationReadStatus.UNREAD, 0, 1);
            assertEquals("Search 100%_", unread.entries().getFirst().message());
            assertTrue(unread.hasNext());
            assertEquals("Search Alpha", platform.searchNotifications(viewer, 1, "search",
                    NotificationReadStatus.UNREAD, 1, 1).entries().getFirst().message());
            assertEquals(0, platform.searchNotifications(viewer, 1, "%_", NotificationReadStatus.READ, 0, 10).entries().size());
            assertEquals(0, platform.searchNotifications(admin, 1, "", NotificationReadStatus.READ, 0, 10).entries().size());
            assertEquals(0, platform.searchNotifications(viewer, other, "", NotificationReadStatus.READ, 0, 10).entries().size());
            assertThrows(UnsupportedOperationException.class, () -> first.entries().clear());
            status.setRollbackOnly();
        });
        assertThrows(SecurityException.class, () -> platform.searchNotifications(null, 1, "", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchNotifications(viewer, -1, "", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchNotifications(viewer, 1, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> platform.searchNotifications(viewer, 1, "", null, 0, 10));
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

    /** PL-013/014: the final legal reference is allocated once before the series is exhausted. */
    @Test
    void numberSeriesAllocatesFinalLegalValueBeforeExhaustion() {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        int auditBefore = platform.audit(admin).size();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createNumberSeries(admin, 1, "MAX-LIMIT", "MAX-");
            assertEquals(1, jdbc.update("UPDATE number_series SET next_value = ? WHERE entity_id = ? AND code = ?",
                    999_999_999L, 1, "MAX-LIMIT"));

            int beforeAllocation = platform.audit(admin).size();
            assertEquals("MAX-999999999", platform.allocateNumber(admin, 1, "MAX-LIMIT", "last-number"));
            assertEquals(1_000_000_000L, platform.numberSeries(admin, 1).stream()
                    .filter(series -> series.code().equals("MAX-LIMIT")).findFirst().orElseThrow().nextValue());
            int afterAllocation = platform.audit(admin).size();
            assertEquals(beforeAllocation + 1, afterAllocation);

            assertThrows(IllegalArgumentException.class,
                    () -> platform.allocateNumber(admin, 1, "MAX-LIMIT", "after-limit"));
            assertEquals("MAX-999999999", platform.allocateNumber(admin, 1, "MAX-LIMIT", "last-number"));
            assertEquals(afterAllocation, platform.audit(admin).size());
            status.setRollbackOnly();
        });

        assertTrue(platform.numberSeries(admin, 1).stream().noneMatch(series -> series.code().equals("MAX-LIMIT")));
        assertEquals(auditBefore, platform.audit(admin).size());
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
