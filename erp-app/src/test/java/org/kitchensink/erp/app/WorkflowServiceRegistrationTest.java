// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWipSourceVerifier;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.workflow.api.FixedAssetPostingWorkflowService;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingWorkflowService;
import org.kitchensink.erp.workflow.api.ProductionRunWorkflowService;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.kitchensink.erp.workflow.api.WorkforcePostingWorkflowService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** Verifies Workflow auto-configuration, named-module boundaries and ordered Flyway registration. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:workflow_app_registration;DB_CLOSE_DELAY=-1",
        "spring.aop.proxy-target-class=false"
})
class WorkflowServiceRegistrationTest {
    private static final String WORKFLOW_LOCATION = "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final String WORKFLOW_SCRIPT = "V23001__shipment_cost_posting.sql";
    private static final String FIXED_ASSET_SCRIPT = "V23005__fixed_asset_capitalization.sql";
    private static final String FIXED_ASSET_CHARGE_SCRIPT = "V23006__fixed_asset_charge.sql";
    private static final String WORKFLOW_WIP_SOURCE_SCRIPT = "V23010__production_wip_source_events.sql";
    private static final String WORKFLOW_PURCHASE_RECEIPT_SCRIPT = "V23011__purchase_receipt_posting_links.sql";

    @TempDir
    Path temporary;

    @Autowired
    private ApplicationContext context;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Flyway appFlyway;

