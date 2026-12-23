// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.quotations.api.QuotationHistory;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;

import static org.junit.jupiter.api.Assertions.*;

/** Behavioral checks for the historical quotation records created by the demo-data recipe. */
final class QuotationHistoryAssertions {
    private record ExpectedQuote(String suffix, QuotationStatus status, List<QuotationStatus> history,
                                 boolean converted) {}

    private static final List<ExpectedQuote> EXPECTED = List.of(
            new ExpectedQuote("OPEN-DRAFT", QuotationStatus.DRAFT, List.of(QuotationStatus.DRAFT), false),
            new ExpectedQuote("OPEN-SUBMITTED", QuotationStatus.SUBMITTED,
                    List.of(QuotationStatus.DRAFT, QuotationStatus.SUBMITTED), false),
            new ExpectedQuote("ACCEPTED", QuotationStatus.ACCEPTED,
                    List.of(QuotationStatus.DRAFT, QuotationStatus.SUBMITTED, QuotationStatus.APPROVED,
                            QuotationStatus.ACCEPTED), true),
            new ExpectedQuote("EXPIRED", QuotationStatus.EXPIRED,
                    List.of(QuotationStatus.DRAFT, QuotationStatus.SUBMITTED, QuotationStatus.APPROVED,
                            QuotationStatus.EXPIRED), false),
            new ExpectedQuote("REJECTED", QuotationStatus.REJECTED,
                    List.of(QuotationStatus.DRAFT, QuotationStatus.SUBMITTED, QuotationStatus.REJECTED), false));

    private static final Map<String, String> SHORT_CODES = Map.of(
            "DEMO-MFG", "MFG", "DEMO-WHOLESALE", "WHL", "DEMO-RETAIL", "RTL");

    private QuotationHistoryAssertions() {}

    /** Verifies supported quote lifecycle histories, business dates, conversion eligibility and stable references.
     * @param actor administrator reading the seeded records
     * @param run completed demo load whose historical boundary is checked
     * @param platform entity owner
     * @param quotations public quotation operations
     * @return deterministic summary suitable for comparing fresh databases
     */
    static List<String> assertHistory(Actor actor, DemoRun run, PlatformService platform,
                                      QuotationService quotations) {
        List<LegalEntity> entities = platform.legalEntities(actor).stream()
                .filter(entity -> SHORT_CODES.containsKey(entity.code()))
                .sorted(Comparator.comparing(LegalEntity::code)).toList();
        assertEquals(3, entities.size());
        Instant afterEnd = run.endDate().plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        List<String> summary = new ArrayList<>();
        for (LegalEntity entity : entities) {
            String prefix = "DEMO-QUOTE-HISTORY-" + SHORT_CODES.get(entity.code()) + "-";
            assertEquals((long) EXPECTED.size(), quotations.searchQuotes(actor, entity.id(), prefix,
                    null, 0, 100).total(), entity.code() + " historical quotation count");
            for (ExpectedQuote expected : EXPECTED) {
                String reference = prefix + expected.suffix();
                var matches = quotations.searchQuotes(actor, entity.id(), reference, null, 0, 10);
                assertEquals(1L, matches.total(), reference);
                var quote = matches.entries().getFirst();
                assertEquals(reference, quote.reference());
                assertEquals(expected.status(), quote.status());
                assertNotNull(quote.createdOn(), reference);
                assertFalse(quote.createdOn().isBefore(run.endDate().minusMonths(24).plusDays(1)), reference);
                assertFalse(quote.createdOn().isAfter(run.endDate()), reference);
                assertTrue(quote.createdAt().isAfter(afterEnd), reference + " audit timestamp is not backdated");

                List<QuotationHistory> history = quotations.history(actor, entity.id(), quote.id());
                assertEquals(expected.history(), history.stream().map(QuotationHistory::status).toList(), reference);
                assertEquals(quote.createdOn(), history.getFirst().businessDate(), reference);
                for (int index = 0; index < history.size(); index++) {
                    QuotationHistory event = history.get(index);
                    assertNotNull(event.businessDate(), reference + " business date");
                    assertFalse(event.businessDate().isAfter(run.endDate()), reference + " event date");
                    assertTrue(event.changedAt().isAfter(afterEnd), reference + " history timestamp is not backdated");
                    if (index > 0) {
                        assertFalse(event.businessDate().isBefore(history.get(index - 1).businessDate()), reference);
                    }
                }

                var revision = quotations.revision(actor, entity.id(), quote.id(), quote.currentRevision());
                assertEquals(1, quotations.lines(actor, entity.id(), quote.id(), quote.currentRevision()).size(),
                        reference + " line snapshot");
                if (expected.status() == QuotationStatus.EXPIRED) {
                    assertEquals(revision.validThrough().plusDays(1), history.getLast().businessDate(), reference);
                }

                var conversions = quotations.conversions(actor, entity.id(), quote.id());
                if (expected.converted()) {
                    assertEquals(1, quotations.acceptedLines(actor, entity.id(), quote.id()).size(), reference);
                    assertEquals(1, conversions.size(), reference);
                    var conversion = conversions.getFirst();
                    assertEquals(reference + "-CONV", conversion.reference());
                    assertEquals(quote.id(), conversion.quoteId());
                    assertEquals(1, conversion.lines().size());
                    assertEquals(0, conversion.lines().getFirst().quantity().compareTo(java.math.BigDecimal.ONE));
                    summary.add(reference + "=" + historySummary(history) + " / " + conversion.reference());
                } else {
                    assertTrue(conversions.isEmpty(), reference);
                    summary.add(reference + "=" + historySummary(history));
                }
            }
        }
        return List.copyOf(summary);
    }

    private static String historySummary(List<QuotationHistory> history) {
        return history.stream().map(event -> event.status().name() + "@" + event.businessDate())
                .collect(Collectors.joining(","));
    }
}