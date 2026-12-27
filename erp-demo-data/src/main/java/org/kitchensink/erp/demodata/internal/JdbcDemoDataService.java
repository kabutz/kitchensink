// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoProgress;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.demodata.api.DemoScenario;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Demo-data load engine (REQ-0002-R1 to R4). A load is an ordered list of {@link DemoPart}s. Each part runs in its own
 * transaction together with its persisted status, so it either commits completely or leaves nothing behind. Progress
 * is committed independently and can be read while a part loads. A failed or interrupted load keeps its committed parts
 * and is continued by repeating the call; the manifest is written only after every part has committed.
 * <p>Serialization uses a lock inside this process, which matches the single-process file-H2 deployment.</p>
 */
public class JdbcDemoDataService implements DemoDataService {
    /** Loader version recorded in the manifest and in the seed fingerprint. */
    static final String VERSION = "loader-engine-v34";
    private static final int MAX_FAILURE = 500;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate required;
    private final TransactionTemplate independent;
    private final PlatformService platform;
    private final List<DemoPart> parts;
    private final Clock clock;
    private final boolean allowTestOnlySizes;
    private final boolean allowManualLargeProfileRun;
    private final ReentrantLock loadLock = new ReentrantLock();

    /**
     * Captures persistence, the ordered parts and the controlled clock.
     * @param jdbc transaction-aware JDBC access for the load tables
     * @param transactionManager transaction manager shared with the owning modules
     * @param platform administrator check and audit trail
     * @param parts ordered parts; their keys must be unique and at most 60 characters
     * @param clock controlled clock; the wall clock is never read directly
     * @param allowTestOnlySizes whether the test-only TINY size may be loaded (tests only)
     * @param allowManualLargeProfileRun whether an owner-authorized manual Big/Huge run is enabled
     */
    public JdbcDemoDataService(JdbcTemplate jdbc, PlatformTransactionManager transactionManager,
                               PlatformService platform, List<DemoPart> parts, Clock clock,
                               boolean allowTestOnlySizes, boolean allowManualLargeProfileRun) {
        this.jdbc = jdbc;
        this.required = new TransactionTemplate(transactionManager);
        this.independent = new TransactionTemplate(transactionManager);
        this.independent.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.platform = platform;
        this.parts = List.copyOf(parts);
        this.clock = clock;
        this.allowTestOnlySizes = allowTestOnlySizes;
        this.allowManualLargeProfileRun = allowManualLargeProfileRun;
        if (this.parts.stream().map(DemoPart::key).distinct().count() != this.parts.size()) {
            throw new IllegalArgumentException("Demo part keys must be unique.");
        }
    }

