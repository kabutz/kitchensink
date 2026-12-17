// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.internal;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.DiscountKind;
import org.kitchensink.erp.pricing.api.PricingBookItem;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingContractPrice;
import org.kitchensink.erp.pricing.api.PricingCoupon;
import org.kitchensink.erp.pricing.api.PricingFxRate;
import org.kitchensink.erp.pricing.api.PricingPriceBook;
import org.kitchensink.erp.pricing.api.PricingPromotion;
import org.kitchensink.erp.pricing.api.PricingQuoteLineRequest;
import org.kitchensink.erp.pricing.api.PricingQuoteRequest;
import org.kitchensink.erp.pricing.api.PricingQuoteResult;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingShippingRule;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.pricing.api.PricingStatusEvent;
import org.kitchensink.erp.pricing.api.PricingTaxCategory;
import org.kitchensink.erp.pricing.api.PricingTaxRule;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies licensed Pricing history and entity-owned quote records across a file-H2 no-op module upgrade. */
class PricingFileDatabaseUpgradeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2025, 6, 15);
    private static final String MIGRATION_LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration";

    @TempDir
    Path directory;

    /** A licensed V04001 file database has no pending migrations and preserves exact Pricing history and records. */
    @Test
    void licensedPricingBaselineSurvivesNoOpUpgradeAndRestart() throws Exception {
        Path database = directory.resolve("pricing-baseline");
        PersistedPricingState sourceState;
        List<MigrationHistory> sourceHistory;
        List<String> sourceSchema;
        try (ConfigurableApplicationContext source = open(database, "--spring.flyway.target=04001")) {
            sourceState = persistPricingState(source.getBean(PricingService.class), source.getBean(CrmService.class),
                    source.getBean(CatalogService.class), source.getBean(PlatformService.class),
                    source.getBean(JdbcTemplate.class));
            Flyway flyway = source.getBean(Flyway.class);
            sourceHistory = migrationHistory(flyway);
            sourceSchema = schema(database);
            assertEquals("V04001__pricing_books_tax_and_fx.sql", sourceHistory.getLast().script());
            assertTrue(sourceHistory.stream().allMatch(MigrationHistory::successful));
            assertEquals(0, flyway.info().pending().length);
        }

        Flyway currentUpgrade = Flyway.configure()
                .dataSource(databaseUrl(database), "sa", "")
                .locations(MIGRATION_LOCATIONS.split(","))
                .validateOnMigrate(true)
                .outOfOrder(false)
                .load();
        currentUpgrade.validate();
        assertEquals(0, currentUpgrade.info().pending().length,
                "Current Pricing migrations should be a no-op over the licensed V04001 baseline");
        currentUpgrade.migrate();
        currentUpgrade.validate();
        assertEquals(0, currentUpgrade.info().pending().length);
        assertEquals(sourceHistory, migrationHistory(currentUpgrade),
                "No-op upgrade changed Flyway rank, version, checksum or state");
        assertEquals(sourceSchema, schema(database), "No-op upgrade changed schema DDL");

        try (ConfigurableApplicationContext target = open(database)) {
            PricingService pricing = target.getBean(PricingService.class);
            PlatformService platform = target.getBean(PlatformService.class);
            JdbcTemplate jdbc = target.getBean(JdbcTemplate.class);
            Flyway flyway = target.getBean(Flyway.class);
            assertEquals(sourceHistory, migrationHistory(flyway));
            assertEquals(sourceSchema, schema(database));
            assertPersistedPricingState(pricing, platform, jdbc, sourceState);

            int auditBeforeRetry = platform.audit(ADMIN).size();
            List<PricingStatusEvent> bookHistory = pricing.priceBookHistory(VIEWER,
                    sourceState.entityId(), sourceState.priceBook().id());
            pricing.changePriceBookStatus(ADMIN, sourceState.entityId(), sourceState.priceBook().id(),
                    PricingStatus.ACTIVE);
            assertThrows(IllegalArgumentException.class, () -> pricing.createPriceBook(ADMIN,
                    sourceState.entityId(), "PRICING-PERSIST-BOOK", "Duplicate persisted book",
                    PricingChannel.B2C, "EUR", null, BigDecimal.ZERO));
            assertThrows(IllegalArgumentException.class, () -> pricing.setFxRate(ADMIN,
                    sourceState.entityId(), "USD", "GBP", DATE, new BigDecimal("0.79")));
            assertThrows(SecurityException.class, () -> pricing.setFxRate(VIEWER,
                    sourceState.entityId(), "USD", "EUR", DATE, BigDecimal.ONE));
            assertThrows(SecurityException.class, () -> pricing.priceBook(VIEWER,
                    sourceState.deniedEntityId(), sourceState.priceBook().id()));
            assertThrows(IllegalArgumentException.class, () -> pricing.priceBook(ADMIN,
                    sourceState.deniedEntityId(), sourceState.priceBook().id()));
            assertThrows(IllegalArgumentException.class, () -> pricing.contractPriceRecord(ADMIN,
                    sourceState.entityId(), Long.MAX_VALUE));
            assertEquals(sourceState.priceBook(), pricing.priceBook(VIEWER,
                    sourceState.entityId(), sourceState.bookId()));
            assertEquals(sourceState.fxRate(), pricing.searchFxRates(VIEWER,
                    sourceState.entityId(), "USD", "GBP", 0, 10).entries().getFirst());
            assertEquals(bookHistory, pricing.priceBookHistory(VIEWER,
                    sourceState.entityId(), sourceState.priceBook().id()));
            assertEquals(sourceState.quote(), simulate(pricing, sourceState));
            assertEquals(auditBeforeRetry, platform.audit(ADMIN).size());

            int auditBeforeRollback = platform.audit(ADMIN).size();
            AtomicLong rolledBackBookId = new AtomicLong();
            new TransactionTemplate(target.getBean(PlatformTransactionManager.class)).executeWithoutResult(status -> {
                long bookId = pricing.createPriceBook(ADMIN, sourceState.entityId(), "ROLLBACK-BOOK",
                        "Rolled back book", PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
                rolledBackBookId.set(bookId);
                pricing.setBookItem(ADMIN, sourceState.entityId(), bookId, sourceState.skuId(),
                        BigDecimal.ONE, "STANDARD");
                pricing.changePriceBookStatus(ADMIN, sourceState.entityId(), bookId, PricingStatus.ACTIVE);
                status.setRollbackOnly();
            });
            assertThrows(IllegalArgumentException.class, () -> pricing.priceBook(ADMIN,
                    sourceState.entityId(), rolledBackBookId.get()));
            assertTrue(pricing.searchPriceBooks(ADMIN, sourceState.entityId(), "ROLLBACK-BOOK",
                    null, null, 0, 10).entries().isEmpty());
            assertEquals(auditBeforeRollback, platform.audit(ADMIN).size());
        }
    }

    /**
     * Persists representative Pricing entities and captures their public API state from the source database.
     * @param pricing source Pricing service
     * @param crm source CRM service
     * @param catalog source Catalog service
     * @param platform source Platform service
     * @param jdbc source database JDBC access for the FX identity not exposed by its read DTO
     * @return source entity state to verify after reopening
     */
    private PersistedPricingState persistPricingState(PricingService pricing, CrmService crm,
                                                       CatalogService catalog, PlatformService platform,
                                                       JdbcTemplate jdbc) {
        String deniedEntityCode = "PRICING-PRIVATE";
        platform.createLegalEntity(ADMIN, deniedEntityCode, "Private pricing entity", "EUR");
        long deniedEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(deniedEntityCode))
                .findFirst()
                .orElseThrow()
                .id();
        platform.setViewerEntityAccess(ADMIN, deniedEntityId, false);

        long customerId = crm.createAccount(ADMIN, 1, "PRICING-PERSIST-CUSTOMER", "Persisted pricing customer",
                AccountType.ORGANIZATION, null, "PRICING-PERSIST-CUSTOMER-ID", null);
        catalog.createFamily(ADMIN, 1, "PRICING-PERSIST-FAMILY", "Persisted pricing family");
        catalog.createCategory(ADMIN, 1, "PRICING-PERSIST-CATEGORY", "Persisted pricing category", null);
        catalog.createUnit(ADMIN, 1, "PRICING-PERSIST-EA", "Persisted each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, 1, "PRICING-PERSIST-SKU", "Persisted pricing SKU",
                "PRICING-PERSIST-FAMILY", "PRICING-PERSIST-CATEGORY", "PRICING-PERSIST-EA",
                TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);

        long bookId = pricing.createPriceBook(ADMIN, 1, "PRICING-PERSIST-BOOK", "Persisted quote book",
                PricingChannel.B2C, "EUR", null, new BigDecimal("10.0000"));
        pricing.setBookItem(ADMIN, 1, bookId, skuId, new BigDecimal("100.0000"), "STANDARD");
        pricing.setVolumeTier(ADMIN, 1, bookId, skuId, new BigDecimal("5.000000"), new BigDecimal("80.0000"));
        pricing.changePriceBookStatus(ADMIN, 1, bookId, PricingStatus.ACTIVE);
        long promotionId = pricing.createPromotion(ADMIN, 1, "PRICING-PERSIST-PROMO", "Persisted promotion", null,
                DiscountKind.PERCENT, new BigDecimal("10.0000"), 50, true, DATE.minusDays(1), DATE.plusDays(1));
        pricing.changePromotionStatus(ADMIN, 1, promotionId, PricingStatus.ACTIVE);
        long couponId = pricing.createCoupon(ADMIN, 1, "PRICING-PERSIST-COUPON", "Persisted fixed coupon",
                DiscountKind.FIXED, new BigDecimal("5.0000"), DATE.minusDays(1), DATE.plusDays(1));
        pricing.changeCouponStatus(ADMIN, 1, couponId, PricingStatus.ACTIVE);
        long contractPriceId = pricing.createContractPrice(ADMIN, 1, customerId, skuId,
                new BigDecimal("70.0000"), DATE.minusDays(1), DATE.plusDays(1));
        long taxCategoryId = pricing.createTaxCategory(ADMIN, 1, "PRICING-PERSIST-TAX", "Persisted tax category");
        long taxRuleId = pricing.createTaxRule(ADMIN, 1, "PRICING-PERSIST-TAX", new BigDecimal("7.5000"),
                false, DATE.minusDays(1), DATE.plusDays(1));
        long fxRateId = pricing.setFxRate(ADMIN, 1, "USD", "GBP", DATE, new BigDecimal("0.78000000"));
        pricing.setShippingRule(ADMIN, 1, PricingChannel.WHOLESALE, "FR", "GBP",
                new BigDecimal("4.25"), new BigDecimal("0.001500"), new BigDecimal("150.00"),
                "PRICING-PERSIST-TAX");

        PricingQuoteResult quote = simulate(pricing, 1, bookId, skuId, "PRICING-PERSIST-COUPON");
        assertEquals(new BigDecimal("465.29"), quote.total());
        assertEquals(new BigDecimal("502.51"), quote.targetTotal());
        int auditCount = platform.audit(ADMIN).size();

        PricingPriceBook book = pricing.priceBook(VIEWER, 1, bookId);
        List<PricingBookItem> bookItems = pricing.bookItems(VIEWER, 1, bookId);
        List<PricingStatusEvent> bookHistory = pricing.priceBookHistory(VIEWER, 1, bookId);
        PricingPromotion promotion = pricing.searchPromotions(VIEWER, 1, "PRICING-PERSIST-PROMO",
                PricingStatus.ACTIVE, 0, 10).entries().getFirst();
        List<PricingStatusEvent> promotionHistory = pricing.promotionHistory(VIEWER, 1, promotionId);
        PricingCoupon coupon = pricing.searchCoupons(VIEWER, 1, "PRICING-PERSIST-COUPON",
                PricingStatus.ACTIVE, 0, 10).entries().getFirst();
        List<PricingStatusEvent> couponHistory = pricing.couponHistory(VIEWER, 1, couponId);
        PricingContractPrice contractPrice = pricing.contractPriceRecord(VIEWER, 1, contractPriceId);
        PricingTaxCategory taxCategory = pricing.taxCategories(VIEWER, 1).stream()
                .filter(category -> category.code().equals("PRICING-PERSIST-TAX"))
                .findFirst()
                .orElseThrow();
        PricingTaxRule taxRule = pricing.taxRule(VIEWER, 1, "PRICING-PERSIST-TAX", DATE);
        PricingFxRate fxRate = pricing.searchFxRates(VIEWER, 1, "USD", "GBP", 0, 10).entries().getFirst();
        Long persistedFxRateId = jdbc.queryForObject("SELECT id FROM pricing_fx_rate WHERE entity_id = ? "
                + "AND source_currency = ? AND target_currency = ? AND as_of = ?", Long.class,
                1L, "USD", "GBP", DATE);
        PricingShippingRule shippingRule = pricing.shippingRules(VIEWER, 1).stream()
                .filter(rule -> rule.channel() == PricingChannel.WHOLESALE
                        && rule.countryCode().equals("FR") && rule.currency().equals("GBP"))
                .findFirst()
                .orElseThrow();
        assertEquals(fxRateId, persistedFxRateId);
        return new PersistedPricingState(1, deniedEntityId, customerId, skuId, bookId, promotionId, couponId,
                contractPriceId, taxCategoryId, taxRuleId, fxRateId, book, bookItems, bookHistory,
                promotion, promotionHistory, coupon, couponHistory, contractPrice, taxCategory, taxRule,
                fxRate, shippingRule, quote, auditCount);
    }

    /**
     * Checks exact persisted Pricing identities, status histories, rates, shipping and quote amounts.
     * @param pricing target Pricing service
     * @param platform target Platform service
     * @param jdbc target database JDBC access
     * @param expected source database state
     */
    private void assertPersistedPricingState(PricingService pricing, PlatformService platform, JdbcTemplate jdbc,
                                             PersistedPricingState expected) {
        assertEquals(expected.priceBook(), pricing.priceBook(VIEWER, expected.entityId(), expected.bookId()));
        assertEquals(expected.bookId(), expected.priceBook().id());
        assertEquals(expected.bookItems(), pricing.bookItems(VIEWER, expected.entityId(), expected.bookId()));
        assertEquals(expected.skuId(), expected.bookItems().getFirst().skuId());
        assertEquals(new BigDecimal("10.0000"), expected.priceBook().markupPercent());
        assertEquals(PricingStatus.ACTIVE, expected.priceBook().status());
        assertEquals(new BigDecimal("100.0000"), expected.bookItems().getFirst().unitPrice());
        assertEquals(new BigDecimal("5.000000"), expected.bookItems().getFirst().tiers().getFirst()
                .minimumQuantity());
        assertEquals(new BigDecimal("80.0000"), expected.bookItems().getFirst().tiers().getFirst().unitPrice());
        assertEquals(expected.bookHistory(),
                pricing.priceBookHistory(VIEWER, expected.entityId(), expected.bookId()));
        assertEquals(List.of("DRAFT", "ACTIVE"), expected.bookHistory().stream()
                .map(PricingStatusEvent::toStatus).toList());
        assertEquals(expected.promotion(), pricing.searchPromotions(VIEWER, expected.entityId(),
                "PRICING-PERSIST-PROMO", PricingStatus.ACTIVE, 0, 10).entries().getFirst());
        assertEquals(expected.promotionId(), expected.promotion().id());
        assertEquals(expected.promotionHistory(),
                pricing.promotionHistory(VIEWER, expected.entityId(), expected.promotionId()));
        assertEquals(List.of("DRAFT", "ACTIVE"), expected.promotionHistory().stream()
                .map(PricingStatusEvent::toStatus).toList());
        assertEquals(expected.coupon(), pricing.searchCoupons(VIEWER, expected.entityId(),
                "PRICING-PERSIST-COUPON", PricingStatus.ACTIVE, 0, 10).entries().getFirst());
        assertEquals(expected.couponId(), expected.coupon().id());
        assertEquals(expected.couponHistory(),
                pricing.couponHistory(VIEWER, expected.entityId(), expected.couponId()));
        assertEquals(List.of("DRAFT", "ACTIVE"), expected.couponHistory().stream()
                .map(PricingStatusEvent::toStatus).toList());
        assertEquals(expected.contractPrice(),
                pricing.contractPriceRecord(VIEWER, expected.entityId(), expected.contractPriceId()));
        assertEquals(expected.contractPriceId(), expected.contractPrice().id());
        assertEquals(new BigDecimal("70.0000"), pricing.contractPrice(VIEWER, expected.entityId(),
                expected.customerId(), expected.skuId(), DATE));
        assertEquals(expected.taxCategory(), pricing.taxCategories(VIEWER, expected.entityId()).stream()
                .filter(category -> category.code().equals("PRICING-PERSIST-TAX")).findFirst().orElseThrow());
        assertEquals(expected.taxCategoryId(), expected.taxCategory().id());
        assertEquals(expected.taxRule(), pricing.taxRule(VIEWER, expected.entityId(), "PRICING-PERSIST-TAX", DATE));
        assertEquals(expected.taxRuleId(), expected.taxRule().id());
        assertEquals(expected.fxRate(), pricing.searchFxRates(VIEWER, expected.entityId(), "USD", "GBP", 0, 10)
                .entries().getFirst());
        assertEquals(expected.fxRateId(), jdbc.queryForObject("SELECT id FROM pricing_fx_rate WHERE entity_id = ? "
                + "AND source_currency = ? AND target_currency = ? AND as_of = ?", Long.class,
                expected.entityId(), "USD", "GBP", DATE));
        assertEquals(expected.shippingRule(), pricing.shippingRules(VIEWER, expected.entityId()).stream()
                .filter(rule -> rule.channel() == PricingChannel.WHOLESALE
                        && rule.countryCode().equals("FR") && rule.currency().equals("GBP"))
                .findFirst().orElseThrow());
        assertEquals(expected.quote(), simulate(pricing, expected));
        assertEquals(new BigDecimal("80.0000"), expected.quote().lines().getFirst().baseUnitPrice());
        assertEquals(new BigDecimal("88.00"), expected.quote().lines().getFirst().effectiveUnitPrice());
        assertEquals(new BigDecimal("391.00"), expected.quote().lines().getFirst().netAmount());
        assertEquals(new BigDecimal("74.29"), expected.quote().lines().getFirst().taxAmount());
        assertEquals(new BigDecimal("465.29"), expected.quote().total());
        assertEquals(new BigDecimal("502.51"), expected.quote().targetTotal());
        assertEquals(expected.auditCount(), platform.audit(ADMIN).size());
    }

    /** Replays the exact stored quote request after reopening the database. */
    private static PricingQuoteResult simulate(PricingService pricing, PersistedPricingState state) {
        return simulate(pricing, state.entityId(), state.bookId(), state.skuId(), "PRICING-PERSIST-COUPON");
    }

    /** Creates the deterministic five-unit, coupon and FX quote used by the persistence fixture. */
    private static PricingQuoteResult simulate(PricingService pricing, long entityId, long bookId,
                                               long skuId, String couponCode) {
        return pricing.simulate(VIEWER, entityId, new PricingQuoteRequest(bookId, null,
                List.of(new PricingQuoteLineRequest(skuId, new BigDecimal("5.000000"))),
                couponCode, "USD", "DE", DATE));
    }

    /**
     * Creates the real pricing-module context against this test's disposable file database.
     * @param database test-owned file database prefix
     * @param extraArguments additional Spring Boot settings such as the licensed Flyway target
     * @return running Pricing test application context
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
                "--logging.level.root=WARN"));
        arguments.addAll(Arrays.asList(extraArguments));
        return new SpringApplicationBuilder(PricingTestApplication.class)
                .web(WebApplicationType.NONE)
                .run(arguments.toArray(String[]::new));
    }

    /** Captures all applied versioned migrations, ranks, checksums and states in install order. */
    private static List<MigrationHistory> migrationHistory(Flyway flyway) {
        return Arrays.stream(flyway.info().applied())
                .filter(migration -> migration.getVersion() != null)
                .sorted(Comparator.comparing(MigrationInfo::getInstalledRank))
                .map(migration -> new MigrationHistory(migration.getInstalledRank(),
                        migration.getVersion().getVersion(), migration.getScript(), migration.getChecksum(),
                        migration.getState().name()))
                .toList();
    }

    /** Returns the H2 schema DDL without row data for source/target comparison. */
    /**
     * Captures schema DDL without row data for source/target comparison.
     * @param database test database file prefix
     * @return sorted H2 DDL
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
        return statements.stream().sorted().toList();
    }

    /** Builds a file-based H2 JDBC URL within the test-owned temporary directory. */
    /** @param database test database file prefix */
    private static String databaseUrl(Path database) {
        return "jdbc:h2:file:" + database.toAbsolutePath().normalize();
    }

    /** One applied versioned row from Flyway's schema history. */
    /** One applied versioned row from Flyway's schema history. */
    private record MigrationHistory(Integer installedRank, String version, String script,
                                    Integer checksum, String state) {
        /** Returns whether the migration was successfully applied. */
        private boolean successful() {
            return "SUCCESS".equals(state);
        }
    }

    /** Entity-scoped Pricing records captured through the public module APIs. */
    /** Entity-scoped Pricing records captured through the public module APIs. */
    private record PersistedPricingState(long entityId, long deniedEntityId,
                                         long customerId, long skuId, long bookId, long promotionId,
                                         long couponId, long contractPriceId, long taxCategoryId,
                                         long taxRuleId, long fxRateId, PricingPriceBook priceBook,
                                         List<PricingBookItem> bookItems, List<PricingStatusEvent> bookHistory,
                                         PricingPromotion promotion, List<PricingStatusEvent> promotionHistory,
                                         PricingCoupon coupon, List<PricingStatusEvent> couponHistory,
                                         PricingContractPrice contractPrice, PricingTaxCategory taxCategory,
                                         PricingTaxRule taxRule, PricingFxRate fxRate, PricingShippingRule shippingRule,
                                         PricingQuoteResult quote, int auditCount) {
    }
}
