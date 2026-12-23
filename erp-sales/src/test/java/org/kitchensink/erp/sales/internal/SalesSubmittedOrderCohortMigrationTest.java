// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Verifies legacy Sales origins, first-submission values and typed cancellation evidence are backfilled. */
class SalesSubmittedOrderCohortMigrationTest {
    private static final String[] MIGRATION_LOCATIONS = {
            "classpath:META-INF/kitchensink/db/migration",
            "classpath:META-INF/kitchensink/crm/db/migration",
            "classpath:META-INF/kitchensink/catalog/db/migration",
            "classpath:META-INF/kitchensink/pricing/db/migration",
            "classpath:META-INF/kitchensink/inventory/db/migration",
            "classpath:META-INF/kitchensink/procurement/db/migration",
            "classpath:META-INF/kitchensink/quotations/db/migration",
            "classpath:META-INF/kitchensink/sales/db/migration"
    };

    @TempDir Path directory;

    @Test
    void v09006BackfillsChannelFirstSubmissionLinesAndCancellationDeltas() {
        String databasePath = directory.resolve("sales-submitted-cohort-upgrade").toAbsolutePath().toString();
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:h2:file:" + databasePath,
                "sa", "");
        Flyway beforeUpgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("09005")).load();
        beforeUpgrade.migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        Instant submittedAt = Instant.parse("2030-06-15T10:00:00Z");
        long amendedAndCancelled = legacyOrder(jdbc, "LEGACY-DIRECT", "DIRECT", "PARTIALLY_CANCELLED",
                submittedAt, new BigDecimal("6"), new BigDecimal("60.00"), new BigDecimal("4"),
                new BigDecimal("2"));
        jdbc.update("INSERT INTO sales_order_amendment (entity_id, order_id, line_number, prior_quantity, "
                        + "new_quantity, prior_unit_price, new_unit_price, prior_net, new_net, prior_tax, new_tax, "
                        + "reason, changed_by, changed_at) VALUES (1, ?, 1, 2, 4, 10, 10, 20, 40, 0, 0, "
                        + "'Draft edit', 'admin', ?)",
                amendedAndCancelled, submittedAt.minusSeconds(1).atOffset(ZoneOffset.UTC));
        jdbc.update("INSERT INTO sales_order_amendment (entity_id, order_id, line_number, prior_quantity, "
                        + "new_quantity, prior_unit_price, new_unit_price, prior_net, new_net, prior_tax, new_tax, "
                        + "reason, changed_by, changed_at) VALUES (1, ?, 1, 4, 6, 10, 10, 40, 60, 0, 0, "
                        + "'Post-submit edit', 'admin', ?)",
                amendedAndCancelled, submittedAt.plusSeconds(1).atOffset(ZoneOffset.UTC));
        jdbc.update("INSERT INTO sales_order_history (entity_id, order_id, from_status, to_status, note, "
                        + "changed_by, changed_at) VALUES (1, ?, 'OPEN', 'PARTIALLY_CANCELLED', 'Cancelled balance', "
                        + "'admin', ?)", amendedAndCancelled, submittedAt.plusSeconds(2).atOffset(ZoneOffset.UTC));

        legacyOrder(jdbc, "LEGACY-QUOTE", "QUOTE", "ON_HOLD", submittedAt.plusSeconds(3),
                BigDecimal.ONE, new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO);
        legacyOrder(jdbc, "LEGACY-CHECKOUT", "CHECKOUT", "OPEN", submittedAt.plusSeconds(4),
                BigDecimal.ONE, new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO);
        legacyOrder(jdbc, "LEGACY-UNKNOWN", "DIRECT", "OPEN", submittedAt.plusSeconds(5),
                BigDecimal.ONE, new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO);
        long ambiguousCancellation = legacyOrder(jdbc, "LEGACY-AMBIGUOUS-CANCEL", "DIRECT",
                "PARTIALLY_CANCELLED", submittedAt.plusSeconds(6), new BigDecimal("2"),
                new BigDecimal("20.00"), BigDecimal.ZERO, BigDecimal.ONE);
        jdbc.update("INSERT INTO sales_order_history (entity_id, order_id, from_status, to_status, note, "
                        + "changed_by, changed_at) VALUES (1, ?, 'OPEN', 'OPEN', 'Ambiguous prior event', 'admin', ?)",
                ambiguousCancellation, submittedAt.plusSeconds(7).atOffset(ZoneOffset.UTC));
        jdbc.update("INSERT INTO sales_order_history (entity_id, order_id, from_status, to_status, note, "
                        + "changed_by, changed_at) VALUES (1, ?, 'OPEN', 'PARTIALLY_CANCELLED', 'Cancelled balance', "
                        + "'admin', ?)", ambiguousCancellation, submittedAt.plusSeconds(8).atOffset(ZoneOffset.UTC));
        jdbc.execute("ALTER TABLE sales_order DROP CONSTRAINT sales_order_source_ck");
        jdbc.update("UPDATE sales_order SET source_type = 'LEGACY' WHERE entity_id = 1 AND reference = ?",
                "LEGACY-UNKNOWN");

        int appliedBeforeUpgrade = beforeUpgrade.info().applied().length;
        Flyway upgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS)
                .target(MigrationVersion.fromVersion("09006")).load();
        assertEquals(1, upgrade.info().pending().length);
        upgrade.migrate();
        upgrade.validate();

        assertEquals(appliedBeforeUpgrade + 1, upgrade.info().applied().length);
        assertEquals("DIRECT", channelOrigin(jdbc, "LEGACY-DIRECT"));
        assertEquals("QUOTATION", channelOrigin(jdbc, "LEGACY-QUOTE"));
        assertEquals("STOREFRONT_CHECKOUT", channelOrigin(jdbc, "LEGACY-CHECKOUT"));
        assertEquals("UNCLASSIFIED", channelOrigin(jdbc, "LEGACY-UNKNOWN"));
        assertEquals(submittedAt, jdbc.queryForObject("SELECT first_submitted_at FROM sales_order "
                + "WHERE entity_id = 1 AND id = ?", java.sql.Timestamp.class, amendedAndCancelled).toInstant());
        assertEquals(new BigDecimal("4.000000"), jdbc.queryForObject("SELECT quantity FROM "
                + "sales_order_submission_line WHERE entity_id = 1 AND order_id = ? AND line_number = 1",
                BigDecimal.class, amendedAndCancelled));
        assertEquals(new BigDecimal("40.00"), jdbc.queryForObject("SELECT net_amount FROM "
                + "sales_order_submission_line WHERE entity_id = 1 AND order_id = ? AND line_number = 1",
                BigDecimal.class, amendedAndCancelled));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_cancellation_line "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, amendedAndCancelled));
        assertEquals(new BigDecimal("-20.00"), jdbc.queryForObject("SELECT net_amount_delta FROM "
                + "sales_order_cancellation_line WHERE entity_id = 1 AND order_id = ? AND line_number = 1",
                BigDecimal.class, amendedAndCancelled));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_cancellation_line "
                + "WHERE entity_id = 1 AND order_id = ?", Integer.class, ambiguousCancellation));

        Flyway laterUpgrade = Flyway.configure().dataSource(dataSource).locations(MIGRATION_LOCATIONS).load();
        assertEquals(1, laterUpgrade.info().pending().length);
        laterUpgrade.migrate();
        laterUpgrade.validate();
        assertEquals(appliedBeforeUpgrade + 2, laterUpgrade.info().applied().length);
    }

    private long legacyOrder(JdbcTemplate jdbc, String reference, String sourceType, String status,
                             Instant submittedAt, BigDecimal currentQuantity, BigDecimal currentNet,
                             BigDecimal shippedQuantity, BigDecimal cancelledQuantity) {
        Long quoteId = sourceType.equals("QUOTE") ? 101L : null;
        Integer quoteRevision = quoteId == null ? null : 1;
        Long conversionId = quoteId;
        jdbc.update("INSERT INTO sales_order (entity_id, reference, payload_hash, account_id, account_reference, "
                        + "account_name, status, currency, order_date, price_book_id, source_type, quotation_id, "
                        + "quotation_revision, quotation_conversion_id, credit_status, hold_reason, sales_rep_id, "
                        + "commission_rate, commission_estimate, created_by) "
                        + "VALUES (1, ?, ?, 1, 'LEGACY-CUSTOMER', 'Legacy customer', ?, 'EUR', ?, 1, ?, ?, ?, ?, "
                        + "'APPROVED', NULL, 'admin', 5, 0, 'admin')",
                reference, "0".repeat(64), status, LocalDate.of(2030, 6, 15), sourceType,
                quoteId, quoteRevision, conversionId);
        long orderId = jdbc.queryForObject("SELECT id FROM sales_order WHERE entity_id = 1 AND reference = ?",
                Long.class, reference);
        BigDecimal totalQuantity = currentQuantity;
        jdbc.update("INSERT INTO sales_order_line (entity_id, order_id, line_number, sku_id, sku_code, description, "
                        + "unit_code, original_quantity, ordered_quantity, shipped_quantity, cancelled_quantity, "
                        + "unit_price, subtotal, discount, net_amount, tax_amount, gross_amount, tax_category, "
                        + "tax_rate, tax_inclusive, price_source) VALUES (1, ?, 1, 777, 'LEGACY-SKU', 'Legacy line', "
                        + "'EA', ?, ?, ?, ?, 10, ?, 0, ?, 0, ?, 'STANDARD', 0, FALSE, 'PRICING')",
                orderId, totalQuantity, currentQuantity, shippedQuantity, cancelledQuantity,
                currentNet, currentNet, currentNet);
        jdbc.update("INSERT INTO sales_order_history (entity_id, order_id, from_status, to_status, note, "
                        + "changed_by, changed_at) VALUES (1, ?, NULL, 'DRAFT', 'Created', 'admin', ?)",
                orderId, submittedAt.minusSeconds(3600).atOffset(ZoneOffset.UTC));
        jdbc.update("INSERT INTO sales_order_history (entity_id, order_id, from_status, to_status, note, "
                        + "changed_by, changed_at) VALUES (1, ?, 'DRAFT', ?, 'Submitted', 'admin', ?)",
                orderId, status.equals("ON_HOLD") ? "ON_HOLD" : "OPEN",
                submittedAt.atOffset(ZoneOffset.UTC));
        return orderId;
    }

    private String channelOrigin(JdbcTemplate jdbc, String reference) {
        return jdbc.queryForObject("SELECT channel_origin FROM sales_order WHERE entity_id = 1 AND reference = ?",
                String.class, reference);
    }
}