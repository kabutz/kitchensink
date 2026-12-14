// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Money;
import org.kitchensink.erp.foundation.api.Quantity;

/** Verifies exact charge arithmetic and non-final coverage/customer-charge review classification. */
class ServiceEstimateCalculatorTest {
    private final ServiceEstimateCalculator calculator = new ServiceEstimateCalculator();
    private final Currency eur = Currency.getInstance("EUR");

    /** SRV-ESTIMATE-01: covered tickets retain all estimated cost for a coverage review, without rounding. */
    @Test
    void calculatesExactLaborAndPartExtensionsForWarrantyReview() {
        ServiceEstimatePreview preview = calculator.calculate(request(WarrantyCoverageStatus.COVERED,
                new BigDecimal("1.25"), new Money(new BigDecimal("80.00"), eur),
                List.of(part(1, "PART-A", new BigDecimal("2"), "12.50"),
                        part(2, "PART-B", new BigDecimal("0.5"), "5.25"))));

        assertEquals(new BigDecimal("100.0000"), preview.laborAmount().amount());
        assertEquals(new BigDecimal("27.625"), preview.partsAmount().amount());
        assertEquals(new BigDecimal("127.6250"), preview.totalAmount().amount());
        assertEquals(ServiceEstimateReviewStatus.WARRANTY_REVIEW_REQUIRED, preview.reviewStatus());
        assertEquals(List.of(1, 2), preview.partLines().stream().map(line -> line.part().lineNumber()).toList());
        assertEquals("EUR", preview.totalAmount().currency().getCurrencyCode());
        assertEquals("PRICE-SOURCE-1", preview.priceEvidenceReference());
    }

    /** SRV-ESTIMATE-02: expired, excluded and inactive-date warranty results require charge review, not billing. */
    @Test
    void classifiesNoncoveredWarrantyResultsAsCustomerChargeReview() {
        for (WarrantyCoverageStatus status : List.of(WarrantyCoverageStatus.NOT_YET_ACTIVE,
                WarrantyCoverageStatus.EXPIRED, WarrantyCoverageStatus.EXCLUDED)) {
            ServiceEstimatePreview preview = calculator.calculate(request(status, BigDecimal.ZERO,
                    new Money(BigDecimal.ZERO, eur), List.of(part(1, "PART-A", BigDecimal.ONE, "10.00"))));

            assertEquals(ServiceEstimateReviewStatus.CUSTOMER_CHARGE_REVIEW_REQUIRED, preview.reviewStatus());
            assertEquals(new BigDecimal("10.00"), preview.totalAmount().amount());
        }
    }