    /** The canonical app discovers Workflow and applies V23001 on fresh and populated file databases. */
    @Test
    void canonicalApplicationRegistersWorkflowAndItsMigration() throws Exception {
        FlywaySettings settings = canonicalSettings();
        assertTrue(settings.outOfOrder(), "Canonical Flyway out-of-order policy is not enabled");
        assertTrue(settings.validateOnMigrate(), "Canonical Flyway validation is not enabled");
        assertTrue(settings.locations().contains(WORKFLOW_LOCATION), "Canonical Flyway locations omit Workflow");

        assertNotNull(context.getBean(ShipmentPostingWorkflowService.class));
        assertNotNull(context.getBean(WorkforcePostingWorkflowService.class));
        assertNotNull(context.getBean(FixedAssetPostingWorkflowService.class));
        assertNotNull(context.getBean(ProductionRunWorkflowService.class));
        assertNotNull(context.getBean(PurchaseReceiptPostingWorkflowService.class));
        assertNotNull(context.getBean(InventoryWipSourceVerifier.class));
        Module workflowModule = ShipmentPostingWorkflowService.class.getModule();
        assertTrue(workflowModule.isNamed());
        assertEquals("org.kitchensink.erp.workflow", workflowModule.getName());
        assertTrue(workflowModule.canRead(PlatformService.class.getModule()));
        assertTrue(workflowModule.canRead(FulfillmentService.class.getModule()));
        assertTrue(workflowModule.canRead(AccountingService.class.getModule()));
        assertTrue(workflowModule.canRead(WorkforceService.class.getModule()));
        assertTrue(workflowModule.canRead(InventoryService.class.getModule()));
        assertTrue(workflowModule.canRead(CatalogService.class.getModule()));
        assertTrue(workflowModule.canRead(ProcurementService.class.getModule()));
        assertTrue(workflowModule.canRead(WorkOrderProductionService.class.getModule()));
        assertTrue(workflowModule.canRead(AssetService.class.getModule()));
        assertTrue(workflowModule.canRead(PayablesService.class.getModule()));
        assertFalse(AssetService.class.getModule().canRead(workflowModule));
        assertFalse(CatalogService.class.getModule().canRead(workflowModule));
        assertFalse(ProcurementService.class.getModule().canRead(workflowModule));
        assertTrue(workflowModule.canRead(Actor.class.getModule()));
        assertFalse(workflowModule.canRead(KitchenSinkApplication.class.getModule()));
        assertEquals(MigrationState.SUCCESS, workflowMigration(appFlyway).getState());
        assertEquals(MigrationState.SUCCESS, migration(appFlyway, WORKFLOW_WIP_SOURCE_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(appFlyway, WORKFLOW_PURCHASE_RECEIPT_SCRIPT).getState());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME IN "
                + "('WORKFLOW_SHIPMENT_COST_POSTING_RUN', 'WORKFLOW_SHIPMENT_COST_POSTING_LINE')", Integer.class));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME IN "
                + "('WORKFLOW_FA_LINE_CAPACITY', 'WORKFLOW_FA_CAPITALIZATION')", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = 'WORKFLOW_WIP_SOURCE_EVENT'", Integer.class));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME IN "
                + "('WORKFLOW_PURCHASE_RECEIPT_POSTING', 'WORKFLOW_PURCHASE_RECEIPT_POSTING_LINE')", Integer.class));

        Path freshDatabase = temporary.resolve("fresh/kitchensink");
        Files.createDirectories(freshDatabase.getParent());
        Flyway freshFlyway = flyway(freshDatabase, settings.locations(), settings);
        freshFlyway.migrate();
        assertEquals(MigrationState.SUCCESS, workflowMigration(freshFlyway).getState());
        assertEquals(MigrationState.SUCCESS, migration(freshFlyway, WORKFLOW_WIP_SOURCE_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(freshFlyway, WORKFLOW_PURCHASE_RECEIPT_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(freshFlyway, FIXED_ASSET_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(freshFlyway, FIXED_ASSET_CHARGE_SCRIPT).getState());

        Path baselineDatabase = temporary.resolve("v25001-baseline/kitchensink");
        Files.createDirectories(baselineDatabase.getParent());
        List<String> baselineLocations = settings.locations().stream()
                .filter(location -> !WORKFLOW_LOCATION.equals(location))
                .toList();
        Flyway baselineFlyway = flyway(baselineDatabase, baselineLocations, settings);
        baselineFlyway.migrate();
        assertTrue(Arrays.stream(baselineFlyway.info().applied())
                .anyMatch(migration -> migration.getVersion() != null
                        && migration.getVersion().getVersion().equals("25001")),
                "The populated upgrade baseline must include Demo Data V25001");
        Map<String, Integer> baselineChecksums = checksums(baselineFlyway);

        Flyway upgradedFlyway = flyway(baselineDatabase, settings.locations(), settings);
        upgradedFlyway.migrate();
        upgradedFlyway.validate();
        assertEquals(MigrationState.OUT_OF_ORDER, workflowMigration(upgradedFlyway).getState());
        assertEquals(MigrationState.OUT_OF_ORDER, migration(upgradedFlyway, WORKFLOW_WIP_SOURCE_SCRIPT).getState());
        assertEquals(MigrationState.OUT_OF_ORDER,
                migration(upgradedFlyway, WORKFLOW_PURCHASE_RECEIPT_SCRIPT).getState());
        assertEquals(MigrationState.OUT_OF_ORDER, migration(upgradedFlyway, FIXED_ASSET_SCRIPT).getState());
        assertEquals(MigrationState.OUT_OF_ORDER, migration(upgradedFlyway, FIXED_ASSET_CHARGE_SCRIPT).getState());
        Map<String, Integer> upgradedChecksums = checksums(upgradedFlyway);
        baselineChecksums.forEach((script, checksum) -> assertEquals(checksum, upgradedChecksums.get(script), script));
        assertEquals(workflowSchema(freshDatabase), workflowSchema(baselineDatabase));

        Flyway restartedFlyway = flyway(baselineDatabase, settings.locations(), settings);
        restartedFlyway.validate();
        assertEquals(WORKFLOW_SCRIPT, workflowMigration(restartedFlyway).getScript());
        assertEquals(WORKFLOW_WIP_SOURCE_SCRIPT, migration(restartedFlyway, WORKFLOW_WIP_SOURCE_SCRIPT).getScript());
        assertEquals(WORKFLOW_PURCHASE_RECEIPT_SCRIPT,
                migration(restartedFlyway, WORKFLOW_PURCHASE_RECEIPT_SCRIPT).getScript());
    }

    private static FlywaySettings canonicalSettings() throws Exception {
        Properties properties = new Properties();
        try (InputStream input = WorkflowServiceRegistrationTest.class.getResourceAsStream("/application.properties")) {
            if (input == null) {
                throw new IllegalStateException("Canonical application.properties is missing");
            }
            properties.load(input);
        }
        List<String> locations = Arrays.stream(properties.getProperty("spring.flyway.locations", "").split(","))
                .map(String::trim)
                .toList();
        return new FlywaySettings(locations,
                Boolean.parseBoolean(properties.getProperty("spring.flyway.out-of-order")),
                Boolean.parseBoolean(properties.getProperty("spring.flyway.validate-on-migrate")));
    }

    private static Flyway flyway(Path database, List<String> locations, FlywaySettings settings) {
        return Flyway.configure()
                .dataSource(databaseUrl(database), "sa", "")
                .locations(locations.toArray(String[]::new))
                .outOfOrder(settings.outOfOrder())
                .validateOnMigrate(settings.validateOnMigrate())
                .load();
    }

    private static MigrationInfo workflowMigration(Flyway flyway) {
        return migration(flyway, WORKFLOW_SCRIPT);
    }

    private static MigrationInfo migration(Flyway flyway, String script) {
        return Arrays.stream(flyway.info().applied())
                .filter(migration -> migration.getScript().equals(script))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Workflow " + script + " was not applied"));
    }

    private static Map<String, Integer> checksums(Flyway flyway) {
        Map<String, Integer> checksums = new TreeMap<>();
        for (MigrationInfo migration : flyway.info().applied()) {
            if (migration.getVersion() != null && migration.getChecksum() != null) {
                checksums.put(migration.getScript(), migration.getChecksum());
            }
        }
        return checksums;
    }

    private static List<String> workflowSchema(Path database) throws SQLException {
        List<String> statements = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(databaseUrl(database), "sa", "");
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SCRIPT NODATA")) {
            while (result.next()) {
                String ddl = result.getString(1).trim();
                if (!ddl.startsWith("--") && (ddl.toUpperCase(Locale.ROOT).contains("WORKFLOW_SHIPMENT_COST_")
                        || ddl.toUpperCase(Locale.ROOT).contains("WORKFLOW_FA_")
                        || ddl.toUpperCase(Locale.ROOT).contains("WORKFLOW_WIP_SOURCE_EVENT")
                        || ddl.toUpperCase(Locale.ROOT).contains("WORKFLOW_PURCHASE_RECEIPT_POSTING"))) {
                    statements.add(ddl.replaceAll("\\\"PUBLIC\\\"\\.\\\"CONSTRAINT_[A-F0-9_]+\\\"",
                            "\"PUBLIC\".\"GENERATED_CONSTRAINT\""));
                }
            }
        }
        return statements.stream().sorted().toList();
    }

    private static String databaseUrl(Path database) {
        return "jdbc:h2:file:" + database.toAbsolutePath().normalize();
    }

    private record FlywaySettings(List<String> locations, boolean outOfOrder, boolean validateOnMigrate) {
    }
}