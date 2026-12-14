// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/** Deterministic, side-effect-free BOM revision selection and multi-level gross-requirement calculation. */
public final class BomExplosionCalculator {
    private static final int SCRAP_QUANTITY_SCALE = 12;
    private static final BigDecimal ONE = BigDecimal.ONE;

    /** Creates a stateless BOM explosion calculator. */
    public BomExplosionCalculator() {
    }

    /**
     * Explodes the active root revision, retaining intermediate assemblies and path detail.
     *
     * <p>Effective dates are inclusive. Lines are traversed by line number and aggregate totals by SKU ID.
     * A line's gross quantity is {@code parent requirement × quantity per ÷ (1 - expected scrap fraction)}.
     * When the scrap fraction is nonzero, that line result is rounded to 12 decimal places HALF_UP;
     * other quantity arithmetic remains exact. A SKU without any supplied BOM revision is treated as
     * purchased. A SKU with revisions but no active revision is an error rather than an implicit purchase.</p>
     *
     * @param request root SKU quantity, date and immutable revision snapshots
     * @return path detail and aggregated gross requirements, including intermediate assemblies
     * @throws IllegalArgumentException if a revision is missing or ambiguous, units disagree, or a BOM cycle exists
     */
    public BomExplosion explode(BomExplosionRequest request) {
        Objects.requireNonNull(request, "request");
        Map<Long, List<BomRevision>> revisionsBySku = groupRevisions(request.revisions());
        BomRevision rootRevision = selectRevision(request.rootSkuId(), request.requiredOn(), revisionsBySku, true);
        requireUnit(request.rootUnitCode(), rootRevision.outputUnitCode(), rootRevision.parentSkuId());

        List<ExplodedComponent> components = new ArrayList<>();
        List<Long> skuPath = new ArrayList<>(List.of(request.rootSkuId()));
        List<Long> revisionPath = new ArrayList<>();
        List<Integer> linePath = new ArrayList<>();
        explodeRevision(rootRevision, request.requiredQuantity(), 1, request.requiredOn(), revisionsBySku,
                skuPath, revisionPath, linePath, components);
        return new BomExplosion(request.rootSkuId(), request.rootUnitCode(), request.requiredQuantity(),
                request.requiredOn(), components, aggregate(components));
    }

    private Map<Long, List<BomRevision>> groupRevisions(List<BomRevision> revisions) {
        Map<Long, List<BomRevision>> grouped = new HashMap<>();
        Set<Long> revisionIds = new HashSet<>();
        for (BomRevision revision : revisions) {
            Objects.requireNonNull(revision, "revision");
            if (!revisionIds.add(revision.id())) {
                throw new IllegalArgumentException("BOM revision identifiers must be unique in one calculation");
            }
            grouped.computeIfAbsent(revision.parentSkuId(), ignored -> new ArrayList<>()).add(revision);
        }
        return grouped;
    }

    private BomRevision selectRevision(long skuId, java.time.LocalDate requiredOn,
                                       Map<Long, List<BomRevision>> revisionsBySku, boolean root) {
        List<BomRevision> revisions = revisionsBySku.getOrDefault(skuId, List.of());
        List<BomRevision> effective = revisions.stream()
                .filter(revision -> !revision.effectiveFrom().isAfter(requiredOn)
                        && (revision.effectiveThrough() == null || !revision.effectiveThrough().isBefore(requiredOn)))
                .sorted(Comparator.comparing(BomRevision::revisionCode).thenComparingLong(BomRevision::id))
                .toList();
        if (effective.size() > 1) {
            throw new IllegalArgumentException("More than one BOM revision is effective for SKU " + skuId);
        }
        if (effective.isEmpty()) {
            if (root || !revisions.isEmpty()) {
                throw new IllegalArgumentException("No BOM revision is effective for SKU " + skuId);
            }
            return null;
        }
        return effective.getFirst();
    }

    private void explodeRevision(BomRevision revision, BigDecimal parentQuantity, int level,
                                 java.time.LocalDate requiredOn, Map<Long, List<BomRevision>> revisionsBySku,
                                 List<Long> skuPath, List<Long> revisionPath, List<Integer> linePath,
                                 List<ExplodedComponent> components) {
        revisionPath.add(revision.id());
        for (BomComponent line : revision.components()) {
            if (skuPath.contains(line.skuId())) {
                throw new IllegalArgumentException("BOM cycle detected: " + skuPath + " -> " + line.skuId());
            }
            BigDecimal requiredQuantity = grossQuantity(parentQuantity, line);
            List<Long> childSkuPath = append(skuPath, line.skuId());
            List<Integer> childLinePath = append(linePath, line.lineNumber());
            List<Long> currentRevisionPath = List.copyOf(revisionPath);
            components.add(new ExplodedComponent(line.skuId(), line.unitCode(), requiredQuantity, level,
                    childSkuPath, currentRevisionPath, childLinePath));

            BomRevision childRevision = selectRevision(line.skuId(), requiredOn, revisionsBySku, false);
            if (childRevision != null) {
                requireUnit(line.unitCode(), childRevision.outputUnitCode(), childRevision.parentSkuId());
                skuPath.add(line.skuId());
                linePath.add(line.lineNumber());
                explodeRevision(childRevision, requiredQuantity, level + 1, requiredOn, revisionsBySku,
                        skuPath, revisionPath, linePath, components);
                linePath.removeLast();
                skuPath.removeLast();
            }
        }
        revisionPath.removeLast();
    }

    private BigDecimal grossQuantity(BigDecimal parentQuantity, BomComponent line) {
        BigDecimal netQuantity = parentQuantity.multiply(line.quantityPer());
        if (line.expectedScrapFraction().signum() == 0) {
            return netQuantity;
        }
        BigDecimal yieldFraction = ONE.subtract(line.expectedScrapFraction());
        return netQuantity.divide(yieldFraction, SCRAP_QUANTITY_SCALE, RoundingMode.HALF_UP);
    }

    private List<ComponentTotal> aggregate(List<ExplodedComponent> components) {
        Map<Long, BigDecimal> totalsBySku = new TreeMap<>();
        Map<Long, String> unitsBySku = new HashMap<>();
        for (ExplodedComponent component : components) {
            String previousUnit = unitsBySku.putIfAbsent(component.skuId(), component.unitCode());
            if (previousUnit != null && !previousUnit.equals(component.unitCode())) {
                throw new IllegalArgumentException("Catalog SKU " + component.skuId() + " has inconsistent base units");
            }
            totalsBySku.merge(component.skuId(), component.requiredQuantity(), BigDecimal::add);
        }
        return totalsBySku.entrySet().stream()
                .map(entry -> new ComponentTotal(entry.getKey(), unitsBySku.get(entry.getKey()), entry.getValue()))
                .toList();
    }

    private void requireUnit(String lineUnit, String revisionUnit, long skuId) {
        if (!lineUnit.equals(revisionUnit)) {
            throw new IllegalArgumentException("BOM component unit does not match the selected subassembly revision for SKU " + skuId);
        }
    }

    private <T> List<T> append(List<T> values, T value) {
        List<T> result = new ArrayList<>(values);
        result.add(value);
        return List.copyOf(result);
    }
}