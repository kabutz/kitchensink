// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceEmployee;
import org.kitchensink.erp.workforce.api.WorkforceExpenseClaim;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementLine;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementRun;
import org.kitchensink.erp.workforce.api.WorkforceExpenseReimbursementStatus;
import org.kitchensink.erp.workforce.api.WorkforceLeaveBalance;
import org.kitchensink.erp.workforce.api.WorkforceLeaveRequest;
import org.kitchensink.erp.workforce.api.WorkforcePayrollLine;
import org.kitchensink.erp.workforce.api.WorkforcePayrollRun;
import org.kitchensink.erp.workforce.api.WorkforcePayrollStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointment;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentRequest;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentSkillRequirement;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentStatus;
import org.kitchensink.erp.workforce.api.WorkforceShift;
import org.kitchensink.erp.workforce.api.WorkforceShiftStatus;
import org.kitchensink.erp.workforce.api.WorkforceSkillAssessment;
import org.kitchensink.erp.workforce.api.WorkforceSkillLevel;
import org.kitchensink.erp.workforce.api.WorkforceTeam;
import org.kitchensink.erp.workforce.api.WorkforceTimeEntry;
import org.kitchensink.erp.workforce.api.WorkforceTimeEntryCorrection;
import org.kitchensink.erp.workforce.api.WorkforceTimeEntryReversal;
import org.kitchensink.erp.workforce.api.WorkforceUtilizationEmployee;
import org.kitchensink.erp.workforce.api.WorkforceUtilizationEmployeePage;
import org.kitchensink.erp.workforce.api.WorkforceUtilizationTotals;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC implementation for fictional workforce workflows and externally posted source snapshots. */
public class JdbcWorkforceService implements WorkforceService {
    private static final BigDecimal MAX_EXPENSE = new BigDecimal("500.00");
    private static final BigDecimal ILLUSTRATIVE_WITHHOLDING_RATE = new BigDecimal("0.10");
    private static final RowMapper<WorkforceEmployee> EMPLOYEE_ROW = (rs, row) -> new WorkforceEmployee(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("team_id"), rs.getString("reference"),
            rs.getString("display_name"), rs.getBigDecimal("hourly_rate"), rs.getInt("annual_leave_days"),
            rs.getString("currency"), rs.getBoolean("active"));
    private static final RowMapper<WorkforceTeam> TEAM_ROW = (rs, row) -> new WorkforceTeam(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getString("reference"), rs.getString("name"));
    private static final RowMapper<WorkforceSkillAssessment> SKILL_ASSESSMENT_ROW = (rs, row) -> {
        java.sql.Date validUntil = rs.getDate("valid_until");
        return new WorkforceSkillAssessment(rs.getLong("id"), rs.getLong("entity_id"),
                rs.getLong("employee_id"), rs.getString("skill_reference"), rs.getString("skill_name"),
                WorkforceSkillLevel.valueOf(rs.getString("proficiency_level")),
                rs.getDate("assessed_on").toLocalDate(), validUntil == null ? null : validUntil.toLocalDate(),
                rs.getString("idempotency_key"), rs.getString("assessed_by"),
                rs.getObject("recorded_at", OffsetDateTime.class).toInstant());
    };
    private static final Pattern APPOINTMENT_KEY = Pattern.compile("[a-z0-9][a-z0-9:_.-]{0,99}");
    private static final RowMapper<WorkforceServiceAppointment> APPOINTMENT_ROW = (rs, row) -> {
        Integer startInput = (Integer) rs.getObject("start_offset_input_seconds");
        Integer endInput = (Integer) rs.getObject("end_offset_input_seconds");
        OffsetDateTime cancelledAt = rs.getObject("cancelled_at", OffsetDateTime.class);
        return new WorkforceServiceAppointment(rs.getLong("id"), rs.getLong("entity_id"),
                rs.getLong("employee_id"), rs.getLong("service_ticket_id"),
                rs.getString("skill_mapping_revision"), List.of(),
                rs.getObject("starts_at", LocalDateTime.class),
                startInput == null ? null : ZoneOffset.ofTotalSeconds(startInput),
                rs.getObject("ends_at", LocalDateTime.class),
                endInput == null ? null : ZoneOffset.ofTotalSeconds(endInput),
                ZoneId.of(rs.getString("zone_id")),
                ZoneOffset.ofTotalSeconds(rs.getInt("start_offset_seconds")),
                ZoneOffset.ofTotalSeconds(rs.getInt("end_offset_seconds")),
                rs.getObject("start_instant", OffsetDateTime.class).toInstant(),
                rs.getObject("end_instant", OffsetDateTime.class).toInstant(),
                WorkforceServiceAppointmentStatus.valueOf(rs.getString("status")), rs.getString("create_key"),
                rs.getString("created_by"), rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getString("cancel_key"), rs.getString("cancel_reason"), rs.getString("cancelled_by"),
                cancelledAt == null ? null : cancelledAt.toInstant());
    };
    private static final RowMapper<WorkforceShift> SHIFT_ROW = (rs, row) -> new WorkforceShift(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("employee_id"),
            rs.getObject("starts_at", LocalDateTime.class), rs.getObject("ends_at", LocalDateTime.class),
            WorkforceShiftStatus.valueOf(rs.getString("status")),
            rs.getObject("created_at", OffsetDateTime.class).toInstant());
    private static final RowMapper<WorkforceLeaveRequest> LEAVE_ROW = (rs, row) ->
            new WorkforceLeaveRequest(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("employee_id"),
                    rs.getString("reference"), rs.getDate("starts_on").toLocalDate(),
                    rs.getDate("ends_on").toLocalDate(), rs.getInt("leave_days"), rs.getString("reason"),
                    WorkforceApprovalStatus.valueOf(rs.getString("status")), rs.getString("decided_by"),
                    rs.getString("decision_note"), rs.getObject("created_at", OffsetDateTime.class).toInstant());
    private static final RowMapper<WorkforceTimeEntry> TIME_ROW = (rs, row) ->
            new WorkforceTimeEntry(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("employee_id"),
                    rs.getString("reference"), rs.getDate("work_date").toLocalDate(),
                    rs.getBigDecimal("hours"), rs.getString("project_reference"), rs.getString("task_reference"),
                    WorkforceApprovalStatus.valueOf(rs.getString("status")), rs.getString("decided_by"),
                    rs.getString("decision_note"),
                    rs.getObject("created_at", OffsetDateTime.class).toInstant());
    private static final RowMapper<WorkforceTimeEntryCorrection> TIME_CORRECTION_ROW = (rs, row) ->
            new WorkforceTimeEntryCorrection(rs.getLong("id"), rs.getLong("entity_id"),
                    rs.getLong("time_entry_id"), rs.getDate("previous_work_date").toLocalDate(),
                    rs.getBigDecimal("previous_hours"), rs.getString("previous_project_reference"),
                    rs.getString("previous_task_reference"), rs.getDate("corrected_work_date").toLocalDate(),
                    rs.getBigDecimal("corrected_hours"), rs.getString("corrected_project_reference"),
                    rs.getString("corrected_task_reference"), rs.getString("reason"),
                    rs.getString("idempotency_key"), rs.getString("corrected_by"),
                    rs.getObject("corrected_at", OffsetDateTime.class).toInstant());
    private static final String TIME_REVERSAL_SELECT = """
            SELECT r.id, r.entity_id, r.time_entry_id, t.employee_id, t.reference AS time_entry_reference,
                t.work_date, t.hours, t.project_reference, t.task_reference, r.reason, r.idempotency_key,
                r.reversed_by, r.reversed_at
            FROM workforce_time_entry_reversal r JOIN workforce_time_entry t
                ON t.entity_id = r.entity_id AND t.id = r.time_entry_id
            """;
    private static final RowMapper<WorkforceTimeEntryReversal> TIME_REVERSAL_ROW = (rs, row) ->
            new WorkforceTimeEntryReversal(rs.getLong("id"), rs.getLong("entity_id"),
                    rs.getLong("time_entry_id"), rs.getLong("employee_id"), rs.getString("time_entry_reference"),
                    rs.getDate("work_date").toLocalDate(), rs.getBigDecimal("hours"),
                    rs.getString("project_reference"), rs.getString("task_reference"), rs.getString("reason"),
                    rs.getString("idempotency_key"), rs.getString("reversed_by"),
                    rs.getObject("reversed_at", OffsetDateTime.class).toInstant());
    private static final RowMapper<WorkforceExpenseClaim> EXPENSE_ROW = (rs, row) ->
            new WorkforceExpenseClaim(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("employee_id"),
                    rs.getString("reference"), rs.getDate("incurred_on").toLocalDate(), rs.getString("category"),
                    rs.getString("description"), rs.getString("receipt_reference"), rs.getBigDecimal("amount"),
                    rs.getString("currency"), WorkforceApprovalStatus.valueOf(rs.getString("status")),
                    rs.getString("decided_by"), rs.getString("decision_note"),
                    rs.getObject("created_at", OffsetDateTime.class).toInstant());
    private static final RowMapper<WorkforceExpenseReimbursementRun> REIMBURSEMENT_RUN_ROW = (rs, row) -> {
        OffsetDateTime approvedAt = rs.getObject("approved_at", OffsetDateTime.class);
        OffsetDateTime cancelledAt = rs.getObject("cancelled_at", OffsetDateTime.class);
        Long postedJournalId = rs.getObject("posted_journal_id", Long.class);
        Long reversalJournalId = rs.getObject("reversal_journal_id", Long.class);
        WorkforceExpenseReimbursementStatus status = WorkforceExpenseReimbursementStatus.valueOf(
                rs.getString("status"));
        if (reversalJournalId != null) {
            status = WorkforceExpenseReimbursementStatus.REVERSED;
        } else if (postedJournalId != null) {
            status = WorkforceExpenseReimbursementStatus.POSTED;
        }
        return new WorkforceExpenseReimbursementRun(rs.getLong("id"), rs.getLong("entity_id"),
                rs.getDate("period_starts_on").toLocalDate(), rs.getDate("period_ends_on").toLocalDate(),
                rs.getBigDecimal("total_amount"), rs.getString("currency"), rs.getInt("claim_count"),
                status,
                rs.getString("idempotency_key"), rs.getString("created_by"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(), rs.getString("approved_by"),
                approvedAt == null ? null : approvedAt.toInstant(), rs.getString("cancelled_by"),
                rs.getString("cancellation_reason"), cancelledAt == null ? null : cancelledAt.toInstant(),
                postedJournalId, rs.getObject("posted_on", LocalDate.class), reversalJournalId,
                rs.getObject("reversed_on", LocalDate.class), rs.getString("reversal_reason"));
    };
    private static final RowMapper<WorkforceExpenseReimbursementLine> REIMBURSEMENT_LINE_ROW = (rs, row) ->
            new WorkforceExpenseReimbursementLine(rs.getLong("entity_id"), rs.getLong("reimbursement_run_id"),
                    rs.getLong("expense_claim_id"), rs.getLong("employee_id"), rs.getString("claim_reference"),
                    rs.getDate("incurred_on").toLocalDate(), rs.getString("category"), rs.getString("description"),
                    rs.getString("receipt_reference"), rs.getBigDecimal("amount"), rs.getString("currency"));
    private static final RowMapper<WorkforcePayrollRun> PAYROLL_ROW = (rs, row) -> {
        OffsetDateTime cancelledAt = rs.getObject("cancelled_at", OffsetDateTime.class);
        Long postedJournalId = rs.getObject("posted_journal_id", Long.class);
        Long reversalJournalId = rs.getObject("reversal_journal_id", Long.class);
        WorkforcePayrollStatus status = cancelledAt == null
                ? WorkforcePayrollStatus.valueOf(rs.getString("status")) : WorkforcePayrollStatus.CANCELLED;
        if (cancelledAt == null && reversalJournalId != null) {
            status = WorkforcePayrollStatus.REVERSED;
        } else if (cancelledAt == null && postedJournalId != null) {
            status = WorkforcePayrollStatus.POSTED;
        }
        return new WorkforcePayrollRun(rs.getLong("id"), rs.getLong("entity_id"),
                rs.getDate("period_starts_on").toLocalDate(), rs.getDate("period_ends_on").toLocalDate(),
                rs.getBigDecimal("gross_amount"), rs.getBigDecimal("illustrative_withholding"),
                rs.getBigDecimal("net_amount"), rs.getString("currency"), rs.getInt("employee_count"),
                status,
                rs.getString("idempotency_key"), rs.getString("approved_by"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("reopened_from_run_id", Long.class), rs.getString("cancelled_by"),
                rs.getString("cancellation_reason"), cancelledAt == null ? null : cancelledAt.toInstant(),
                postedJournalId, rs.getObject("posted_on", LocalDate.class), reversalJournalId,
                rs.getObject("reversed_on", LocalDate.class), rs.getString("reversal_reason"),
                rs.getObject("replacement_for_run_id", Long.class));
    };
    private static final RowMapper<WorkforcePayrollLine> PAYROLL_LINE_ROW = (rs, row) ->
            new WorkforcePayrollLine(rs.getLong("payroll_run_id"), rs.getLong("employee_id"),
                    rs.getString("employee_reference"), rs.getBigDecimal("hours"),
                    rs.getBigDecimal("hourly_rate"), rs.getBigDecimal("gross_amount"),
                    rs.getBigDecimal("illustrative_withholding"), rs.getBigDecimal("net_amount"),
                    rs.getString("currency"));

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final AccountingService accounting;
    private final Clock clock;

    /** Creates the Workforce service with a shared JDBC transaction boundary. */
    public JdbcWorkforceService(JdbcTemplate jdbc, PlatformService platform, AccountingService accounting, Clock clock) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.accounting = accounting;
        this.clock = clock;
    }

    @Override
    @Transactional
    public long createTeam(Actor actor, long entityId, String reference, String name) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        String teamReference = reference(reference);
        String teamName = text(name, 120, "Team name");
        if (exists("SELECT id FROM workforce_team WHERE entity_id = ? AND reference = ?", entityId, teamReference)) {
            throw new IllegalArgumentException("Team reference already exists in this legal entity.");
        }
        Instant now = clock.instant();
        long teamId = insert("""
                INSERT INTO workforce_team (entity_id, reference, name, created_by, created_at)
                VALUES (?, ?, ?, ?, ?)
                """, entityId, teamReference, teamName, actor.id(), offset(now));
        event(actor, entityId, "TEAM", teamId, "TEAM_CREATED", "Fictional team " + teamReference + " created.", now);
        return teamId;
    }