    /** SRV-ESTIMATE-03: malformed, empty, duplicate and mixed-currency inputs are rejected. */
    @Test
    void rejectsMalformedEstimateInputsAndMixedCurrencies() {
        ServiceEstimatePartRequest first = part(1, "PART-A", BigDecimal.ONE, "10.00");
        assertThrows(IllegalArgumentException.class, () -> new ServiceEstimateRequest(" ", coverage(
                WarrantyCoverageStatus.COVERED), BigDecimal.ONE, new Money(BigDecimal.ONE, eur), List.of(first)));
        assertThrows(IllegalArgumentException.class, () -> new ServiceEstimateRequest("PRICE", coverage(
                WarrantyCoverageStatus.COVERED), BigDecimal.ZERO, new Money(BigDecimal.ONE, eur), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ServiceEstimateRequest("PRICE", coverage(
                WarrantyCoverageStatus.COVERED), BigDecimal.ONE, new Money(BigDecimal.ONE, eur),
                List.of(first, first)));
        assertThrows(IllegalArgumentException.class, () -> new ServiceEstimateRequest("P".repeat(161), coverage(
                WarrantyCoverageStatus.COVERED), BigDecimal.ONE, new Money(BigDecimal.ONE, eur), List.of(first)));
        assertThrows(IllegalArgumentException.class, () -> new ServiceEstimateRequest("PRICE", coverage(
                WarrantyCoverageStatus.COVERED), BigDecimal.ONE.negate(), new Money(BigDecimal.ONE, eur), List.of(first)));
        assertThrows(IllegalArgumentException.class, () -> new ServiceEstimateRequest("PRICE", coverage(
                WarrantyCoverageStatus.COVERED), new BigDecimal("10000.01"), new Money(BigDecimal.ONE, eur),
                List.of(first)));
        assertThrows(IllegalArgumentException.class, () -> new ServiceEstimateRequest("PRICE", coverage(
                WarrantyCoverageStatus.COVERED), BigDecimal.ONE, new Money(BigDecimal.ONE.negate(), eur), List.of(first)));
        assertThrows(IllegalArgumentException.class, () -> part(1, "PART-A", BigDecimal.ZERO, "1"));
        assertThrows(IllegalArgumentException.class, () -> part(1, "PART-A", BigDecimal.ONE, "-1"));
        assertThrows(IllegalArgumentException.class, () -> estimatePart(0, 2, "PART-A", "Part A",
                BigDecimal.ONE, new Money(BigDecimal.ONE, eur)));
        assertThrows(IllegalArgumentException.class, () -> estimatePart(1, 0, "PART-A", "Part A",
                BigDecimal.ONE, new Money(BigDecimal.ONE, eur)));
        assertThrows(IllegalArgumentException.class, () -> estimatePart(1, 2, " ", "Part A",
                BigDecimal.ONE, new Money(BigDecimal.ONE, eur)));
        assertThrows(IllegalArgumentException.class, () -> estimatePart(1, 2, "S".repeat(81), "Part A",
                BigDecimal.ONE, new Money(BigDecimal.ONE, eur)));
        assertThrows(IllegalArgumentException.class, () -> estimatePart(1, 2, "PART-A", " ",
                BigDecimal.ONE, new Money(BigDecimal.ONE, eur)));
        assertThrows(IllegalArgumentException.class, () -> estimatePart(1, 2, "PART-A", "N".repeat(161),
                BigDecimal.ONE, new Money(BigDecimal.ONE, eur)));
        List<ServiceEstimatePartRequest> tooManyParts = new ArrayList<>();
        for (int line = 1; line <= 101; line++) {
            tooManyParts.add(part(line, "PART-" + line, BigDecimal.ONE, "1"));
        }
        assertThrows(IllegalArgumentException.class, () -> new ServiceEstimateRequest("PRICE", coverage(
                WarrantyCoverageStatus.COVERED), BigDecimal.ZERO, new Money(BigDecimal.ZERO, eur), tooManyParts));
        ServiceEstimateRequest mixed = request(WarrantyCoverageStatus.COVERED, BigDecimal.ONE,
                new Money(BigDecimal.ONE, eur), List.of(new ServiceEstimatePartRequest(1, 2, "PART-B", "Part B",
                        new Quantity(BigDecimal.ONE, "EA"), new Money(BigDecimal.ONE, Currency.getInstance("USD")))));
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(mixed));
    }

