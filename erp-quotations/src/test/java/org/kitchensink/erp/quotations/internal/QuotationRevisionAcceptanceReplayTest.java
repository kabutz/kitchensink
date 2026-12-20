// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.DiscountKind;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

/** Verifies revision comparison and acceptance replay across independently committed service calls. */
@SpringBootTest(classes = {QuotationTestApplication.class,
        QuotationRevisionAcceptanceReplayTest.FixedClockConfiguration.class},
        properties = {
        "spring.datasource.url=jdbc:h2:mem:quotation_revision_acceptance_replay",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.main.allow-bean-definition-overriding=true",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration"
}, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class QuotationRevisionAcceptanceReplayTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate TODAY = LocalDate.of(2025, 6, 15);

    @LocalServerPort private int port;
    @Autowired private QuotationService quotations;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private JdbcTemplate jdbc;

    /** QT-006/008: Compares adjacent snapshots and persists one exact acceptance despite replay. */
    @Test
    void revisionDiffAndAcceptanceReplayRemainStableAcrossTransactions() throws Exception {
        long customerId = crm.createAccount(ADMIN, 1, "QT-REPLAY-CUSTOMER", "Revision Replay Customer",
                AccountType.ORGANIZATION, null, "QT-REPLAY-CUSTOMER", null);
        catalog.createFamily(ADMIN, 1, "QT-REPLAY-FAMILY", "Revision replay products");
        catalog.createCategory(ADMIN, 1, "QT-REPLAY-CATEGORY", "Revision replay category", null);
        catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        long requiredSku = activeSku("QT-REPLAY-REQUIRED");
        long optionalSku = activeSku("QT-REPLAY-OPTIONAL");
        long priceBookId = pricing.createPriceBook(ADMIN, 1, "QT-REPLAY-BOOK", "Revision replay book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, requiredSku, new BigDecimal("25.00"), "STANDARD");
        pricing.setBookItem(ADMIN, 1, priceBookId, optionalSku, new BigDecimal("10.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);

        long quoteId = quotations.createQuote(ADMIN, 1, "QT-REPLAY-QUOTE", customerId, TODAY.plusDays(30),
                priceBookId, "DE", "BASE", List.of(
                        line("BASE", "Standard", requiredSku, "1", false),
                        line("BASE", "Standard", optionalSku, "1", true)));
        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
        assertEquals(2, quotations.reviseQuote(ADMIN, 1, quoteId, TODAY, priceBookId, "DE", "BASE",
                List.of(line("BASE", "Standard", requiredSku, "2", false),
                        line("BASE", "Standard", optionalSku, "1", true))));

        var previousLines = quotations.lines(ADMIN, 1, quoteId, 1);
        var currentLines = quotations.lines(ADMIN, 1, quoteId, 2);
        assertEquals(new BigDecimal("1.000000"), previousLines.getFirst().quantity());
        assertEquals(new BigDecimal("2.000000"), currentLines.getFirst().quantity());
        assertEquals(new BigDecimal("29.75"), previousLines.getFirst().grossAmount());
        assertEquals(new BigDecimal("59.50"), currentLines.getFirst().grossAmount());
        assertEquals(QuotationStatus.SUPERSEDED, quotations.revision(ADMIN, 1, quoteId, 1).status());

        String detail = detailPage(quoteId);
        int diffStart = detail.indexOf("Revision diff (previous snapshot vs current)");
        assertTrue(diffStart >= 0, detail);
        int diffEnd = detail.indexOf("</table>", diffStart);
        assertTrue(diffEnd > diffStart, detail);
        String diff = detail.substring(diffStart, diffEnd);
        assertTrue(diff.contains("1.000000 EA"), diff);
        assertTrue(diff.contains("2.000000 EA"), diff);
        assertTrue(diff.contains("29.75"), diff);
        assertTrue(diff.contains("59.50"), diff);
        assertTrue(diff.indexOf("1.000000 EA") < diff.indexOf("2.000000 EA"), diff);
        assertTrue(diff.indexOf("29.75") < diff.indexOf("59.50"), diff);

        platform.createLegalEntity(ADMIN, "QT-REPLAY-OTHER", "Other quotation entity", "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("QT-REPLAY-OTHER")).findFirst().orElseThrow().id();
        quotations.submitRevision(ADMIN, 1, quoteId, 2);
        quotations.approveRevision(ADMIN, 1, quoteId, 2, "");
        assertEquals(TODAY, quotations.revision(ADMIN, 1, quoteId, 2).validThrough());
        int historyBeforeRejectedAttempts = jdbc.queryForObject("SELECT COUNT(*) FROM quotation_history "
                + "WHERE entity_id = ? AND quote_id = ?", Integer.class, 1, quoteId);
        int auditBeforeAcceptance = platform.audit(ADMIN).size();
        assertThrows(EmptyResultDataAccessException.class, () -> quotations.acceptRevision(ADMIN, otherEntityId,
                quoteId, 2, "BASE", List.of(2)));
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptRevision(ADMIN, 1, quoteId, 1, "BASE", List.of(2)));
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptRevision(ADMIN, 1, quoteId, 2, "OTHER", List.of(2)));
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptRevision(ADMIN, 1, quoteId, 2, "BASE", List.of(3)));
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptRevision(ADMIN, 1, quoteId, 2, "BASE", List.of(2, 2)));
        assertThrows(SecurityException.class,
                () -> quotations.acceptRevision(VIEWER, 1, quoteId, 2, "BASE", List.of(2)));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM quotation_acceptance "
                + "WHERE entity_id = ? AND quote_id = ?", Integer.class, 1, quoteId));
        assertEquals(historyBeforeRejectedAttempts, jdbc.queryForObject("SELECT COUNT(*) FROM quotation_history "
                + "WHERE entity_id = ? AND quote_id = ?", Integer.class, 1, quoteId));
        assertEquals(auditBeforeAcceptance, platform.audit(ADMIN).size());
        quotations.acceptRevision(ADMIN, 1, quoteId, 2, "BASE", List.of(2));
        var accepted = quotations.acceptedLines(ADMIN, 1, quoteId);
        assertEquals(List.of(1, 2), accepted.stream().map(line -> line.lineNumber()).toList());
        assertEquals(new BigDecimal("71.40"), jdbc.queryForObject("SELECT accepted_total FROM quotation_acceptance "
                + "WHERE entity_id = ? AND quote_id = ?", BigDecimal.class, 1, quoteId));
        int historyCount = jdbc.queryForObject("SELECT COUNT(*) FROM quotation_history "
                + "WHERE entity_id = ? AND quote_id = ? AND status = 'ACCEPTED'", Integer.class, 1, quoteId);
        assertEquals(1, historyCount);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM quotation_acceptance "
                + "WHERE entity_id = ? AND quote_id = ?", Integer.class, 1, quoteId));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM quotation_acceptance_line "
                + "WHERE entity_id = ? AND quote_id = ?", Integer.class, 1, quoteId));
        int auditAfterAcceptance = platform.audit(ADMIN).size();
        assertEquals(auditBeforeAcceptance + 1, auditAfterAcceptance);

        quotations.acceptRevision(ADMIN, 1, quoteId, 2, "BASE", List.of(2));
        assertThrows(IllegalArgumentException.class,
                () -> quotations.acceptRevision(ADMIN, 1, quoteId, 2, "BASE", List.of()));
        assertEquals(historyCount, jdbc.queryForObject("SELECT COUNT(*) FROM quotation_history "
                + "WHERE entity_id = ? AND quote_id = ? AND status = 'ACCEPTED'", Integer.class, 1, quoteId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM quotation_acceptance "
                + "WHERE entity_id = ? AND quote_id = ?", Integer.class, 1, quoteId));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM quotation_acceptance_line "
                + "WHERE entity_id = ? AND quote_id = ?", Integer.class, 1, quoteId));
        assertEquals(auditAfterAcceptance, platform.audit(ADMIN).size());
        assertTrue(detailPage(quoteId).contains("Accepted snapshot"));
    }

    /** QT-003/006/008: later Pricing changes affect new revisions, never persisted or accepted snapshots. */
    @Test
    void pricingDriftIsCapturedOnlyByNewRevisionsAndNotAcceptance() {
        long customerId = crm.createAccount(ADMIN, 1, "QT-DRIFT-CUSTOMER", "Pricing Drift Customer",
                AccountType.ORGANIZATION, null, "QT-DRIFT-CUSTOMER", null);
        catalog.createFamily(ADMIN, 1, "QT-DRIFT-FAMILY", "Pricing drift products");
        catalog.createCategory(ADMIN, 1, "QT-DRIFT-CATEGORY", "Pricing drift category", null);
        catalog.createUnit(ADMIN, 1, "QT-DRIFT-EA", "Pricing drift each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, 1, "QT-DRIFT-SKU", "Pricing drift product",
                "QT-DRIFT-FAMILY", "QT-DRIFT-CATEGORY", "QT-DRIFT-EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long priceBookId = pricing.createPriceBook(ADMIN, 1, "QT-DRIFT-BOOK", "Pricing drift book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("100.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        var requestedLine = new QuotationLineRequest("BASE", "Standard", skuId, BigDecimal.ONE,
                "QT-DRIFT-EA", false, 14, new BigDecimal("30.00"));

        long quoteId = quotations.createQuote(ADMIN, 1, "QT-DRIFT-QUOTE", customerId, TODAY.plusDays(30),
                priceBookId, "DE", "BASE", List.of(requestedLine));
        var originalLine = quotations.lines(ADMIN, 1, quoteId, 1).getFirst();
        assertEquals(new BigDecimal("119.00"), quotations.revision(ADMIN, 1, quoteId, 1).requiredTotal());
        assertEquals(new BigDecimal("100.00"), originalLine.subtotal());
        assertEquals(new BigDecimal("0.00"), originalLine.discount());
        assertEquals(new BigDecimal("19.00"), originalLine.taxAmount());
        assertEquals(new BigDecimal("119.00"), originalLine.grossAmount());

        long promotionId = pricing.createPromotion(ADMIN, 1, "QT-DRIFT-PROMO", "Pricing drift promotion", skuId,
                DiscountKind.PERCENT, new BigDecimal("10.00"), 10, true, TODAY, TODAY.plusDays(30));
        pricing.changePromotionStatus(ADMIN, 1, promotionId, PricingStatus.ACTIVE);
        assertEquals(originalLine, quotations.lines(ADMIN, 1, quoteId, 1).getFirst());

        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
        assertEquals(2, quotations.reviseQuote(ADMIN, 1, quoteId, TODAY.plusDays(30), priceBookId,
                "DE", "BASE", List.of(requestedLine)));
        var promotionalLine = quotations.lines(ADMIN, 1, quoteId, 2).getFirst();
        assertEquals(QuotationStatus.SUPERSEDED, quotations.revision(ADMIN, 1, quoteId, 1).status());
        assertEquals(originalLine, quotations.lines(ADMIN, 1, quoteId, 1).getFirst());
        assertEquals(new BigDecimal("100.00"), promotionalLine.subtotal());
        assertEquals(new BigDecimal("10.00"), promotionalLine.discount());
        assertEquals(new BigDecimal("90.00"), promotionalLine.netAmount());
        assertEquals(new BigDecimal("17.10"), promotionalLine.taxAmount());
        assertEquals(new BigDecimal("107.10"), promotionalLine.grossAmount());
        assertEquals(new BigDecimal("107.10"), quotations.revision(ADMIN, 1, quoteId, 2).requiredTotal());

        quotations.submitRevision(ADMIN, 1, quoteId, 2);
        quotations.approveRevision(ADMIN, 1, quoteId, 2, "");
        quotations.acceptRevision(ADMIN, 1, quoteId, 2, "BASE", List.of());
        var acceptedLines = quotations.acceptedLines(ADMIN, 1, quoteId);
        assertEquals(new BigDecimal("90.0000"), acceptedLines.getFirst().unitPrice());
        assertEquals(new BigDecimal("107.10"), acceptedLines.getFirst().grossAmount());

        pricing.changePromotionStatus(ADMIN, 1, promotionId, PricingStatus.CLOSED);
        long currentQuoteId = quotations.createQuote(ADMIN, 1, "QT-DRIFT-CURRENT", customerId, TODAY.plusDays(30),
                priceBookId, "DE", "BASE", List.of(requestedLine));
        assertEquals(new BigDecimal("119.00"), quotations.revision(ADMIN, 1, currentQuoteId, 1).requiredTotal());
        assertEquals(originalLine, quotations.lines(ADMIN, 1, quoteId, 1).getFirst());
        assertEquals(promotionalLine, quotations.lines(ADMIN, 1, quoteId, 2).getFirst());
        assertEquals(acceptedLines, quotations.acceptedLines(ADMIN, 1, quoteId));
    }

    /** QT-012: Concurrent acceptance and cancellation serialize into exactly one terminal state. */
    @Test
    void acceptanceAndCancellationSerializeOnQuoteLock() throws Exception {
        catalog.createFamily(ADMIN, 1, "QT-CANCEL-RACE-FAMILY", "Cancellation race products");
        catalog.createCategory(ADMIN, 1, "QT-CANCEL-RACE-CATEGORY", "Cancellation race category", null);
        if (catalog.searchUnits(ADMIN, 1, "EA", 0, 10).entries().isEmpty()) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long customerId = crm.createAccount(ADMIN, 1, "QT-CANCEL-RACE-CUSTOMER", "Cancellation race customer",
                AccountType.ORGANIZATION, null, "QT-CANCEL-RACE-CUSTOMER", null);
        long skuId = catalog.createProduct(ADMIN, 1, "QT-CANCEL-RACE-SKU", "Cancellation race SKU",
                "QT-CANCEL-RACE-FAMILY", "QT-CANCEL-RACE-CATEGORY", "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long priceBookId = pricing.createPriceBook(ADMIN, 1, "QT-CANCEL-RACE-BOOK", "Cancellation race book",
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("25.00"), "STANDARD");
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        long quoteId = quotations.createQuote(ADMIN, 1, "QT-CANCEL-RACE-QUOTE", customerId, TODAY,
                priceBookId, "DE", "BASE", List.of(line("BASE", "Cancellation race", skuId, "1", false)));
        quotations.submitRevision(ADMIN, 1, quoteId, 1);
        quotations.approveRevision(ADMIN, 1, quoteId, 1, "");
        int historyBefore = quotations.history(ADMIN, 1, quoteId).size();
        int auditBefore = platform.audit(ADMIN).size();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var cancellation = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Cancellation race did not start");
                }
                try {
                    quotations.cancelQuote(ADMIN, 1, quoteId, "Concurrent withdrawal");
                    return true;
                } catch (IllegalArgumentException expected) {
                    return false;
                }
            });
            var acceptance = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Acceptance race did not start");
                }
                try {
                    quotations.acceptRevision(ADMIN, 1, quoteId, 1, "BASE", List.of());
                    return true;
                } catch (IllegalArgumentException expected) {
                    return false;
                }
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            boolean cancellationSucceeded = cancellation.get(10, TimeUnit.SECONDS);
            boolean acceptanceSucceeded = acceptance.get(10, TimeUnit.SECONDS);
            assertTrue(cancellationSucceeded ^ acceptanceSucceeded);
        }

        QuotationStatus terminalStatus = quotations.quote(ADMIN, 1, quoteId).status();
        assertTrue(terminalStatus == QuotationStatus.ACCEPTED || terminalStatus == QuotationStatus.CANCELLED);
        assertEquals(1, quotations.history(ADMIN, 1, quoteId).size() - historyBefore);
        assertEquals(auditBefore + 1, platform.audit(ADMIN).size());
        assertEquals(terminalStatus == QuotationStatus.ACCEPTED ? 1 : 0,
                jdbc.queryForObject("SELECT COUNT(*) FROM quotation_acceptance "
                        + "WHERE entity_id = 1 AND quote_id = ?", Integer.class, quoteId));
        assertEquals(terminalStatus == QuotationStatus.CANCELLED ? 1 : 0,
                jdbc.queryForObject("SELECT COUNT(*) FROM quotation_cancellation "
                        + "WHERE entity_id = 1 AND quote_id = ?", Integer.class, quoteId));
    }

    /**
     * Creates and activates one same-entity SKU for quote revision fixtures.
     * @param code normalized SKU reference
     * @return active SKU identifier
     */
    private long activeSku(String code) {
        long sku = catalog.createProduct(ADMIN, 1, code, code, "QT-REPLAY-FAMILY", "QT-REPLAY-CATEGORY", "EA",
                TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, sku, CatalogLifecycle.ACTIVE);
        return sku;
    }

    /**
     * Creates one quote line with a stable unit cost and lead estimate.
     *
     * @param alternative alternative code
     * @param name alternative display name
     * @param skuId same-entity active SKU
     * @param quantity positive decimal quantity
     * @param optional whether acceptance must explicitly select the line
     * @return line request for the quote
     */
    private static QuotationLineRequest line(String alternative, String name, long skuId,
                                             String quantity, boolean optional) {
        return new QuotationLineRequest(alternative, name, skuId, new BigDecimal(quantity), "EA",
                optional, 14, new BigDecimal("5.00"));
    }

    /**
     * Reads the persisted quote detail page as the default read-only persona.
     *
     * @param quoteId quote whose current and previous snapshots are rendered
     * @return rendered HTML detail page
     * @throws IOException if the local HTTP response cannot be read
     */
    private String detailPage(long quoteId) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) URI.create(
                "http://127.0.0.1:" + port + "/quotations/" + quoteId).toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        try {
            int status = connection.getResponseCode();
            assertEquals(200, status);
            try (var response = connection.getInputStream()) {
                return new String(response.readAllBytes(), StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }

    /** Supplies a fixed business date for the expiry-boundary acceptance case. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfiguration {
        /**
         * Provides the fixed quotation clock under its production bean name.
         *
         * @return UTC clock fixed at the valid-through boundary
         */
        @Bean
        @Primary
        public Clock quotationClock() {
            return Clock.fixed(Instant.parse("2025-06-15T12:00:00Z"), ZoneOffset.UTC);
        }
    }
}
