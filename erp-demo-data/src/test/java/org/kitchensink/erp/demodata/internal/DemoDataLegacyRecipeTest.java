// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoProgress;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import static org.junit.jupiter.api.Assertions.*;

/** File-H2 restart regressions for rejecting completed and interrupted v10/v11/v12 recipes. */
class DemoDataLegacyRecipeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final String LEGACY_V10 = "loader-engine-v10";
    private static final String LEGACY_V11 = "loader-engine-v11";
    private static final String LEGACY_V12 = "loader-engine-v12";
    private static final DemoProfile PROFILE = DemoProfile.SMALL;
    private static final LocalDate END_DATE = LocalDate.of(2026, 1, 1);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-02T00:00:00Z"), ZoneOffset.UTC);
    private static final List<String> V10_PART_KEYS = List.of(
            "MASTER-DEMO-MFG", "MASTER-DEMO-WHOLESALE", "MASTER-DEMO-RETAIL");
    private static final List<String> V11_PART_KEYS = List.of(
            "MASTER-DEMO-MFG", "MASTER-DEMO-WHOLESALE", "MASTER-DEMO-RETAIL",
            "FISCAL-OPEN-DEMO-MFG", "FISCAL-OPEN-DEMO-WHOLESALE", "FISCAL-OPEN-DEMO-RETAIL");
    private static final List<String> V12_PART_KEYS = List.of(
            "MASTER-DEMO-MFG", "MASTER-DEMO-WHOLESALE", "MASTER-DEMO-RETAIL",
            "FISCAL-OPEN-DEMO-MFG", "FISCAL-OPEN-DEMO-WHOLESALE", "FISCAL-OPEN-DEMO-RETAIL",
            "B2B-HISTORY-DEMO-MFG", "B2B-HISTORY-DEMO-WHOLESALE");
    private static final String FLYWAY_LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,classpath:META-INF/kitchensink/assets/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/storefront/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,classpath:META-INF/kitchensink/payables/db/migration,"
            + "classpath:META-INF/kitchensink/treasury/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,classpath:META-INF/kitchensink/receivables/db/migration,"
            + "classpath:META-INF/kitchensink/projects/db/migration,classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/risk/db/migration,classpath:META-INF/kitchensink/subscriptions/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/manufacturing/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration,"
            + "classpath:META-INF/kitchensink/quality/db/migration,"
            + "classpath:META-INF/kitchensink/demodata/db/migration";

    @TempDir
    Path temporary;

    /** A probe part detects accidental replay of a legacy part. */
    private record CountingPart(String key, AtomicInteger calls) implements DemoPart {
        @Override
        public String title() {
            return "Legacy part " + key;
        }

        @Override
        public DemoCounts load(DemoLoadContext context) {
            calls.incrementAndGet();
            return DemoCounts.NONE;
        }
    }

    /** Completed and interrupted v10/v11/v12 records all require a fresh database after restart. */
    @Test
    void completedAndInterruptedPreviousRecipesAreRejectedWithoutWritesAfterRestart() throws Exception {
        assertLegacyLoadRejected("completed-v10", LEGACY_V10, V10_PART_KEYS, true);
        assertLegacyLoadRejected("interrupted-v10", LEGACY_V10, V10_PART_KEYS, false);
        assertLegacyLoadRejected("completed-v11", LEGACY_V11, V11_PART_KEYS, true);
        assertLegacyLoadRejected("interrupted-v11", LEGACY_V11, V11_PART_KEYS, false);
        assertLegacyLoadRejected("completed-v12", LEGACY_V12, V12_PART_KEYS, true);
        assertLegacyLoadRejected("interrupted-v12", LEGACY_V12, V12_PART_KEYS, false);
    }

    private void assertLegacyLoadRejected(String databaseName, String version, List<String> partKeys,
                                          boolean completed) throws Exception {
        Path database = database(databaseName);
        List<String> statuses = completed ? partKeys.stream().map(ignored -> "COMPLETE").toList()
                : interruptedStatuses(version, partKeys);
        try (ConfigurableApplicationContext initial = application(database).run()) {
            JdbcTemplate jdbc = initial.getBean(JdbcTemplate.class);
            PlatformService platform = initial.getBean(PlatformService.class);
            long manufacturing = createLegacyEntity(platform, "DEMO-MFG");
            if (completed || version.equals(LEGACY_V11) || version.equals(LEGACY_V12)) {
                createLegacyEntity(platform, "DEMO-WHOLESALE");
                createLegacyEntity(platform, "DEMO-RETAIL");
            }
            if (completed) {
                jdbc.update("INSERT INTO demo_seed_scenario(scenario_number, entity_id, title, expected_state, path) "
                                + "VALUES(1, ?, 'Reserved sink demand', 'Five units reserved', '/inventory/workbench')",
                        manufacturing);
            }
            insertLegacyLoad(jdbc, version, completed ? "COMPLETE" : "IN_PROGRESS", partKeys, statuses);
            if (completed) insertLegacyManifest(jdbc, version);
        }

        try (ConfigurableApplicationContext restarted = application(database).run()) {
            JdbcTemplate jdbc = restarted.getBean(JdbcTemplate.class);
            AtomicInteger partCalls = new AtomicInteger();
            JdbcDemoDataService loader = loader(restarted, partCalls, partKeys);
            DemoRun manifestBefore = loader.current(ADMIN).orElse(null);
            if (completed) {
                assertNotNull(manifestBefore);
                assertEquals(version, manifestBefore.version());
                assertEquals(legacyFingerprint(version, PROFILE, END_DATE), manifestBefore.fingerprint());
            } else {
                assertNull(manifestBefore);
            }
            DemoProgress progressBefore = loader.progress(ADMIN);
            assertEquals(statuses.stream().filter("COMPLETE"::equals).count(), progressBefore.partsCompleted());
            if (!completed) {
                int currentPart = Math.toIntExact(progressBefore.partsCompleted());
                assertEquals("Legacy part " + partKeys.get(currentPart), progressBefore.currentPart());
            }
            int entityCount = count(jdbc, "legal_entity");
            int scenarioCount = count(jdbc, "demo_seed_scenario");
            int manifestCount = count(jdbc, "demo_seed_run");
            int auditCount = count(jdbc, "organization_audit");
            Timestamp updatedAt = loadUpdatedAt(jdbc);
            List<String> partRows = partStates(jdbc);

            IllegalArgumentException mismatch = assertThrows(IllegalArgumentException.class,
                    () -> loader.seed(ADMIN, PROFILE, END_DATE));
            assertTrue(mismatch.getMessage().contains("separate database"), mismatch.getMessage());

            assertEquals(manifestBefore, loader.current(ADMIN).orElse(null));
            assertEquals(progressBefore, loader.progress(ADMIN));
            assertEquals(updatedAt, loadUpdatedAt(jdbc));
            assertEquals(partRows, partStates(jdbc));
            assertEquals(entityCount, count(jdbc, "legal_entity"));
            assertEquals(scenarioCount, count(jdbc, "demo_seed_scenario"));
            assertEquals(manifestCount, count(jdbc, "demo_seed_run"));
            assertEquals(auditCount, count(jdbc, "organization_audit"));
            assertEquals(0, partCalls.get());
        }
    }

    private static JdbcDemoDataService loader(ConfigurableApplicationContext context, AtomicInteger partCalls,
                                              List<String> partKeys) {
        List<DemoPart> parts = partKeys.stream()
                .<DemoPart>map(key -> new CountingPart(key, partCalls)).toList();
        return new JdbcDemoDataService(context.getBean(JdbcTemplate.class),
                context.getBean(PlatformTransactionManager.class), context.getBean(PlatformService.class),
                parts, CLOCK, false, false);
    }

    private void insertLegacyManifest(JdbcTemplate jdbc, String version) {
        jdbc.update("INSERT INTO demo_seed_run (id, seed_version, profile, reference_date, fingerprint, entities, "
                        + "skus, customers, suppliers, warehouses, stores, movements, purchase_orders) "
                        + "VALUES(1, ?, ?, ?, ?, 3, 1200, 800, 60, 6, 4, 66, 3)",
                version, PROFILE.name(), END_DATE, legacyFingerprint(version, PROFILE, END_DATE));
    }

    private void insertLegacyLoad(JdbcTemplate jdbc, String version, String state, List<String> partKeys,
                                  List<String> statuses) {
        Timestamp now = Timestamp.from(CLOCK.instant());
        jdbc.update("INSERT INTO demo_load(id, seed_version, profile, end_date, state, started_at, updated_at) "
                        + "VALUES(1, ?, ?, ?, ?, ?, ?)",
                version, PROFILE.name(), END_DATE, state, now, now);
        for (int ordinal = 0; ordinal < partKeys.size(); ordinal++) {
            String key = partKeys.get(ordinal);
            String status = statuses.get(ordinal);
            jdbc.update("INSERT INTO demo_load_part(part_key, ordinal, title, status, completed_at) VALUES(?, ?, ?, ?, ?)",
                    key, ordinal, "Legacy part " + key, status,
                    status.equals("COMPLETE") ? now : null);
        }
    }

    private List<String> interruptedStatuses(String version, List<String> partKeys) {
        int completed = version.equals(LEGACY_V12) ? 7 : version.equals(LEGACY_V11) ? 4 : 1;
        List<String> statuses = new ArrayList<>(partKeys.size());
        for (int item = 0; item < partKeys.size(); item++) {
            statuses.add(item < completed ? "COMPLETE" : item == completed ? "RUNNING" : "PENDING");
        }
        return List.copyOf(statuses);
    }

    /** Computes a persisted v10/v11/v12 fingerprint fixture for historical recipe parameters. */
    static String legacyFingerprint(String version, DemoProfile profile, LocalDate endDate) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest((version + "|" + profile + "|" + endDate)
                    .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Required SHA-256 is unavailable.", exception);
        }
    }

    private Path database(String name) throws Exception {
        Path file = temporary.resolve(name).resolve("kitchensink");
        Files.createDirectories(file.getParent());
        return file;
    }

    private static SpringApplicationBuilder application(Path database) {
        String url = "jdbc:h2:file:" + database.toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=1000";
        return new SpringApplicationBuilder(DemoDataTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + url,
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + FLYWAY_LOCATIONS,
                        "spring.aop.proxy-target-class=false", "kitchensink.demo.allow-tiny=true");
    }

    private static Timestamp loadUpdatedAt(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT updated_at FROM demo_load WHERE id = 1", Timestamp.class);
    }

    private static String loadState(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT state FROM demo_load WHERE id = 1", String.class);
    }

    private static List<String> partStates(JdbcTemplate jdbc) {
        return jdbc.queryForList("SELECT part_key || ':' || status FROM demo_load_part ORDER BY ordinal", String.class);
    }

    private static int count(JdbcTemplate jdbc, String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private static long createLegacyEntity(PlatformService platform, String code) {
        platform.createLegalEntity(ADMIN, code, "Legacy " + code, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow(() -> new IllegalStateException("Created entity is not listed: " + code)).id();
    }
}