    /** SRV-ESTIMATE-CONTRACT-01: public result values reject inconsistent review and amount snapshots. */
    @Test
    void rejectsInconsistentPublicPreviewValuesAndPartExtensions() {
        ServiceEstimatePreview valid = calculator.calculate(request(WarrantyCoverageStatus.COVERED,
                new BigDecimal("2"), new Money(new BigDecimal("10.00"), eur),
                List.of(part(1, "PART-A", BigDecimal.ONE, "5.00"))));
        Currency usd = Currency.getInstance("USD");
        assertThrows(IllegalArgumentException.class, () -> copy(valid, " ", valid.warrantyCoverage(),
                valid.reviewStatus(), valid.laborHours(), valid.laborHourlyCharge(), valid.laborAmount(),
                valid.partLines(), valid.partsAmount(), valid.totalAmount()));
        assertThrows(IllegalArgumentException.class, () -> copy(valid, valid.priceEvidenceReference(),
                valid.warrantyCoverage(), valid.reviewStatus(), BigDecimal.ONE.negate(), valid.laborHourlyCharge(),
                valid.laborAmount(), valid.partLines(), valid.partsAmount(), valid.totalAmount()));
        assertThrows(IllegalArgumentException.class, () -> copy(valid, valid.priceEvidenceReference(),
                valid.warrantyCoverage(), ServiceEstimateReviewStatus.CUSTOMER_CHARGE_REVIEW_REQUIRED,
                valid.laborHours(), valid.laborHourlyCharge(), valid.laborAmount(), valid.partLines(),
                valid.partsAmount(), valid.totalAmount()));
        assertThrows(IllegalArgumentException.class, () -> copy(valid, valid.priceEvidenceReference(),
                valid.warrantyCoverage(), valid.reviewStatus(), valid.laborHours(), valid.laborHourlyCharge(),
                new Money(valid.laborAmount().amount(), usd), valid.partLines(), valid.partsAmount(), valid.totalAmount()));
        assertThrows(IllegalArgumentException.class, () -> copy(valid, valid.priceEvidenceReference(),
                valid.warrantyCoverage(), valid.reviewStatus(), valid.laborHours(), valid.laborHourlyCharge(),
                valid.laborAmount(), valid.partLines(), new Money(valid.partsAmount().amount(), usd),
                valid.totalAmount()));
        assertThrows(IllegalArgumentException.class, () -> copy(valid, valid.priceEvidenceReference(),
                valid.warrantyCoverage(), valid.reviewStatus(), valid.laborHours(), valid.laborHourlyCharge(),
                valid.laborAmount(), valid.partLines(), valid.partsAmount(), new Money(valid.totalAmount().amount(), usd)));
        assertThrows(IllegalArgumentException.class, () -> copy(valid, valid.priceEvidenceReference(),
                valid.warrantyCoverage(), valid.reviewStatus(), valid.laborHours(), valid.laborHourlyCharge(),
                new Money(valid.laborAmount().amount().add(BigDecimal.ONE), eur), valid.partLines(), valid.partsAmount(),
                valid.totalAmount()));
        Money increasedParts = valid.partsAmount().add(new Money(BigDecimal.ONE, eur));
        assertThrows(IllegalArgumentException.class, () -> copy(valid, valid.priceEvidenceReference(),
                valid.warrantyCoverage(), valid.reviewStatus(), valid.laborHours(), valid.laborHourlyCharge(),
                valid.laborAmount(), valid.partLines(), increasedParts, valid.totalAmount().add(new Money(BigDecimal.ONE, eur))));
        assertThrows(IllegalArgumentException.class, () -> copy(valid, valid.priceEvidenceReference(),
                valid.warrantyCoverage(), valid.reviewStatus(), valid.laborHours(), valid.laborHourlyCharge(),
                valid.laborAmount(), valid.partLines(), valid.partsAmount(), valid.totalAmount().add(new Money(BigDecimal.ONE, eur))));

        ServiceEstimatePartRequest part = valid.partLines().getFirst().part();
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceEstimatePartPreview(part, new Money(BigDecimal.ONE, usd)));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceEstimatePartPreview(part, new Money(BigDecimal.ONE.negate(), eur)));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceEstimatePartPreview(part, new Money(new BigDecimal("4.99"), eur)));
    }

    private ServiceEstimateRequest request(WarrantyCoverageStatus status, BigDecimal laborHours,
                                           Money hourlyCharge, List<ServiceEstimatePartRequest> parts) {
        return new ServiceEstimateRequest("PRICE-SOURCE-1", coverage(status), laborHours, hourlyCharge, parts);
    }

    private ServiceEstimatePartRequest part(int line, String sku, BigDecimal quantity, String unitCharge) {
        return new ServiceEstimatePartRequest(line, line + 10L, sku, sku + " name",
                new Quantity(quantity, "EA"), new Money(new BigDecimal(unitCharge), eur));
    }

    private ServiceEstimatePartRequest estimatePart(int line, long skuId, String sku, String name,
                                                    BigDecimal quantity, Money unitCharge) {
        return new ServiceEstimatePartRequest(line, skuId, sku, name, new Quantity(quantity, "EA"), unitCharge);
    }

    private ServiceEstimatePreview copy(ServiceEstimatePreview original, String evidence,
                                        WarrantyCoverageResult coverage, ServiceEstimateReviewStatus review,
                                        BigDecimal hours, Money hourlyCharge, Money laborAmount,
                                        List<ServiceEstimatePartPreview> parts, Money partsAmount, Money totalAmount) {
        return new ServiceEstimatePreview(evidence, coverage, review, hours, hourlyCharge, laborAmount,
                parts, partsAmount, totalAmount);
    }

    private WarrantyCoverageResult coverage(WarrantyCoverageStatus status) {
        return new WarrantyCoverageResult(status, 1, 2, "SERIAL-1", "LEAK", LocalDate.of(2026, 3, 15),
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
    }
}