    @Override
    @Transactional
    public long createEmployee(Actor actor, long entityId, long teamId, String reference, String displayName,
                               BigDecimal hourlyRate, int annualLeaveDays) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        WorkforceTeam team = requireTeam(entityId, teamId);
        String employeeReference = reference(reference);
        String name = text(displayName, 120, "Fictional employee display name");
        BigDecimal rate = exact(hourlyRate, 4, 12, "Illustrative hourly rate", true);
        if (annualLeaveDays < 0 || annualLeaveDays > 60) {
            throw new IllegalArgumentException("Annual leave allowance must be between 0 and 60 weekdays.");
        }
        if (exists("SELECT id FROM workforce_employee WHERE entity_id = ? AND reference = ?",
                entityId, employeeReference)) {
            throw new IllegalArgumentException("Employee reference already exists in this legal entity.");
        }
        Instant now = clock.instant();
        long employeeId = insert("""
                INSERT INTO workforce_employee (entity_id, team_id, reference, display_name, hourly_rate,
                    annual_leave_days, currency, active, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, ?, ?)
                """, entityId, team.id(), employeeReference, name, rate, annualLeaveDays,
                entity.currency(), actor.id(), offset(now));
        event(actor, entityId, "EMPLOYEE", employeeId, "EMPLOYEE_CREATED",
                "Fictional employee " + employeeReference + " added to " + team.reference() + ".", now);
        return employeeId;
    }

    @Override
    @Transactional
    public WorkforceEmployee updateEmployeeProfile(Actor actor, long entityId, long employeeId, long teamId,
                                                    String displayName, BigDecimal hourlyRate, int annualLeaveDays,
                                                    String reason) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        WorkforceEmployee employee = lockEmployee(entityId, employeeId);
        WorkforceTeam team = requireTeam(entityId, teamId);
        String name = text(displayName, 120, "Fictional employee display name");
        BigDecimal rate = exact(hourlyRate, 4, 12, "Illustrative hourly rate", true);
        String note = text(reason, 300, "Employee profile update reason");
        if (annualLeaveDays < 0 || annualLeaveDays > 60) {
            throw new IllegalArgumentException("Annual leave allowance must be between 0 and 60 weekdays.");
        }
        if (employee.hourlyRate().compareTo(rate) != 0
                && (exists("SELECT id FROM workforce_time_entry WHERE entity_id = ? AND employee_id = ?",
                entityId, employeeId)
                || exists("SELECT payroll_run_id FROM workforce_payroll_line WHERE entity_id = ? AND employee_id = ?",
                entityId, employeeId))) {
            throw new IllegalStateException("Hourly rate cannot change after time has been recorded.");
        }
        if (employee.annualLeaveDays() != annualLeaveDays
                && exists("SELECT id FROM workforce_leave_request WHERE entity_id = ? AND employee_id = ?",
                entityId, employeeId)) {
            throw new IllegalStateException("Annual leave allowance cannot change after leave history exists.");
        }
        if (employee.teamId() == team.id() && employee.displayName().equals(name)
                && employee.hourlyRate().compareTo(rate) == 0 && employee.annualLeaveDays() == annualLeaveDays) {
            return employee;
        }
        int updated = jdbc.update("""
                UPDATE workforce_employee SET team_id = ?, display_name = ?, hourly_rate = ?, annual_leave_days = ?
                WHERE entity_id = ? AND id = ? AND active = TRUE
                """, team.id(), name, rate, annualLeaveDays, entityId, employeeId);
        if (updated != 1) {
            throw new IllegalStateException("Employee status changed while the profile was being updated.");
        }
        event(actor, entityId, "EMPLOYEE", employeeId, "EMPLOYEE_UPDATED", note, clock.instant());
        return requireEmployee(entityId, employeeId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkforceEmployee> employees(Actor actor, long entityId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        return jdbc.query("SELECT * FROM workforce_employee WHERE entity_id = ? ORDER BY id",
                EMPLOYEE_ROW, entityId);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)
    public WorkforceUtilizationTotals workforceUtilizationTotals(Actor actor, long entityId,
                                                                 LocalDate startsOn, LocalDate endsOn) {
        requireAdministrator(actor);
        UtilizationWindow window = utilizationWindow(startsOn, endsOn);
        ZoneId timeZone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        Map<Long, UtilizationSeconds> totals = utilizationSeconds(entityId, window, null);
        UtilizationSeconds entityTotals = new UtilizationSeconds();
        totals.values().forEach(entityTotals::add);
        return new WorkforceUtilizationTotals(entityId, startsOn, endsOn, timeZone, clock.instant(),
                entityTotals.scheduledSeconds, entityTotals.approvedLeaveScheduledSeconds,
                entityTotals.approvedWorkedSeconds);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)
    public WorkforceUtilizationEmployeePage workforceUtilizationEmployeePage(Actor actor, long entityId,
                                                                               LocalDate startsOn, LocalDate endsOn,
                                                                               int page, int size) {
        requireAdministrator(actor);
        UtilizationWindow window = utilizationWindow(startsOn, endsOn);
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Employee page must be nonnegative and size must be from 1 to 100.");
        }
        ZoneId timeZone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        long offset = (long) page * size;
        List<UtilizationEmployeeIdentity> selected = jdbc.query("""
                SELECT id, reference, display_name FROM workforce_employee
                WHERE entity_id = ? ORDER BY id LIMIT ? OFFSET ?
                """, (rs, row) -> new UtilizationEmployeeIdentity(rs.getLong("id"), rs.getString("reference"),
                rs.getString("display_name")), entityId, size + 1, offset);
        boolean hasNext = selected.size() > size;
        List<UtilizationEmployeeIdentity> pageEmployees = hasNext
                ? selected.subList(0, size) : selected;
        List<Long> employeeIds = pageEmployees.stream().map(UtilizationEmployeeIdentity::employeeId).toList();
        Map<Long, UtilizationSeconds> secondsByEmployee = utilizationSeconds(entityId, window, employeeIds);
        List<WorkforceUtilizationEmployee> rows = pageEmployees.stream()
                .map(employee -> {
                    UtilizationSeconds seconds = secondsByEmployee.get(employee.employeeId());
                    return new WorkforceUtilizationEmployee(employee.employeeId(), employee.reference(),
                            employee.displayName(), seconds.scheduledSeconds,
                            seconds.approvedLeaveScheduledSeconds, seconds.approvedWorkedSeconds);
                }).toList();
        return new WorkforceUtilizationEmployeePage(entityId, startsOn, endsOn, timeZone, clock.instant(),
                page, size, hasNext, rows);
    }

    @Override
    @Transactional
    public WorkforceSkillAssessment recordSkillAssessment(Actor actor, long entityId, long employeeId,
                                                            String skillReference, String skillName,
                                                            WorkforceSkillLevel proficiencyLevel, LocalDate assessedOn,
                                                            LocalDate validUntil, String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        WorkforceEmployee employee = lockEmployeeRecord(entityId, employeeId);
        String skillCode = reference(skillReference);
        String name = text(skillName, 120, "Skill name");
        if (proficiencyLevel == null) {
            throw new IllegalArgumentException("Skill proficiency level is required.");
        }
        if (assessedOn == null || assessedOn.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("Skill assessment date is required and cannot be in the future.");
        }
        if (validUntil != null && validUntil.isBefore(assessedOn)) {
            throw new IllegalArgumentException("Skill validity cannot end before its assessment date.");
        }
        String key = idempotencyKey(idempotencyKey);
        WorkforceSkillAssessment existing = skillAssessmentForIdempotency(entityId, key);
        if (existing != null) {
            if (existing.employeeId() == employeeId && existing.skillReference().equals(skillCode)
                    && existing.skillName().equals(name) && existing.proficiencyLevel() == proficiencyLevel
                    && existing.assessedOn().equals(assessedOn)
                    && java.util.Objects.equals(existing.validUntil(), validUntil)) {
                return existing;
            }
            throw new IllegalArgumentException("The skill assessment idempotency key was already used with a different payload.");
        }
        if (!employee.active()) {
            throw new IllegalStateException("Inactive employees cannot receive new Workforce records.");
        }
        LocalDate latestAssessment = jdbc.queryForObject("""
                SELECT MAX(assessed_on) FROM workforce_skill_assessment
                WHERE entity_id = ? AND employee_id = ? AND skill_reference = ?
                """, (rs, row) -> {
            java.sql.Date latest = rs.getDate(1);
            return latest == null ? null : latest.toLocalDate();
        }, entityId, employeeId, skillCode);
        if (latestAssessment != null && !assessedOn.isAfter(latestAssessment)) {
            throw new IllegalArgumentException("A skill reassessment must be later than the previous assessment.");
        }

        Instant now = clock.instant();
        long assessmentId = insert("""
                INSERT INTO workforce_skill_assessment (entity_id, employee_id, skill_reference, skill_name,
                    proficiency_level, assessed_on, valid_until, idempotency_key, assessed_by, recorded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, entityId, employeeId, skillCode, name, proficiencyLevel.name(), assessedOn,
                validUntil, key, actor.id(), offset(now));
        event(actor, entityId, "SKILL_ASSESSMENT", assessmentId, "SKILL_ASSESSED",
                "Fictional skill " + skillCode + " assessed for employee " + employee.reference() + ".", now);
        return requireSkillAssessment(entityId, assessmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkforceSkillAssessment> skillAssessments(Actor actor, long entityId, long employeeId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireEmployee(entityId, employeeId);
        return jdbc.query("""
                SELECT * FROM workforce_skill_assessment
                WHERE entity_id = ? AND employee_id = ? ORDER BY assessed_on DESC, id DESC
                """, SKILL_ASSESSMENT_ROW, entityId, employeeId);
    }

    @Override
    @Transactional
    public WorkforceEmployee deactivateEmployee(Actor actor, long entityId, long employeeId, String reason) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        String note = text(reason, 300, "Employee deactivation reason");
        List<WorkforceEmployee> rows = jdbc.query("""
                SELECT * FROM workforce_employee WHERE entity_id = ? AND id = ? FOR UPDATE
                """, EMPLOYEE_ROW, entityId, employeeId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Employee does not exist in the selected entity.");
        }
        WorkforceEmployee employee = rows.getFirst();
        if (!employee.active()) {
            return employee;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (exists("""
                SELECT id FROM workforce_service_appointment WHERE entity_id = ? AND employee_id = ?
                    AND status = 'BOOKED'
                """, entityId, employeeId)) {
            throw new IllegalStateException("Cancel booked service appointments before deactivation.");
        }
        ensureNoPendingEmployeeWork(entityId, employeeId, now);
        int updated = jdbc.update("""
                UPDATE workforce_employee SET active = FALSE WHERE entity_id = ? AND id = ? AND active = TRUE
                """, entityId, employeeId);
        if (updated != 1) {
            throw new IllegalStateException("Employee status changed while deactivation was being processed.");
        }
        event(actor, entityId, "EMPLOYEE", employeeId, "EMPLOYEE_DEACTIVATED", note, clock.instant());
        return requireEmployee(entityId, employeeId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkforceTeam> teams(Actor actor, long entityId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        return jdbc.query("SELECT * FROM workforce_team WHERE entity_id = ? ORDER BY id", TEAM_ROW, entityId);
    }

    @Override
    @Transactional
    public WorkforceShift scheduleShift(Actor actor, long entityId, long employeeId,
                                        LocalDateTime startsAt, LocalDateTime endsAt) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        WorkforceEmployee employee = lockEmployee(entityId, employeeId);
        if (startsAt == null || endsAt == null || !endsAt.isAfter(startsAt)) {
            throw new IllegalArgumentException("Shift end must be after its start.");
        }
        Duration shiftLength = Duration.between(startsAt, endsAt);
        if (shiftLength.compareTo(Duration.ofHours(12)) > 0) {
            throw new IllegalArgumentException("A scheduled shift cannot exceed 12 hours.");
        }
        List<WorkforceShift> shifts = jdbc.query("""
                SELECT * FROM workforce_shift WHERE entity_id = ? AND employee_id = ? AND status = 'SCHEDULED'
                ORDER BY starts_at FOR UPDATE
                """, SHIFT_ROW, entityId, employeeId);
        for (WorkforceShift shift : shifts) {
            if (startsAt.isBefore(shift.endsAt()) && endsAt.isAfter(shift.startsAt())) {
                throw new IllegalStateException("Employee already has an overlapping scheduled shift.");
            }
            if (!shift.endsAt().isAfter(startsAt)
                    && Duration.between(shift.endsAt(), startsAt).compareTo(Duration.ofHours(11)) < 0) {
                throw new IllegalStateException("At least 11 hours of rest are required between shifts.");
            }
            if (!endsAt.isAfter(shift.startsAt())
                    && Duration.between(endsAt, shift.startsAt()).compareTo(Duration.ofHours(11)) < 0) {
                throw new IllegalStateException("At least 11 hours of rest are required between shifts.");
            }
        }
        Instant now = clock.instant();
        long shiftId = insert("""
                INSERT INTO workforce_shift (entity_id, employee_id, starts_at, ends_at, status, created_by, created_at)
                VALUES (?, ?, ?, ?, 'SCHEDULED', ?, ?)
                """, entityId, employee.id(), startsAt, endsAt, actor.id(), offset(now));
        event(actor, entityId, "SHIFT", shiftId, "SHIFT_SCHEDULED", "Shift scheduled for "
                + employee.reference() + " from " + startsAt + " to " + endsAt + ".", now);
        return requireShift(entityId, shiftId);
    }

    @Override
    @Transactional
    public WorkforceShift cancelShift(Actor actor, long entityId, long shiftId, String reason) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        WorkforceShift shift = requireShift(entityId, shiftId);
        String note = text(reason, 300, "Shift cancellation reason");
        if (shift.status() == WorkforceShiftStatus.CANCELLED) {
            return shift;
        }
        lockEmployeeRecord(entityId, shift.employeeId());
        shift = requireShift(entityId, shiftId);
        if (shift.status() == WorkforceShiftStatus.CANCELLED) {
            return shift;
        }
        if (!shift.startsAt().isAfter(LocalDateTime.ofInstant(clock.instant(), clock.getZone()))) {
            throw new IllegalStateException("A started shift cannot be cancelled.");
        }
        ensureNoBookedAppointmentInShift(actor, entityId, shift);
        Instant now = clock.instant();
        jdbc.update("UPDATE workforce_shift SET status = 'CANCELLED' WHERE entity_id = ? AND id = ?",
                entityId, shiftId);
        event(actor, entityId, "SHIFT", shiftId, "SHIFT_CANCELLED", note, now);
        return requireShift(entityId, shiftId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkforceShift> shifts(Actor actor, long entityId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        return jdbc.query("SELECT * FROM workforce_shift WHERE entity_id = ? ORDER BY starts_at, id",
                SHIFT_ROW, entityId);
    }

    @Override
    @Transactional
    public WorkforceLeaveRequest requestLeave(Actor actor, long entityId, long employeeId, String reference,
                                               LocalDate startsOn, LocalDate endsOn, String reason,
                                               String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        WorkforceEmployee employee = lockEmployee(entityId, employeeId);
        String leaveReference = reference(reference);
        String note = text(reason, 240, "Leave reason");
        String key = idempotencyKey(idempotencyKey);
        if (startsOn == null || endsOn == null || endsOn.isBefore(startsOn)
                || startsOn.getYear() != endsOn.getYear()) {
            throw new IllegalArgumentException("Leave dates must be ordered and within one calendar year.");
        }
        int leaveDays = weekdays(startsOn, endsOn);
        if (leaveDays == 0) {
            throw new IllegalArgumentException("Leave request must include at least one weekday.");
        }
        List<WorkforceLeaveRequest> replay = jdbc.query("""
                SELECT * FROM workforce_leave_request WHERE entity_id = ? AND idempotency_key = ?
                """, LEAVE_ROW, entityId, key);
        if (!replay.isEmpty()) {
            WorkforceLeaveRequest existing = replay.getFirst();
            if (existing.employeeId() == employeeId && existing.reference().equals(leaveReference)
                    && existing.startsOn().equals(startsOn) && existing.endsOn().equals(endsOn)
                    && existing.reason().equals(note)) {
                return existing;
            }
            throw new IllegalArgumentException("Leave request idempotency key was reused with a different payload.");
        }
        if (exists("""
                SELECT id FROM workforce_leave_request WHERE entity_id = ? AND employee_id = ?
                    AND status <> 'REJECTED' AND starts_on <= ? AND ends_on >= ?
                """, entityId, employeeId, endsOn, startsOn)) {
            throw new IllegalStateException("Leave dates overlap another submitted or approved request.");
        }
        ensureNoBookedAppointmentOnDates(entityId, employeeId, startsOn, endsOn);
        WorkforceLeaveBalance balance = leaveBalanceFor(entityId, employee, startsOn);
        if (leaveDays > balance.remainingDays()) {
            throw new IllegalStateException("Requested weekdays exceed the employee's available leave balance.");
        }
        Instant now = clock.instant();
        long leaveId = insert("""
                INSERT INTO workforce_leave_request (entity_id, employee_id, reference, starts_on, ends_on,
                    leave_days, reason, status, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', ?, ?, ?)
                """, entityId, employee.id(), leaveReference, startsOn, endsOn, leaveDays, note, key,
                actor.id(), offset(now));
        event(actor, entityId, "LEAVE", leaveId, "LEAVE_SUBMITTED",
                leaveReference + " submitted for " + leaveDays + " weekdays.", now);
        return requireLeave(entityId, leaveId);
    }

    @Override
    @Transactional
    public WorkforceLeaveRequest decideLeave(Actor actor, long entityId, long leaveRequestId,
                                             WorkforceApprovalStatus decision, String note) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        WorkforceLeaveRequest request = requireLeave(entityId, leaveRequestId);
        if (decision != WorkforceApprovalStatus.APPROVED && decision != WorkforceApprovalStatus.REJECTED) {
            throw new IllegalArgumentException("Leave decision must be APPROVED or REJECTED.");
        }
        String decisionNote = text(note, 300, "Leave decision note");
        if (request.status() != WorkforceApprovalStatus.SUBMITTED) {
            if (request.status() == decision && actor.id().equals(request.decidedBy())
                    && decisionNote.equals(request.decisionNote())) {
                return request;
            }
            throw new IllegalStateException("Only submitted leave requests can receive a new decision.");
        }
        lockEmployee(entityId, request.employeeId());
        if (decision == WorkforceApprovalStatus.APPROVED) {
            ensureNoBookedAppointmentOnDates(entityId, request.employeeId(), request.startsOn(), request.endsOn());
        }
        Instant now = clock.instant();
        jdbc.update("""
                UPDATE workforce_leave_request SET status = ?, decided_by = ?, decision_note = ?
                WHERE entity_id = ? AND id = ? AND status = 'SUBMITTED'
                """, decision.name(), actor.id(), decisionNote, entityId, leaveRequestId);
        event(actor, entityId, "LEAVE", leaveRequestId, "LEAVE_" + decision,
                request.reference() + " " + decisionNote, now);
        return requireLeave(entityId, leaveRequestId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkforceLeaveRequest> leaveRequests(Actor actor, long entityId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        return jdbc.query("SELECT * FROM workforce_leave_request WHERE entity_id = ? ORDER BY starts_on, id",
                LEAVE_ROW, entityId);
    }

    @Override
    @Transactional(readOnly = true)
    public WorkforceLeaveBalance leaveBalance(Actor actor, long entityId, long employeeId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        return leaveBalanceFor(entityId, requireEmployee(entityId, employeeId), LocalDate.now(clock));
    }

    @Override
    @Transactional
    public WorkforceTimeEntry recordTimeEntry(Actor actor, long entityId, long employeeId, String reference,
                                              LocalDate workDate, BigDecimal hours,
                                              String projectReference, String taskReference, String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        WorkforceEmployee employee = lockEmployee(entityId, employeeId);
        String timeReference = reference(reference);
        BigDecimal exactHours = exact(hours, 2, 5, "Timesheet hours", false);
        if (exactHours.compareTo(new BigDecimal("12.00")) > 0) {
            throw new IllegalArgumentException("A timesheet line cannot exceed 12 hours per day.");
        }
        if (workDate == null || workDate.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("Timesheet work date is required and cannot be in the future.");
        }
        String project = projectReference == null || projectReference.isBlank() ? null : reference(projectReference);
        String task = taskReference == null || taskReference.isBlank() ? null : reference(taskReference);
        if (task != null && project == null) {
            throw new IllegalArgumentException("A task reference requires its project reference.");
        }
        String key = idempotencyKey(idempotencyKey);
        List<WorkforceTimeEntry> replay = jdbc.query("""
                SELECT * FROM workforce_time_entry WHERE entity_id = ? AND idempotency_key = ?
                """, TIME_ROW, entityId, key);
        if (!replay.isEmpty()) {
            WorkforceTimeEntry existing = replay.getFirst();
            if (existing.employeeId() == employeeId && existing.reference().equals(timeReference)
                    && existing.workDate().equals(workDate) && existing.hours().compareTo(exactHours) == 0
                    && java.util.Objects.equals(existing.projectReference(), project)
                    && java.util.Objects.equals(existing.taskReference(), task)) {
                return existing;
            }
            throw new IllegalArgumentException("Timesheet idempotency key was reused with a different payload.");
        }
        if (hasPayrollRun(entityId, workDate)) {
            throw new IllegalStateException("The employee's pay period is locked by a payroll preview.");
        }
        ensureNoApprovedLeave(entityId, employeeId, workDate);
        if (exists("SELECT id FROM workforce_time_entry WHERE entity_id = ? AND reference = ?",
                entityId, timeReference)) {
            throw new IllegalArgumentException("Timesheet reference already exists in this legal entity.");
        }
        Instant now = clock.instant();
        long entryId = insert("""
                INSERT INTO workforce_time_entry (entity_id, employee_id, reference, work_date, hours,
                    project_reference, task_reference, status, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', ?, ?, ?)
                """, entityId, employee.id(), timeReference, workDate, exactHours, project, task,
                key, actor.id(), offset(now));
        event(actor, entityId, "TIME", entryId, "TIME_SUBMITTED", timeReference + " submitted.", now);
        return requireTimeEntry(entityId, entryId);
    }

    @Override
    @Transactional
    public WorkforceTimeEntryCorrection correctSubmittedTimeEntry(Actor actor, long entityId, long timeEntryId,
                                                                   LocalDate correctedWorkDate,
                                                                   BigDecimal correctedHours,
                                                                   String correctedProjectReference,
                                                                   String correctedTaskReference, String reason,
                                                                   String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        String key = idempotencyKey(idempotencyKey);
        String note = text(reason, 300, "Timesheet correction reason");
        BigDecimal exactHours = exact(correctedHours, 2, 5, "Corrected timesheet hours", false);
        if (exactHours.compareTo(new BigDecimal("12.00")) > 0) {
            throw new IllegalArgumentException("A timesheet line cannot exceed 12 hours per day.");
        }
        if (correctedWorkDate == null || correctedWorkDate.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("Corrected work date is required and cannot be in the future.");
        }
        String project = correctedProjectReference == null || correctedProjectReference.isBlank()
                ? null : reference(correctedProjectReference);
        String task = correctedTaskReference == null || correctedTaskReference.isBlank()
                ? null : reference(correctedTaskReference);
        if (task != null && project == null) {
            throw new IllegalArgumentException("A task reference requires its project reference.");
        }
        WorkforceTimeEntryCorrection replay = timeCorrectionByKey(entityId, key);
        if (replay != null) {
            if (correctionMatches(replay, timeEntryId, correctedWorkDate, exactHours, project, task, note)) {
                return replay;
            }
            throw new IllegalArgumentException("Timesheet correction key was reused with a different payload.");
        }
        WorkforceTimeEntry entry = requireTimeEntry(entityId, timeEntryId);
        lockEmployee(entityId, entry.employeeId());
        entry = lockTimeEntry(entityId, timeEntryId);
        replay = timeCorrectionByKey(entityId, key);
        if (replay != null) {
            if (correctionMatches(replay, timeEntryId, correctedWorkDate, exactHours, project, task, note)) {
                return replay;
            }
            throw new IllegalArgumentException("Timesheet correction key was reused with a different payload.");
        }
        if (entry.status() != WorkforceApprovalStatus.SUBMITTED) {
            throw new IllegalStateException("Only submitted timesheet lines can be corrected.");
        }
        if (entry.workDate().equals(correctedWorkDate) && entry.hours().compareTo(exactHours) == 0
                && java.util.Objects.equals(entry.projectReference(), project)
                && java.util.Objects.equals(entry.taskReference(), task)) {
            throw new IllegalArgumentException("Timesheet correction must change at least one source value.");
        }
        if (hasPayrollRun(entityId, entry.workDate()) || hasPayrollRun(entityId, correctedWorkDate)) {
            throw new IllegalStateException("Timesheet correction is blocked by a locked payroll period.");
        }
        ensureNoApprovedLeave(entityId, entry.employeeId(), correctedWorkDate);
        LocalDate monday = correctedWorkDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate sunday = monday.plusDays(6);
        BigDecimal dailyHours = sumHoursExcludingEntry(entityId, entry.employeeId(), correctedWorkDate,
                correctedWorkDate, timeEntryId).add(exactHours);
        BigDecimal weeklyHours = sumHoursExcludingEntry(entityId, entry.employeeId(), monday, sunday,
                timeEntryId).add(exactHours);
        if (dailyHours.compareTo(new BigDecimal("12.00")) > 0) {
            throw new IllegalStateException("Corrected timesheets cannot exceed 12 hours per employee per day.");
        }
        if (weeklyHours.compareTo(new BigDecimal("48.00")) > 0) {
            throw new IllegalStateException("Corrected timesheets cannot exceed 48 hours per employee per week.");
        }
        Instant now = clock.instant();
        long correctionId = insert("""
                INSERT INTO workforce_time_entry_correction (entity_id, time_entry_id, previous_work_date,
                    previous_hours, previous_project_reference, previous_task_reference, corrected_work_date,
                    corrected_hours, corrected_project_reference, corrected_task_reference, reason,
                    idempotency_key, corrected_by, corrected_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, entityId, timeEntryId, entry.workDate(), entry.hours(), entry.projectReference(),
                entry.taskReference(), correctedWorkDate, exactHours, project, task, note, key, actor.id(), offset(now));
        int updated = jdbc.update("""
                UPDATE workforce_time_entry SET work_date = ?, hours = ?, project_reference = ?, task_reference = ?
                WHERE entity_id = ? AND id = ? AND status = 'SUBMITTED'
                """, correctedWorkDate, exactHours, project, task, entityId, timeEntryId);
        if (updated != 1) {
            throw new IllegalStateException("Timesheet status changed while correction was being processed.");
        }
        event(actor, entityId, "TIME", timeEntryId, "TIME_CORRECTED",
                entry.reference() + " corrected; snapshot " + correctionId, now);
        return requireTimeCorrection(entityId, correctionId);
    }

    @Override
    @Transactional
    public WorkforceTimeEntry decideTimeEntry(Actor actor, long entityId, long timeEntryId,
                                              WorkforceApprovalStatus decision, String note) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        WorkforceTimeEntry entry = requireTimeEntry(entityId, timeEntryId);
        if (decision != WorkforceApprovalStatus.APPROVED && decision != WorkforceApprovalStatus.REJECTED) {
            throw new IllegalArgumentException("Timesheet decision must be APPROVED or REJECTED.");
        }
        String decisionNote = text(note, 300, "Timesheet decision note");
        if (entry.status() != WorkforceApprovalStatus.SUBMITTED) {
            if (entry.status() == decision && actor.id().equals(entry.decidedBy())
                    && decisionNote.equals(entry.decisionNote())) {
                return entry;
            }
            throw new IllegalStateException("Only submitted timesheet lines can receive a new decision.");
        }
        lockEmployee(entityId, entry.employeeId());
        if (hasPayrollRun(entityId, entry.workDate())) {
            throw new IllegalStateException("Timesheet approval is blocked by a locked payroll period.");
        }
        if (decision == WorkforceApprovalStatus.APPROVED) {
            ensureNoApprovedLeave(entityId, entry.employeeId(), entry.workDate());
            LocalDate monday = entry.workDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            LocalDate sunday = monday.plusDays(6);
            BigDecimal dailyHours = sumHours(entityId, entry.employeeId(), entry.workDate(), entry.workDate());
            BigDecimal weeklyHours = sumHours(entityId, entry.employeeId(), monday, sunday);
            if (dailyHours.compareTo(new BigDecimal("12.00")) > 0) {
                throw new IllegalStateException("Approved timesheets cannot exceed 12 hours per employee per day.");
            }
            if (weeklyHours.compareTo(new BigDecimal("48.00")) > 0) {
                throw new IllegalStateException("Approved timesheets cannot exceed 48 hours per employee per week.");
            }
        }
        Instant now = clock.instant();
        jdbc.update("""
                UPDATE workforce_time_entry SET status = ?, decided_by = ?, decision_note = ?
                WHERE entity_id = ? AND id = ? AND status = 'SUBMITTED'
                """, decision.name(), actor.id(), decisionNote, entityId, timeEntryId);
        event(actor, entityId, "TIME", timeEntryId, "TIME_" + decision,
                entry.reference() + " " + decisionNote, now);
        return requireTimeEntry(entityId, timeEntryId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkforceTimeEntry> timeEntries(Actor actor, long entityId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        return jdbc.query("SELECT * FROM workforce_time_entry WHERE entity_id = ? ORDER BY work_date, id",
                TIME_ROW, entityId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkforceTimeEntryCorrection> timeEntryCorrections(Actor actor, long entityId, long timeEntryId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireTimeEntry(entityId, timeEntryId);
        return jdbc.query("""
                SELECT * FROM workforce_time_entry_correction
                WHERE entity_id = ? AND time_entry_id = ? ORDER BY id
                """, TIME_CORRECTION_ROW, entityId, timeEntryId);
    }

    @Override
    @Transactional
    public WorkforceTimeEntryReversal reverseApprovedTimeEntry(Actor actor, long entityId, long timeEntryId,
                                                                String reason, String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        String key = idempotencyKey(idempotencyKey);
        String note = text(reason, 300, "Timesheet reversal reason");
        WorkforceTimeEntryReversal replay = timeReversalByKey(entityId, key);
        if (replay != null) {
            if (replay.timeEntryId() == timeEntryId && replay.reason().equals(note)) {
                return replay;
            }
            throw new IllegalArgumentException("Timesheet reversal key was reused with a different payload.");
        }
        WorkforceTimeEntry entry = requireTimeEntry(entityId, timeEntryId);
        lockEmployeeRecord(entityId, entry.employeeId());
        entry = lockTimeEntry(entityId, timeEntryId);
        replay = timeReversalByKey(entityId, key);
        if (replay != null) {
            if (replay.timeEntryId() == timeEntryId && replay.reason().equals(note)) {
                return replay;
            }
            throw new IllegalArgumentException("Timesheet reversal key was reused with a different payload.");
        }
        if (entry.status() != WorkforceApprovalStatus.APPROVED) {
            throw new IllegalStateException("Only approved timesheet lines can be reversed.");
        }
        if (exists("SELECT id FROM workforce_time_entry_reversal WHERE entity_id = ? AND time_entry_id = ?",
                entityId, timeEntryId)) {
            throw new IllegalStateException("An approved timesheet line can be reversed only once.");
        }
        LocalDate periodStartsOn = entry.workDate().withDayOfMonth(1);
        LocalDate periodEndsOn = entry.workDate().with(TemporalAdjusters.lastDayOfMonth());
        if (lockPayrollPeriod(entityId, periodStartsOn, periodEndsOn) != null) {
            throw new IllegalStateException("Timesheet reversal is blocked by a locked payroll period.");
        }
        Instant now = clock.instant();
        long reversalId = insert("""
                INSERT INTO workforce_time_entry_reversal
                    (entity_id, time_entry_id, reason, idempotency_key, reversed_by, reversed_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, entityId, timeEntryId, note, key, actor.id(), offset(now));
        event(actor, entityId, "TIME_REVERSAL", reversalId, "TIME_REVERSED",
                entry.reference() + " fully reversed; approved source retained.", now);
        return requireTimeReversal(entityId, reversalId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkforceTimeEntryReversal> timeEntryReversals(Actor actor, long entityId, long timeEntryId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireTimeEntry(entityId, timeEntryId);
        return jdbc.query(TIME_REVERSAL_SELECT + " WHERE r.entity_id = ? AND r.time_entry_id = ? ORDER BY r.id",
                TIME_REVERSAL_ROW, entityId, timeEntryId);
    }

    @Override
    @Transactional
    public WorkforceExpenseClaim submitExpenseClaim(Actor actor, long entityId, long employeeId,
                                                    String reference, LocalDate incurredOn, String category,
                                                    String description, String receiptReference, BigDecimal amount,
                                                    String idempotencyKey) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        WorkforceEmployee employee = lockEmployee(entityId, employeeId);
        String expenseReference = reference(reference);
        String expenseCategory = text(category, 60, "Expense category");
        String expenseDescription = text(description, 240, "Expense description");
        String receipt = text(receiptReference, 80, "Receipt reference");
        BigDecimal exactAmount = exact(amount, 2, 19, "Expense amount", false);
        if (exactAmount.signum() <= 0 || exactAmount.compareTo(MAX_EXPENSE) > 0) {
            throw new IllegalArgumentException("Illustrative expense limit is 500.00 in entity functional currency per claim line.");
        }
        if (incurredOn == null || incurredOn.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("Expense date is required and cannot be in the future.");
        }
        String key = idempotencyKey(idempotencyKey);
        List<WorkforceExpenseClaim> replay = jdbc.query("""
                SELECT * FROM workforce_expense_claim WHERE entity_id = ? AND idempotency_key = ?
                """, EXPENSE_ROW, entityId, key);
        if (!replay.isEmpty()) {
            WorkforceExpenseClaim existing = replay.getFirst();
            if (existing.employeeId() == employeeId && existing.reference().equals(expenseReference)
                    && existing.incurredOn().equals(incurredOn) && existing.category().equals(expenseCategory)
                    && existing.description().equals(expenseDescription) && existing.receiptReference().equals(receipt)
                    && existing.amount().compareTo(exactAmount) == 0 && existing.currency().equals(entity.currency())) {
                return existing;
            }
            throw new IllegalArgumentException("Expense idempotency key was reused with a different payload.");
        }
        LocalDate periodStartsOn = incurredOn.withDayOfMonth(1);
        LocalDate periodEndsOn = incurredOn.with(TemporalAdjusters.lastDayOfMonth());
        if (lockExpenseReimbursementPeriod(entityId, periodStartsOn, periodEndsOn) != null) {
            throw new IllegalStateException("An active reimbursement preview locks this expense month.");
        }
        if (exists("SELECT id FROM workforce_expense_claim WHERE entity_id = ? AND reference = ?",
                entityId, expenseReference)) {
            throw new IllegalArgumentException("Expense reference already exists in this legal entity.");
        }
        Instant now = clock.instant();
        long claimId = insert("""
                INSERT INTO workforce_expense_claim (entity_id, employee_id, reference, incurred_on, category,
                    description, receipt_reference, amount, currency, status, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', ?, ?, ?)
                """, entityId, employee.id(), expenseReference, incurredOn, expenseCategory,
                expenseDescription, receipt, exactAmount, entity.currency(), key, actor.id(), offset(now));
        event(actor, entityId, "EXPENSE", claimId, "EXPENSE_SUBMITTED", expenseReference + " submitted.", now);
        return requireExpense(entityId, claimId);
    }

    @Override
    @Transactional
    public WorkforceExpenseClaim decideExpenseClaim(Actor actor, long entityId, long claimId,
                                                    WorkforceApprovalStatus decision, String note) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        WorkforceExpenseClaim claim = requireExpense(entityId, claimId);
        if (decision != WorkforceApprovalStatus.APPROVED && decision != WorkforceApprovalStatus.REJECTED) {
            throw new IllegalArgumentException("Expense decision must be APPROVED or REJECTED.");
        }
        String decisionNote = text(note, 300, "Expense decision note");
        if (claim.status() != WorkforceApprovalStatus.SUBMITTED) {
            if (claim.status() == decision && actor.id().equals(claim.decidedBy())
                    && decisionNote.equals(claim.decisionNote())) {
                return claim;
            }
            throw new IllegalStateException("Only submitted expense claims can receive a new decision.");
        }
        LocalDate periodStartsOn = claim.incurredOn().withDayOfMonth(1);
        LocalDate periodEndsOn = claim.incurredOn().with(TemporalAdjusters.lastDayOfMonth());
        if (lockExpenseReimbursementPeriod(entityId, periodStartsOn, periodEndsOn) != null) {
            throw new IllegalStateException("An active reimbursement preview locks this expense month.");
        }
        Instant now = clock.instant();
        jdbc.update("""
                UPDATE workforce_expense_claim SET status = ?, decided_by = ?, decision_note = ?
                WHERE entity_id = ? AND id = ? AND status = 'SUBMITTED'
                """, decision.name(), actor.id(), decisionNote, entityId, claimId);
        event(actor, entityId, "EXPENSE", claimId, "EXPENSE_" + decision,
                claim.reference() + " " + decisionNote, now);
        return requireExpense(entityId, claimId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkforceExpenseClaim> expenseClaims(Actor actor, long entityId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        return jdbc.query("SELECT * FROM workforce_expense_claim WHERE entity_id = ? ORDER BY incurred_on, id",
                EXPENSE_ROW, entityId);
    }

    @Override
    @Transactional
    public WorkforceExpenseReimbursementRun generateExpenseReimbursementPreview(
            Actor actor, long entityId, LocalDate periodStartsOn, LocalDate periodEndsOn, String idempotencyKey) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        validateMonthlyPeriod(periodStartsOn, periodEndsOn);
        String key = idempotencyKey(idempotencyKey);
        List<WorkforceExpenseReimbursementRun> replays = jdbc.query("""
                SELECT * FROM workforce_expense_reimbursement_run WHERE entity_id = ? AND idempotency_key = ?
                """, REIMBURSEMENT_RUN_ROW, entityId, key);
        if (!replays.isEmpty()) {
            WorkforceExpenseReimbursementRun existing = replays.getFirst();
            if (existing.periodStartsOn().equals(periodStartsOn) && existing.periodEndsOn().equals(periodEndsOn)) {
                return existing;
            }
            throw new IllegalArgumentException("Reimbursement idempotency key was reused for another period.");
        }
        if (lockExpenseReimbursementPeriod(entityId, periodStartsOn, periodEndsOn) != null) {
            throw new IllegalStateException("An active reimbursement preview already locks this entity month.");
        }
        if (exists("""
                SELECT id FROM workforce_expense_claim WHERE entity_id = ? AND incurred_on BETWEEN ? AND ?
                    AND status = 'SUBMITTED'
                """, entityId, periodStartsOn, periodEndsOn)) {
            throw new IllegalStateException("Resolve all submitted expense claims before generating a monthly preview.");
        }
        List<WorkforceExpenseClaim> claims = jdbc.query("""
                SELECT * FROM workforce_expense_claim WHERE entity_id = ? AND incurred_on BETWEEN ? AND ?
                    AND status = 'APPROVED'
                    AND NOT EXISTS (SELECT 1 FROM workforce_expense_reimbursement_claim_consumption c
                        WHERE c.entity_id = workforce_expense_claim.entity_id
                            AND c.expense_claim_id = workforce_expense_claim.id)
                ORDER BY incurred_on, id
                """, EXPENSE_ROW, entityId, periodStartsOn, periodEndsOn);
        if (claims.isEmpty()) {
            throw new IllegalStateException("The month has no approved expense claims to preview.");
        }
        BigDecimal totalAmount = BigDecimal.ZERO.setScale(2);
        for (WorkforceExpenseClaim claim : claims) {
            if (!claim.currency().equals(entity.currency())) {
                throw new IllegalStateException("Expense currency differs from the entity functional currency.");
            }
            totalAmount = totalAmount.add(claim.amount());
        }
        totalAmount = exact(totalAmount, 2, 19, "Reimbursement preview total", false);
        Instant now = clock.instant();
        long runId = insert("""
                INSERT INTO workforce_expense_reimbursement_run
                    (entity_id, period_starts_on, period_ends_on, total_amount, currency, claim_count,
                     status, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'DRAFT_PREVIEW', ?, ?, ?)
                """, entityId, periodStartsOn, periodEndsOn, totalAmount, entity.currency(), claims.size(),
                key, actor.id(), offset(now));
        for (WorkforceExpenseClaim claim : claims) {
            jdbc.update("""
                    INSERT INTO workforce_expense_reimbursement_line
                        (entity_id, reimbursement_run_id, expense_claim_id, employee_id, claim_reference,
                         incurred_on, category, description, receipt_reference, amount, currency)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, entityId, runId, claim.id(), claim.employeeId(), claim.reference(), claim.incurredOn(),
                    claim.category(), claim.description(), claim.receiptReference(), claim.amount(), claim.currency());
        }
        jdbc.update("""
                UPDATE workforce_expense_reimbursement_period_lock SET active_run_id = ?
                WHERE entity_id = ? AND period_starts_on = ? AND period_ends_on = ? AND active_run_id IS NULL
                """, runId, entityId, periodStartsOn, periodEndsOn);
        event(actor, entityId, "EXPENSE_REIMBURSEMENT", runId, "REIMBURSEMENT_PREVIEW_CREATED",
                claims.size() + " approved expense claims snapshotted; no payment or journal.", now);
        return requireExpenseReimbursementRun(entityId, runId);
    }

    @Override
    @Transactional
    public WorkforceExpenseReimbursementRun approveExpenseReimbursementPreview(
            Actor actor, long entityId, long reimbursementRunId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        WorkforceExpenseReimbursementRun initial = requireExpenseReimbursementRun(entityId, reimbursementRunId);
        Long activeRunId = lockExpenseReimbursementPeriod(entityId,
                initial.periodStartsOn(), initial.periodEndsOn());
        WorkforceExpenseReimbursementRun run = requireExpenseReimbursementRun(entityId, reimbursementRunId);
        if (run.status() == WorkforceExpenseReimbursementStatus.APPROVED_PREVIEW) {
            return run;
        }
        if (run.status() != WorkforceExpenseReimbursementStatus.DRAFT_PREVIEW || activeRunId == null
                || activeRunId != run.id()) {
            throw new IllegalStateException("Only the active draft reimbursement preview can be approved.");
        }
        Instant now = clock.instant();
        jdbc.update("""
                UPDATE workforce_expense_reimbursement_run
                SET status = 'APPROVED_PREVIEW', approved_by = ?, approved_at = ?
                WHERE entity_id = ? AND id = ? AND status = 'DRAFT_PREVIEW'
                """, actor.id(), offset(now), entityId, reimbursementRunId);
        event(actor, entityId, "EXPENSE_REIMBURSEMENT", reimbursementRunId, "REIMBURSEMENT_PREVIEW_APPROVED",
                "Expense reimbursement snapshot approved; no payment or journal.", now);
        return requireExpenseReimbursementRun(entityId, reimbursementRunId);
    }

    @Override
    @Transactional
    public WorkforceExpenseReimbursementRun cancelExpenseReimbursementPreview(
            Actor actor, long entityId, long reimbursementRunId, String reason) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        String cancellationReason = text(reason, 300, "Reimbursement cancellation reason");
        WorkforceExpenseReimbursementRun initial = requireExpenseReimbursementRun(entityId, reimbursementRunId);
        if (initial.status() == WorkforceExpenseReimbursementStatus.CANCELLED_PREVIEW) {
            if (actor.id().equals(initial.cancelledBy())
                    && cancellationReason.equals(initial.cancellationReason())) {
                return initial;
            }
            throw new IllegalStateException("Cancelled reimbursement previews retain their original audit record.");
        }
        Long activeRunId = lockExpenseReimbursementPeriod(entityId,
                initial.periodStartsOn(), initial.periodEndsOn());
        WorkforceExpenseReimbursementRun run = requireExpenseReimbursementRun(entityId, reimbursementRunId);
        if (run.status() == WorkforceExpenseReimbursementStatus.CANCELLED_PREVIEW) {
            if (actor.id().equals(run.cancelledBy()) && cancellationReason.equals(run.cancellationReason())) {
                return run;
            }
            throw new IllegalStateException("Cancelled reimbursement previews retain their original audit record.");
        }
        if (activeRunId == null || activeRunId != run.id()) {
            throw new IllegalStateException("Only the active reimbursement preview can be cancelled.");
        }
        if (run.status() != WorkforceExpenseReimbursementStatus.DRAFT_PREVIEW
                && run.status() != WorkforceExpenseReimbursementStatus.APPROVED_PREVIEW) {
            throw new IllegalStateException("Posted or reversed reimbursement sources cannot be cancelled.");
        }
        Instant now = clock.instant();
        int cancelled = jdbc.update("""
                UPDATE workforce_expense_reimbursement_run
                SET status = 'CANCELLED_PREVIEW', cancelled_by = ?, cancellation_reason = ?, cancelled_at = ?
                WHERE entity_id = ? AND id = ? AND status IN ('DRAFT_PREVIEW', 'APPROVED_PREVIEW')
                    AND posted_journal_id IS NULL AND reversal_journal_id IS NULL
                """, actor.id(), cancellationReason, offset(now), entityId, reimbursementRunId);
        if (cancelled != 1) {
            throw new IllegalStateException("Reimbursement preview changed while cancellation was being processed.");
        }
        int released = jdbc.update("""
                UPDATE workforce_expense_reimbursement_period_lock SET active_run_id = NULL
                WHERE entity_id = ? AND period_starts_on = ? AND period_ends_on = ? AND active_run_id = ?
                """, entityId, run.periodStartsOn(), run.periodEndsOn(), run.id());
        if (released != 1) {
            throw new IllegalStateException("Reimbursement period lock changed while cancellation was being processed.");
        }
        event(actor, entityId, "EXPENSE_REIMBURSEMENT", reimbursementRunId, "REIMBURSEMENT_PREVIEW_CANCELLED",
                cancellationReason + "; snapshot retained, no payment or journal to reverse.", now);
        return requireExpenseReimbursementRun(entityId, reimbursementRunId);
    }

    @Override
    @Transactional
    public WorkforceExpenseReimbursementRun recordExpenseReimbursementPosting(
            Actor actor, long entityId, long reimbursementRunId, long journalId, LocalDate postedOn) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        WorkforceExpenseReimbursementRun initial = requireExpenseReimbursementRun(entityId, reimbursementRunId);
        Long activeRunId = lockExpenseReimbursementPeriod(entityId,
                initial.periodStartsOn(), initial.periodEndsOn());
        WorkforceExpenseReimbursementRun run = requireExpenseReimbursementRun(entityId, reimbursementRunId);
        if (run.status() == WorkforceExpenseReimbursementStatus.POSTED
                || run.status() == WorkforceExpenseReimbursementStatus.REVERSED) {
            if (!java.util.Objects.equals(run.postedJournalId(), journalId)
                    || !java.util.Objects.equals(run.postedOn(), postedOn)) {
                throw new IllegalStateException("Reimbursement posting source already has a different journal marker.");
            }
            List<WorkforceExpenseReimbursementLine> lines = reimbursementSourceLines(entityId, run);
            requireClaimConsumptionMatches(run, lines);
            if (run.status() == WorkforceExpenseReimbursementStatus.REVERSED) {
                requireReimbursementReversal(actor, run, run.reversalJournalId(), run.reversedOn(),
                        run.reversalReason());
            } else {
                requireReimbursementJournal(actor, run, journalId, postedOn, JournalStatus.POSTED);
            }
            return run;
        }
        if (run.status() != WorkforceExpenseReimbursementStatus.APPROVED_PREVIEW
                || activeRunId == null || activeRunId.longValue() != run.id()) {
            throw new IllegalStateException("Only the active approved reimbursement snapshot can be posted.");
        }
        if (postedOn == null || !postedOn.equals(run.periodEndsOn())) {
            throw new IllegalArgumentException("Reimbursement journal date must equal the snapshot's final date.");
        }
        List<WorkforceExpenseReimbursementLine> lines = reimbursementSourceLines(entityId, run);
        if (lines.size() != run.claimCount()) {
            throw new IllegalStateException("Reimbursement claim snapshot is incomplete.");
        }
        requireReimbursementJournal(actor, run, journalId, postedOn, JournalStatus.POSTED);
        List<WorkforceExpenseReimbursementLine> orderedLines = lockUnconsumedReimbursementClaims(entityId, lines);
        int updated = jdbc.update("""
                UPDATE workforce_expense_reimbursement_run
                SET posted_journal_id = ?, posted_on = ?
                WHERE entity_id = ? AND id = ? AND status = 'APPROVED_PREVIEW'
                    AND posted_journal_id IS NULL AND reversal_journal_id IS NULL
                """, journalId, postedOn, entityId, run.id());
        if (updated != 1) {
            throw new IllegalStateException("Reimbursement source changed while posting was being recorded.");
        }
        for (WorkforceExpenseReimbursementLine line : orderedLines) {
            int inserted = jdbc.update("""
                    INSERT INTO workforce_expense_reimbursement_claim_consumption
                        (entity_id, expense_claim_id, reimbursement_run_id, posted_journal_id, posted_on)
                    VALUES (?, ?, ?, ?, ?)
                    """, entityId, line.expenseClaimId(), run.id(), journalId, postedOn);
            if (inserted != 1) {
                throw new IllegalStateException("Reimbursement claim consumption was not recorded.");
            }
        }
        Instant now = clock.instant();
        event(actor, entityId, "EXPENSE_REIMBURSEMENT", run.id(), "REIMBURSEMENT_POSTED",
                "Validated journal " + journalId + " recorded; " + orderedLines.size() + " claims consumed.", now);
        return requireExpenseReimbursementRun(entityId, run.id());
    }

    @Override
    @Transactional
    public WorkforceExpenseReimbursementRun recordExpenseReimbursementReversal(
            Actor actor, long entityId, long reimbursementRunId, long reversalJournalId,
            LocalDate reversedOn, String reason) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        String reversalReason = text(reason, 240, "Reimbursement reversal reason");
        WorkforceExpenseReimbursementRun initial = requireExpenseReimbursementRun(entityId, reimbursementRunId);
        Long activeRunId = lockExpenseReimbursementPeriod(entityId,
                initial.periodStartsOn(), initial.periodEndsOn());
        WorkforceExpenseReimbursementRun run = requireExpenseReimbursementRun(entityId, reimbursementRunId);
        List<WorkforceExpenseReimbursementLine> lines = reimbursementSourceLines(entityId, run);
        if (run.status() == WorkforceExpenseReimbursementStatus.REVERSED) {
            if (!java.util.Objects.equals(run.reversalJournalId(), reversalJournalId)
                    || !java.util.Objects.equals(run.reversedOn(), reversedOn)
                    || !reversalReason.equals(run.reversalReason())) {
                throw new IllegalStateException("Reimbursement source already has a different reversal marker.");
            }
            requireClaimConsumptionMatches(run, lines);
            requireReimbursementReversal(actor, run, reversalJournalId, reversedOn, reversalReason);
            return run;
        }
        if (run.status() != WorkforceExpenseReimbursementStatus.POSTED
                || activeRunId == null || activeRunId.longValue() != run.id()) {
            throw new IllegalStateException("Only the active posted reimbursement source can be reversed.");
        }
        requireClaimConsumptionMatches(run, lines);
        requireReimbursementReversal(actor, run, reversalJournalId, reversedOn, reversalReason);
        int updated = jdbc.update("""
                UPDATE workforce_expense_reimbursement_run
                SET reversal_journal_id = ?, reversed_on = ?, reversal_reason = ?
                WHERE entity_id = ? AND id = ? AND status = 'APPROVED_PREVIEW'
                    AND posted_journal_id IS NOT NULL AND reversal_journal_id IS NULL
                """, reversalJournalId, reversedOn, reversalReason, entityId, run.id());
        if (updated != 1) {
            throw new IllegalStateException("Reimbursement source changed while reversal was being recorded.");
        }
        for (WorkforceExpenseReimbursementLine line : orderedClaimLines(lines)) {
            int consumed = jdbc.update("""
                    UPDATE workforce_expense_reimbursement_claim_consumption
                    SET reversal_journal_id = ?, reversed_on = ?, reversal_reason = ?
                    WHERE entity_id = ? AND expense_claim_id = ? AND reimbursement_run_id = ?
                        AND posted_journal_id = ? AND posted_on = ? AND reversal_journal_id IS NULL
                    """, reversalJournalId, reversedOn, reversalReason, entityId, line.expenseClaimId(), run.id(),
                    run.postedJournalId(), run.postedOn());
            if (consumed != 1) {
                throw new IllegalStateException("Reimbursement claim consumption changed during reversal.");
            }
        }
        int released = jdbc.update("""
                UPDATE workforce_expense_reimbursement_period_lock SET active_run_id = NULL
                WHERE entity_id = ? AND period_starts_on = ? AND period_ends_on = ? AND active_run_id = ?
                """, entityId, run.periodStartsOn(), run.periodEndsOn(), run.id());
        if (released != 1) {
            throw new IllegalStateException("Reimbursement period lock changed during reversal.");
        }
        Instant now = clock.instant();
        event(actor, entityId, "EXPENSE_REIMBURSEMENT", run.id(), "REIMBURSEMENT_REVERSED",
                "Reversal journal " + reversalJournalId + " recorded; consumed claims remain unavailable.", now);
        return requireExpenseReimbursementRun(entityId, run.id());
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkforceExpenseReimbursementRun> expenseReimbursementRuns(Actor actor, long entityId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        return jdbc.query("""
                SELECT * FROM workforce_expense_reimbursement_run WHERE entity_id = ?
                ORDER BY period_starts_on DESC, id DESC
                """, REIMBURSEMENT_RUN_ROW, entityId);
    }

    @Override
    @Transactional(readOnly = true)
    public WorkforceExpenseReimbursementRun expenseReimbursementRun(Actor actor, long entityId,
                                                                      long reimbursementRunId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        return requireExpenseReimbursementRun(entityId, reimbursementRunId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkforceExpenseReimbursementLine> expenseReimbursementLines(
            Actor actor, long entityId, long reimbursementRunId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requireExpenseReimbursementRun(entityId, reimbursementRunId);
        return jdbc.query("""
                SELECT * FROM workforce_expense_reimbursement_line
                WHERE entity_id = ? AND reimbursement_run_id = ? ORDER BY incurred_on, expense_claim_id
                """, REIMBURSEMENT_LINE_ROW, entityId, reimbursementRunId);
    }

    @Override
    @Transactional
    public WorkforcePayrollRun generatePayrollPreview(Actor actor, long entityId, LocalDate periodStartsOn,
                                                      LocalDate periodEndsOn, String idempotencyKey) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        validateMonthlyPeriod(periodStartsOn, periodEndsOn);
        String key = idempotencyKey(idempotencyKey);
        Long activeRunId = lockPayrollPeriod(entityId, periodStartsOn, periodEndsOn);
        List<WorkforcePayrollRun> byKey = jdbc.query("""
                SELECT * FROM workforce_payroll_run WHERE entity_id = ? AND idempotency_key = ?
                """, PAYROLL_ROW, entityId, key);
        if (!byKey.isEmpty()) {
            WorkforcePayrollRun existing = byKey.getFirst();
            if (existing.periodStartsOn().equals(periodStartsOn) && existing.periodEndsOn().equals(periodEndsOn)) {
                return existing;
            }
            throw new IllegalArgumentException("Payroll idempotency key was reused for another period.");
        }
        if (activeRunId != null) {
            throw new IllegalStateException("A payroll preview already locks this entity pay period.");
        }
        if (exists("""
                SELECT id FROM workforce_payroll_run
                WHERE entity_id = ? AND period_starts_on = ? AND period_ends_on = ?
                """, entityId, periodStartsOn, periodEndsOn)) {
            throw new IllegalStateException("A retained payroll source exists; use its explicit replacement flow.");
        }
        return createPayrollSnapshot(actor, entity, periodStartsOn, periodEndsOn, key, null, null);
    }

    @Override
    @Transactional
    public WorkforcePayrollRun reopenPayrollPreview(Actor actor, long entityId, long cancelledRunId,
                                                     String idempotencyKey) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        String key = idempotencyKey(idempotencyKey);
        WorkforcePayrollRun cancelledRun = requirePayrollRun(entityId, cancelledRunId);
        List<WorkforcePayrollRun> byKey = jdbc.query("""
                SELECT * FROM workforce_payroll_run WHERE entity_id = ? AND idempotency_key = ?
                """, PAYROLL_ROW, entityId, key);
        if (!byKey.isEmpty()) {
            WorkforcePayrollRun existing = byKey.getFirst();
            if (java.util.Objects.equals(existing.reopenedFromRunId(), cancelledRunId)
                    && existing.periodStartsOn().equals(cancelledRun.periodStartsOn())
                    && existing.periodEndsOn().equals(cancelledRun.periodEndsOn())) {
                return existing;
            }
            throw new IllegalArgumentException("Payroll idempotency key was reused for a different preview.");
        }
        if (cancelledRun.status() != WorkforcePayrollStatus.CANCELLED) {
            throw new IllegalStateException("Only a cancelled payroll preview can be reopened.");
        }
        validateMonthlyPeriod(cancelledRun.periodStartsOn(), cancelledRun.periodEndsOn());
        Long activeRunId = lockPayrollPeriod(entityId, cancelledRun.periodStartsOn(), cancelledRun.periodEndsOn());
        if (activeRunId != null) {
            throw new IllegalStateException("Another payroll preview already locks this entity pay period.");
        }
        Long latestRunId = jdbc.queryForObject("""
                SELECT MAX(id) FROM workforce_payroll_run
                WHERE entity_id = ? AND period_starts_on = ? AND period_ends_on = ?
                """, Long.class, entityId, cancelledRun.periodStartsOn(), cancelledRun.periodEndsOn());
        if (latestRunId == null || latestRunId != cancelledRunId) {
            throw new IllegalStateException("Only the latest cancelled preview can be reopened.");
        }
        return createPayrollSnapshot(actor, platform.legalEntity(actor, entityId), cancelledRun.periodStartsOn(),
                cancelledRun.periodEndsOn(), key, cancelledRunId, null);
    }

    @Override
    @Transactional
    public WorkforcePayrollRun replaceReversedPayrollPreview(
            Actor actor, long entityId, long reversedRunId, String idempotencyKey) {
        requireAdministrator(actor);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        String key = idempotencyKey(idempotencyKey);
        WorkforcePayrollRun reversedRun = requirePayrollRun(entityId, reversedRunId);
        List<WorkforcePayrollRun> byKey = jdbc.query("""
                SELECT * FROM workforce_payroll_run WHERE entity_id = ? AND idempotency_key = ?
                """, PAYROLL_ROW, entityId, key);
        if (!byKey.isEmpty()) {
            WorkforcePayrollRun existing = byKey.getFirst();
            if (java.util.Objects.equals(existing.replacementForRunId(), reversedRunId)
                    && existing.periodStartsOn().equals(reversedRun.periodStartsOn())
                    && existing.periodEndsOn().equals(reversedRun.periodEndsOn())) {
                return existing;
            }
            throw new IllegalArgumentException("Payroll idempotency key was reused for a different replacement.");
        }
        if (reversedRun.status() != WorkforcePayrollStatus.REVERSED) {
            throw new IllegalStateException("Only a reversed payroll source can create a replacement snapshot.");
        }
        validateMonthlyPeriod(reversedRun.periodStartsOn(), reversedRun.periodEndsOn());
        Long activeRunId = lockPayrollPeriod(entityId, reversedRun.periodStartsOn(), reversedRun.periodEndsOn());
        reversedRun = requirePayrollRun(entityId, reversedRunId);
        List<WorkforcePayrollRun> afterLockByKey = jdbc.query("""
                SELECT * FROM workforce_payroll_run WHERE entity_id = ? AND idempotency_key = ?
                """, PAYROLL_ROW, entityId, key);
        if (!afterLockByKey.isEmpty()) {
            WorkforcePayrollRun existing = afterLockByKey.getFirst();
            if (java.util.Objects.equals(existing.replacementForRunId(), reversedRunId)
                    && existing.periodStartsOn().equals(reversedRun.periodStartsOn())
                    && existing.periodEndsOn().equals(reversedRun.periodEndsOn())) {
                return existing;
            }
            throw new IllegalArgumentException("Payroll idempotency key was reused for a different replacement.");
        }
        if (reversedRun.status() != WorkforcePayrollStatus.REVERSED || activeRunId != null) {
            throw new IllegalStateException("A payroll preview already locks this reversed source period.");
        }
        Long latestRunId = jdbc.queryForObject("""
                SELECT MAX(id) FROM workforce_payroll_run
                WHERE entity_id = ? AND period_starts_on = ? AND period_ends_on = ?
                """, Long.class, entityId, reversedRun.periodStartsOn(), reversedRun.periodEndsOn());
        if (latestRunId == null || latestRunId.longValue() != reversedRunId
                || exists("SELECT id FROM workforce_payroll_run WHERE entity_id = ? AND replacement_for_run_id = ?",
                entityId, reversedRunId)) {
            throw new IllegalStateException("Only the latest reversed run without a replacement can be replaced.");
        }
        return createPayrollSnapshot(actor, entity, reversedRun.periodStartsOn(), reversedRun.periodEndsOn(),
                key, null, reversedRunId);
    }

    private WorkforcePayrollRun createPayrollSnapshot(Actor actor, LegalEntity entity, LocalDate periodStartsOn,
                                                       LocalDate periodEndsOn, String key, Long reopenedFromRunId,
                                                       Long replacementForRunId) {
        long entityId = entity.id();
        if (exists("""
                SELECT id FROM workforce_time_entry WHERE entity_id = ? AND status = 'SUBMITTED'
                    AND work_date BETWEEN ? AND ?
                """, entityId, periodStartsOn, periodEndsOn)) {
            throw new IllegalStateException("Resolve submitted timesheet lines before generating payroll.");
        }
        List<PayrollInput> inputs = jdbc.query("""
                SELECT e.id, e.reference, e.hourly_rate, SUM(t.hours) AS hours
                FROM workforce_time_entry t JOIN workforce_employee e
                    ON e.entity_id = t.entity_id AND e.id = t.employee_id
                WHERE t.entity_id = ? AND t.status = 'APPROVED' AND t.work_date BETWEEN ? AND ?
                    AND NOT EXISTS (SELECT 1 FROM workforce_time_entry_reversal r
                        WHERE r.entity_id = t.entity_id AND r.time_entry_id = t.id)
                GROUP BY e.id, e.reference, e.hourly_rate ORDER BY e.id
                """, (rs, row) -> new PayrollInput(rs.getLong("id"), rs.getString("reference"),
                rs.getBigDecimal("hourly_rate"), rs.getBigDecimal("hours")),
                entityId, periodStartsOn, periodEndsOn);
        if (inputs.isEmpty()) {
            throw new IllegalStateException("No approved timesheet hours are available for this payroll period.");
        }
        List<PayrollCalculation> calculations = new ArrayList<>();
        BigDecimal grossTotal = BigDecimal.ZERO.setScale(2);
        BigDecimal withholdingTotal = BigDecimal.ZERO.setScale(2);
        for (PayrollInput input : inputs) {
            BigDecimal gross = input.hours().multiply(input.hourlyRate()).setScale(2, RoundingMode.HALF_UP);
            BigDecimal withholding = gross.multiply(ILLUSTRATIVE_WITHHOLDING_RATE)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal net = gross.subtract(withholding);
            calculations.add(new PayrollCalculation(input, gross, withholding, net));
            grossTotal = grossTotal.add(gross);
            withholdingTotal = withholdingTotal.add(withholding);
        }
        BigDecimal netTotal = grossTotal.subtract(withholdingTotal);
        Instant now = clock.instant();
        long runId = insert("""
                INSERT INTO workforce_payroll_run (entity_id, period_starts_on, period_ends_on, gross_amount,
                    illustrative_withholding, net_amount, currency, employee_count, status, idempotency_key,
                    created_by, created_at, reopened_from_run_id, replacement_for_run_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?)
                """, entityId, periodStartsOn, periodEndsOn, grossTotal, withholdingTotal, netTotal,
                entity.currency(), calculations.size(), key, actor.id(), offset(now), reopenedFromRunId,
                replacementForRunId);
        for (PayrollCalculation calculation : calculations) {
            PayrollInput input = calculation.input();
            jdbc.update("""
                    INSERT INTO workforce_payroll_line (entity_id, payroll_run_id, employee_id,
                        employee_reference, hours, hourly_rate, gross_amount, illustrative_withholding,
                        net_amount, currency)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, entityId, runId, input.employeeId(), input.employeeReference(), input.hours(),
                    input.hourlyRate(), calculation.gross(), calculation.withholding(), calculation.net(),
                    entity.currency());
        }
        int activated = jdbc.update("""
                UPDATE workforce_payroll_period_lock SET active_run_id = ?
                WHERE entity_id = ? AND period_starts_on = ? AND period_ends_on = ? AND active_run_id IS NULL
                """, runId, entityId, periodStartsOn, periodEndsOn);
        if (activated != 1) {
            throw new IllegalStateException("Payroll period lock changed while the preview was being created.");
        }
        String eventType = replacementForRunId != null ? "PAYROLL_PREVIEW_REPLACED"
                : reopenedFromRunId == null ? "PAYROLL_PREVIEW_CREATED" : "PAYROLL_PREVIEW_REOPENED";
        String action = replacementForRunId != null ? "replaced reversed run " + replacementForRunId
                : reopenedFromRunId == null ? "created" : "reopened from " + reopenedFromRunId;
        event(actor, entityId, "PAYROLL", runId, eventType,
                "Non-posting payroll preview " + action + " for " + periodStartsOn + " through " + periodEndsOn + ".",
                now);
        platform.recordAuditEvent(actor, "Illustrative payroll preview " + runId + " " + action + " for entity "
                + entityId + "; no tax filing, journal or payment");
        return requirePayrollRun(entityId, runId);
    }

    @Override
    @Transactional
    public WorkforcePayrollRun approvePayrollPreview(Actor actor, long entityId, long payrollRunId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        WorkforcePayrollRun run = requirePayrollRun(entityId, payrollRunId);
        Long activeRunId = lockPayrollPeriod(entityId, run.periodStartsOn(), run.periodEndsOn());
        run = requirePayrollRun(entityId, payrollRunId);
        if (activeRunId == null || activeRunId.longValue() != payrollRunId) {
            throw new IllegalStateException("Only the active payroll preview can be approved.");
        }
        if (run.status() == WorkforcePayrollStatus.APPROVED) {
            return run;
        }
        if (run.status() != WorkforcePayrollStatus.DRAFT) {
            throw new IllegalStateException("Only a draft payroll preview can be approved.");
        }
        Instant now = clock.instant();
        int updated = jdbc.update("""
                UPDATE workforce_payroll_run SET status = 'APPROVED', approved_by = ?
                WHERE entity_id = ? AND id = ? AND status = 'DRAFT' AND cancelled_at IS NULL
                """, actor.id(), entityId, payrollRunId);
        if (updated != 1) {
            throw new IllegalStateException("Payroll preview changed while approval was being processed.");
        }
        event(actor, entityId, "PAYROLL", payrollRunId, "PAYROLL_PREVIEW_APPROVED",
                "Simulated payroll preview approved; no posting or payment.", now);
        platform.recordAuditEvent(actor, "Illustrative payroll preview " + payrollRunId
                + " approved for entity " + entityId + "; no journal or payment");
        return requirePayrollRun(entityId, payrollRunId);
    }

    @Override
    @Transactional
    public WorkforcePayrollRun cancelPayrollPreview(Actor actor, long entityId, long payrollRunId, String reason) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        String note = text(reason, 300, "Payroll preview cancellation reason");
        WorkforcePayrollRun run = requirePayrollRun(entityId, payrollRunId);
        if (run.status() == WorkforcePayrollStatus.CANCELLED) {
            if (actor.id().equals(run.cancelledBy()) && note.equals(run.cancellationReason())) {
                return run;
            }
            throw new IllegalStateException("Cancelled payroll preview is immutable; its period may be reopened.");
        }
        Long activeRunId = lockPayrollPeriod(entityId, run.periodStartsOn(), run.periodEndsOn());
        run = requirePayrollRun(entityId, payrollRunId);
        if (run.status() == WorkforcePayrollStatus.CANCELLED) {
            if (actor.id().equals(run.cancelledBy()) && note.equals(run.cancellationReason())) {
                return run;
            }
            throw new IllegalStateException("Payroll preview was cancelled with a different reason.");
        }
        if (activeRunId == null || activeRunId.longValue() != payrollRunId) {
            throw new IllegalStateException("Only the active payroll preview can be cancelled.");
        }
        if (run.status() != WorkforcePayrollStatus.DRAFT && run.status() != WorkforcePayrollStatus.APPROVED) {
            throw new IllegalStateException("Posted or reversed payroll sources cannot be cancelled.");
        }
        Instant now = clock.instant();
        int cancelled = jdbc.update("""
                UPDATE workforce_payroll_run SET cancelled_by = ?, cancellation_reason = ?, cancelled_at = ?
                WHERE entity_id = ? AND id = ? AND status IN ('DRAFT', 'APPROVED') AND cancelled_at IS NULL
                    AND posted_journal_id IS NULL AND reversal_journal_id IS NULL
                """, actor.id(), note, offset(now), entityId, payrollRunId);
        if (cancelled != 1) {
            throw new IllegalStateException("Payroll preview changed while cancellation was being processed.");
        }
        int released = jdbc.update("""
                UPDATE workforce_payroll_period_lock SET active_run_id = NULL
                WHERE entity_id = ? AND period_starts_on = ? AND period_ends_on = ? AND active_run_id = ?
                """, entityId, run.periodStartsOn(), run.periodEndsOn(), payrollRunId);
        if (released != 1) {
            throw new IllegalStateException("Payroll period lock changed while cancellation was being processed.");
        }
        event(actor, entityId, "PAYROLL", payrollRunId, "PAYROLL_PREVIEW_CANCELLED",
                "Simulated payroll preview cancelled; snapshot retained and period released.", now);
        platform.recordAuditEvent(actor, "Illustrative payroll preview " + payrollRunId + " cancelled for entity "
                + entityId + "; no journal or payment was reversed");
        return requirePayrollRun(entityId, payrollRunId);
    }

    @Override
    @Transactional
    public WorkforcePayrollRun recordPayrollPosting(
            Actor actor, long entityId, long payrollRunId, long journalId, LocalDate postedOn) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        WorkforcePayrollRun initial = requirePayrollRun(entityId, payrollRunId);
        Long activeRunId = lockPayrollPeriod(entityId, initial.periodStartsOn(), initial.periodEndsOn());
        WorkforcePayrollRun run = requirePayrollRun(entityId, payrollRunId);
        if (run.status() == WorkforcePayrollStatus.POSTED || run.status() == WorkforcePayrollStatus.REVERSED) {
            if (!java.util.Objects.equals(run.postedJournalId(), journalId)
                    || !java.util.Objects.equals(run.postedOn(), postedOn)) {
                throw new IllegalStateException("Payroll source already has a different posting marker.");
            }
            if (run.status() == WorkforcePayrollStatus.REVERSED) {
                requirePayrollReversal(actor, run, run.reversalJournalId(), run.reversedOn(), run.reversalReason());
            } else {
                requirePayrollJournal(actor, run, journalId, postedOn, JournalStatus.POSTED);
            }
            return run;
        }
        if (run.status() != WorkforcePayrollStatus.APPROVED
                || activeRunId == null || activeRunId.longValue() != run.id()) {
            throw new IllegalStateException("Only the active approved payroll source can be posted.");
        }
        if (postedOn == null || !postedOn.equals(run.periodEndsOn())) {
            throw new IllegalArgumentException("Payroll journal date must equal the snapshot's final date.");
        }
        requirePayrollJournal(actor, run, journalId, postedOn, JournalStatus.POSTED);
        int updated = jdbc.update("""
                UPDATE workforce_payroll_run SET posted_journal_id = ?, posted_on = ?
                WHERE entity_id = ? AND id = ? AND status = 'APPROVED' AND cancelled_at IS NULL
                    AND posted_journal_id IS NULL AND reversal_journal_id IS NULL
                """, journalId, postedOn, entityId, run.id());
        if (updated != 1) {
            throw new IllegalStateException("Payroll source changed while posting was being recorded.");
        }
        Instant now = clock.instant();
        event(actor, entityId, "PAYROLL", run.id(), "PAYROLL_POSTED",
                "Validated journal " + journalId + " recorded for the immutable payroll snapshot.", now);
        return requirePayrollRun(entityId, run.id());
    }

    @Override
    @Transactional
    public WorkforcePayrollRun recordPayrollReversal(
            Actor actor, long entityId, long payrollRunId, long reversalJournalId, LocalDate reversedOn, String reason) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        String reversalReason = text(reason, 240, "Payroll reversal reason");
        WorkforcePayrollRun initial = requirePayrollRun(entityId, payrollRunId);
        Long activeRunId = lockPayrollPeriod(entityId, initial.periodStartsOn(), initial.periodEndsOn());
        WorkforcePayrollRun run = requirePayrollRun(entityId, payrollRunId);
        if (run.status() == WorkforcePayrollStatus.REVERSED) {
            if (!java.util.Objects.equals(run.reversalJournalId(), reversalJournalId)
                    || !java.util.Objects.equals(run.reversedOn(), reversedOn)
                    || !reversalReason.equals(run.reversalReason())) {
                throw new IllegalStateException("Payroll source already has a different reversal marker.");
            }
            requirePayrollReversal(actor, run, reversalJournalId, reversedOn, reversalReason);
            return run;
        }
        if (run.status() != WorkforcePayrollStatus.POSTED
                || activeRunId == null || activeRunId.longValue() != run.id()) {
            throw new IllegalStateException("Only the active posted payroll source can be reversed.");
        }
        requirePayrollReversal(actor, run, reversalJournalId, reversedOn, reversalReason);
        int updated = jdbc.update("""
                UPDATE workforce_payroll_run
                SET reversal_journal_id = ?, reversed_on = ?, reversal_reason = ?
                WHERE entity_id = ? AND id = ? AND status = 'APPROVED'
                    AND posted_journal_id IS NOT NULL AND reversal_journal_id IS NULL
                """, reversalJournalId, reversedOn, reversalReason, entityId, run.id());
        if (updated != 1) {
            throw new IllegalStateException("Payroll source changed while reversal was being recorded.");
        }
        int released = jdbc.update("""
                UPDATE workforce_payroll_period_lock SET active_run_id = NULL
                WHERE entity_id = ? AND period_starts_on = ? AND period_ends_on = ? AND active_run_id = ?
                """, entityId, run.periodStartsOn(), run.periodEndsOn(), run.id());
        if (released != 1) {
            throw new IllegalStateException("Payroll period lock changed during reversal.");
        }
        Instant now = clock.instant();
        event(actor, entityId, "PAYROLL", run.id(), "PAYROLL_REVERSED",
                "Reversal journal " + reversalJournalId + " recorded; original snapshot and posting markers retained.",
                now);
        return requirePayrollRun(entityId, run.id());
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkforcePayrollRun> payrollRuns(Actor actor, long entityId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        return jdbc.query("""
                SELECT * FROM workforce_payroll_run WHERE entity_id = ?
                ORDER BY period_starts_on DESC, id DESC
                """, PAYROLL_ROW, entityId);
    }

    @Override
    @Transactional(readOnly = true)
    public WorkforcePayrollRun payrollRun(Actor actor, long entityId, long payrollRunId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        return requirePayrollRun(entityId, payrollRunId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkforcePayrollLine> payrollLines(Actor actor, long entityId, long payrollRunId) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requirePayrollRun(entityId, payrollRunId);
        return jdbc.query("""
                SELECT * FROM workforce_payroll_line WHERE entity_id = ? AND payroll_run_id = ?
                ORDER BY employee_id
                """, PAYROLL_LINE_ROW, entityId, payrollRunId);
    }

    @Override
    @Transactional
    public WorkforceServiceAppointment createServiceAppointment(
            Actor actor, long entityId, WorkforceServiceAppointmentRequest request) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        if (request == null) {
            throw new IllegalArgumentException("Service appointment request is required.");
        }
        String key = appointmentKey(request.externalKey());
        if (request.serviceTicketId() <= 0) {
            throw new IllegalArgumentException("Service ticket reference is required.");
        }
        String revision = text(request.skillMappingRevision(), 100, "Skill mapping revision");
        List<WorkforceServiceAppointmentSkillRequirement> skills = requiredSkills(request.requiredSkills());
        if (request.startsAt() == null || request.endsAt() == null) {
            throw new IllegalArgumentException("Appointment start and end are required.");
        }
        WorkforceEmployee employee = lockEmployeeRecord(entityId, request.employeeId());
        WorkforceServiceAppointment existing = appointmentByKey(entityId, "create_key", key);
        if (existing != null) {
            if (appointmentMatches(existing, request, revision, skills)) {
                return existing;
            }
            throw new IllegalArgumentException("The service appointment key was already used with a different payload.");
        }
        if (!employee.active()) {
            throw new IllegalStateException("Inactive employees cannot receive new Workforce records.");
        }
        ZoneId zone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        ZoneOffset startOffset = resolveOffset(zone, request.startsAt(), request.startOffset(), "start");
        ZoneOffset endOffset = resolveOffset(zone, request.endsAt(), request.endOffset(), "end");
        Instant startInstant = request.startsAt().toInstant(startOffset);
        Instant endInstant = request.endsAt().toInstant(endOffset);
        if (!startInstant.isBefore(endInstant)) {
            throw new IllegalArgumentException("Appointment end must be after its start.");
        }
        requireSkillEvidence(entityId, employee.id(), skills, request.startsAt().toLocalDate(),
                request.endsAt().toLocalDate());
        if (exists("""
                SELECT id FROM workforce_leave_request WHERE entity_id = ? AND employee_id = ?
                    AND status IN ('SUBMITTED', 'APPROVED') AND starts_on <= ? AND ends_on >= ?
                """, entityId, employee.id(), request.endsAt().toLocalDate(), request.startsAt().toLocalDate())) {
            throw new IllegalStateException("Submitted or approved leave makes the employee unavailable.");
        }
        requireContainingShift(entityId, employee.id(), zone, request, startInstant, endInstant);
        if (exists("""
                SELECT id FROM workforce_service_appointment WHERE entity_id = ? AND employee_id = ?
                    AND status = 'BOOKED' AND start_instant < ? AND end_instant > ?
                """, entityId, employee.id(), offset(endInstant), offset(startInstant))) {
            throw new IllegalStateException("Employee already has an overlapping booked appointment.");
        }
        if (exists("""
                SELECT id FROM workforce_service_appointment WHERE entity_id = ? AND service_ticket_id = ?
                    AND status = 'BOOKED'
                """, entityId, request.serviceTicketId())) {
            throw new IllegalStateException("The service ticket already has a booked appointment.");
        }
        Instant now = clock.instant();
        long appointmentId;
        try {
            appointmentId = insert("""
                    INSERT INTO workforce_service_appointment (entity_id, employee_id, service_ticket_id,
                        skill_mapping_revision, starts_at, ends_at, start_offset_input_seconds,
                        end_offset_input_seconds, zone_id, start_offset_seconds, end_offset_seconds,
                        start_instant, end_instant, status, active_ticket_key, create_key, created_by, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'BOOKED', ?, ?, ?, ?)
                    """, entityId, employee.id(), request.serviceTicketId(), revision, request.startsAt(),
                    request.endsAt(), request.startOffset() == null ? null : request.startOffset().getTotalSeconds(),
                    request.endOffset() == null ? null : request.endOffset().getTotalSeconds(), zone.getId(),
                    startOffset.getTotalSeconds(), endOffset.getTotalSeconds(), offset(startInstant),
                    offset(endInstant), request.serviceTicketId(), key, actor.id(), offset(now));
        } catch (DuplicateKeyException ex) {
            WorkforceServiceAppointment raced = appointmentByKey(entityId, "create_key", key);
            if (raced != null && appointmentMatches(raced, request, revision, skills)) {
                return raced;
            }
            if (raced != null) {
                throw new IllegalArgumentException(
                        "The service appointment key was already used with a different payload.", ex);
            }
            throw new IllegalStateException("The service ticket already has a booked appointment.", ex);
        }
        for (int position = 0; position < skills.size(); position++) {
            WorkforceServiceAppointmentSkillRequirement skill = skills.get(position);
            jdbc.update("""
                    INSERT INTO workforce_service_appointment_skill (entity_id, appointment_id, position,
                        skill_reference, minimum_level) VALUES (?, ?, ?, ?, ?)
                    """, entityId, appointmentId, position, skill.skillReference(), skill.minimumLevel().name());
        }
        event(actor, entityId, "SERVICE_APPT", appointmentId, "APPOINTMENT_BOOKED",
                "Service ticket " + request.serviceTicketId() + " booked for " + employee.reference() + " from "
                        + startInstant + " to " + endInstant + ".", now);
        return requireServiceAppointment(entityId, appointmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public WorkforceServiceAppointment serviceAppointment(Actor actor, long entityId, long appointmentId) {
        platform.legalEntity(actor, entityId);
        return requireServiceAppointment(entityId, appointmentId);
    }

    @Override
    @Transactional
    public WorkforceServiceAppointment cancelServiceAppointment(
            Actor actor, long entityId, long appointmentId, String externalKey, String reason) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        String key = appointmentKey(externalKey);
        String note = text(reason, 300, "Service appointment cancellation reason");
        WorkforceServiceAppointment appointment = requireServiceAppointment(entityId, appointmentId);
        lockEmployeeRecord(entityId, appointment.employeeId());
        appointment = requireServiceAppointment(entityId, appointmentId);
        WorkforceServiceAppointment replay = appointmentByKey(entityId, "cancel_key", key);
        if (replay != null) {
            if (replay.id() == appointmentId && note.equals(replay.cancelReason())) {
                return replay;
            }
            throw new IllegalArgumentException("The service appointment cancellation key was already used with a different payload.");
        }
        if (appointment.status() != WorkforceServiceAppointmentStatus.BOOKED) {
            throw new IllegalStateException("Only a booked service appointment can be cancelled.");
        }
        Instant now = clock.instant();
        int updated = jdbc.update("""
                UPDATE workforce_service_appointment SET status = 'CANCELLED', active_ticket_key = NULL,
                    cancel_key = ?, cancel_reason = ?, cancelled_by = ?, cancelled_at = ?
                WHERE entity_id = ? AND id = ? AND status = 'BOOKED'
                """, key, note, actor.id(), offset(now), entityId, appointmentId);
        if (updated != 1) {
            throw new IllegalStateException("Service appointment changed while cancellation was being processed.");
        }
        event(actor, entityId, "SERVICE_APPT", appointmentId, "APPOINTMENT_CANCELLED", note, now);
        return requireServiceAppointment(entityId, appointmentId);
    }

    private String appointmentKey(String key) {
        if (key == null || !APPOINTMENT_KEY.matcher(key).matches()) {
            throw new IllegalArgumentException(
                    "Appointment key must be 1–100 canonical lowercase letters, digits or :_.- characters.");
        }
        return key;
    }

    private List<WorkforceServiceAppointmentSkillRequirement> requiredSkills(
            List<WorkforceServiceAppointmentSkillRequirement> requested) {
        if (requested == null) {
            throw new IllegalArgumentException("Required skills are mandatory; use an empty list only for no-skill mapping.");
        }
        List<WorkforceServiceAppointmentSkillRequirement> skills = new ArrayList<>();
        for (WorkforceServiceAppointmentSkillRequirement skill : requested) {
            if (skill == null || skill.minimumLevel() == null) {
                throw new IllegalArgumentException("Each required skill needs a reference and minimum level.");
            }
            WorkforceServiceAppointmentSkillRequirement normalized =
                    new WorkforceServiceAppointmentSkillRequirement(reference(skill.skillReference()),
                            skill.minimumLevel());
            if (skills.stream().anyMatch(other -> other.skillReference().equals(normalized.skillReference()))) {
                throw new IllegalArgumentException("Required skill references must be unique.");
            }
            skills.add(normalized);
        }
        return List.copyOf(skills);
    }

    private boolean appointmentMatches(WorkforceServiceAppointment existing, WorkforceServiceAppointmentRequest request,
                                       String revision, List<WorkforceServiceAppointmentSkillRequirement> skills) {
        return existing.serviceTicketId() == request.serviceTicketId()
                && existing.employeeId() == request.employeeId()
                && existing.skillMappingRevision().equals(revision)
                && existing.requiredSkills().equals(skills)
                && existing.startsAt().equals(request.startsAt()) && existing.endsAt().equals(request.endsAt())
                && Objects.equals(existing.startOffsetInput(), request.startOffset())
                && Objects.equals(existing.endOffsetInput(), request.endOffset());
    }

    private ZoneOffset resolveOffset(ZoneId zone, LocalDateTime local, ZoneOffset supplied, String label) {
        List<ZoneOffset> valid = zone.getRules().getValidOffsets(local);
        if (valid.isEmpty()) {
            throw new IllegalArgumentException("Appointment " + label + " falls in a daylight-saving gap.");
        }
        if (supplied != null) {
            if (!valid.contains(supplied)) {
                throw new IllegalArgumentException("Appointment " + label + " offset is not valid for the entity time zone.");
            }
            return supplied;
        }
        if (valid.size() != 1) {
            throw new IllegalArgumentException("Appointment " + label + " is ambiguous; supply its offset.");
        }
        return valid.getFirst();
    }

    private Instant shiftInstant(ZoneId zone, LocalDateTime local) {
        List<ZoneOffset> valid = zone.getRules().getValidOffsets(local);
        if (valid.size() != 1) {
            throw new IllegalStateException("A shift bound is missing or ambiguous in the entity time zone.");
        }
        return local.toInstant(valid.getFirst());
    }

    private void requireSkillEvidence(long entityId, long employeeId,
                                      List<WorkforceServiceAppointmentSkillRequirement> skills,
                                      LocalDate startDate, LocalDate endDate) {
        for (WorkforceServiceAppointmentSkillRequirement skill : skills) {
            List<WorkforceSkillAssessment> latest = jdbc.query("""
                    SELECT * FROM workforce_skill_assessment
                    WHERE entity_id = ? AND employee_id = ? AND skill_reference = ? AND assessed_on <= ?
                    ORDER BY assessed_on DESC, id DESC LIMIT 1
                    """, SKILL_ASSESSMENT_ROW, entityId, employeeId, skill.skillReference(), startDate);
            if (latest.isEmpty() || latest.getFirst().proficiencyLevel().compareTo(skill.minimumLevel()) < 0
                    || (latest.getFirst().validUntil() != null && latest.getFirst().validUntil().isBefore(endDate))) {
                throw new IllegalStateException("Employee lacks current recorded evidence for skill "
                        + skill.skillReference() + ".");
            }
        }
    }

    private void requireContainingShift(long entityId, long employeeId, ZoneId zone,
                                        WorkforceServiceAppointmentRequest request,
                                        Instant startInstant, Instant endInstant) {
        List<WorkforceShift> candidates = jdbc.query("""
                SELECT * FROM workforce_shift WHERE entity_id = ? AND employee_id = ? AND status = 'SCHEDULED'
                    AND starts_at < ? AND ends_at > ? ORDER BY starts_at
                """, SHIFT_ROW, entityId, employeeId, request.endsAt().plusDays(1), request.startsAt().minusDays(1));
        for (WorkforceShift shift : candidates) {
            Instant shiftStart = shiftInstant(zone, shift.startsAt());
            Instant shiftEnd = shiftInstant(zone, shift.endsAt());
            if (!shiftStart.isAfter(startInstant) && !shiftEnd.isBefore(endInstant)) {
                return;
            }
        }
        throw new IllegalStateException("The appointment must fit wholly inside one scheduled shift.");
    }

    private void ensureNoBookedAppointmentOnDates(long entityId, long employeeId, LocalDate startsOn, LocalDate endsOn) {
        if (exists("""
                SELECT id FROM workforce_service_appointment WHERE entity_id = ? AND employee_id = ?
                    AND status = 'BOOKED' AND CAST(starts_at AS DATE) <= ? AND CAST(ends_at AS DATE) >= ?
                """, entityId, employeeId, endsOn, startsOn)) {
            throw new IllegalStateException("Cancel booked service appointments on these dates before leave.");
        }
    }

    private void ensureNoBookedAppointmentInShift(Actor actor, long entityId, WorkforceShift shift) {
        List<Instant[]> candidates = jdbc.query("""
                SELECT start_instant, end_instant FROM workforce_service_appointment
                WHERE entity_id = ? AND employee_id = ? AND status = 'BOOKED' AND starts_at < ? AND ends_at > ?
                """, (rs, row) -> new Instant[] {rs.getObject("start_instant", OffsetDateTime.class).toInstant(),
                        rs.getObject("end_instant", OffsetDateTime.class).toInstant()},
                entityId, shift.employeeId(), shift.endsAt().plusDays(1), shift.startsAt().minusDays(1));
        if (candidates.isEmpty()) {
            return;
        }
        ZoneId zone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        Instant shiftStart = shiftInstant(zone, shift.startsAt());
        Instant shiftEnd = shiftInstant(zone, shift.endsAt());
        for (Instant[] window : candidates) {
            if (!window[0].isBefore(shiftStart) && !window[1].isAfter(shiftEnd)) {
                throw new IllegalStateException("Cancel the booked service appointment inside this shift first.");
            }
        }
    }

    private WorkforceServiceAppointment appointmentByKey(long entityId, String column, String key) {
        List<WorkforceServiceAppointment> rows = jdbc.query(
                "SELECT * FROM workforce_service_appointment WHERE entity_id = ? AND " + column + " = ?",
                APPOINTMENT_ROW, entityId, key);
        return rows.isEmpty() ? null : withSkills(rows.getFirst());
    }

    private WorkforceServiceAppointment requireServiceAppointment(long entityId, long appointmentId) {
        List<WorkforceServiceAppointment> rows = jdbc.query(
                "SELECT * FROM workforce_service_appointment WHERE entity_id = ? AND id = ?",
                APPOINTMENT_ROW, entityId, appointmentId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Service appointment does not exist in the selected entity.");
        }
        return withSkills(rows.getFirst());
    }

    private WorkforceServiceAppointment withSkills(WorkforceServiceAppointment row) {
        List<WorkforceServiceAppointmentSkillRequirement> skills = jdbc.query("""
                SELECT skill_reference, minimum_level FROM workforce_service_appointment_skill
                WHERE entity_id = ? AND appointment_id = ? ORDER BY position
                """, (rs, index) -> new WorkforceServiceAppointmentSkillRequirement(rs.getString("skill_reference"),
                        WorkforceSkillLevel.valueOf(rs.getString("minimum_level"))), row.entityId(), row.id());
        return new WorkforceServiceAppointment(row.id(), row.entityId(), row.employeeId(), row.serviceTicketId(),
                row.skillMappingRevision(), skills, row.startsAt(), row.startOffsetInput(), row.endsAt(),
                row.endOffsetInput(), row.zoneId(), row.startOffset(), row.endOffset(), row.startInstant(),
                row.endInstant(), row.status(), row.createKey(), row.createdBy(), row.createdAt(), row.cancelKey(),
                row.cancelReason(), row.cancelledBy(), row.cancelledAt());
    }

    private WorkforceLeaveBalance leaveBalanceFor(long entityId, WorkforceEmployee employee, LocalDate yearReference) {
        LocalDate yearStartsOn = LocalDate.of(yearReference.getYear(), 1, 1);
        LocalDate yearEndsOn = LocalDate.of(yearReference.getYear(), 12, 31);
        Integer reserved = jdbc.queryForObject("""
                SELECT COALESCE(SUM(leave_days), 0) FROM workforce_leave_request
                WHERE entity_id = ? AND employee_id = ? AND status = 'SUBMITTED'
                    AND starts_on BETWEEN ? AND ?
                """, Integer.class, entityId, employee.id(), yearStartsOn, yearEndsOn);
        Integer used = jdbc.queryForObject("""
                SELECT COALESCE(SUM(leave_days), 0) FROM workforce_leave_request
                WHERE entity_id = ? AND employee_id = ? AND status = 'APPROVED'
                    AND starts_on BETWEEN ? AND ?
                """, Integer.class, entityId, employee.id(), yearStartsOn, yearEndsOn);
        return new WorkforceLeaveBalance(employee.id(), employee.annualLeaveDays(), reserved, used,
                employee.annualLeaveDays() - reserved - used);
    }

    private void ensureNoApprovedLeave(long entityId, long employeeId, LocalDate workDate) {
        if (exists("""
                SELECT id FROM workforce_leave_request WHERE entity_id = ? AND employee_id = ?
                    AND status = 'APPROVED' AND ? BETWEEN starts_on AND ends_on
                """, entityId, employeeId, workDate)) {
            throw new IllegalStateException("Approved leave prevents time entry on this date.");
        }
    }

    private void ensureNoPendingEmployeeWork(long entityId, long employeeId, LocalDateTime now) {
        if (exists("""
                SELECT id FROM workforce_shift WHERE entity_id = ? AND employee_id = ?
                    AND status = 'SCHEDULED' AND starts_at > ?
                """, entityId, employeeId, now)
                || exists("""
                SELECT id FROM workforce_leave_request WHERE entity_id = ? AND employee_id = ?
                    AND status = 'SUBMITTED'
                """, entityId, employeeId)
                || exists("""
                SELECT id FROM workforce_time_entry WHERE entity_id = ? AND employee_id = ?
                    AND status = 'SUBMITTED'
                """, entityId, employeeId)
                || exists("""
                SELECT id FROM workforce_expense_claim WHERE entity_id = ? AND employee_id = ?
                    AND status = 'SUBMITTED'
                """, entityId, employeeId)) {
            throw new IllegalStateException("Cancel future shifts and resolve submitted approvals before deactivation.");
        }
    }

    private BigDecimal sumHours(long entityId, long employeeId, LocalDate startsOn, LocalDate endsOn) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(t.hours), CAST(0 AS DECIMAL(9, 2))) FROM workforce_time_entry t
                WHERE t.entity_id = ? AND t.employee_id = ? AND t.work_date BETWEEN ? AND ?
                    AND t.status IN ('SUBMITTED', 'APPROVED')
                    AND NOT EXISTS (SELECT 1 FROM workforce_time_entry_reversal r
                        WHERE r.entity_id = t.entity_id AND r.time_entry_id = t.id)
                """, BigDecimal.class, entityId, employeeId, startsOn, endsOn);
    }

    private BigDecimal sumHoursExcludingEntry(long entityId, long employeeId, LocalDate startsOn,
                                              LocalDate endsOn, long excludedEntryId) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(t.hours), CAST(0 AS DECIMAL(9, 2))) FROM workforce_time_entry t
                WHERE t.entity_id = ? AND t.employee_id = ? AND t.id <> ? AND t.work_date BETWEEN ? AND ?
                    AND t.status IN ('SUBMITTED', 'APPROVED')
                    AND NOT EXISTS (SELECT 1 FROM workforce_time_entry_reversal r
                        WHERE r.entity_id = t.entity_id AND r.time_entry_id = t.id)
                """, BigDecimal.class, entityId, employeeId, excludedEntryId, startsOn, endsOn);
    }

    private WorkforceTimeEntryReversal timeReversalByKey(long entityId, String key) {
        List<WorkforceTimeEntryReversal> rows = jdbc.query(TIME_REVERSAL_SELECT
                        + " WHERE r.entity_id = ? AND r.idempotency_key = ?",
                TIME_REVERSAL_ROW, entityId, key);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private WorkforceTimeEntryCorrection timeCorrectionByKey(long entityId, String key) {
        List<WorkforceTimeEntryCorrection> rows = jdbc.query("""
                SELECT * FROM workforce_time_entry_correction WHERE entity_id = ? AND idempotency_key = ?
                """, TIME_CORRECTION_ROW, entityId, key);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private boolean correctionMatches(WorkforceTimeEntryCorrection correction, long timeEntryId,
                                      LocalDate workDate, BigDecimal hours, String project, String task,
                                      String reason) {
        return correction.timeEntryId() == timeEntryId && correction.correctedWorkDate().equals(workDate)
                && correction.correctedHours().compareTo(hours) == 0
                && java.util.Objects.equals(correction.correctedProjectReference(), project)
                && java.util.Objects.equals(correction.correctedTaskReference(), task)
                && correction.reason().equals(reason);
    }

    private boolean hasPayrollRun(long entityId, LocalDate date) {
        return exists("""
                SELECT active_run_id FROM workforce_payroll_period_lock
                WHERE entity_id = ? AND active_run_id IS NOT NULL AND ? BETWEEN period_starts_on AND period_ends_on
                """, entityId, date);
    }

    private Long lockPayrollPeriod(long entityId, LocalDate startsOn, LocalDate endsOn) {
        try {
            jdbc.update("""
                    INSERT INTO workforce_payroll_period_lock
                        (entity_id, period_starts_on, period_ends_on, active_run_id)
                    VALUES (?, ?, ?, NULL)
                    """, entityId, startsOn, endsOn);
        } catch (DuplicateKeyException ignored) {
            // Existing period rows are locked by the following query.
        }
        List<Long> activeRunIds = jdbc.query("""
                SELECT active_run_id FROM workforce_payroll_period_lock
                WHERE entity_id = ? AND period_starts_on = ? AND period_ends_on = ? FOR UPDATE
                """, (rs, row) -> rs.getObject("active_run_id", Long.class), entityId, startsOn, endsOn);
        if (activeRunIds.isEmpty()) {
            throw new IllegalStateException("Payroll period lock could not be acquired.");
        }
        return activeRunIds.getFirst();
    }

    private Long lockExpenseReimbursementPeriod(long entityId, LocalDate startsOn, LocalDate endsOn) {
        try {
            jdbc.update("""
                    INSERT INTO workforce_expense_reimbursement_period_lock
                        (entity_id, period_starts_on, period_ends_on, active_run_id)
                    VALUES (?, ?, ?, NULL)
                    """, entityId, startsOn, endsOn);
        } catch (DuplicateKeyException ignored) {
            // Existing period rows are locked by the following query.
        }
        List<Long> activeRunIds = jdbc.query("""
                SELECT active_run_id FROM workforce_expense_reimbursement_period_lock
                WHERE entity_id = ? AND period_starts_on = ? AND period_ends_on = ? FOR UPDATE
                """, (rs, row) -> rs.getObject("active_run_id", Long.class), entityId, startsOn, endsOn);
        if (activeRunIds.isEmpty()) {
            throw new IllegalStateException("Expense reimbursement period lock could not be acquired.");
        }
        return activeRunIds.getFirst();
    }

    private int weekdays(LocalDate startsOn, LocalDate endsOn) {
        int days = 0;
        for (LocalDate day = startsOn; !day.isAfter(endsOn); day = day.plusDays(1)) {
            if (day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY) {
                days++;
            }
        }
        return days;
    }

    private void validateMonthlyPeriod(LocalDate startsOn, LocalDate endsOn) {
        if (startsOn == null || endsOn == null) {
            throw new IllegalArgumentException("Payroll period must be the first through last day of one month.");
        }
        if (!startsOn.equals(startsOn.withDayOfMonth(1))
                || !endsOn.equals(startsOn.with(TemporalAdjusters.lastDayOfMonth()))) {
            throw new IllegalArgumentException("Payroll period must be the first through last day of one month.");
        }
    }

    private boolean exists(String sql, Object... parameters) {
        return !jdbc.queryForList(sql, Long.class, parameters).isEmpty();
    }

    private long insert(String sql, Object... parameters) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int index = 0; index < parameters.length; index++) {
                statement.setObject(index + 1, parameters[index]);
            }
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Database did not return a Workforce identifier.");
        }
        return key.longValue();
    }

    private List<WorkforceExpenseReimbursementLine> reimbursementSourceLines(
            long entityId, WorkforceExpenseReimbursementRun run) {
        return jdbc.query("""
                SELECT * FROM workforce_expense_reimbursement_line
                WHERE entity_id = ? AND reimbursement_run_id = ? ORDER BY expense_claim_id
                """, REIMBURSEMENT_LINE_ROW, entityId, run.id());
    }

    private List<WorkforceExpenseReimbursementLine> lockUnconsumedReimbursementClaims(
            long entityId, List<WorkforceExpenseReimbursementLine> lines) {
        List<WorkforceExpenseReimbursementLine> ordered = orderedClaimLines(lines);
        for (WorkforceExpenseReimbursementLine line : ordered) {
            List<Long> claimIds = jdbc.query("""
                    SELECT id FROM workforce_expense_claim
                    WHERE entity_id = ? AND id = ? AND status = 'APPROVED' FOR UPDATE
                    """, (rs, row) -> rs.getLong("id"), entityId, line.expenseClaimId());
            if (claimIds.isEmpty()) {
                throw new IllegalStateException("Reimbursement source claim is no longer approved.");
            }
            if (exists("""
                    SELECT expense_claim_id FROM workforce_expense_reimbursement_claim_consumption
                    WHERE entity_id = ? AND expense_claim_id = ?
                    """, entityId, line.expenseClaimId())) {
                throw new IllegalStateException("An expense claim can be consumed by only one reimbursement posting.");
            }
        }
        return ordered;
    }

    private List<WorkforceExpenseReimbursementLine> orderedClaimLines(
            List<WorkforceExpenseReimbursementLine> lines) {
        return lines.stream().sorted(Comparator.comparingLong(WorkforceExpenseReimbursementLine::expenseClaimId))
                .toList();
    }

    private void requireClaimConsumptionMatches(WorkforceExpenseReimbursementRun run,
                                                 List<WorkforceExpenseReimbursementLine> lines) {
        List<ExpenseClaimConsumption> consumptions = jdbc.query("""
                SELECT * FROM workforce_expense_reimbursement_claim_consumption
                WHERE entity_id = ? AND reimbursement_run_id = ? ORDER BY expense_claim_id
                """, (rs, row) -> new ExpenseClaimConsumption(rs.getLong("expense_claim_id"),
                rs.getLong("reimbursement_run_id"), rs.getLong("posted_journal_id"),
                rs.getObject("posted_on", LocalDate.class), rs.getObject("reversal_journal_id", Long.class),
                rs.getObject("reversed_on", LocalDate.class), rs.getString("reversal_reason")),
                run.entityId(), run.id());
        List<WorkforceExpenseReimbursementLine> ordered = orderedClaimLines(lines);
        if (run.postedJournalId() == null || run.postedOn() == null
                || consumptions.size() != ordered.size() || ordered.size() != run.claimCount()) {
            throw new IllegalStateException("Reimbursement claim-consumption evidence is incomplete.");
        }
        for (int index = 0; index < ordered.size(); index++) {
            ExpenseClaimConsumption consumption = consumptions.get(index);
            if (consumption.expenseClaimId() != ordered.get(index).expenseClaimId()
                    || consumption.reimbursementRunId() != run.id()
                    || consumption.postedJournalId() != run.postedJournalId()
                    || !consumption.postedOn().equals(run.postedOn())) {
                throw new IllegalStateException("Reimbursement claim-consumption evidence conflicts with its source.");
            }
            if (run.status() == WorkforceExpenseReimbursementStatus.REVERSED) {
                if (!java.util.Objects.equals(consumption.reversalJournalId(), run.reversalJournalId())
                        || !java.util.Objects.equals(consumption.reversedOn(), run.reversedOn())
                        || !java.util.Objects.equals(consumption.reversalReason(), run.reversalReason())) {
                    throw new IllegalStateException("Reversed claim-consumption evidence is incomplete.");
                }
            } else if (consumption.reversalJournalId() != null || consumption.reversedOn() != null
                    || consumption.reversalReason() != null) {
                throw new IllegalStateException("Unreversed reimbursement source has reversed claim evidence.");
            }
        }
    }

    private void requirePayrollJournal(Actor actor, WorkforcePayrollRun run, long journalId, LocalDate journalDate,
                                       JournalStatus expectedStatus) {
        requireAccountingJournal(actor, run.entityId(), journalId,
                "WP" + Long.toString(run.id(), 36).toUpperCase(Locale.ROOT), "WORKFORCE-PAYROLL",
                "RUN:" + run.id(), run.periodEndsOn(), run.currency(), expectedStatus);
        if (!run.periodEndsOn().equals(journalDate)) {
            throw new IllegalArgumentException("Payroll posting date does not match the payroll source period.");
        }
    }

    private void requireReimbursementJournal(Actor actor, WorkforceExpenseReimbursementRun run,
                                            long journalId, LocalDate journalDate, JournalStatus expectedStatus) {
        requireAccountingJournal(actor, run.entityId(), journalId,
                "WR" + Long.toString(run.id(), 36).toUpperCase(Locale.ROOT), "WF-REIMBURSEMENT",
                "RUN:" + run.id(), run.periodEndsOn(), run.currency(), expectedStatus);
        if (!run.periodEndsOn().equals(journalDate)) {
            throw new IllegalArgumentException("Reimbursement posting date does not match its source period.");
        }
    }

    private JournalEntry requireAccountingJournal(Actor actor, long entityId, long journalId, String reference,
                                                   String sourceType, String sourceReference, LocalDate journalDate,
                                                   String currency, JournalStatus expectedStatus) {
        if (journalId <= 0 || journalDate == null) {
            throw new IllegalArgumentException("Accounting journal identifier and date are required.");
        }
        JournalEntry journal = accounting.journal(actor, entityId, journalId);
        if (journal.entityId() != entityId || !journal.reference().equals(reference)
                || !journal.sourceType().equals(sourceType) || !journal.sourceReference().equals(sourceReference)
                || !journal.journalDate().equals(journalDate) || !journal.currency().equals(currency)
                || journal.status() != expectedStatus) {
            throw new IllegalArgumentException("Accounting journal does not match the expected Workforce source.");
        }
        return journal;
    }

    private void requirePayrollReversal(Actor actor, WorkforcePayrollRun run, long reversalJournalId,
                                        LocalDate reversedOn, String reason) {
        if (run.postedJournalId() == null || run.postedOn() == null || reversedOn == null
                || reversedOn.isBefore(run.postedOn())) {
            throw new IllegalArgumentException("Payroll reversal must be dated on or after its original journal.");
        }
        String originalReference = "WP" + Long.toString(run.id(), 36).toUpperCase(Locale.ROOT);
        JournalEntry original = requireAccountingJournal(actor, run.entityId(), run.postedJournalId(),
                originalReference, "WORKFORCE-PAYROLL", "RUN:" + run.id(), run.postedOn(), run.currency(),
                JournalStatus.REVERSED);
        requireLinkedReversal(actor, run.entityId(), reversalJournalId, reversedOn, reason, run.currency(), original);
    }

    private void requireReimbursementReversal(Actor actor, WorkforceExpenseReimbursementRun run,
                                              long reversalJournalId, LocalDate reversedOn, String reason) {
        if (run.postedJournalId() == null || run.postedOn() == null || reversedOn == null
                || reversedOn.isBefore(run.postedOn())) {
            throw new IllegalArgumentException("Reimbursement reversal must be dated on or after its journal.");
        }
        String originalReference = "WR" + Long.toString(run.id(), 36).toUpperCase(Locale.ROOT);
        JournalEntry original = requireAccountingJournal(actor, run.entityId(), run.postedJournalId(),
                originalReference, "WF-REIMBURSEMENT", "RUN:" + run.id(), run.postedOn(), run.currency(),
                JournalStatus.REVERSED);
        requireLinkedReversal(actor, run.entityId(), reversalJournalId, reversedOn, reason, run.currency(), original);
    }

    private void requireLinkedReversal(Actor actor, long entityId, long reversalJournalId, LocalDate reversedOn,
                                       String reason, String currency, JournalEntry original) {
        if (reversedOn == null || reversedOn.isBefore(original.journalDate())) {
            throw new IllegalArgumentException("Reversal date must be on or after the original journal date.");
        }
        if (!java.util.Objects.equals(original.reversedById(), reversalJournalId)) {
            throw new IllegalArgumentException("Original Accounting journal is not linked to the supplied reversal.");
        }
        String reversalReference = "WX" + Long.toString(original.id(), 36).toUpperCase(Locale.ROOT);
        JournalEntry reversal = requireAccountingJournal(actor, entityId, reversalJournalId, reversalReference,
                "REVERSAL", "JOURNAL-" + original.id(), reversedOn, currency, JournalStatus.POSTED);
        if (!java.util.Objects.equals(reversal.reversalOfId(), original.id())
                || !reversal.description().equals("Reversal of " + original.reference() + ": " + reason)) {
            throw new IllegalArgumentException("Accounting reversal does not exactly match the Workforce source.");
        }
    }

    private void event(Actor actor, long entityId, String recordType, long recordId,
                       String eventType, String description, Instant occurredAt) {
        jdbc.update("""
                INSERT INTO workforce_history (entity_id, record_type, record_id, event_type, description, actor_id, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, entityId, recordType, recordId, eventType, text(description, 300, "History description"),
                actor.id(), offset(occurredAt));
        platform.recordAuditEvent(actor, "Workforce " + eventType + " " + recordType + " " + recordId
                + " in entity " + entityId);
    }

    private WorkforceTeam requireTeam(long entityId, long teamId) {
        List<WorkforceTeam> rows = jdbc.query("SELECT * FROM workforce_team WHERE entity_id = ? AND id = ?",
                TEAM_ROW, entityId, teamId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Team does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private WorkforceEmployee requireEmployee(long entityId, long employeeId) {
        List<WorkforceEmployee> rows = jdbc.query("SELECT * FROM workforce_employee WHERE entity_id = ? AND id = ?",
                EMPLOYEE_ROW, entityId, employeeId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Employee does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private WorkforceSkillAssessment skillAssessmentForIdempotency(long entityId, String key) {
        List<WorkforceSkillAssessment> rows = jdbc.query("""
                SELECT * FROM workforce_skill_assessment WHERE entity_id = ? AND idempotency_key = ?
                """, SKILL_ASSESSMENT_ROW, entityId, key);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private WorkforceSkillAssessment requireSkillAssessment(long entityId, long assessmentId) {
        List<WorkforceSkillAssessment> rows = jdbc.query("""
                SELECT * FROM workforce_skill_assessment WHERE entity_id = ? AND id = ?
                """, SKILL_ASSESSMENT_ROW, entityId, assessmentId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Skill assessment does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private WorkforceEmployee lockEmployee(long entityId, long employeeId) {
        WorkforceEmployee employee = lockEmployeeRecord(entityId, employeeId);
        if (!employee.active()) {
            throw new IllegalStateException("Inactive employees cannot receive new Workforce records.");
        }
        return employee;
    }

    private WorkforceEmployee lockEmployeeRecord(long entityId, long employeeId) {
        List<WorkforceEmployee> rows = jdbc.query("""
                SELECT * FROM workforce_employee WHERE entity_id = ? AND id = ? FOR UPDATE
                """, EMPLOYEE_ROW, entityId, employeeId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Employee does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private WorkforceShift requireShift(long entityId, long shiftId) {
        List<WorkforceShift> rows = jdbc.query("SELECT * FROM workforce_shift WHERE entity_id = ? AND id = ?",
                SHIFT_ROW, entityId, shiftId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Shift does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private WorkforceLeaveRequest requireLeave(long entityId, long leaveId) {
        List<WorkforceLeaveRequest> rows = jdbc.query("""
                SELECT * FROM workforce_leave_request WHERE entity_id = ? AND id = ?
                """, LEAVE_ROW, entityId, leaveId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Leave request does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private WorkforceTimeEntry requireTimeEntry(long entityId, long entryId) {
        List<WorkforceTimeEntry> rows = jdbc.query("""
                SELECT * FROM workforce_time_entry WHERE entity_id = ? AND id = ?
                """, TIME_ROW, entityId, entryId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Timesheet line does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private WorkforceTimeEntry lockTimeEntry(long entityId, long entryId) {
        List<WorkforceTimeEntry> rows = jdbc.query("""
                SELECT * FROM workforce_time_entry WHERE entity_id = ? AND id = ? FOR UPDATE
                """, TIME_ROW, entityId, entryId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Timesheet line does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private WorkforceTimeEntryCorrection requireTimeCorrection(long entityId, long correctionId) {
        List<WorkforceTimeEntryCorrection> rows = jdbc.query("""
                SELECT * FROM workforce_time_entry_correction WHERE entity_id = ? AND id = ?
                """, TIME_CORRECTION_ROW, entityId, correctionId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Timesheet correction does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private WorkforceTimeEntryReversal requireTimeReversal(long entityId, long reversalId) {
        List<WorkforceTimeEntryReversal> rows = jdbc.query(TIME_REVERSAL_SELECT
                        + " WHERE r.entity_id = ? AND r.id = ?",
                TIME_REVERSAL_ROW, entityId, reversalId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Timesheet reversal does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private WorkforceExpenseClaim requireExpense(long entityId, long claimId) {
        List<WorkforceExpenseClaim> rows = jdbc.query("""
                SELECT * FROM workforce_expense_claim WHERE entity_id = ? AND id = ?
                """, EXPENSE_ROW, entityId, claimId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Expense claim does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private WorkforceExpenseReimbursementRun requireExpenseReimbursementRun(long entityId, long runId) {
        List<WorkforceExpenseReimbursementRun> rows = jdbc.query("""
                SELECT * FROM workforce_expense_reimbursement_run WHERE entity_id = ? AND id = ?
                """, REIMBURSEMENT_RUN_ROW, entityId, runId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Expense reimbursement preview does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    private WorkforcePayrollRun requirePayrollRun(long entityId, long runId) {
        List<WorkforcePayrollRun> rows = jdbc.query("""
                SELECT * FROM workforce_payroll_run WHERE entity_id = ? AND id = ?
                """, PAYROLL_ROW, entityId, runId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Payroll run does not exist in the selected entity.");
        }
        return rows.getFirst();
    }

    /** Validates the inclusive dates and derives their half-open local-time interval. */
    private UtilizationWindow utilizationWindow(LocalDate startsOn, LocalDate endsOn) {
        if (startsOn == null || endsOn == null || endsOn.isBefore(startsOn)) {
            throw new IllegalArgumentException("Utilization dates are required and must be ordered.");
        }
        if (endsOn.equals(LocalDate.MAX)) {
            throw new IllegalArgumentException("Utilization end date must have a representable exclusive boundary.");
        }
        return new UtilizationWindow(startsOn, endsOn, startsOn.atStartOfDay(), endsOn.plusDays(1).atStartOfDay());
    }

    /** Loads and calculates all utilization sources using entity and optional employee filters. */
    private Map<Long, UtilizationSeconds> utilizationSeconds(long entityId, UtilizationWindow window,
                                                              List<Long> employeeIds) {
        Map<Long, UtilizationSeconds> secondsByEmployee = new HashMap<>();
        if (employeeIds != null) {
            employeeIds.forEach(employeeId -> secondsByEmployee.put(employeeId, new UtilizationSeconds()));
            if (employeeIds.isEmpty()) {
                return secondsByEmployee;
            }
        }

        String shiftFilter = utilizationEmployeeFilter("s", employeeIds);
        List<Object> shiftParameters = new ArrayList<>(List.of(entityId, window.endExclusive(), window.startInclusive()));
        addEmployeeParameters(shiftParameters, employeeIds);
        List<UtilizationShift> shifts = jdbc.query("""
                SELECT s.employee_id, s.starts_at, s.ends_at FROM workforce_shift s
                WHERE s.entity_id = ? AND s.status = 'SCHEDULED' AND s.starts_at < ? AND s.ends_at > ?
                """ + shiftFilter + " ORDER BY s.employee_id, s.starts_at, s.ends_at, s.id",
                (rs, row) -> new UtilizationShift(rs.getLong("employee_id"),
                        rs.getObject("starts_at", LocalDateTime.class), rs.getObject("ends_at", LocalDateTime.class)),
                shiftParameters.toArray());

        String leaveFilter = utilizationEmployeeFilter("l", employeeIds);
        List<Object> leaveParameters = new ArrayList<>(List.of(entityId, window.endsOn(), window.startsOn()));
        addEmployeeParameters(leaveParameters, employeeIds);
        List<UtilizationLeaveRange> approvedLeave = jdbc.query("""
                SELECT l.employee_id, l.starts_on, l.ends_on FROM workforce_leave_request l
                WHERE l.entity_id = ? AND l.status = 'APPROVED' AND l.starts_on <= ? AND l.ends_on >= ?
                """ + leaveFilter + " ORDER BY l.employee_id, l.starts_on, l.ends_on, l.id",
                (rs, row) -> new UtilizationLeaveRange(rs.getLong("employee_id"),
                        rs.getDate("starts_on").toLocalDate(), rs.getDate("ends_on").toLocalDate()),
                leaveParameters.toArray());
        Map<Long, List<UtilizationLeaveRange>> leaveByEmployee = new HashMap<>();
        approvedLeave.forEach(leave -> leaveByEmployee.computeIfAbsent(leave.employeeId(), ignored -> new ArrayList<>())
                .add(leave));

        Map<Long, LocalDateTime> previousShiftEnds = new HashMap<>();
        for (UtilizationShift shift : shifts) {
            Duration duration = Duration.between(shift.startsAt(), shift.endsAt());
            if (!shift.endsAt().isAfter(shift.startsAt()) || duration.compareTo(Duration.ofHours(12)) > 0
                    || shift.startsAt().getNano() != 0 || shift.endsAt().getNano() != 0) {
                throw new IllegalStateException("Scheduled shift has invalid duration data for utilization.");
            }
            LocalDateTime previousEnd = previousShiftEnds.put(shift.employeeId(), shift.endsAt());
            if (previousEnd != null && shift.startsAt().isBefore(previousEnd)) {
                throw new IllegalStateException("Overlapping scheduled shifts prevent a valid utilization total.");
            }
            LocalDateTime clippedStart = laterOf(shift.startsAt(), window.startInclusive());
            LocalDateTime clippedEnd = earlierOf(shift.endsAt(), window.endExclusive());
            if (!clippedStart.isBefore(clippedEnd)) {
                continue;
            }
            UtilizationSeconds seconds = secondsByEmployee.computeIfAbsent(shift.employeeId(),
                    ignored -> new UtilizationSeconds());
            seconds.addScheduled(Duration.between(clippedStart, clippedEnd).getSeconds());
            addApprovedLeaveSeconds(seconds, clippedStart, clippedEnd,
                    leaveByEmployee.getOrDefault(shift.employeeId(), List.of()));
        }

        String timeFilter = utilizationEmployeeFilter("t", employeeIds);
        List<Object> timeParameters = new ArrayList<>(List.of(entityId, window.startsOn(), window.endsOn()));
        addEmployeeParameters(timeParameters, employeeIds);
        jdbc.query("""
                SELECT t.employee_id, SUM(CASE WHEN r.id IS NULL THEN t.hours ELSE 0 END) AS approved_hours
                FROM workforce_time_entry t
                LEFT JOIN workforce_time_entry_reversal r
                    ON r.entity_id = t.entity_id AND r.time_entry_id = t.id
                WHERE t.entity_id = ? AND t.status = 'APPROVED' AND t.work_date >= ? AND t.work_date <= ?
                """ + timeFilter + " GROUP BY t.employee_id",
                rs -> {
                    while (rs.next()) {
                        long employeeId = rs.getLong("employee_id");
                        BigDecimal hours = rs.getBigDecimal("approved_hours");
                        long seconds = hours.multiply(BigDecimal.valueOf(3_600)).longValueExact();
                        secondsByEmployee.computeIfAbsent(employeeId, ignored -> new UtilizationSeconds())
                                .addWorked(seconds);
                    }
                    return null;
                }, timeParameters.toArray());
        return secondsByEmployee;
    }

    /** Adds the unique weekday leave coverage intersecting one already-clipped shift. */
    private void addApprovedLeaveSeconds(UtilizationSeconds seconds, LocalDateTime shiftStart,
                                        LocalDateTime shiftEnd, List<UtilizationLeaveRange> leaveRanges) {
        LocalDate date = shiftStart.toLocalDate();
        LocalDate lastDate = shiftEnd.minusNanos(1).toLocalDate();
        while (!date.isAfter(lastDate)) {
            boolean weekday = date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY;
            boolean covered = false;
            if (weekday) {
                for (UtilizationLeaveRange leave : leaveRanges) {
                    if (leave.covers(date)) {
                        covered = true;
                        break;
                    }
                }
            }
            if (covered) {
                LocalDateTime dayStart = date.atStartOfDay();
                LocalDateTime dayEnd = date.plusDays(1).atStartOfDay();
                LocalDateTime overlapStart = laterOf(shiftStart, dayStart);
                LocalDateTime overlapEnd = earlierOf(shiftEnd, dayEnd);
                seconds.addApprovedLeave(Duration.between(overlapStart, overlapEnd).getSeconds());
            }
            date = date.plusDays(1);
        }
    }

    private String utilizationEmployeeFilter(String alias, List<Long> employeeIds) {
        if (employeeIds == null) {
            return "";
        }
        String placeholders = String.join(", ", employeeIds.stream().map(ignored -> "?").toList());
        return " AND " + alias + ".employee_id IN (" + placeholders + ")";
    }

    private void addEmployeeParameters(List<Object> parameters, List<Long> employeeIds) {
        if (employeeIds != null) {
            parameters.addAll(employeeIds);
        }
    }

    private LocalDateTime laterOf(LocalDateTime first, LocalDateTime second) {
        return first.isAfter(second) ? first : second;
    }

    private LocalDateTime earlierOf(LocalDateTime first, LocalDateTime second) {
        return first.isBefore(second) ? first : second;
    }

    private void requireAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Workforce mutations and sensitive payroll data require an administrator.");
        }
    }

    private String reference(String input) {
        if (input == null || !input.trim().matches("[A-Z0-9][A-Z0-9_-]{0,39}")) {
            throw new IllegalArgumentException("Reference must use 1–40 uppercase letters, digits, _ or -.");
        }
        return input.trim();
    }

    private String text(String input, int maxLength, String label) {
        if (input == null || input.trim().isEmpty() || input.trim().length() > maxLength) {
            throw new IllegalArgumentException(label + " is required and must be at most " + maxLength + " characters.");
        }
        return input.trim();
    }

    private String idempotencyKey(String input) {
        if (input == null || !input.matches("[A-Za-z0-9][A-Za-z0-9:_.-]{0,99}")) {
            throw new IllegalArgumentException("Idempotency key must be 1–100 safe letters, digits or :_.- characters.");
        }
        return input;
    }

    private BigDecimal exact(BigDecimal value, int scale, int precision, String label, boolean allowZero) {
        if (value == null || value.signum() < 0 || (!allowZero && value.signum() == 0)) {
            throw new IllegalArgumentException(label + " must be " + (allowZero ? "nonnegative" : "positive") + ".");
        }
        try {
            BigDecimal normalized = value.setScale(scale, RoundingMode.UNNECESSARY);
            if (normalized.precision() > precision) {
                throw new IllegalArgumentException(label + " exceeds supported precision.");
            }
            return normalized;
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(label + " must be exactly representable to " + scale + " decimals.", ex);
        }
    }

    private OffsetDateTime offset(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    /** Inclusive date range and matching half-open local date-time boundaries. */
    private record UtilizationWindow(LocalDate startsOn, LocalDate endsOn, LocalDateTime startInclusive,
                                     LocalDateTime endExclusive) {}

    /** Employee fields needed by the bounded detail page without pay information. */
    private record UtilizationEmployeeIdentity(long employeeId, String reference, String displayName) {}

    /** Local shift interval needed for overlap validation and duration calculation. */
    private record UtilizationShift(long employeeId, LocalDateTime startsAt, LocalDateTime endsAt) {}

    /** Inclusive approved leave date range for one employee. */
    private record UtilizationLeaveRange(long employeeId, LocalDate startsOn, LocalDate endsOn) {
        private boolean covers(LocalDate date) {
            return !date.isBefore(startsOn) && !date.isAfter(endsOn);
        }
    }

    /** Mutable exact-second totals used only while assembling one result. */
    private static final class UtilizationSeconds {
        private long scheduledSeconds;
        private long approvedLeaveScheduledSeconds;
        private long approvedWorkedSeconds;

        private void addScheduled(long seconds) {
            scheduledSeconds = Math.addExact(scheduledSeconds, seconds);
        }

        private void addApprovedLeave(long seconds) {
            approvedLeaveScheduledSeconds = Math.addExact(approvedLeaveScheduledSeconds, seconds);
        }

        private void addWorked(long seconds) {
            approvedWorkedSeconds = Math.addExact(approvedWorkedSeconds, seconds);
        }

        private void add(UtilizationSeconds other) {
            addScheduled(other.scheduledSeconds);
            addApprovedLeave(other.approvedLeaveScheduledSeconds);
            addWorked(other.approvedWorkedSeconds);
        }
    }

    private record PayrollInput(long employeeId, String employeeReference, BigDecimal hourlyRate, BigDecimal hours) {}

    private record PayrollCalculation(PayrollInput input, BigDecimal gross, BigDecimal withholding, BigDecimal net) {}

    private record ExpenseClaimConsumption(long expenseClaimId, long reimbursementRunId, long postedJournalId,
                                           LocalDate postedOn, Long reversalJournalId, LocalDate reversedOn,
                                           String reversalReason) {}
}