    /** {@inheritDoc} */
    @Override
    public DemoRun seed(Actor actor, DemoProfile profile, LocalDate endDate) {
        authorize(actor);
        if (profile == null || endDate == null || endDate.getYear() < 2000 || endDate.getYear() > 2099) {
            throw new IllegalArgumentException("Select a size and an end date between 2000 and 2099.");
        }
        if (profile.testOnly() && !allowTestOnlySizes) {
            throw new IllegalArgumentException("The " + profile + " size is for automated tests only.");
        }
        if (endDate.isAfter(defaultEndDate())) {
            throw new IllegalArgumentException("The end date cannot be in the future.");
        }
        loadLock.lock();
        try {
            Optional<DemoRun> previous = current(actor);
            if (previous.isPresent()) {
                return sameParameters(previous.orElseThrow(), profile, endDate);
            }
            if (!profile.availableForManualRun(allowManualLargeProfileRun)) {
                throw new IllegalArgumentException("The " + profile + " size is not available yet.");
            }
            startOrContinue(profile, endDate);
            DemoLoadContext context = new DemoLoadContext(actor, profile, endDate, clock, VERSION, this::registerScenario);
            for (DemoPart part : parts) {
                runPart(part, context);
            }
            return complete(actor, profile, endDate);
        } finally {
            loadLock.unlock();
        }
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public Optional<DemoRun> current(Actor actor) {
        authorize(actor);
        List<DemoScenario> scenarios = jdbc.query("SELECT * FROM demo_seed_scenario ORDER BY scenario_number",
                (rs, row) -> new DemoScenario(rs.getInt("scenario_number"), rs.getLong("entity_id"),
                        rs.getString("title"), rs.getString("expected_state"), rs.getString("path")));
        return jdbc.query("SELECT * FROM demo_seed_run WHERE id = 1", (rs, row) -> new DemoRun(
                rs.getString("seed_version"), DemoProfile.valueOf(rs.getString("profile")),
                rs.getDate("reference_date").toLocalDate(), rs.getString("fingerprint"),
                rs.getInt("entities"), rs.getInt("skus"), rs.getInt("customers"), rs.getInt("suppliers"),
                rs.getInt("warehouses"), rs.getInt("stores"), rs.getInt("movements"),
                rs.getInt("purchase_orders"), rs.getInt("sales_orders"), rs.getInt("receivable_invoices"),
                rs.getInt("receivable_payments"), rs.getInt("payable_invoices"),
                rs.getInt("payable_payments"), rs.getInt("subscriptions"),
                rs.getInt("subscription_invoices"), rs.getInt("subscription_payments"),
                rs.getInt("fixed_assets"), rs.getInt("sales_returns"), rs.getInt("fulfillment_returns"),
                rs.getInt("customer_return_dispositions"), rs.getInt("receivable_credits"),
                rs.getInt("receivable_refunds"), rs.getInt("service_tickets"),
                rs.getInt("production_orders"), scenarios)).stream().findFirst();
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public DemoProgress progress(Actor actor) {
        authorize(actor);
        record LoadRow(String state, String failure, Instant startedAt, Instant updatedAt) {}
        List<LoadRow> load = jdbc.query("SELECT state, failure, started_at, updated_at FROM demo_load WHERE id = 1",
                (rs, row) -> new LoadRow(rs.getString("state"), rs.getString("failure"),
                        rs.getTimestamp("started_at").toInstant(), rs.getTimestamp("updated_at").toInstant()));
        if (load.isEmpty()) {
            return new DemoProgress("NOT_STARTED", "", 0, 0, 0, 0.0, "", Duration.ZERO);
        }
        record PartRow(String title, String status, long items) {}
        List<PartRow> rows = jdbc.query("SELECT title, status, entities + skus + customers + suppliers + warehouses "
                        + "+ stores + movements + purchase_orders + sales_orders + receivable_invoices "
                        + "+ receivable_payments + payable_invoices + payable_payments + subscriptions "
                        + "+ subscription_invoices + subscription_payments + fixed_assets + sales_returns "
                        + "+ fulfillment_returns + customer_return_dispositions + receivable_credits "
                        + "+ receivable_refunds + service_tickets + production_orders + items AS total "
                        + "FROM demo_load_part ORDER BY ordinal",
                (rs, row) -> new PartRow(rs.getString("title"), rs.getString("status"), rs.getLong("total")));
        int completed = (int) rows.stream().filter(part -> part.status().equals("COMPLETE")).count();
        long items = rows.stream().filter(part -> part.status().equals("COMPLETE")).mapToLong(PartRow::items).sum();
        LoadRow currentLoad = load.getFirst();
        String state = currentLoad.state();
        String current = rows.stream().filter(part -> !part.status().equals("COMPLETE")).findFirst()
                .map(PartRow::title).orElse("");
        double fraction = rows.isEmpty() ? 0.0 : (double) completed / rows.size();
        String failure = currentLoad.failure() == null ? "" : currentLoad.failure();
        Instant end = state.equals("IN_PROGRESS") ? clock.instant() : currentLoad.updatedAt();
        Duration elapsed = Duration.between(currentLoad.startedAt(), end);
        if (elapsed.isNegative()) elapsed = Duration.ZERO;
        return new DemoProgress(state, current, completed, rows.size(), items, fraction, failure, elapsed);
    }

    /** {@inheritDoc} */
    @Override
    public LocalDate defaultEndDate() {
        return LocalDate.now(clock);
    }

    private DemoRun sameParameters(DemoRun run, DemoProfile profile, LocalDate endDate) {
        if (run.profile() != profile || !run.referenceDate().equals(endDate) || !run.version().equals(VERSION)) {
            throw new IllegalArgumentException("Demo data already exists with different parameters; use a separate database.");
        }
        return run;
    }

    /** Records a new load, or verifies that an unfinished one has the same size, end date and parts. */
    private void startOrContinue(DemoProfile profile, LocalDate endDate) {
        independent.executeWithoutResult(status -> {
            Timestamp now = Timestamp.from(clock.instant());
            List<String[]> existing = jdbc.query("SELECT seed_version, profile, end_date FROM demo_load WHERE id = 1",
                    (rs, row) -> new String[]{rs.getString(1), rs.getString(2), rs.getDate(3).toLocalDate().toString()});
            if (existing.isEmpty()) {
                jdbc.update("INSERT INTO demo_load(id, seed_version, profile, end_date, state, started_at, updated_at) "
                        + "VALUES(1, ?, ?, ?, 'IN_PROGRESS', ?, ?)", VERSION, profile.name(), endDate, now, now);
                for (int ordinal = 0; ordinal < parts.size(); ordinal++) {
                    jdbc.update("INSERT INTO demo_load_part(part_key, ordinal, title, status) VALUES(?, ?, ?, 'PENDING')",
                            parts.get(ordinal).key(), ordinal, parts.get(ordinal).title());
                }
                return;
            }
            String[] started = existing.getFirst();
            List<String> storedKeys = jdbc.queryForList("SELECT part_key FROM demo_load_part ORDER BY ordinal",
                    String.class);
            if (!started[0].equals(VERSION) || !started[1].equals(profile.name())
                    || !started[2].equals(endDate.toString())
                    || !storedKeys.equals(parts.stream().map(DemoPart::key).toList())) {
                throw new IllegalArgumentException(
                        "An unfinished demo load has different parameters; use a separate database.");
            }
            jdbc.update("UPDATE demo_load SET state = 'IN_PROGRESS', failure = NULL, updated_at = ? WHERE id = 1", now);
        });
    }

    /** Runs one part in its own transaction; a failure rolls the part back and is recorded for the next attempt. */
    private void runPart(DemoPart part, DemoLoadContext context) {
        String status = jdbc.queryForObject("SELECT status FROM demo_load_part WHERE part_key = ?", String.class,
                part.key());
        if ("COMPLETE".equals(status)) {
            return;
        }
        independent.executeWithoutResult(s -> jdbc.update(
                "UPDATE demo_load_part SET status = 'RUNNING', failure = NULL WHERE part_key = ?", part.key()));
        try {
            required.executeWithoutResult(s -> {
                DemoCounts counts = part.load(context);
                jdbc.update("UPDATE demo_load_part SET status = 'COMPLETE', entities = ?, skus = ?, customers = ?, "
                                + "suppliers = ?, warehouses = ?, stores = ?, movements = ?, purchase_orders = ?, "
                                + "sales_orders = ?, receivable_invoices = ?, receivable_payments = ?, "
                                + "payable_invoices = ?, payable_payments = ?, subscriptions = ?, "
                                + "subscription_invoices = ?, subscription_payments = ?, fixed_assets = ?, "
                                + "sales_returns = ?, fulfillment_returns = ?, customer_return_dispositions = ?, "
                                + "receivable_credits = ?, receivable_refunds = ?, service_tickets = ?, "
                                + "production_orders = ?, items = ?, failure = NULL, "
                                + "completed_at = ? WHERE part_key = ?",
                        counts.entities(), counts.skus(), counts.customers(), counts.suppliers(),
                        counts.warehouses(), counts.stores(), counts.movements(), counts.purchaseOrders(),
                        counts.salesOrders(), counts.receivableInvoices(), counts.receivablePayments(),
                        counts.payableInvoices(), counts.payablePayments(), counts.subscriptions(),
                        counts.subscriptionInvoices(), counts.subscriptionPayments(), counts.fixedAssets(),
                        counts.salesReturns(), counts.fulfillmentReturns(), counts.customerReturnDispositions(),
                        counts.receivableCredits(), counts.receivableRefunds(), counts.serviceTickets(),
                        counts.productionOrders(), counts.items(),
                        Timestamp.from(clock.instant()), part.key());
            });
        } catch (RuntimeException failure) {
            recordFailure(part.key(), failure);
            throw failure;
        }
    }

    /** Writes the manifest, after every part has committed, in one transaction with the completion audit. */
    private DemoRun complete(Actor actor, DemoProfile profile, LocalDate endDate) {
        try {
            required.executeWithoutResult(status -> {
                int[] sums = jdbc.queryForObject("SELECT COALESCE(SUM(entities), 0), COALESCE(SUM(skus), 0), "
                                + "COALESCE(SUM(customers), 0), COALESCE(SUM(suppliers), 0), "
                                + "COALESCE(SUM(warehouses), 0), COALESCE(SUM(stores), 0), "
                                + "COALESCE(SUM(movements), 0), COALESCE(SUM(purchase_orders), 0), "
                                + "COALESCE(SUM(sales_orders), 0), COALESCE(SUM(receivable_invoices), 0), "
                                + "COALESCE(SUM(receivable_payments), 0), COALESCE(SUM(payable_invoices), 0), "
                                + "COALESCE(SUM(payable_payments), 0), COALESCE(SUM(subscriptions), 0), "
                                + "COALESCE(SUM(subscription_invoices), 0), COALESCE(SUM(subscription_payments), 0), "
                                + "COALESCE(SUM(fixed_assets), 0), COALESCE(SUM(sales_returns), 0), "
                                + "COALESCE(SUM(fulfillment_returns), 0), "
                                + "COALESCE(SUM(customer_return_dispositions), 0), "
                                + "COALESCE(SUM(receivable_credits), 0), COALESCE(SUM(receivable_refunds), 0), "
                                + "COALESCE(SUM(service_tickets), 0), COALESCE(SUM(production_orders), 0) "
                                + "FROM demo_load_part",
                        (rs, row) -> new int[]{rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getInt(5),
                                rs.getInt(6), rs.getInt(7), rs.getInt(8), rs.getInt(9), rs.getInt(10), rs.getInt(11),
                                rs.getInt(12), rs.getInt(13), rs.getInt(14), rs.getInt(15), rs.getInt(16),
                                rs.getInt(17), rs.getInt(18), rs.getInt(19), rs.getInt(20), rs.getInt(21),
                                rs.getInt(22), rs.getInt(23), rs.getInt(24)});
                jdbc.update("INSERT INTO demo_seed_run (id, seed_version, profile, reference_date, fingerprint, "
                                + "entities, skus, customers, suppliers, warehouses, stores, movements, purchase_orders, "
                                + "sales_orders, receivable_invoices, receivable_payments, payable_invoices, "
                                + "payable_payments, subscriptions, subscription_invoices, subscription_payments, "
                                + "fixed_assets, sales_returns, fulfillment_returns, customer_return_dispositions, "
                                + "receivable_credits, receivable_refunds, service_tickets, production_orders) "
                                + "VALUES(1, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", VERSION,
                        profile.name(), endDate, fingerprint(profile, endDate), sums[0], sums[1], sums[2], sums[3],
                        sums[4], sums[5], sums[6], sums[7], sums[8], sums[9], sums[10], sums[11], sums[12], sums[13],
                        sums[14], sums[15], sums[16], sums[17], sums[18], sums[19], sums[20], sums[21], sums[22],
                        sums[23]);
                jdbc.update("UPDATE demo_load SET state = 'COMPLETE', failure = NULL, updated_at = ? WHERE id = 1",
                        Timestamp.from(clock.instant()));
                platform.recordAuditEvent(actor, "Completed fictional demo load " + VERSION + " " + profile
                        + " ending " + endDate);
            });
        } catch (RuntimeException failure) {
            recordFailure(null, failure);
            throw failure;
        }
        return current(actor).orElseThrow();
    }

    private void recordFailure(String partKey, RuntimeException failure) {
        String message = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
        String text = message.length() > MAX_FAILURE ? message.substring(0, MAX_FAILURE) : message;
        try {
            independent.executeWithoutResult(status -> {
                if (partKey != null) {
                    jdbc.update("UPDATE demo_load_part SET status = 'FAILED', failure = ? WHERE part_key = ?",
                            text, partKey);
                }
                jdbc.update("UPDATE demo_load SET state = 'FAILED', failure = ?, updated_at = ? WHERE id = 1",
                        text, Timestamp.from(clock.instant()));
            });
        } catch (RuntimeException secondary) {
            failure.addSuppressed(secondary);
        }
    }

    /** Adds a numbered guided scenario inside the registering part's transaction. */
    private void registerScenario(DemoScenario scenario) {
        jdbc.update("INSERT INTO demo_seed_scenario(scenario_number, entity_id, title, expected_state, path) "
                + "VALUES((SELECT COALESCE(MAX(scenario_number), 0) + 1 FROM demo_seed_scenario), ?, ?, ?, ?)",
                scenario.entityId(), scenario.title(), scenario.expected(), scenario.path());
    }

    /** Rejects forged/stale administrator personas before reading global seed metadata. */
    private void authorize(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN || !platform.localActor(actor.id()).equals(actor)) {
            throw new SecurityException("Only a registered local administrator may load or inspect demo data.");
        }
    }

    /** Hashes the deterministic recipe identity, not database-generated IDs or elapsed time. */
    private static String fingerprint(DemoProfile profile, LocalDate date) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest((VERSION + "|" + profile + "|" + date).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Required SHA-256 is unavailable.", ex);
        }
    }
}
