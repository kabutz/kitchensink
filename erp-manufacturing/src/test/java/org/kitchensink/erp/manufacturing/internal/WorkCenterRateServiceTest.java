// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.WorkCenter;
import org.kitchensink.erp.manufacturing.api.WorkCenterRate;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateRequest;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateService;
import org.kitchensink.erp.manufacturing.api.WorkCenterRequest;
import org.kitchensink.erp.manufacturing.config.ManufacturingConfiguration;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Verifies effective-dated work-center rates, entity scope, retries, auditing and file persistence. */
@SpringBootTest(classes = WorkCenterRateServiceTest.TestApplication.class, properties = {
        "spring.datasource.type=org.springframework.jdbc.datasource.DriverManagerDataSource",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/platform/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/manufacturing/db/migration",
        "spring.aop.proxy-target-class=false"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WorkCenterRateServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1;
    private static final LocalDate JANUARY = LocalDate.of(2026, 1, 1);
    private static final Instant NOW = Instant.parse("2026-12-19T10:00:00Z");
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();

    @TempDir
    static Path temporary;

    @Autowired WorkCenterRateService rates;
    @Autowired RoutingService routings;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;
    @Autowired AuditFailureSwitch auditFailure;

    /** Selects the latest effective rate and proves the stored history survives an H2 restart. */
    @Test
    void selectsEffectiveRateAndPreservesRateChangesAcrossFileReload() {
        WorkCenter center = workCenter(ENTITY_ID);
        WorkCenterRate first = rates.createRate(ADMIN, ENTITY_ID,
                request("first", center.id(), JANUARY, "48.0000", "25.0000"));
        WorkCenterRate second = rates.createRate(ADMIN, ENTITY_ID,
                request("second", center.id(), LocalDate.of(2026, 7, 1), "54.0000", "30.0000"));

        assertNotEquals(first.id(), second.id());
        assertEquals("EUR", first.currency());
        assertEquals("admin", first.recordedBy());
        assertEquals(NOW, first.recordedAt());
        assertEquals(first, rates.rateInForce(VIEWER, ENTITY_ID, center.id(), JANUARY));
        assertEquals(first, rates.rateInForce(VIEWER, ENTITY_ID, center.id(), LocalDate.of(2026, 6, 30)));
        assertEquals(second, rates.rateInForce(VIEWER, ENTITY_ID, center.id(), LocalDate.of(2026, 7, 1)));
        assertThrows(IllegalArgumentException.class,
                () -> rates.rateInForce(VIEWER, ENTITY_ID, center.id(), JANUARY.minusDays(1)));

        jdbc.execute("SHUTDOWN");

        assertEquals(first, rates.rateInForce(VIEWER, ENTITY_ID, center.id(), LocalDate.of(2026, 6, 30)));
        assertEquals(second, rates.rateInForce(VIEWER, ENTITY_ID, center.id(), LocalDate.of(2026, 7, 1)));
    }

    /** Exact retries return their original row; changed keys or effective dates cannot add another row. */
    @Test
    void makesRateCreationIdempotentAndRejectsConflictingRetries() {
        WorkCenter center = workCenter(ENTITY_ID);
        WorkCenterRateRequest original = request("same-key", center.id(), JANUARY, "48.0000", "25.0000");
        long auditsBefore = auditCount();

        WorkCenterRate created = rates.createRate(ADMIN, ENTITY_ID, original);

        assertEquals(created, rates.createRate(ADMIN, ENTITY_ID, original));
        assertThrows(IllegalArgumentException.class, () -> rates.createRate(ADMIN, ENTITY_ID,
                request("same-key", center.id(), JANUARY, "49.0000", "25.0000")));
        assertThrows(IllegalArgumentException.class, () -> rates.createRate(ADMIN, ENTITY_ID,
                request("other-key", center.id(), JANUARY, "48.0000", "25.0000")));
        assertEquals(1, rateCount(ENTITY_ID, center.id()));
        assertEquals(auditsBefore + 1, auditCount());
    }

    /** Zero is an explicit rate value, and the maximum supported overhead percentage is inclusive. */
    @Test
    void acceptsAnExplicitZeroRateAndMaximumOverheadPercentage() {
        WorkCenter center = workCenter(ENTITY_ID);

        WorkCenterRate zero = rates.createRate(ADMIN, ENTITY_ID,
                request("zero-rate", center.id(), JANUARY, "0.0000", "1000.0000"));

        assertEquals(0, zero.hourlyRate().compareTo(BigDecimal.ZERO));
        assertEquals(0, zero.overheadPercent().compareTo(new BigDecimal("1000.0000")));
        assertEquals(zero, rates.rateInForce(VIEWER, ENTITY_ID, center.id(), JANUARY));
    }

    /** Uses the entity currency and reports a center owned by another entity as not found. */
    @Test
    void scopesCentersAndCurrencyToTheRequestedEntity() {
        String code = "RATE-ENTITY-" + NEXT_FIXTURE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Rate test entity", "GBP");
        LegalEntity otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(code)).findFirst().orElseThrow();
        WorkCenter otherCenter = workCenter(otherEntity.id());

        WorkCenterRate otherRate = rates.createRate(ADMIN, otherEntity.id(),
                request("same-entity-key", otherCenter.id(), JANUARY, "37.5000", "10.0000"));

        assertEquals("GBP", otherRate.currency());
        assertThrows(IllegalArgumentException.class,
                () -> rates.rateInForce(ADMIN, ENTITY_ID, otherCenter.id(), JANUARY));
        assertThrows(IllegalArgumentException.class, () -> rates.createRate(ADMIN, ENTITY_ID,
                request("foreign-center", otherCenter.id(), JANUARY, "37.5000", "10.0000")));
    }

    /** Viewers may read rates, but only administrators may create them. */
    @Test
    void deniesViewerRateWrites() {
        WorkCenter center = workCenter(ENTITY_ID);

        assertThrows(SecurityException.class, () -> rates.createRate(VIEWER, ENTITY_ID,
                request("viewer-write", center.id(), JANUARY, "48.0000", "25.0000")));
        assertEquals(0, rateCount(ENTITY_ID, center.id()));
    }

    /** A failure after the Platform audit call rolls back both the rate row and its audit event. */
    @Test
    void rollsBackRateWhenItsAuditFails() {
        WorkCenter center = workCenter(ENTITY_ID);
        long auditsBefore = auditCount();
        auditFailure.failRateAudit = true;

        try {
            assertThrows(IllegalStateException.class, () -> rates.createRate(ADMIN, ENTITY_ID,
                    request("audit-failure", center.id(), JANUARY, "48.0000", "25.0000")));

            assertEquals(0, rateCount(ENTITY_ID, center.id()));
            assertEquals(auditsBefore, auditCount());
        } finally {
            auditFailure.failRateAudit = false;
        }
    }

    private WorkCenter workCenter(long entityId) {
        int suffix = NEXT_FIXTURE.incrementAndGet();
        return routings.createWorkCenter(ADMIN, entityId,
                new WorkCenterRequest("RATE-CENTER-" + suffix, "Rate test center " + suffix));
    }

    private WorkCenterRateRequest request(String key, long workCenterId, LocalDate effectiveFrom,
                                          String hourlyRate, String overheadPercent) {
        return new WorkCenterRateRequest("rate-" + key, workCenterId,
                effectiveFrom, new BigDecimal(hourlyRate), new BigDecimal(overheadPercent));
    }

    private long auditCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class);
    }

    private long rateCount(long entityId, long workCenterId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_work_center_rate"
                + " WHERE entity_id = ? AND work_center_id = ?", Long.class, entityId, workCenterId);
    }

    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({PlatformConfiguration.class, CatalogConfiguration.class, ManufacturingConfiguration.class, TestPorts.class})
    static class TestApplication {}

    @TestConfiguration(proxyBeanMethods = false)
    static class TestPorts {
        @Bean
        @Primary
        @Qualifier("manufacturingClock")
        Clock manufacturingTestClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        @Primary
        PlatformService auditedPlatformService(@Qualifier("platformService") PlatformService delegate,
                                               AuditFailureSwitch auditFailure) {
            return (PlatformService) Proxy.newProxyInstance(PlatformService.class.getClassLoader(),
                    new Class<?>[]{PlatformService.class}, (proxy, method, args) -> {
                        Object result;
                        try {
                            result = method.invoke(delegate, args);
                        } catch (InvocationTargetException exception) {
                            throw exception.getCause();
                        }
                        if ("recordAuditEvent".equals(method.getName()) && args != null && args.length == 2
                                && args[1] instanceof String message && auditFailure.failRateAudit
                                && message.startsWith("Manufacturing work center rate created")) {
                            throw new IllegalStateException("Work-center rate audit unavailable");
                        }
                        return result;
                    });
        }

        @Bean
        AuditFailureSwitch auditFailureSwitch() {
            return new AuditFailureSwitch();
        }
    }

    static class AuditFailureSwitch {
        volatile boolean failRateAudit;
    }

    @DynamicPropertySource
    static void fileDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + temporary.resolve("manufacturing-work-center-rates").toAbsolutePath());
    }
}