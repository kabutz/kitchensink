// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WarrantyCoverageCalculatorTest {
    private final WarrantyCoverageCalculator calculator = new WarrantyCoverageCalculator();
    private final InstalledAssetSnapshot asset = asset(10, 20, 30, "SN-100",
            "2026-01-01", "2026-12-31", Set.of("MISUSE"));

    @Test
    void treatsCoverageStartAndExpiryAsInclusive() {
        assertEquals(WarrantyCoverageStatus.COVERED,
                evaluate("2026-01-01", "NORMAL").status());
        assertEquals(WarrantyCoverageStatus.COVERED,
                evaluate("2026-12-31", "NORMAL").status());
        assertEquals(WarrantyCoverageStatus.EXPIRED,
                evaluate("2027-01-01", "NORMAL").status());
        assertEquals(WarrantyCoverageStatus.NOT_YET_ACTIVE,
                evaluate("2025-12-31", "NORMAL").status());
    }

    @Test
    void excludedIssueRemainsChargeableDuringActiveWarrantyDates() {
        WarrantyCoverageResult result = evaluate("2026-06-01", "misuse");

        assertEquals(WarrantyCoverageStatus.EXCLUDED, result.status());
        assertEquals(40, result.sourceSalesOrderId());
        assertEquals(50, result.sourceShipmentId());
        assertEquals("MISUSE", result.issueCode());
    }

    @Test
    void rejectsDifferentEntityCustomerSkuOrSerial() {
        assertThrows(IllegalArgumentException.class, () -> calculator.evaluate(asset,
                request(11, 20, 30, "SN-100", "2026-06-01", "NORMAL")));
        assertThrows(IllegalArgumentException.class, () -> calculator.evaluate(asset,
                request(10, 21, 30, "SN-100", "2026-06-01", "NORMAL")));
        assertThrows(IllegalArgumentException.class, () -> calculator.evaluate(asset,
                request(10, 20, 31, "SN-100", "2026-06-01", "NORMAL")));
        assertThrows(IllegalArgumentException.class, () -> calculator.evaluate(asset,
                request(10, 20, 30, "SN-101", "2026-06-01", "NORMAL")));
    }

    @Test
    void rejectsInvalidAssetTermsAndTicketIdentity() {
        assertThrows(IllegalArgumentException.class, () -> asset(10, 20, 30, "SN-1",
                "2026-12-31", "2026-01-01", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> asset(10, 20, 30, "SN-1",
                "2026-01-01", "2026-12-31", Set.of(" ")));
        assertThrows(IllegalArgumentException.class, () -> asset(0, 20, 30, "SN-1",
                "2026-01-01", "2026-12-31", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> asset(10, 0, 30, "SN-1",
                "2026-01-01", "2026-12-31", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> asset(10, 20, 0, "SN-1",
                "2026-01-01", "2026-12-31", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> asset(10, 20, 30, " ",
                "2026-01-01", "2026-12-31", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetSnapshot(10, 20, 30,
                "SN-1", 0, 50, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new InstalledAssetSnapshot(10, 20, 30,
                "SN-1", 40, 0, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), Set.of()));
        assertThrows(IllegalArgumentException.class,
                () -> request(0, 20, 30, "SN-1", "2026-06-01", "NORMAL"));
        assertThrows(IllegalArgumentException.class,
                () -> request(10, 0, 30, "SN-1", "2026-06-01", "NORMAL"));
        assertThrows(IllegalArgumentException.class,
                () -> request(10, 20, 0, "SN-1", "2026-06-01", "NORMAL"));
        assertThrows(IllegalArgumentException.class,
                () -> request(10, 20, 30, " ", "2026-06-01", "NORMAL"));
        assertThrows(IllegalArgumentException.class,
                () -> request(10, 20, 30, "SN-1", "2026-06-01", " "));
        assertThrows(IllegalArgumentException.class, () -> new WarrantyCoverageResult(WarrantyCoverageStatus.EXPIRED,
                0, 50, "SN-1", "NORMAL", LocalDate.parse("2027-01-01"),
                LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31")));
        assertThrows(IllegalArgumentException.class, () -> new WarrantyCoverageResult(WarrantyCoverageStatus.EXPIRED,
                40, 0, "SN-1", "NORMAL", LocalDate.parse("2027-01-01"),
                LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31")));
        assertThrows(IllegalArgumentException.class, () -> new WarrantyCoverageResult(WarrantyCoverageStatus.EXPIRED,
                40, 50, " ", "NORMAL", LocalDate.parse("2027-01-01"),
                LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31")));
        assertThrows(IllegalArgumentException.class, () -> new WarrantyCoverageResult(WarrantyCoverageStatus.EXPIRED,
                40, 50, "SN-1", " ", LocalDate.parse("2027-01-01"),
                LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31")));
    }

    private WarrantyCoverageResult evaluate(String ticketDate, String issueCode) {
        return calculator.evaluate(asset, request(10, 20, 30, "SN-100", ticketDate, issueCode));
    }

    private InstalledAssetSnapshot asset(long entityId, long customerId, long skuId, String serial,
                                         String starts, String expires, Set<String> exclusions) {
        return new InstalledAssetSnapshot(entityId, customerId, skuId, serial, 40, 50,
                LocalDate.parse(starts), LocalDate.parse(expires), exclusions);
    }

    private WarrantyEvaluationRequest request(long entityId, long customerId, long skuId, String serial,
                                              String ticketDate, String issueCode) {
        return new WarrantyEvaluationRequest(entityId, customerId, skuId, serial,
                LocalDate.parse(ticketDate), issueCode);
    }
}