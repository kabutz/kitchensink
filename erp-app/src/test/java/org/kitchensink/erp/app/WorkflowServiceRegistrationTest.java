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
import java.util.Set;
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
import org.kitchensink.erp.workflow.api.SupplierReturnPostingWorkflowService;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.kitchensink.erp.workflow.api.WorkflowFinishedOutputService;
import org.kitchensink.erp.workflow.api.WorkforcePostingWorkflowService;
import org.kitchensink.erp.workflow.api.OutputReportWorkflowService;
import org.kitchensink.erp.workflow.api.WipMaterialReturnWorkflowService;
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
    private static final String PROCUREMENT_LOCATION = "classpath:META-INF/kitchensink/procurement/db/migration";
    private static final String WORKFLOW_LOCATION = "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final Set<String> ACCOUNTING_SCRIPTS = Set.of(
            "V05001__accounting_general_ledger.sql",
            "V05002__accounting_account_mappings.sql",
            "V05003__accounting_posting_batches.sql",
            "V05004__payroll_and_reimbursement_account_roles.sql",
            "V05005__fixed_asset_account_roles.sql",
            "V05006__production_account_roles.sql",
            "V05007__accounting_cogs_mapping_history.sql");
    private static final Set<String> INVENTORY_SCRIPTS = Set.of(
            "V06001__inventory_stock_control.sql",
            "V06002__inventory_quality_hold.sql",
            "V06003__inventory_wip_disposition_state.sql",
            "V06004__inventory_wip_disposition_events.sql",
            "V06005__supplier_return_source_layers.sql");
    private static final Set<String> MANUFACTURING_SCRIPTS = Set.of(
            "V14001__manufacturing_bom_revisions.sql",
            "V14002__manufacturing_routings_and_work_centers.sql",
            "V14003__manufacturing_draft_work_orders.sql",
            "V14004__manufacturing_mrp_plans.sql",
            "V14005__manufacturing_work_order_production_runs.sql",
            "V14006__manufacturing_work_center_rates.sql",
            "V14007__manufacturing_work_order_operations.sql",
            "V14008__manufacturing_operation_confirmations.sql",
            "V14009__manufacturing_operation_reversals_and_completion.sql",
            "V14010__manufacturing_output_reports.sql",
            "V14011__manufacturing_output_report_entity_date_index.sql",
            "V14012__manufacturing_output_report_accepted_evidence.sql",
            "V14013__manufacturing_work_order_release_business_date.sql");
    private static final Set<String> PROCUREMENT_SCRIPTS = Set.of(
            "V07001__procurement_sourcing_and_orders.sql",
            "V07002__supplier_return_reversals.sql",
            "V07003__receipt_matching_price_snapshots.sql",
            "V07004__receipt_matching_base_quantities.sql",
            "V07005__supplier_return_financial_posted.sql");
    private static final String WORKFLOW_SCRIPT = "V23001__shipment_cost_posting.sql";
    private static final String FIXED_ASSET_SCRIPT = "V23005__fixed_asset_capitalization.sql";
    private static final String FIXED_ASSET_CHARGE_SCRIPT = "V23006__fixed_asset_charge.sql";
    private static final String WORKFLOW_WIP_SOURCE_SCRIPT = "V23010__production_wip_source_events.sql";
    private static final String WORKFLOW_PURCHASE_RECEIPT_SCRIPT = "V23011__purchase_receipt_posting_links.sql";
    private static final String WORKFLOW_SUPPLIER_RETURN_SCRIPT = "V23016__supplier_return_credit_posting.sql";
    private static final String WORKFLOW_FINISHED_OUTPUT_SCRIPT = "V23019__finished_output_receipt_posting.sql";
    private static final String WORKFLOW_OUTPUT_REPORT_SCRIPT = "V23020__workflow_output_report_links.sql";
    private static final String WORKFLOW_PRODUCTION_WIP_ACCOUNTING_SCRIPT =
            "V23021__production_wip_accounting_postings.sql";
    private static final String WORKFLOW_WIP_MATERIAL_RETURN_SCRIPT =
            "V23022__wip_material_return_events_and_postings.sql";
    private static final String WORKFLOW_PRODUCTION_GENEALOGY_SCRIPT =
            "V23023__production_genealogy_snapshots.sql";
    private static final String WORKFLOW_PRODUCTION_COMPLETION_SCRIPT = "V23024__workflow_production_completion.sql";
    private static final Set<String> WORKFLOW_SCRIPTS = Set.of(
            WORKFLOW_SCRIPT,
            "V23002__subscription_billing_result.sql",
            "V23003__service_appointment_relationship.sql",
            "V23004__project_expense_import.sql",
            FIXED_ASSET_SCRIPT,
            FIXED_ASSET_CHARGE_SCRIPT,
            "V23007__subscription_billing_batch_jobs.sql",
            "V23008__fixed_asset_depreciation_batch_jobs.sql",
            "V23009__checkout_consumption.sql",
            WORKFLOW_WIP_SOURCE_SCRIPT,
            WORKFLOW_PURCHASE_RECEIPT_SCRIPT,
            "V23012__checkout_settlement.sql",
            "V23013__subscription_billing_result_recorded_at.sql",
            "V23015__customer_return_disposition_posting.sql",
            WORKFLOW_SUPPLIER_RETURN_SCRIPT,
            "V23017__checkout_allocated_refund.sql",
            "V23018__workflow_wip_output_allocation_events.sql",
            WORKFLOW_FINISHED_OUTPUT_SCRIPT,
            WORKFLOW_OUTPUT_REPORT_SCRIPT,
            WORKFLOW_PRODUCTION_WIP_ACCOUNTING_SCRIPT,
            WORKFLOW_WIP_MATERIAL_RETURN_SCRIPT,
            WORKFLOW_PRODUCTION_GENEALOGY_SCRIPT,
            WORKFLOW_PRODUCTION_COMPLETION_SCRIPT);

    @TempDir
    Path temporary;

    @Autowired
    private ApplicationContext context;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Flyway appFlyway;

    /** Verifies composed production services, JPMS boundaries and cross-module migrations on fresh and upgraded DBs. */
    @Test
    void canonicalApplicationRegistersWorkflowAndItsMigration() throws Exception {
        FlywaySettings settings = canonicalSettings();
        assertTrue(settings.outOfOrder(), "Canonical Flyway out-of-order policy is not enabled");
        assertTrue(settings.validateOnMigrate(), "Canonical Flyway validation is not enabled");
        assertTrue(settings.locations().contains(PROCUREMENT_LOCATION), "Canonical Flyway locations omit Procurement");
        assertTrue(settings.locations().contains(WORKFLOW_LOCATION), "Canonical Flyway locations omit Workflow");

        assertNotNull(context.getBean(ShipmentPostingWorkflowService.class));
        assertNotNull(context.getBean(WorkforcePostingWorkflowService.class));
        assertNotNull(context.getBean(FixedAssetPostingWorkflowService.class));
        assertNotNull(context.getBean(ProductionRunWorkflowService.class));
        assertNotNull(context.getBean(PurchaseReceiptPostingWorkflowService.class));
        assertNotNull(context.getBean(SupplierReturnPostingWorkflowService.class));
        assertNotNull(context.getBean(WorkflowFinishedOutputService.class));
        assertNotNull(context.getBean(OutputReportWorkflowService.class));
        assertNotNull(context.getBean(WipMaterialReturnWorkflowService.class));
        assertNotNull(context.getBean(InventoryWipSourceVerifier.class));
        Module workflowModule = PurchaseReceiptPostingWorkflowService.class.getModule();
        assertTrue(workflowModule.isNamed());
        assertEquals("org.kitchensink.erp.workflow", workflowModule.getName());
        assertTrue(workflowModule.isExported("org.kitchensink.erp.workflow.api"));
        assertTrue(workflowModule.isOpen("org.kitchensink.erp.workflow.config", Autowired.class.getModule()));
        assertTrue(workflowModule.isOpen("org.kitchensink.erp.workflow.internal", Autowired.class.getModule()));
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
        assertFalse(InventoryService.class.getModule().canRead(workflowModule));
        assertTrue(workflowModule.canRead(Actor.class.getModule()));
        assertFalse(workflowModule.canRead(KitchenSinkApplication.class.getModule()));
        assertModuleMigrations(appFlyway, "05", ACCOUNTING_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(appFlyway, "06", INVENTORY_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(appFlyway, "07", PROCUREMENT_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(appFlyway, "14", MANUFACTURING_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(appFlyway, "23", WORKFLOW_SCRIPTS, MigrationState.SUCCESS);
        assertCrossModuleMigrationOrder(appFlyway);
        assertEquals(MigrationState.SUCCESS, workflowMigration(appFlyway).getState());
        assertEquals(MigrationState.SUCCESS, migration(appFlyway, WORKFLOW_WIP_SOURCE_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(appFlyway, WORKFLOW_PURCHASE_RECEIPT_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(appFlyway, WORKFLOW_SUPPLIER_RETURN_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(appFlyway, WORKFLOW_FINISHED_OUTPUT_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(appFlyway, WORKFLOW_OUTPUT_REPORT_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS,
                migration(appFlyway, WORKFLOW_PRODUCTION_WIP_ACCOUNTING_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(appFlyway, WORKFLOW_WIP_MATERIAL_RETURN_SCRIPT).getState());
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
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME IN "
                + "('WORKFLOW_SUPPLIER_RETURN_POSTING', 'WORKFLOW_SUPPLIER_RETURN_POSTING_ALLOCATION')",
                Integer.class));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME IN "
                + "('WORKFLOW_FINISHED_OUTPUT_POSTING', 'WORKFLOW_FINISHED_OUTPUT_POSTING_LINE')", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = 'WORKFLOW_OUTPUT_REPORT_LINK'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = 'WORKFLOW_WIP_ACCOUNTING_POSTING'", Integer.class));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME IN "
                + "('WORKFLOW_WIP_MATERIAL_RETURN_EVENT', 'WORKFLOW_WIP_MATERIAL_RETURN_POSTING')", Integer.class));

        Path freshDatabase = temporary.resolve("fresh/kitchensink");
        Files.createDirectories(freshDatabase.getParent());
        Flyway freshFlyway = flyway(freshDatabase, settings.locations(), settings);
        freshFlyway.migrate();
        assertModuleMigrations(freshFlyway, "05", ACCOUNTING_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(freshFlyway, "06", INVENTORY_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(freshFlyway, "07", PROCUREMENT_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(freshFlyway, "14", MANUFACTURING_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(freshFlyway, "23", WORKFLOW_SCRIPTS, MigrationState.SUCCESS);
        assertCrossModuleMigrationOrder(freshFlyway);
        assertEquals(MigrationState.SUCCESS, workflowMigration(freshFlyway).getState());
        assertEquals(MigrationState.SUCCESS, migration(freshFlyway, WORKFLOW_WIP_SOURCE_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(freshFlyway, WORKFLOW_PURCHASE_RECEIPT_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(freshFlyway, WORKFLOW_SUPPLIER_RETURN_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(freshFlyway, WORKFLOW_FINISHED_OUTPUT_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(freshFlyway, WORKFLOW_OUTPUT_REPORT_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS,
                migration(freshFlyway, WORKFLOW_PRODUCTION_WIP_ACCOUNTING_SCRIPT).getState());
        assertEquals(MigrationState.SUCCESS, migration(freshFlyway, WORKFLOW_WIP_MATERIAL_RETURN_SCRIPT).getState());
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
        assertModuleMigrations(baselineFlyway, "06", INVENTORY_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(baselineFlyway, "07", PROCUREMENT_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(baselineFlyway, "05", ACCOUNTING_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(baselineFlyway, "14", MANUFACTURING_SCRIPTS, MigrationState.SUCCESS);
        assertTrue(moduleMigrations(baselineFlyway, "23").isEmpty(),
                "The Workflow-free upgrade baseline must not contain Workflow migrations");
        Map<String, Integer> baselineChecksums = checksums(baselineFlyway);

        Flyway upgradedFlyway = flyway(baselineDatabase, settings.locations(), settings);
        upgradedFlyway.migrate();
        upgradedFlyway.validate();
        assertModuleMigrations(upgradedFlyway, "05", ACCOUNTING_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(upgradedFlyway, "06", INVENTORY_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(upgradedFlyway, "07", PROCUREMENT_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(upgradedFlyway, "14", MANUFACTURING_SCRIPTS, MigrationState.SUCCESS);
        assertModuleMigrations(upgradedFlyway, "23", WORKFLOW_SCRIPTS, MigrationState.OUT_OF_ORDER);
        assertCrossModuleMigrationOrder(upgradedFlyway);
        assertEquals(MigrationState.OUT_OF_ORDER, workflowMigration(upgradedFlyway).getState());
        assertEquals(MigrationState.OUT_OF_ORDER, migration(upgradedFlyway, WORKFLOW_WIP_SOURCE_SCRIPT).getState());
        assertEquals(MigrationState.OUT_OF_ORDER,
                migration(upgradedFlyway, WORKFLOW_PURCHASE_RECEIPT_SCRIPT).getState());
        assertEquals(MigrationState.OUT_OF_ORDER,
                migration(upgradedFlyway, WORKFLOW_SUPPLIER_RETURN_SCRIPT).getState());
        assertEquals(MigrationState.OUT_OF_ORDER,
                migration(upgradedFlyway, WORKFLOW_FINISHED_OUTPUT_SCRIPT).getState());
        assertEquals(MigrationState.OUT_OF_ORDER,
                migration(upgradedFlyway, WORKFLOW_OUTPUT_REPORT_SCRIPT).getState());
        assertEquals(MigrationState.OUT_OF_ORDER,
                migration(upgradedFlyway, WORKFLOW_PRODUCTION_WIP_ACCOUNTING_SCRIPT).getState());
        assertEquals(MigrationState.OUT_OF_ORDER,
                migration(upgradedFlyway, WORKFLOW_WIP_MATERIAL_RETURN_SCRIPT).getState());
        assertEquals(MigrationState.OUT_OF_ORDER, migration(upgradedFlyway, FIXED_ASSET_SCRIPT).getState());
        assertEquals(MigrationState.OUT_OF_ORDER, migration(upgradedFlyway, FIXED_ASSET_CHARGE_SCRIPT).getState());
        Map<String, Integer> upgradedChecksums = checksums(upgradedFlyway);
        baselineChecksums.forEach((script, checksum) -> assertEquals(checksum, upgradedChecksums.get(script), script));
        assertEquals(moduleChecksums(freshFlyway, "07"), moduleChecksums(upgradedFlyway, "07"),
                "Procurement migration checksums changed on upgrade");
        assertEquals(moduleChecksums(freshFlyway, "23"), moduleChecksums(upgradedFlyway, "23"),
                "Workflow migration checksums differ between fresh and upgraded databases");
        assertEquals(moduleSchema(freshDatabase, "PROCUREMENT_"), moduleSchema(baselineDatabase, "PROCUREMENT_"),
                "Procurement schema differs between fresh and upgraded databases");
        assertEquals(moduleSchema(freshDatabase, "WORKFLOW_"), moduleSchema(baselineDatabase, "WORKFLOW_"),
                "Workflow schema differs between fresh and upgraded databases");

        Flyway restartedFlyway = flyway(baselineDatabase, settings.locations(), settings);
        restartedFlyway.validate();
        assertEquals(WORKFLOW_SCRIPT, workflowMigration(restartedFlyway).getScript());
        assertEquals(WORKFLOW_WIP_SOURCE_SCRIPT, migration(restartedFlyway, WORKFLOW_WIP_SOURCE_SCRIPT).getScript());
        assertEquals(WORKFLOW_PURCHASE_RECEIPT_SCRIPT,
                migration(restartedFlyway, WORKFLOW_PURCHASE_RECEIPT_SCRIPT).getScript());
        assertEquals(WORKFLOW_SUPPLIER_RETURN_SCRIPT,
                migration(restartedFlyway, WORKFLOW_SUPPLIER_RETURN_SCRIPT).getScript());
        assertEquals(WORKFLOW_FINISHED_OUTPUT_SCRIPT,
                migration(restartedFlyway, WORKFLOW_FINISHED_OUTPUT_SCRIPT).getScript());
        assertEquals(WORKFLOW_OUTPUT_REPORT_SCRIPT,
                migration(restartedFlyway, WORKFLOW_OUTPUT_REPORT_SCRIPT).getScript());
        assertEquals(WORKFLOW_PRODUCTION_WIP_ACCOUNTING_SCRIPT,
                migration(restartedFlyway, WORKFLOW_PRODUCTION_WIP_ACCOUNTING_SCRIPT).getScript());
        assertEquals(WORKFLOW_WIP_MATERIAL_RETURN_SCRIPT,
                migration(restartedFlyway, WORKFLOW_WIP_MATERIAL_RETURN_SCRIPT).getScript());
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
                .orElseThrow(() -> new IllegalStateException("Migration " + script + " was not applied"));
    }

    private static Map<String, MigrationInfo> moduleMigrations(Flyway flyway, String versionPrefix) {
        Map<String, MigrationInfo> migrations = new TreeMap<>();
        for (MigrationInfo migration : flyway.info().applied()) {
            if (migration.getScript() != null && migration.getScript().startsWith("V" + versionPrefix)) {
                migrations.put(migration.getScript(), migration);
            }
        }
        return migrations;
    }

    private static void assertModuleMigrations(Flyway flyway, String versionPrefix,
            Set<String> scripts, MigrationState expectedState) {
        Map<String, MigrationInfo> migrations = moduleMigrations(flyway, versionPrefix);
        assertEquals(scripts, migrations.keySet());
        migrations.forEach((script, migration) -> assertEquals(expectedState, migration.getState(), script));
    }

    private static void assertCrossModuleMigrationOrder(Flyway flyway) {
        List<String> scripts = List.of("V05007__accounting_cogs_mapping_history.sql",
                "V06005__supplier_return_source_layers.sql",
                "V14012__manufacturing_output_report_accepted_evidence.sql",
                "V14013__manufacturing_work_order_release_business_date.sql",
                WORKFLOW_PRODUCTION_WIP_ACCOUNTING_SCRIPT,
                WORKFLOW_WIP_MATERIAL_RETURN_SCRIPT,
                WORKFLOW_PRODUCTION_GENEALOGY_SCRIPT,
                WORKFLOW_PRODUCTION_COMPLETION_SCRIPT);
        int previousInstalledRank = 0;
        for (String script : scripts) {
            MigrationInfo migration = migration(flyway, script);
            assertTrue(migration.getInstalledRank() > previousInstalledRank,
                    "Cross-module migration order is invalid at " + script);
            previousInstalledRank = migration.getInstalledRank();
        }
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

    private static Map<String, Integer> moduleChecksums(Flyway flyway, String versionPrefix) {
        Map<String, Integer> checksums = new TreeMap<>();
        moduleMigrations(flyway, versionPrefix).forEach((script, migration) -> {
            if (migration.getChecksum() != null) {
                checksums.put(script, migration.getChecksum());
            }
        });
        return checksums;
    }

    private static List<String> moduleSchema(Path database, String modulePrefix) throws SQLException {
        List<String> statements = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(databaseUrl(database), "sa", "");
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SCRIPT NODATA")) {
            while (result.next()) {
                String ddl = result.getString(1).trim();
                if (!ddl.startsWith("--") && ddl.toUpperCase(Locale.ROOT).contains(modulePrefix)) {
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