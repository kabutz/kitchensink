// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class BomExplosionCalculatorTest {
    private final BomExplosionCalculator calculator = new BomExplosionCalculator();

    @Test
    void explodesNestedBomWithIntermediateAssembliesScrapAndStableTotals() {
        BomRevision finishedGood = revision(101, 100, "A", "EA", "2026-01-01", null,
                component(1, 200, "EA", "1.5", "0.25"), component(2, 300, "EA", "3", "0"));
        BomRevision subassembly = revision(201, 200, "B", "EA", "2026-01-01", null,
                component(1, 400, "KG", "2.5", "0"));

        BomExplosion result = calculator.explode(request(100, "EA", "2", "2026-02-01", finishedGood, subassembly));

        assertEquals(3, result.components().size());
        assertDecimal("4", result.components().get(0).requiredQuantity());
        assertDecimal("10.0", result.components().get(1).requiredQuantity());
        assertEquals(List.of(100L, 200L, 400L), result.components().get(1).skuPath());
        assertEquals(List.of(101L, 201L), result.components().get(1).revisionPath());
        assertEquals(List.of(1, 1), result.components().get(1).linePath());
        assertEquals(List.of(200L, 300L, 400L), result.totals().stream().map(ComponentTotal::skuId).toList());
        assertDecimal("4", result.totals().get(0).requiredQuantity());
        assertDecimal("6", result.totals().get(1).requiredQuantity());
        assertDecimal("10.0", result.totals().get(2).requiredQuantity());
    }

    @Test
    void selectsRevisionOnInclusiveEffectiveDateBoundaries() {
        BomRevision oldRevision = revision(101, 100, "A", "EA", "2025-01-01", "2025-12-31",
                component(1, 200, "EA", "1", "0"));
        BomRevision newRevision = revision(102, 100, "B", "EA", "2026-01-01", null,
                component(1, 300, "EA", "2", "0"));

        BomExplosion oldResult = calculator.explode(request(100, "EA", "1", "2025-12-31", oldRevision, newRevision));
        BomExplosion newResult = calculator.explode(request(100, "EA", "1", "2026-01-01", oldRevision, newRevision));

        assertEquals(200, oldResult.components().getFirst().skuId());
        assertEquals(300, newResult.components().getFirst().skuId());
    }

    @Test
    void rejectsOverlappingEffectiveRevisions() {
        BomRevision first = revision(101, 100, "A", "EA", "2026-01-01", "2026-12-31",
                component(1, 200, "EA", "1", "0"));
        BomRevision second = revision(102, 100, "B", "EA", "2026-06-01", null,
                component(1, 300, "EA", "1", "0"));

        assertThrows(IllegalArgumentException.class,
                () -> calculator.explode(request(100, "EA", "1", "2026-06-01", first, second)));
    }

    @Test
    void detectsDirectAndIndirectCycles() {
        BomRevision root = revision(101, 100, "A", "EA", "2026-01-01", null,
                component(1, 200, "EA", "1", "0"));
        BomRevision subassembly = revision(201, 200, "A", "EA", "2026-01-01", null,
                component(1, 100, "EA", "1", "0"));
        BomRevision direct = revision(301, 300, "A", "EA", "2026-01-01", null,
                component(1, 300, "EA", "1", "0"));

        assertThrows(IllegalArgumentException.class,
                () -> calculator.explode(request(100, "EA", "1", "2026-02-01", root, subassembly)));
        assertThrows(IllegalArgumentException.class,
                () -> calculator.explode(request(300, "EA", "1", "2026-02-01", direct)));
    }

    @Test
    void rejectsSubassemblyRevisionGapInsteadOfTreatingItAsPurchased() {
        BomRevision root = revision(101, 100, "A", "EA", "2026-01-01", null,
                component(1, 200, "EA", "1", "0"));
        BomRevision futureSubassembly = revision(201, 200, "B", "EA", "2026-03-01", null,
                component(1, 300, "EA", "1", "0"));

        assertThrows(IllegalArgumentException.class,
                () -> calculator.explode(request(100, "EA", "1", "2026-02-01", root, futureSubassembly)));
    }

    @Test
    void treatsSkuWithoutAnyBomAsPurchasedAndRoundsScrapAtTwelvePlaces() {
        BomRevision root = revision(101, 100, "A", "EA", "2026-01-01", null,
                component(1, 200, "EA", "1", "0.1"));

        BomExplosion result = calculator.explode(request(100, "EA", "1", "2026-02-01", root));

        assertEquals(1, result.components().size());
        assertDecimal("1.111111111111", result.totals().getFirst().requiredQuantity());
    }

    @Test
    void rejectsSubassemblyOutputUnitMismatchAndInconsistentUnitsForSameSku() {
        BomRevision root = revision(101, 100, "A", "EA", "2026-01-01", null,
                component(1, 200, "KG", "1", "0"));
        BomRevision subassembly = revision(201, 200, "A", "EA", "2026-01-01", null,
                component(1, 300, "EA", "1", "0"));
        BomRevision duplicateUnits = revision(301, 300, "A", "EA", "2026-01-01", null,
                component(1, 400, "EA", "1", "0"), component(2, 400, "KG", "1", "0"));

        assertThrows(IllegalArgumentException.class,
                () -> calculator.explode(request(100, "EA", "1", "2026-02-01", root, subassembly)));
        assertThrows(IllegalArgumentException.class,
                () -> calculator.explode(request(200, "KG", "1", "2026-02-01", subassembly)));
        assertThrows(IllegalArgumentException.class,
                () -> calculator.explode(request(300, "EA", "1", "2026-02-01", duplicateUnits)));
    }

    @Test
    void validatesInputsAndReturnsImmutableSnapshots() {
        assertThrows(IllegalArgumentException.class, () -> component(1, 200, "EA", "0", "0"));
        assertThrows(IllegalArgumentException.class, () -> component(1, 200, "EA", "1", "1"));
        assertThrows(IllegalArgumentException.class, () -> component(0, 200, "EA", "1", "0"));
        assertThrows(IllegalArgumentException.class, () -> component(1, 0, "EA", "1", "0"));
        assertThrows(IllegalArgumentException.class, () -> component(1, 200, "EA", "1", "-0.1"));
        assertThrows(IllegalArgumentException.class, () -> component(1, 200, "éA", "1", "0"));
        assertThrows(IllegalArgumentException.class, () -> new BomRevision(0, 100, "A", "EA",
                LocalDate.parse("2026-01-01"), null, List.of(component(1, 200, "EA", "1", "0"))));
        assertThrows(IllegalArgumentException.class, () -> new BomRevision(101, 100, "A", "EA",
                LocalDate.parse("2026-01-02"), LocalDate.parse("2026-01-01"),
                List.of(component(1, 200, "EA", "1", "0"))));
        assertThrows(IllegalArgumentException.class, () -> new BomRevision(101, 100, "A", "EA",
                LocalDate.parse("2026-01-01"), null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new BomRevision(101, 100, "A", "EA",
                LocalDate.parse("2026-01-01"), null,
                List.of(component(1, 200, "EA", "1", "0"), component(1, 300, "EA", "1", "0"))));
        assertThrows(IllegalArgumentException.class, () -> new BomExplosionRequest(0, "EA",
                BigDecimal.ONE, LocalDate.parse("2026-01-01"), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new BomExplosionRequest(100, "EA",
                BigDecimal.ZERO, LocalDate.parse("2026-01-01"), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ExplodedComponent(0, "EA", BigDecimal.ONE,
                1, List.of(100L, 200L), List.of(101L), List.of(1)));
        assertThrows(IllegalArgumentException.class, () -> new ExplodedComponent(200, "EA", BigDecimal.ONE,
                0, List.of(100L, 200L), List.of(101L), List.of(1)));
        assertThrows(IllegalArgumentException.class, () -> new ComponentTotal(0, "EA", BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> new ComponentTotal(200, "EA", BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new BomExplosion(0, "EA", BigDecimal.ONE,
                LocalDate.parse("2026-01-01"), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new BomExplosion(100, "EA", BigDecimal.ZERO,
                LocalDate.parse("2026-01-01"), List.of(), List.of()));
        BomRevision root = revision(101, 100, "A", "EA", "2026-01-01", null,
                component(1, 200, "EA", "1", "0"));
        BomExplosion result = calculator.explode(request(100, "EA", "1", "2026-02-01", root));

        assertThrows(UnsupportedOperationException.class, () -> result.components().clear());
        assertThrows(UnsupportedOperationException.class, () -> root.components().clear());
        assertTrue(result.components().getFirst().requiredQuantity().compareTo(BigDecimal.ZERO) > 0);
        assertThrows(IllegalArgumentException.class,
                () -> calculator.explode(request(100, "EA", "1", "2025-12-31", root)));
    }

    private BomExplosionRequest request(long rootSkuId, String rootUnit, String quantity, String requiredOn,
                                         BomRevision... revisions) {
        return new BomExplosionRequest(rootSkuId, rootUnit, new BigDecimal(quantity), LocalDate.parse(requiredOn),
                List.of(revisions));
    }

    private BomRevision revision(long id, long parentSkuId, String revisionCode, String outputUnit,
                                 String effectiveFrom, String effectiveThrough, BomComponent... components) {
        return new BomRevision(id, parentSkuId, revisionCode, outputUnit, LocalDate.parse(effectiveFrom),
                effectiveThrough == null ? null : LocalDate.parse(effectiveThrough), List.of(components));
    }

    private BomComponent component(int lineNumber, long skuId, String unit, String quantityPer, String scrapFraction) {
        return new BomComponent(lineNumber, skuId, unit, new BigDecimal(quantityPer), new BigDecimal(scrapFraction));
    }

    private void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}