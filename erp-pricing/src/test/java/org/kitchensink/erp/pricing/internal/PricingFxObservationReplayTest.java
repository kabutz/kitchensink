// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies FX observation persistence and replay behavior in an isolated database context. */
@SpringBootTest(classes = PricingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:pricing_fx_observation_replay",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration",
        "spring.aop.proxy-target-class=false"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PricingFxObservationReplayTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2025, 6, 15);

    @Autowired PricingService pricing;
    @Autowired PlatformService platform;

    /** PR-007: Duplicate observations preserve the original and a later valid pair can still be recorded. */
    @Test
    void fxObservationReplayAndRecoveryAreIsolatedByEntity() {
        platform.createLegalEntity(ADMIN, "PRICE-USD-FX", "Pricing USD FX", "USD");
        long usdEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("PRICE-USD-FX")).findFirst().orElseThrow().id();
        assertEquals("USD", platform.legalEntity(ADMIN, usdEntity).currency());

        long rateId = pricing.setFxRate(ADMIN, usdEntity, "usd", "eur", DATE, new BigDecimal("0.925"));
        assertTrue(rateId > 0);
        assertFxRate(usdEntity, "USD", "EUR", DATE, "0.92500000");
        assertTrue(pricing.searchFxRates(ADMIN, 1, "USD", "EUR", 0, 10).entries().isEmpty());

        int auditBeforeReplay = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class,
                () -> pricing.setFxRate(ADMIN, usdEntity, "USD", "EUR", DATE, new BigDecimal("0.925")));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.setFxRate(ADMIN, usdEntity, "USD", "EUR", DATE, new BigDecimal("0.926")));
        assertEquals(auditBeforeReplay, platform.audit(ADMIN).size());
        assertFxRate(usdEntity, "USD", "EUR", DATE, "0.92500000");

        long recoveryId = pricing.setFxRate(ADMIN, usdEntity, "EUR", "GBP", DATE.plusDays(1),
                new BigDecimal("0.785"));
        assertTrue(recoveryId > 0);
        assertEquals(auditBeforeReplay + 1, platform.audit(ADMIN).size());
        assertFxRate(usdEntity, "EUR", "GBP", DATE.plusDays(1), "0.78500000");

        assertThrows(IllegalArgumentException.class,
                () -> pricing.setFxRate(ADMIN, usdEntity, "CAD", "EUR", DATE, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.setFxRate(ADMIN, usdEntity, "USD", "USD", DATE, BigDecimal.ONE));
        assertThrows(SecurityException.class,
                () -> pricing.setFxRate(VIEWER, usdEntity, "USD", "CAD", DATE, BigDecimal.ONE));
        assertEquals(auditBeforeReplay + 1, platform.audit(ADMIN).size());
    }

    /**
     * Confirms the persisted source, target, effective date and precision of one FX observation.
     *
     * @param entityId entity owning the observation
     * @param sourceCurrency source currency to query
     * @param targetCurrency target currency to query
     * @param asOf expected observation date
     * @param expectedRate expected eight-decimal rate
     */
    private void assertFxRate(long entityId, String sourceCurrency, String targetCurrency,
                              LocalDate asOf, String expectedRate) {
        var rates = pricing.searchFxRates(ADMIN, entityId, sourceCurrency, targetCurrency, 0, 10);
        assertEquals(1, rates.entries().size());
        var rate = rates.entries().getFirst();
        assertEquals(sourceCurrency, rate.sourceCurrency());
        assertEquals(targetCurrency, rate.targetCurrency());
        assertEquals(asOf, rate.asOf());
        assertEquals(new BigDecimal(expectedRate), rate.rate());
    }
}