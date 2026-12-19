// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.WorkCenterRate;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateRequest;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC persistence adapter for immutable, entity-scoped work-center cost rates. */
public class JdbcWorkCenterRateService implements WorkCenterRateService {
    private static final RowMapper<StoredRate> RATE_MAPPER = (rs, row) -> new StoredRate(
            new WorkCenterRate(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("work_center_id"),
                    rs.getDate("effective_from").toLocalDate(), rs.getString("currency"),
                    rs.getBigDecimal("hourly_rate"), rs.getBigDecimal("overhead_percent"),
                    Instant.parse(rs.getString("recorded_at")), rs.getString("recorded_by")),
            rs.getString("request_fingerprint"));

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final Clock clock;

    /** Creates the adapter using public Platform contracts, transaction-aware JDBC and a controlled clock.
     *
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit operations
     * @param clock deterministic UTC source for rate audit timestamps
     */
    public JdbcWorkCenterRateService(JdbcTemplate jdbc, PlatformService platform, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public WorkCenterRate createRate(Actor actor, long entityId, WorkCenterRateRequest request) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        Objects.requireNonNull(request, "request");
        requireWorkCenter(entityId, request.workCenterId());

        String fingerprint = fingerprint(request);
        StoredRate existing = findByRequestKey(entityId, request.requestKey());
        if (existing != null) {
            if (!existing.fingerprint().equals(fingerprint)) {
                throw new IllegalArgumentException("Work-center rate request key was reused with different content");
            }
            return existing.rate();
        }
        if (effectiveDateExists(entityId, request.workCenterId(), request.effectiveFrom())) {
            throw new IllegalArgumentException("A work-center rate already exists for that effective date");
        }

        Instant recordedAt = clock.instant();
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO manufacturing_work_center_rate"
                    + " (entity_id, work_center_id, effective_from, currency, hourly_rate, overhead_percent,"
                    + " request_key, request_fingerprint, recorded_at, recorded_by)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setLong(2, request.workCenterId());
            statement.setDate(3, Date.valueOf(request.effectiveFrom()));
            statement.setString(4, entity.currency());
            statement.setBigDecimal(5, request.hourlyRate());
            statement.setBigDecimal(6, request.overheadPercent());
            statement.setString(7, request.requestKey());
            statement.setString(8, fingerprint);
            statement.setString(9, recordedAt.toString());
            statement.setString(10, actor.id());
            return statement;
        }, key);
        Number generatedId = key.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("Database did not return a work-center rate identifier");
        }

        WorkCenterRate created = loadRate(entityId, generatedId.longValue());
        platform.recordAuditEvent(actor, "Manufacturing work center rate created: " + created.id()
                + " for work center " + created.workCenterId() + " effective " + created.effectiveFrom());
        return created;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public WorkCenterRate rateInForce(Actor actor, long entityId, long workCenterId, LocalDate on) {
        Objects.requireNonNull(actor, "actor");
        platform.legalEntity(actor, entityId);
        if (workCenterId < 1) {
            throw new IllegalArgumentException("Work-center identifier must be positive");
        }
        Objects.requireNonNull(on, "on");
        requireWorkCenter(entityId, workCenterId);
        List<StoredRate> matches = jdbc.query("SELECT id, entity_id, work_center_id, effective_from, currency,"
                        + " hourly_rate, overhead_percent, request_fingerprint, recorded_at, recorded_by"
                        + " FROM manufacturing_work_center_rate WHERE entity_id = ? AND work_center_id = ?"
                        + " AND effective_from <= ? ORDER BY effective_from DESC LIMIT 1",
                RATE_MAPPER, entityId, workCenterId, Date.valueOf(on));
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("No work-center rate is effective for this entity and date");
        }
        return matches.getFirst().rate();
    }

    private void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator may change work-center rates");
        }
    }

    private void requireWorkCenter(long entityId, long workCenterId) {
        if (workCenterId < 1) {
            throw new IllegalArgumentException("Work-center identifier must be positive");
        }
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_work_center"
                + " WHERE entity_id = ? AND id = ?", Integer.class, entityId, workCenterId);
        if (count == null || count == 0) {
            throw new IllegalArgumentException("Work center not found in this legal entity");
        }
    }

    private StoredRate findByRequestKey(long entityId, String requestKey) {
        List<StoredRate> rates = jdbc.query("SELECT id, entity_id, work_center_id, effective_from, currency,"
                        + " hourly_rate, overhead_percent, request_fingerprint, recorded_at, recorded_by"
                        + " FROM manufacturing_work_center_rate WHERE entity_id = ? AND request_key = ?",
                RATE_MAPPER, entityId, requestKey);
        return rates.isEmpty() ? null : rates.getFirst();
    }

    private boolean effectiveDateExists(long entityId, long workCenterId, LocalDate effectiveFrom) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_work_center_rate"
                        + " WHERE entity_id = ? AND work_center_id = ? AND effective_from = ?",
                Integer.class, entityId, workCenterId, Date.valueOf(effectiveFrom));
        return count != null && count > 0;
    }

    private WorkCenterRate loadRate(long entityId, long rateId) {
        List<StoredRate> rates = jdbc.query("SELECT id, entity_id, work_center_id, effective_from, currency,"
                        + " hourly_rate, overhead_percent, request_fingerprint, recorded_at, recorded_by"
                        + " FROM manufacturing_work_center_rate WHERE entity_id = ? AND id = ?",
                RATE_MAPPER, entityId, rateId);
        if (rates.isEmpty()) {
            throw new IllegalStateException("Created work-center rate was not found in its legal entity");
        }
        return rates.getFirst().rate();
    }

    private String fingerprint(WorkCenterRateRequest request) {
        String content = request.workCenterId() + "\n" + request.effectiveFrom() + "\n"
                + request.hourlyRate().setScale(4).toPlainString() + "\n"
                + request.overheadPercent().setScale(4).toPlainString();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private record StoredRate(WorkCenterRate rate, String fingerprint) {}
}