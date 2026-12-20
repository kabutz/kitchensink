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

/** File-H2 restart regressions for rejecting completed and interrupted v10 recipes. */
class DemoDataLegacyRecipeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final String LEGACY_VERSION = "loader-engine-v10";
    private static final DemoProfile PROFILE = DemoProfile.SMALL;
    private static final LocalDate END_DATE = LocalDate.of(2026, 1, 1);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-02T00:00:00Z"), ZoneOffset.UTC);
    private static final List<String> LEGACY_PART_KEYS = List.of(
            "MASTER-DEMO-MFG", "MASTER-DEMO-WHOLESALE", "MASTER-DEMO-RETAIL");
    private static final String FLYWAY_LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/projects/db/migration,classpath:META-INF/kitchensink/workforce/db/migration,"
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

    /** Completed and interrupted v10 records both require a fresh database after restart. */
    @Test
    void completedAndInterruptedV10LoadsAreRejectedWithoutWritesAfterRestart() throws Exception {
        assertLegacyLoadRejected("completed-v10", true);
        assertLegacyLoadRejected("interrupted-v10", false);
    }

    private void assertLegacyLoadRejected(String databaseName, boolean completed) throws Exception {
        Path database = database(databaseName);
        List<String> statuses = completed ? List.of("COMPLETE", "COMPLETE", "COMPLETE")
                : List.of("COMPLETE", "RUNNING", "PENDING");
        try (ConfigurableApplicationContext initial = application(database).run()) {
            JdbcTemplate jdbc = initial.getBean(JdbcTemplate.class);
            PlatformService platform = initial.getBean(PlatformService.class);
            long manufacturing = createLegacyEntity(platform, "DEMO-MFG");
            if (completed) {
                createLegacyEntity(platform, "DEMO-WHOLESALE");
                createLegacyEntity(platform, "DEMO-RETAIL");
                jdbc.update("INSERT INTO demo_seed_scenario(scenario_number, entity_id, title, expected_state, path) "
                                + "VALUES(1, ?, 'Reserved sink demand', 'Five units reserved', '/inventory/workbench')",
                        manufacturing);
            }
            insertLegacyLoad(jdbc, completed ? "COMPLETE" : "IN_PROGRESS", statuses);
            if (completed) insertLegacyManifest(jdbc);
        }

        try (ConfigurableApplicationContext restarted = application(database).run()) {
            JdbcTemplate jdbc = restarted.getBean(JdbcTemplate.class);
            AtomicInteger partCalls = new AtomicInteger();
            JdbcDemoDataService loader = loader(restarted, partCalls);
            DemoRun manifestBefore = loader.current(ADMIN).orElse(null);
            if (completed) {
                assertNotNull(manifestBefore);
                assertEquals(LEGACY_VERSION, manifestBefore.version());
                assertEquals(legacyFingerprint(PROFILE, END_DATE), manifestBefore.fingerprint());
            } else {
                assertNull(manifestBefore);
            }
            DemoProgress progressBefore = loader.progress(ADMIN);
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

    private static JdbcDemoDataService loader(ConfigurableApplicationContext context, AtomicInteger partCalls) {
        List<DemoPart> parts = LEGACY_PART_KEYS.stream()
                .<DemoPart>map(key -> new CountingPart(key, partCalls)).toList();
        return new JdbcDemoDataService(context.getBean(JdbcTemplate.class),
                context.getBean(PlatformTransactionManager.class), context.getBean(PlatformService.class),
                parts, CLOCK, false);
    }

    private void insertLegacyManifest(JdbcTemplate jdbc) {
        jdbc.update("INSERT INTO demo_seed_run VALUES(1, ?, ?, ?, ?, 3, 1200, 800, 60, 6, 4, 66, 3)",
                LEGACY_VERSION, PROFILE.name(), END_DATE, legacyFingerprint(PROFILE, END_DATE));
    }

    private void insertLegacyLoad(JdbcTemplate jdbc, String state, List<String> statuses) {
        Timestamp now = Timestamp.from(CLOCK.instant());
        jdbc.update("INSERT INTO demo_load(id, seed_version, profile, end_date, state, started_at, updated_at) "
                        + "VALUES(1, ?, ?, ?, ?, ?, ?)",
                LEGACY_VERSION, PROFILE.name(), END_DATE, state, now, now);
        for (int ordinal = 0; ordinal < LEGACY_PART_KEYS.size(); ordinal++) {
            String key = LEGACY_PART_KEYS.get(ordinal);
            String status = statuses.get(ordinal);
            jdbc.update("INSERT INTO demo_load_part(part_key, ordinal, title, status, completed_at) VALUES(?, ?, ?, ?, ?)",
                    key, ordinal, "Legacy part " + key, status,
                    status.equals("COMPLETE") ? now : null);
        }
    }

    /** Computes the persisted v10 fingerprint fixture for the supplied historical recipe parameters. */
    static String legacyFingerprint(DemoProfile profile, LocalDate endDate) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest((LEGACY_VERSION + "|" + profile + "|" + endDate)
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