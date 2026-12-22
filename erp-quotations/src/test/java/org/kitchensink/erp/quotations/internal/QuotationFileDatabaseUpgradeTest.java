// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.internal;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.quotations.api.Quotation;
import org.kitchensink.erp.quotations.api.QuotationAlternative;
import org.kitchensink.erp.quotations.api.QuotationConversion;
import org.kitchensink.erp.quotations.api.QuotationConversionLine;
import org.kitchensink.erp.quotations.api.QuotationConversionLineRequest;
import org.kitchensink.erp.quotations.api.QuotationHistory;
import org.kitchensink.erp.quotations.api.QuotationLine;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.api.QuotationRevision;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies licensed quotation state across an additive file-H2 migration, cancellation and restart. */
class QuotationFileDatabaseUpgradeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate TODAY = LocalDate.of(2025, 6, 15);
    private static final String MIGRATION_LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration";

    @TempDir
    Path directory;

    /** A licensed V08001 file database preserves quote state through V08002/V08003 migrations and restart. */
    @Test
    void licensedQuotationBaselineUpgradesWithCancellationTableAndRestart() throws Exception {
        Path database = directory.resolve("quotation-baseline");
        PersistedQuotationState sourceState;
        PersistedQuotationState persistedSourceState;
        List<MigrationHistory> sourceHistory;
        List<String> sourceSchema;
        List<MigrationHistory> upgradedHistory;
        List<String> upgradedSchema;
        long cancelledQuoteId;
        List<QuotationHistory> cancellationHistory;
        int cancellationAuditCount;
        try (ConfigurableApplicationContext source = open(database)) {
            persistedSourceState = persistQuotationState(source.getBean(QuotationService.class),
                    source.getBean(PlatformService.class), source.getBean(CrmService.class),
                    source.getBean(CatalogService.class), source.getBean(PricingService.class),
                    source.getBean(JdbcTemplate.class));
        }
        restoreV08001Baseline(database);
        sourceState = withoutBusinessDates(persistedSourceState);
        Flyway sourceBaseline = Flyway.configure()
                .dataSource(databaseUrl(database), "sa", "")
                .locations(MIGRATION_LOCATIONS.split(","))
                .validateOnMigrate(true)
                .outOfOrder(false)
                .load();
        sourceHistory = migrationHistory(sourceBaseline);
        sourceSchema = schema(database);
        assertEquals("V08001__quotation_revisions_and_acceptance.sql", sourceHistory.getLast().script());
        assertTrue(sourceHistory.stream().allMatch(MigrationHistory::successful));
        assertEquals(2, sourceBaseline.info().pending().length);
        assertEquals("V08002__quotation_cancellation.sql", sourceBaseline.info().pending()[0].getScript());
        assertEquals("V08003__quotation_loader_business_dates.sql", sourceBaseline.info().pending()[1].getScript());

        Flyway currentUpgrade = Flyway.configure()
                .dataSource(databaseUrl(database), "sa", "")
                .locations(MIGRATION_LOCATIONS.split(","))
                .validateOnMigrate(true)
                .outOfOrder(false)
                .load();
        assertEquals(2, currentUpgrade.info().pending().length,
                "V08002 and V08003 should be pending over the licensed V08001 baseline");
        assertEquals("V08002__quotation_cancellation.sql", currentUpgrade.info().pending()[0].getScript());
        assertEquals("V08003__quotation_loader_business_dates.sql", currentUpgrade.info().pending()[1].getScript());
        currentUpgrade.migrate();
        currentUpgrade.validate();
        assertEquals(0, currentUpgrade.info().pending().length);
        upgradedHistory = migrationHistory(currentUpgrade);
        upgradedSchema = schema(database);
        assertEquals(sourceHistory, upgradedHistory.subList(0, sourceHistory.size()),
                "Upgrade changed the licensed migration history");
        assertEquals("V08003__quotation_loader_business_dates.sql", upgradedHistory.getLast().script());
        List<String> normalizedUpgradeSchema = upgradedSchema.stream()
                .map(QuotationFileDatabaseUpgradeTest::withoutBusinessDateColumns).toList();
        List<String> missingSchema = sourceSchema.stream()
                .filter(statement -> !normalizedUpgradeSchema.contains(statement)).toList();
        assertTrue(missingSchema.isEmpty(), "Upgrade changed existing schema DDL: " + missingSchema);
        assertTrue(upgradedSchema.stream().anyMatch(statement -> statement.contains("QUOTATION_CANCELLATION")));
        assertTrue(upgradedSchema.stream().anyMatch(statement -> statement.contains("\"CREATED_ON\" DATE")));
        assertTrue(upgradedSchema.stream().anyMatch(statement -> statement.contains("\"BUSINESS_DATE\" DATE")));

        try (ConfigurableApplicationContext target = open(database)) {
            QuotationService quotations = target.getBean(QuotationService.class);
            PlatformService platform = target.getBean(PlatformService.class);
            JdbcTemplate jdbc = target.getBean(JdbcTemplate.class);
            Flyway flyway = target.getBean(Flyway.class);
            assertEquals(upgradedHistory, migrationHistory(flyway));
            assertEquals(upgradedSchema, schema(database));
            assertPersistedQuotationState(quotations, platform, jdbc, sourceState, sourceState.auditCount());
            assertNull(quotations.quote(ADMIN, 1, sourceState.quoteId()).createdOn());
            assertTrue(quotations.history(ADMIN, 1, sourceState.quoteId()).stream()
                    .allMatch(event -> event.businessDate() == null));

            int auditBeforeRetry = platform.audit(ADMIN).size();
            quotations.acceptRevision(ADMIN, 1, sourceState.quoteId(), 2, "BASE", List.of(2));
            assertEquals(sourceState.conversion(), quotations.recordConversion(ADMIN, 1,
                    sourceState.quoteId(), "QT-PERSIST-CONVERSION",
                    List.of(new QuotationConversionLineRequest(1, BigDecimal.ONE))));
            assertThrows(IllegalArgumentException.class, () -> quotations.acceptRevision(ADMIN, 1,
                    sourceState.quoteId(), 2, "BASE", List.of()));
            assertThrows(IllegalArgumentException.class, () -> quotations.recordConversion(ADMIN, 1,
                    sourceState.quoteId(), "QT-PERSIST-CONVERSION",
                    List.of(new QuotationConversionLineRequest(1, new BigDecimal("1.500000")))));
            assertThrows(IllegalArgumentException.class, () -> quotations.recordConversion(ADMIN, 1,
                    sourceState.quoteId(), "QT-PERSIST-OVER-CONVERSION",
                    List.of(new QuotationConversionLineRequest(1, new BigDecimal("1.500000")))));
            assertThrows(SecurityException.class,
                    () -> quotations.quote(VIEWER, sourceState.deniedEntityId(), sourceState.quoteId()));
            assertThrows(IllegalArgumentException.class,
                    () -> quotations.quote(ADMIN, sourceState.deniedEntityId(), sourceState.quoteId()));
            assertThrows(SecurityException.class, () -> quotations.acceptRevision(VIEWER, 1,
                    sourceState.quoteId(), 2, "BASE", List.of(2)));
            assertEquals(sourceState.history(), quotations.history(ADMIN, 1, sourceState.quoteId()));
            assertEquals(sourceState.conversions(), quotations.conversions(ADMIN, 1, sourceState.quoteId()));
            assertEquals(auditBeforeRetry, platform.audit(ADMIN).size());

            int auditBeforeRollback = platform.audit(ADMIN).size();
            AtomicLong rolledBackQuoteId = new AtomicLong();
            new TransactionTemplate(target.getBean(PlatformTransactionManager.class)).executeWithoutResult(status -> {
                long quoteId = quotations.createQuote(ADMIN, 1, "QT-PERSIST-ROLLBACK", sourceState.customerId(),
                        TODAY.plusDays(2), sourceState.priceBookId(), "DE", "BASE",
                        List.of(line("BASE", "Rollback quote", sourceState.requiredSkuId(), "1", false, "10")));
                rolledBackQuoteId.set(quoteId);
                status.setRollbackOnly();
            });
            assertThrows(IllegalArgumentException.class,
                    () -> quotations.quote(ADMIN, 1, rolledBackQuoteId.get()));
            assertEquals(1, quotations.searchQuotes(ADMIN, 1, "QT-PERSIST-QUOTE", null, 0, 10).total());
            assertEquals(auditBeforeRollback, platform.audit(ADMIN).size());

            cancelledQuoteId = quotations.createQuote(ADMIN, 1, "QT-PERSIST-CANCEL", sourceState.customerId(),
                    TODAY.plusDays(2), sourceState.priceBookId(), "DE", "BASE",
                    List.of(line("BASE", "Persistent cancellation", sourceState.requiredSkuId(), "1", false, "10")));
            int historyBeforeCancellation = quotations.history(ADMIN, 1, cancelledQuoteId).size();
            int auditBeforeCancellation = platform.audit(ADMIN).size();
            quotations.cancelQuote(ADMIN, 1, cancelledQuoteId, "Persisted customer withdrawal");
            cancellationHistory = quotations.history(ADMIN, 1, cancelledQuoteId);
            cancellationAuditCount = platform.audit(ADMIN).size();
            assertEquals(QuotationStatus.CANCELLED, quotations.quote(ADMIN, 1, cancelledQuoteId).status());
            assertEquals(historyBeforeCancellation + 1, cancellationHistory.size());
            assertEquals(auditBeforeCancellation + 1, cancellationAuditCount);
        }

        try (ConfigurableApplicationContext restarted = open(database)) {
            QuotationService quotations = restarted.getBean(QuotationService.class);
            PlatformService platform = restarted.getBean(PlatformService.class);
            JdbcTemplate jdbc = restarted.getBean(JdbcTemplate.class);
            Flyway flyway = restarted.getBean(Flyway.class);
            assertEquals(upgradedHistory, migrationHistory(flyway));
            assertPersistedQuotationState(quotations, platform, jdbc, sourceState, cancellationAuditCount);
            assertEquals(QuotationStatus.CANCELLED, quotations.quote(ADMIN, 1, cancelledQuoteId).status());
            assertEquals(QuotationStatus.CANCELLED,
                    quotations.revision(ADMIN, 1, cancelledQuoteId, 1).status());
            assertEquals(cancellationHistory, quotations.history(ADMIN, 1, cancelledQuoteId));
            assertEquals(TODAY, jdbc.queryForObject("SELECT cancelled_on FROM quotation_cancellation "
                    + "WHERE entity_id = 1 AND quote_id = ?", LocalDate.class, cancelledQuoteId));
            quotations.cancelQuote(ADMIN, 1, cancelledQuoteId, "Persisted customer withdrawal");
            assertEquals(cancellationHistory, quotations.history(ADMIN, 1, cancelledQuoteId));
            assertEquals(cancellationAuditCount, platform.audit(ADMIN).size());
        }
    }

    /**
     * Persists a revision, selected optional acceptance and partial conversion in the source file database.
     * @param quotations source Quotation service
     * @param platform source Platform service
     * @param crm source CRM service
     * @param catalog source Catalog service
     * @param pricing source Pricing service
     * @param jdbc source database access for the persisted acceptance amount
     * @return source state to verify after reopening
     */
    private PersistedQuotationState persistQuotationState(QuotationService quotations, PlatformService platform,
                                                          CrmService crm, CatalogService catalog,
                                                          PricingService pricing, JdbcTemplate jdbc) {
        platform.createLegalEntity(ADMIN, "QT-PERSIST-PRIVATE", "Private quotation entity", "EUR");
        long deniedEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("QT-PERSIST-PRIVATE"))
                .findFirst()
                .orElseThrow()
                .id();
        platform.setViewerEntityAccess(ADMIN, deniedEntityId, false);

        long customerId = crm.createAccount(ADMIN, 1, "QT-PERSIST-CUSTOMER", "Persistent quote customer",
                AccountType.ORGANIZATION, null, "QT-PERSIST-CUSTOMER-ID", null);
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        catalog.createFamily(ADMIN, 1, "QT-PERSIST-FAMILY", "Persistent quotation family");
        catalog.createCategory(ADMIN, 1, "QT-PERSIST-CATEGORY", "Persistent quotation category", null);
        catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        long requiredSkuId = activeSku(catalog, "QT-PERSIST-REQUIRED");
        long optionalSkuId = activeSku(catalog, "QT-PERSIST-OPTIONAL");
        long priceBookId = pricing.createPriceBook(ADMIN, 1, "QT-PERSIST-BOOK", "Persistent quotation book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, requiredSkuId, new BigDecimal("25.00"), "STANDARD");
        pricing.setBookItem(ADMIN, 1, priceBookId, optionalSkuId, new BigDecimal("10.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);

        long quoteId = quotations.createQuote(ADMIN, 1, "QT-PERSIST-QUOTE", customerId, TODAY.plusDays(30),
                priceBookId, "DE", "BASE", List.of(
                        line("BASE", "Standard", requiredSkuId, "1", false, "10"),
                        line("BASE", "Standard", optionalSkuId, "1", true, "5")));
        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
        assertEquals(2, quotations.reviseQuote(ADMIN, 1, quoteId, TODAY, priceBookId, "DE", "BASE",
                List.of(line("BASE", "Standard", requiredSkuId, "2", false, "10"),
                        line("BASE", "Standard", optionalSkuId, "1", true, "5"))));
        quotations.submitRevision(ADMIN, 1, quoteId, 2);
        quotations.approveRevision(ADMIN, 1, quoteId, 2, "");

        int historyBeforeAcceptedRetries = quotations.history(ADMIN, 1, quoteId).size();
        int auditBeforeAcceptedRetries = platform.audit(ADMIN).size();
        quotations.acceptRevision(ADMIN, 1, quoteId, 2, "BASE", List.of(2));
        quotations.acceptRevision(ADMIN, 1, quoteId, 2, "BASE", List.of(2));
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptRevision(ADMIN, 1, quoteId, 2, "BASE", List.of()));
        assertThrows(SecurityException.class,
                () -> quotations.acceptRevision(VIEWER, 1, quoteId, 2, "BASE", List.of(2)));
        assertEquals(historyBeforeAcceptedRetries + 1, quotations.history(ADMIN, 1, quoteId).size());
        assertEquals(auditBeforeAcceptedRetries + 1, platform.audit(ADMIN).size());

        int historyBeforeConversions = quotations.history(ADMIN, 1, quoteId).size();
        int auditBeforeConversions = platform.audit(ADMIN).size();
        QuotationConversion conversion = quotations.recordConversion(ADMIN, 1, quoteId,
                "QT-PERSIST-CONVERSION", List.of(new QuotationConversionLineRequest(1, BigDecimal.ONE)));
        assertEquals(conversion, quotations.recordConversion(ADMIN, 1, quoteId, "QT-PERSIST-CONVERSION",
                List.of(new QuotationConversionLineRequest(1, new BigDecimal("1.000000")))));
        assertThrows(IllegalArgumentException.class, () -> quotations.recordConversion(ADMIN, 1, quoteId,
                "QT-PERSIST-CONVERSION", List.of(new QuotationConversionLineRequest(1,
                        new BigDecimal("1.500000")))));
        assertThrows(IllegalArgumentException.class, () -> quotations.recordConversion(ADMIN, 1, quoteId,
                "QT-PERSIST-OVER-CONVERSION", List.of(new QuotationConversionLineRequest(1,
                        new BigDecimal("1.500000")))));
        assertEquals(historyBeforeConversions, quotations.history(ADMIN, 1, quoteId).size());
        assertEquals(auditBeforeConversions + 1, platform.audit(ADMIN).size());
        int auditAfterConversion = platform.audit(ADMIN).size();
        assertEquals(1, quotations.conversions(ADMIN, 1, quoteId).size());

        Quotation quote = quotations.quote(ADMIN, 1, quoteId);
        List<QuotationRevision> revisions = List.of(quotations.revision(ADMIN, 1, quoteId, 1),
                quotations.revision(ADMIN, 1, quoteId, 2));
        List<QuotationLine> firstRevisionLines = quotations.lines(ADMIN, 1, quoteId, 1);
        List<QuotationLine> secondRevisionLines = quotations.lines(ADMIN, 1, quoteId, 2);
        List<QuotationAlternative> firstAlternatives = quotations.alternatives(ADMIN, 1, quoteId, 1);
        List<QuotationAlternative> secondAlternatives = quotations.alternatives(ADMIN, 1, quoteId, 2);
        List<QuotationConversionLine> acceptedLines = quotations.acceptedLines(ADMIN, 1, quoteId);
        List<QuotationConversion> conversions = quotations.conversions(ADMIN, 1, quoteId);
        BigDecimal acceptedTotal = jdbc.queryForObject("SELECT accepted_total FROM quotation_acceptance "
                + "WHERE entity_id = ? AND quote_id = ?", BigDecimal.class, 1, quoteId);
        int auditCount = platform.audit(ADMIN).size();
        assertEquals(new BigDecimal("71.40"), acceptedTotal);
        assertEquals(new BigDecimal("59.50"), revisions.get(1).requiredTotal());
        assertEquals(auditAfterConversion, auditCount);
        return new PersistedQuotationState(1, deniedEntityId, customerId, requiredSkuId, optionalSkuId,
                priceBookId, quoteId, quote, revisions, firstRevisionLines, secondRevisionLines,
                firstAlternatives, secondAlternatives, quotations.history(ADMIN, 1, quoteId),
                acceptedLines, acceptedTotal, conversion, conversions, auditCount);
    }

    /**
     * Checks all saved quote, revision, accepted-line, conversion and lifecycle records after reopening.
     * @param quotations target Quotation service
     * @param platform target Platform service
     * @param jdbc target database access for the accepted amount
     * @param expected source database state
     */
    private void assertPersistedQuotationState(QuotationService quotations, PlatformService platform,
                                               JdbcTemplate jdbc, PersistedQuotationState expected,
                                               int expectedAuditCount) {
        assertEquals(expected.quote(), quotations.quote(VIEWER, expected.entityId(), expected.quoteId()));
        assertEquals(QuotationStatus.ACCEPTED, expected.quote().status());
        assertEquals(2, expected.quote().currentRevision());
        assertEquals(expected.revisions().get(0), quotations.revision(VIEWER, expected.entityId(),
                expected.quoteId(), 1));
        assertEquals(expected.revisions().get(1), quotations.revision(VIEWER, expected.entityId(),
                expected.quoteId(), 2));
        assertEquals(QuotationStatus.SUPERSEDED, expected.revisions().get(0).status());
        assertEquals(QuotationStatus.ACCEPTED, expected.revisions().get(1).status());
        assertEquals(expected.firstRevisionLines(), quotations.lines(VIEWER, expected.entityId(),
                expected.quoteId(), 1));
        assertEquals(expected.secondRevisionLines(), quotations.lines(VIEWER, expected.entityId(),
                expected.quoteId(), 2));
        assertEquals(expected.requiredSkuId(), expected.firstRevisionLines().getFirst().skuId());
        assertEquals(expected.optionalSkuId(), expected.secondRevisionLines().get(1).skuId());
        assertTrue(expected.secondRevisionLines().get(1).optional());
        assertEquals(new BigDecimal("29.75"), expected.firstRevisionLines().getFirst().grossAmount());
        assertEquals(new BigDecimal("59.50"), expected.secondRevisionLines().getFirst().grossAmount());
        assertEquals(expected.firstAlternatives(), quotations.alternatives(VIEWER, expected.entityId(),
                expected.quoteId(), 1));
        assertEquals(expected.secondAlternatives(), quotations.alternatives(VIEWER, expected.entityId(),
                expected.quoteId(), 2));
        assertEquals(new BigDecimal("29.75"), expected.firstAlternatives().getFirst().requiredTotal());
        assertEquals(new BigDecimal("59.50"), expected.secondAlternatives().getFirst().requiredTotal());
        assertEquals(expected.history(), quotations.history(VIEWER, expected.entityId(), expected.quoteId()));
        assertEquals(1, expected.history().stream().filter(event -> event.status() == QuotationStatus.ACCEPTED).count());
        assertEquals(1, expected.history().stream()
                .filter(event -> event.status() == QuotationStatus.SUPERSEDED).count());
        assertEquals(expected.acceptedLines(), quotations.acceptedLines(VIEWER, expected.entityId(),
                expected.quoteId()));
        assertEquals(List.of(1, 2), expected.acceptedLines().stream()
                .map(QuotationConversionLine::lineNumber).toList());
        assertEquals(new BigDecimal("59.50"), expected.acceptedLines().getFirst().grossAmount());
        assertEquals(new BigDecimal("11.90"), expected.acceptedLines().get(1).grossAmount());
        assertEquals(expected.acceptedTotal(), jdbc.queryForObject("SELECT accepted_total FROM quotation_acceptance "
                + "WHERE entity_id = ? AND quote_id = ?", BigDecimal.class,
                expected.entityId(), expected.quoteId()));
        assertEquals(new BigDecimal("71.40"), expected.acceptedTotal());
        assertEquals(expected.conversion(), quotations.conversion(VIEWER, expected.entityId(),
                expected.conversion().id()));
        assertEquals("ELIGIBLE", expected.conversion().status());
        assertEquals(new BigDecimal("1.000000"), expected.conversion().lines().getFirst().quantity());
        assertEquals(new BigDecimal("29.75"), expected.conversion().lines().getFirst().grossAmount());
        assertEquals(expected.conversions(), quotations.conversions(VIEWER, expected.entityId(), expected.quoteId()));
        assertEquals(1, expected.conversions().size());
        assertEquals(1, quotations.searchQuotes(VIEWER, expected.entityId(), "QT-PERSIST-QUOTE",
                null, 0, 10).total());
        assertEquals(expectedAuditCount, platform.audit(ADMIN).size());
    }

    /**
     * Creates and activates one same-entity SKU for the persistent quotation scenario.
     * @param catalog module-owned Catalog API
     * @param code unique SKU code
     * @return active SKU identifier
     */
    private long activeSku(CatalogService catalog, String code) {
        long skuId = catalog.createProduct(ADMIN, 1, code, code + " product", "QT-PERSIST-FAMILY",
                "QT-PERSIST-CATEGORY", "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    /**
     * Creates a stable quote line request with explicit unit cost and lead estimate.
     * @param alternative alternative code
     * @param name alternative name
     * @param skuId same-entity SKU identifier
     * @param quantity positive quantity text
     * @param optional whether acceptance must explicitly select the line
     * @param estimatedUnitCost line cost estimate text
     * @return quote line request
     */
    private static QuotationLineRequest line(String alternative, String name, long skuId, String quantity,
                                             boolean optional, String estimatedUnitCost) {
        return new QuotationLineRequest(alternative, name, skuId, new BigDecimal(quantity), "EA", optional,
                14, new BigDecimal(estimatedUnitCost));
    }

    /**
     * Starts the real quotation-module composition against this test's disposable file database.
     * @param database test-owned H2 database path
     * @param extraArguments additional Spring Boot settings such as the Flyway target
     * @return running quotation application context
     */
    private ConfigurableApplicationContext open(Path database, String... extraArguments) {
        List<String> arguments = new ArrayList<>(List.of(
                "--spring.datasource.url=" + databaseUrl(database),
                "--spring.datasource.username=sa",
                "--spring.datasource.password=",
                "--spring.flyway.locations=" + MIGRATION_LOCATIONS,
                "--spring.flyway.validate-on-migrate=true",
                "--spring.flyway.out-of-order=false",
                "--spring.aop.proxy-target-class=false",
                "--spring.main.allow-bean-definition-overriding=true",
                "--spring.main.banner-mode=off",
                "--logging.level.root=WARN"));
        arguments.addAll(Arrays.asList(extraArguments));
        return new SpringApplicationBuilder(QuotationTestApplication.class, FixedClockConfiguration.class)
                .web(WebApplicationType.NONE)
                .run(arguments.toArray(String[]::new));
    }

    /**
     * Captures the applied versioned migrations, checksums and Flyway states in installed order.
     * @param flyway configured Flyway instance
     * @return immutable applied migration history
     */
    private static List<MigrationHistory> migrationHistory(Flyway flyway) {
        return Arrays.stream(flyway.info().applied())
                .filter(migration -> migration.getVersion() != null)
                .sorted(Comparator.comparing(MigrationInfo::getInstalledRank))
                .map(migration -> new MigrationHistory(migration.getInstalledRank(),
                        migration.getVersion().getVersion(), migration.getScript(), migration.getChecksum(),
                        migration.getState().name()))
                .toList();
    }

    /**
     * Returns the H2 schema DDL without row data for source/target comparison.
     * @param database H2 database path
     * @return sorted schema DDL
     * @throws Exception if H2 cannot execute `SCRIPT NODATA`
     */
    private static List<String> schema(Path database) throws Exception {
        List<String> statements = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(databaseUrl(database), "sa", "");
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SCRIPT NODATA")) {
            while (result.next()) {
                statements.add(result.getString(1).trim());
            }
        }
        return statements.stream()
                .filter(statement -> !statement.startsWith("--"))
                .sorted()
                .toList();
    }

    private static String withoutBusinessDateColumns(String statement) {
        return statement.replaceAll(",\\s*\"CREATED_ON\" DATE", "")
                .replaceAll(",\\s*\"BUSINESS_DATE\" DATE", "");
    }

    /**
     * Builds a file-based H2 URL inside the test-owned temporary directory.
     * @param database H2 database path
     * @return file-based JDBC URL
     */
    private static String databaseUrl(Path database) {
        return "jdbc:h2:file:" + database.toAbsolutePath().normalize();
    }

    /** Restores the disposable current database to its licensed pre-cancellation V08001 baseline. */
    private static void restoreV08001Baseline(Path database) throws Exception {
        try (Connection connection = DriverManager.getConnection(databaseUrl(database), "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE quotation_cancellation");
            statement.execute("ALTER TABLE quotation_quote DROP COLUMN created_on");
            statement.execute("ALTER TABLE quotation_history DROP COLUMN business_date");
            int removed = statement.executeUpdate("DELETE FROM \"flyway_schema_history\" "
                    + "WHERE \"version\" IN ('08002', '08003')");
            if (removed != 2) {
                throw new IllegalStateException("Expected V08002 and V08003 history rows to remove");
            }
        }
    }

    /** Models the null business dates that an additive migration leaves on pre-existing records. */
    private static PersistedQuotationState withoutBusinessDates(PersistedQuotationState state) {
        Quotation quote = state.quote();
        Quotation legacyQuote = new Quotation(quote.id(), quote.entityId(), quote.reference(), quote.accountId(),
                quote.accountName(), quote.currentRevision(), quote.status(), quote.createdAt(), null);
        List<QuotationHistory> legacyHistory = state.history().stream()
                .map(event -> new QuotationHistory(event.revisionNumber(), event.status(), event.note(),
                        event.changedBy(), event.changedAt(), null))
                .toList();
        return new PersistedQuotationState(state.entityId(), state.deniedEntityId(), state.customerId(),
                state.requiredSkuId(), state.optionalSkuId(), state.priceBookId(), state.quoteId(), legacyQuote,
                state.revisions(), state.firstRevisionLines(), state.secondRevisionLines(), state.firstAlternatives(),
                state.secondAlternatives(), legacyHistory, state.acceptedLines(), state.acceptedTotal(),
                state.conversion(), state.conversions(), state.auditCount());
    }

    /** One applied versioned migration row from Flyway's schema history. */
    private record MigrationHistory(Integer installedRank, String version, String script,
                                    Integer checksum, String state) {
        /** Returns whether the migration was successfully applied. */
        private boolean successful() {
            return "SUCCESS".equals(state);
        }
    }

    /** Entity-scoped Quotation records captured through the public module APIs. */
    private record PersistedQuotationState(long entityId, long deniedEntityId, long customerId,
                                           long requiredSkuId, long optionalSkuId, long priceBookId, long quoteId,
                                           Quotation quote, List<QuotationRevision> revisions,
                                           List<QuotationLine> firstRevisionLines,
                                           List<QuotationLine> secondRevisionLines,
                                           List<QuotationAlternative> firstAlternatives,
                                           List<QuotationAlternative> secondAlternatives,
                                           List<QuotationHistory> history,
                                           List<QuotationConversionLine> acceptedLines,
                                           BigDecimal acceptedTotal, QuotationConversion conversion,
                                           List<QuotationConversion> conversions, int auditCount) {
    }

    /** Supplies a fixed business date to keep approval and acceptance boundaries deterministic. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfiguration {
        /** Provides the fixed quotation clock under its production bean name. */
        @Bean
        @Primary
        public Clock quotationClock() {
            return Clock.fixed(Instant.parse("2025-06-15T12:00:00Z"), ZoneOffset.UTC);
        }
    }
}