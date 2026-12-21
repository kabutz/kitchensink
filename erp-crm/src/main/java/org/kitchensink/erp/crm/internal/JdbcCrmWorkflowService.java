// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Statement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.ActivityStatus;
import org.kitchensink.erp.crm.api.ActivityType;
import org.kitchensink.erp.crm.api.CampaignStatus;
import org.kitchensink.erp.crm.api.CrmActivity;
import org.kitchensink.erp.crm.api.CrmCampaign;
import org.kitchensink.erp.crm.api.CrmCampaignMember;
import org.kitchensink.erp.crm.api.CrmLead;
import org.kitchensink.erp.crm.api.CrmLifecycleEvent;
import org.kitchensink.erp.crm.api.CrmNote;
import org.kitchensink.erp.crm.api.CrmOpportunity;
import org.kitchensink.erp.crm.api.CrmOpportunityRevision;
import org.kitchensink.erp.crm.api.CrmPage;
import org.kitchensink.erp.crm.api.CrmTerritory;
import org.kitchensink.erp.crm.api.CrmWorkflowService;
import org.kitchensink.erp.crm.api.LeadStatus;
import org.kitchensink.erp.crm.api.OpportunityStage;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/** Entity-scoped CRM pipeline, engagement, campaign and territory use cases. */
public class JdbcCrmWorkflowService implements CrmWorkflowService {
    private static final Pattern REFERENCE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,39}");
    private static final Pattern LEAD_REFERENCE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,34}");
    private static final RowMapper<CrmLead> LEAD_MAPPER = JdbcCrmWorkflowService::leadRow;
    private static final RowMapper<CrmOpportunity> OPPORTUNITY_MAPPER = JdbcCrmWorkflowService::opportunityRow;
    private static final RowMapper<CrmActivity> ACTIVITY_MAPPER = JdbcCrmWorkflowService::activityRow;
    private static final RowMapper<CrmTerritory> TERRITORY_MAPPER = JdbcCrmWorkflowService::territoryRow;
    private static final RowMapper<CrmCampaign> CAMPAIGN_MAPPER = (rs, row) -> campaignRow(rs);
    private static final RowMapper<CrmNote> NOTE_MAPPER = JdbcCrmWorkflowService::noteRow;
    private static final RowMapper<CrmOpportunityRevision> OPPORTUNITY_REVISION_MAPPER = (rs, row) ->
            new CrmOpportunityRevision(rs.getInt("revision"), rs.getBigDecimal("estimated_value"),
                    rs.getDate("expected_close_date").toLocalDate(), rs.getString("changed_by"),
                    rs.getTimestamp("changed_at").toInstant());
    private static final RowMapper<CrmLifecycleEvent> EVENT_MAPPER = (rs, row) ->
            new CrmLifecycleEvent(rs.getString("from_status"), rs.getString("to_status"),
                    rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant());

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final org.kitchensink.erp.crm.api.CrmService crm;

    /**
     * Creates the workflow service.
     * @param jdbc transaction-aware JDBC access
     * @param platform entity access and shared audit operations
     * @param crm account and contact commands used by lead conversion
     */
    public JdbcCrmWorkflowService(JdbcTemplate jdbc, PlatformService platform,
                                  org.kitchensink.erp.crm.api.CrmService crm) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.crm = crm;
    }

    @Override
    public CrmPage<CrmLead> searchLeads(Actor actor, long entityId, String text, LeadStatus status,
                                         int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text);
        validatePage(page, size);
        String filter = status == null ? "" : " AND status = ?";
        List<Object> args = new java.util.ArrayList<>(List.of(entityId, text, text, text, text));
        if (status != null) {
            args.add(status.name());
        }
        args.add(size + 1);
        args.add(page * size);
        List<CrmLead> rows = jdbc.query("SELECT * FROM crm_lead WHERE entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(reference)) > 0 OR LOCATE(LOWER(?), LOWER(name)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(organization_name)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(email)) > 0) " + filter
                        + " ORDER BY LOWER(name), id LIMIT ? OFFSET ?", LEAD_MAPPER, args.toArray());
        return page(rows, page, size);
    }

    @Override
    public CrmLead lead(Actor actor, long entityId, long leadId) {
        authorizeRead(actor, entityId);
        return requireLead(entityId, leadId, false);
    }

    @Override
    @Transactional
    public long createLead(Actor actor, long entityId, String reference, String name, String organizationName,
                          AccountType accountType, String email, String phone, String source) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedReference = normalizeReference(reference, true);
        String normalizedName = requiredText(name, 120, "lead name");
        String organization = optionalText(organizationName, 120, "organization name");
        String normalizedEmail = optionalText(email, 254, "lead email");
        if (!normalizedEmail.isEmpty() && !normalizedEmail.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            throw new IllegalArgumentException("Invalid lead email.");
        }
        String normalizedPhone = optionalText(phone, 40, "lead phone");
        String normalizedSource = optionalText(source, 60, "lead source");
        if (accountType == null || (accountType == AccountType.ORGANIZATION && organization.isEmpty())) {
            throw new IllegalArgumentException("Lead account type and organization name are required.");
        }
        try {
            jdbc.update("INSERT INTO crm_lead (entity_id, reference, name, organization_name, account_type, "
                            + "email, phone, source) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, normalizedReference, normalizedName, organization, accountType.name(),
                    normalizedEmail, normalizedPhone, normalizedSource);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Lead reference already exists in this entity.", ex);
        }
        long id = jdbc.queryForObject("SELECT id FROM crm_lead WHERE entity_id = ? AND reference = ?",
                Long.class, entityId, normalizedReference);
        recordLeadStatus(entityId, id, null, LeadStatus.NEW, actor.id());
        audit(actor, "CRM lead created: " + normalizedReference + " for entity " + entityId);
        return id;
    }

    @Override
    @Transactional
    public void qualifyLead(Actor actor, long entityId, long leadId, boolean qualified) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmLead lead = lockLead(entityId, leadId);
        LeadStatus target = qualified ? LeadStatus.QUALIFIED : LeadStatus.DISQUALIFIED;
        if (lead.status() == target) {
            return;
        }
        if (lead.status() != LeadStatus.NEW) {
            throw new IllegalArgumentException("Only a new lead can be qualified or disqualified.");
        }
        jdbc.update("UPDATE crm_lead SET status = ? WHERE entity_id = ? AND id = ?",
                target.name(), entityId, leadId);
        recordLeadStatus(entityId, leadId, lead.status(), target, actor.id());
        audit(actor, "CRM lead status changed: " + lead.reference() + " to " + target + " for entity " + entityId);
    }

    @Override
    @Transactional
    public long convertLead(Actor actor, long entityId, long leadId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmLead lead = lockLead(entityId, leadId);
        if (lead.status() == LeadStatus.CONVERTED) {
            return lead.convertedAccountId();
        }
        if (lead.status() != LeadStatus.QUALIFIED) {
            throw new IllegalArgumentException("Only a qualified lead can be converted.");
        }
        String accountReference = "LEAD-" + lead.reference();
        String customerIdentifier = uniqueLeadCustomerIdentifier(entityId, lead.id());
        String accountName = lead.accountType() == AccountType.ORGANIZATION
                ? lead.organizationName() : lead.name();
        long accountId = crm.createAccount(actor, entityId, accountReference, accountName,
                lead.accountType(), null, customerIdentifier, null);
        crm.createContact(actor, entityId, accountId, lead.name(), "Lead contact",
                lead.email(), lead.phone(), false);
        jdbc.update("UPDATE crm_lead SET status = 'CONVERTED', converted_account_id = ? "
                        + "WHERE entity_id = ? AND id = ? AND status = 'QUALIFIED'",
                accountId, entityId, leadId);
        recordLeadStatus(entityId, leadId, LeadStatus.QUALIFIED, LeadStatus.CONVERTED, actor.id());
        audit(actor, "CRM lead converted: " + lead.reference() + " to account " + accountReference
                + " with customer identifier " + customerIdentifier + " for entity " + entityId);
        return accountId;
    }

    /** Builds the next collision-free entity-scoped customer identifier for a converted lead.
     * @param entityId owning legal entity
     * @param leadId converted lead ID
     * @return `LEAD-{leadId}` or the first available incremented suffix
     */
    private String uniqueLeadCustomerIdentifier(long entityId, long leadId) {
        String baseIdentifier = "LEAD-" + leadId;
        String candidate = baseIdentifier;
        long suffix = 2;
        while (jdbc.queryForObject("SELECT COUNT(*) FROM crm_account WHERE entity_id = ? "
                + "AND customer_identifier = ?", Integer.class, entityId, candidate) > 0) {
            candidate = baseIdentifier + "-" + suffix++;
        }
        return candidate;
    }

    @Override
    public List<CrmLifecycleEvent> leadHistory(Actor actor, long entityId, long leadId) {
        authorizeRead(actor, entityId);
        requireLead(entityId, leadId, false);
        return lifecycle(entityId, leadId, "crm_lead_status_history", "lead_id");
    }

    @Override
    public List<CrmLifecycleEvent> creditHistory(Actor actor, long entityId, long accountId) {
        authorizeRead(actor, entityId);
        requireAccount(entityId, accountId);
        return lifecycle(entityId, accountId, "crm_account_credit_history", "account_id");
    }

    @Override
    public CrmPage<CrmOpportunity> searchOpportunities(Actor actor, long entityId, String text,
                                                        OpportunityStage stage, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text);
        validatePage(page, size);
        String filter = stage == null ? "" : " AND stage = ?";
        List<Object> args = new java.util.ArrayList<>(List.of(entityId, text, text));
        if (stage != null) {
            args.add(stage.name());
        }
        args.add(size + 1);
        args.add(page * size);
        List<CrmOpportunity> rows = jdbc.query("SELECT * FROM crm_opportunity WHERE entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(reference)) > 0 OR LOCATE(LOWER(?), LOWER(name)) > 0)"
                        + filter + " ORDER BY expected_close_date, id LIMIT ? OFFSET ?",
                OPPORTUNITY_MAPPER, args.toArray());
        return page(rows, page, size);
    }

    @Override
    @Transactional
    public long createOpportunity(Actor actor, long entityId, long accountId, String reference, String name,
                                  BigDecimal estimatedValue, LocalDate expectedCloseDate) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        requireUnmergedAccount(entityId, accountId);
        String normalizedReference = normalizeReference(reference, false);
        String normalizedName = requiredText(name, 120, "opportunity name");
        BigDecimal value = monetaryValue(estimatedValue);
        if (expectedCloseDate == null) {
            throw new IllegalArgumentException("Expected close date is required.");
        }
        String currency = platform.legalEntity(actor, entityId).currency();
        try {
            jdbc.update("INSERT INTO crm_opportunity (entity_id, account_id, reference, name, estimated_value, "
                            + "currency, expected_close_date, territory_id) "
                            + "SELECT entity_id, id, ?, ?, ?, ?, ?, territory_id FROM crm_account "
                            + "WHERE entity_id = ? AND id = ?",
                    normalizedReference, normalizedName, value, currency, expectedCloseDate, entityId, accountId);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Opportunity reference already exists in this entity.", ex);
        }
        long id = jdbc.queryForObject("SELECT id FROM crm_opportunity WHERE entity_id = ? AND reference = ?",
                Long.class, entityId, normalizedReference);
        recordOpportunityStage(entityId, id, null, OpportunityStage.PROSPECTING, actor.id());
        audit(actor, "CRM opportunity created: " + normalizedReference + " for entity " + entityId);
        return id;
    }

    @Override
    public CrmOpportunity opportunity(Actor actor, long entityId, long opportunityId) {
        authorizeRead(actor, entityId);
        return requireOpportunity(entityId, opportunityId);
    }

    @Override
    @Transactional
    public void changeOpportunityStage(Actor actor, long entityId, long opportunityId, OpportunityStage stage) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmOpportunity opportunity = lockOpportunity(entityId, opportunityId);
        if (stage == null) {
            throw new IllegalArgumentException("Opportunity stage is required.");
        }
        if (opportunity.stage() == stage) {
            return;
        }
        if (!opportunityTransitionAllowed(opportunity.stage(), stage)) {
            throw new IllegalArgumentException("Opportunity stage transition is not allowed.");
        }
        jdbc.update("UPDATE crm_opportunity SET stage = ? WHERE entity_id = ? AND id = ?",
                stage.name(), entityId, opportunityId);
        recordOpportunityStage(entityId, opportunityId, opportunity.stage(), stage, actor.id());
        audit(actor, "CRM opportunity stage changed: " + opportunity.reference() + " to " + stage
                + " for entity " + entityId);
    }

    @Override
    public List<CrmLifecycleEvent> territoryHistory(Actor actor, long entityId, long territoryId) {
        authorizeRead(actor, entityId);
        requireTerritory(entityId, territoryId);
        return lifecycle(entityId, territoryId, "crm_territory_status_history", "territory_id");
    }

    @Override
    @Transactional
    public void amendOpportunity(Actor actor, long entityId, long opportunityId,
                                 BigDecimal estimatedValue, LocalDate expectedCloseDate) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmOpportunity opportunity = lockOpportunity(entityId, opportunityId);
        if (opportunity.stage() == OpportunityStage.WON || opportunity.stage() == OpportunityStage.LOST) {
            throw new IllegalArgumentException("A closed opportunity cannot be amended.");
        }
        BigDecimal value = monetaryValue(estimatedValue);
        if (expectedCloseDate == null) {
            throw new IllegalArgumentException("Expected close date is required.");
        }
        if (opportunity.estimatedValue().compareTo(value) == 0
                && opportunity.expectedCloseDate().equals(expectedCloseDate)) {
            return;
        }
        int revision = jdbc.queryForObject("SELECT COALESCE(MAX(revision), 0) + 1 "
                        + "FROM crm_opportunity_revision WHERE entity_id = ? AND opportunity_id = ?",
                Integer.class, entityId, opportunityId);
        jdbc.update("INSERT INTO crm_opportunity_revision "
                        + "(entity_id, opportunity_id, revision, estimated_value, expected_close_date, changed_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?)", entityId, opportunityId, revision,
                opportunity.estimatedValue(), opportunity.expectedCloseDate(), actor.id());
        jdbc.update("UPDATE crm_opportunity SET estimated_value = ?, expected_close_date = ? "
                        + "WHERE entity_id = ? AND id = ?", value, expectedCloseDate, entityId, opportunityId);
        audit(actor, "CRM opportunity estimate amended: " + opportunity.reference() + " for entity " + entityId);
    }

    @Override
    public List<CrmLifecycleEvent> opportunityHistory(Actor actor, long entityId, long opportunityId) {
        authorizeRead(actor, entityId);
        requireOpportunity(entityId, opportunityId);
        return lifecycle(entityId, opportunityId, "crm_opportunity_stage_history", "opportunity_id");
    }

    @Override
    public List<CrmOpportunityRevision> opportunityRevisions(Actor actor, long entityId, long opportunityId) {
        authorizeRead(actor, entityId);
        requireOpportunity(entityId, opportunityId);
        return List.copyOf(jdbc.query("SELECT * FROM crm_opportunity_revision "
                        + "WHERE entity_id = ? AND opportunity_id = ? ORDER BY revision DESC",
                OPPORTUNITY_REVISION_MAPPER, entityId, opportunityId));
    }

    @Override
    public CrmPage<CrmActivity> searchActivities(Actor actor, long entityId, String text, Long accountId,
                                                 ActivityStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text);
        validatePage(page, size);
        if (accountId != null) {
            requireUnmergedAccount(entityId, accountId);
        }
        String accountFilter = accountId == null ? "" : " AND account_id = ?";
        String statusFilter = status == null ? "" : " AND status = ?";
        List<Object> args = new java.util.ArrayList<>(List.of(entityId, text, text));
        if (accountId != null) {
            args.add(accountId);
        }
        if (status != null) {
            args.add(status.name());
        }
        args.add(size + 1);
        args.add(page * size);
        List<CrmActivity> rows = jdbc.query("SELECT * FROM crm_activity WHERE entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(subject)) > 0 OR LOCATE(LOWER(?), LOWER(details)) > 0)"
                        + accountFilter + statusFilter + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                ACTIVITY_MAPPER, args.toArray());
        return page(rows, page, size);
    }

    @Override
    @Transactional
    public long recordActivity(Actor actor, long entityId, Long accountId, Long leadId, Long opportunityId,
                               ActivityType type, String subject, String details,
                               LocalDate dueDate, LocalDate followUpDate) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        int subjects = (accountId == null ? 0 : 1) + (leadId == null ? 0 : 1) + (opportunityId == null ? 0 : 1);
        if (subjects != 1) {
            throw new IllegalArgumentException("An activity must reference exactly one account, lead or opportunity.");
        }
        if (accountId != null) {
            requireUnmergedAccount(entityId, accountId);
        } else if (leadId != null) {
            requireLead(entityId, leadId, false);
        } else {
            requireOpportunity(entityId, opportunityId);
        }
        if (type == null) {
            throw new IllegalArgumentException("Activity type is required.");
        }
        String normalizedSubject = requiredText(subject, 120, "activity subject");
        String normalizedDetails = optionalText(details, 1000, "activity details");
        if (type == ActivityType.FOLLOW_UP && dueDate == null) {
            throw new IllegalArgumentException("A follow-up task requires a due date.");
        }
        if (dueDate != null && followUpDate != null && followUpDate.isBefore(dueDate)) {
            throw new IllegalArgumentException("Follow-up date cannot precede the due date.");
        }
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO crm_activity "
                    + "(entity_id, account_id, lead_id, opportunity_id, activity_type, subject, details, "
                    + "due_date, follow_up_date, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setObject(2, accountId);
            statement.setObject(3, leadId);
            statement.setObject(4, opportunityId);
            statement.setString(5, type.name());
            statement.setString(6, normalizedSubject);
            statement.setString(7, normalizedDetails);
            statement.setObject(8, dueDate);
            statement.setObject(9, followUpDate);
            statement.setString(10, actor.id());
            return statement;
        }, keyHolder);
        long id = generatedId(keyHolder);
        recordActivityStatus(entityId, id, null, ActivityStatus.OPEN, actor.id());
        audit(actor, "CRM " + type + " activity recorded for entity " + entityId);
        return id;
    }

    @Override
    @Transactional
    public void completeActivity(Actor actor, long entityId, long activityId) {
        changeActivityStatus(actor, entityId, activityId, ActivityStatus.COMPLETED);
    }

    @Override
    @Transactional
    public void cancelActivity(Actor actor, long entityId, long activityId) {
        changeActivityStatus(actor, entityId, activityId, ActivityStatus.CANCELLED);
    }

    @Override
    public List<CrmLifecycleEvent> activityHistory(Actor actor, long entityId, long activityId) {
        authorizeRead(actor, entityId);
        requireActivity(entityId, activityId);
        return lifecycle(entityId, activityId, "crm_activity_status_history", "activity_id");
    }

    @Override
    public CrmPage<CrmTerritory> searchTerritories(Actor actor, long entityId, String text, Boolean active,
                                                   int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text);
        validatePage(page, size);
        String filter = active == null ? "" : " AND active = ?";
        List<Object> args = new java.util.ArrayList<>(List.of(entityId, text, text));
        if (active != null) {
            args.add(active);
        }
        args.add(size + 1);
        args.add(page * size);
        List<CrmTerritory> rows = jdbc.query("SELECT * FROM crm_territory WHERE entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(reference)) > 0 OR LOCATE(LOWER(?), LOWER(name)) > 0)"
                        + filter + " ORDER BY reference, id LIMIT ? OFFSET ?", TERRITORY_MAPPER, args.toArray());
        return page(rows, page, size);
    }

    @Override
    @Transactional
    public long createTerritory(Actor actor, long entityId, String reference, String name) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedReference = normalizeReference(reference, false);
        String normalizedName = requiredText(name, 120, "territory name");
        try {
            jdbc.update("INSERT INTO crm_territory (entity_id, reference, name) VALUES (?, ?, ?)",
                    entityId, normalizedReference, normalizedName);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Territory reference already exists in this entity.", ex);
        }
        long id = jdbc.queryForObject("SELECT id FROM crm_territory WHERE entity_id = ? AND reference = ?",
                Long.class, entityId, normalizedReference);
        jdbc.update("INSERT INTO crm_territory_status_history "
                        + "(entity_id, territory_id, revision, from_status, to_status, changed_by) "
                        + "VALUES (?, ?, 1, NULL, 'ACTIVE', ?)", entityId, id, actor.id());
        audit(actor, "CRM territory created: " + normalizedReference + " for entity " + entityId);
        return id;
    }

    @Override
    @Transactional
    public void setTerritoryActive(Actor actor, long entityId, long territoryId, boolean active) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmTerritory territory = requireTerritory(entityId, territoryId);
        if (territory.active() == active) {
            return;
        }
        jdbc.update("UPDATE crm_territory SET active = ? WHERE entity_id = ? AND id = ?",
                active, entityId, territoryId);
        int revision = jdbc.queryForObject("SELECT COALESCE(MAX(revision), 0) + 1 "
                        + "FROM crm_territory_status_history WHERE entity_id = ? AND territory_id = ?",
                Integer.class, entityId, territoryId);
        jdbc.update("INSERT INTO crm_territory_status_history "
                        + "(entity_id, territory_id, revision, from_status, to_status, changed_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?)", entityId, territoryId, revision,
                territory.active() ? "ACTIVE" : "INACTIVE", active ? "ACTIVE" : "INACTIVE", actor.id());
        audit(actor, "CRM territory status changed: " + territory.reference() + " active=" + active
                + " for entity " + entityId);
    }

    @Override
    @Transactional
    public void assignTerritory(Actor actor, long entityId, long accountId, Long territoryId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        requireUnmergedAccount(entityId, accountId);
        if (territoryId != null && !requireTerritory(entityId, territoryId).active()) {
            throw new IllegalArgumentException("An inactive territory cannot be assigned.");
        }
        Long oldId = jdbc.queryForObject("SELECT territory_id FROM crm_account WHERE entity_id = ? AND id = ?",
                Long.class, entityId, accountId);
        if (Objects.equals(oldId, territoryId)) {
            return;
        }
        jdbc.update("UPDATE crm_account SET territory_id = ? WHERE entity_id = ? AND id = ?",
                territoryId, entityId, accountId);
        int revision = jdbc.queryForObject("SELECT COALESCE(MAX(revision), 0) + 1 "
                        + "FROM crm_account_territory_history WHERE entity_id = ? AND account_id = ?",
                Integer.class, entityId, accountId);
        jdbc.update("INSERT INTO crm_account_territory_history "
                        + "(entity_id, account_id, revision, from_territory_id, to_territory_id, changed_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?)", entityId, accountId, revision, oldId, territoryId, actor.id());
        audit(actor, "CRM account territory changed: account " + accountId + " for entity " + entityId);
    }

    @Override
    public CrmTerritory accountTerritory(Actor actor, long entityId, long accountId) {
        authorizeRead(actor, entityId);
        requireAccount(entityId, accountId);
        Long territoryId = jdbc.queryForObject("SELECT territory_id FROM crm_account WHERE entity_id = ? AND id = ?",
                Long.class, entityId, accountId);
        return territoryId == null ? null : requireTerritory(entityId, territoryId);
    }

    @Override
    public List<CrmLifecycleEvent> territoryAssignmentHistory(Actor actor, long entityId, long accountId) {
        authorizeRead(actor, entityId);
        requireAccount(entityId, accountId);
        return List.copyOf(jdbc.query("SELECT CAST(from_territory_id AS VARCHAR) AS from_status, "
                        + "CAST(to_territory_id AS VARCHAR) AS to_status, changed_by, changed_at "
                        + "FROM crm_account_territory_history WHERE entity_id = ? AND account_id = ? ORDER BY revision",
                EVENT_MAPPER, entityId, accountId));
    }

    @Override
    public CrmPage<CrmCampaign> searchCampaigns(Actor actor, long entityId, String text, CampaignStatus status,
                                                 int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text);
        validatePage(page, size);
        String filter = status == null ? "" : " AND status = ?";
        List<Object> args = new java.util.ArrayList<>(List.of(entityId, text, text));
        if (status != null) {
            args.add(status.name());
        }
        args.add(size + 1);
        args.add(page * size);
        List<CrmCampaign> rows = jdbc.query("SELECT c.*, (SELECT COUNT(*) FROM crm_campaign_member m "
                        + "WHERE m.entity_id = c.entity_id AND m.campaign_id = c.id) AS member_count "
                        + "FROM crm_campaign c WHERE c.entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(c.reference)) > 0 OR LOCATE(LOWER(?), LOWER(c.name)) > 0)"
                        + filter + " ORDER BY c.reference, c.id LIMIT ? OFFSET ?",
                CAMPAIGN_MAPPER, args.toArray());
        return page(rows, page, size);
    }

    @Override
    @Transactional
    public long createCampaign(Actor actor, long entityId, String reference, String name, AccountType targetType) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedReference = normalizeReference(reference, false);
        String normalizedName = requiredText(name, 120, "campaign name");
        try {
            jdbc.update("INSERT INTO crm_campaign (entity_id, reference, name, target_account_type) "
                            + "VALUES (?, ?, ?, ?)", entityId, normalizedReference, normalizedName,
                    targetType == null ? null : targetType.name());
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Campaign reference already exists in this entity.", ex);
        }
        long id = jdbc.queryForObject("SELECT id FROM crm_campaign WHERE entity_id = ? AND reference = ?",
                Long.class, entityId, normalizedReference);
        recordCampaignStatus(entityId, id, null, CampaignStatus.DRAFT, actor.id());
        audit(actor, "CRM campaign created: " + normalizedReference + " for entity " + entityId);
        return id;
    }

    @Override
    public CrmCampaign campaign(Actor actor, long entityId, long campaignId) {
        authorizeRead(actor, entityId);
        return requireCampaign(entityId, campaignId);
    }

    @Override
    @Transactional
    public void activateCampaign(Actor actor, long entityId, long campaignId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmCampaign campaign = lockCampaign(entityId, campaignId);
        if (campaign.status() == CampaignStatus.ACTIVE) {
            return;
        }
        if (campaign.status() != CampaignStatus.DRAFT) {
            throw new IllegalArgumentException("Only a draft campaign can be activated.");
        }
        String typeFilter = campaign.targetAccountType() == null ? "" : " AND account_type = ?";
        if (campaign.targetAccountType() == null) {
            jdbc.update("INSERT INTO crm_campaign_member (entity_id, campaign_id, account_id, account_reference, "
                            + "account_name) SELECT entity_id, ?, id, reference, name FROM crm_account "
                            + "WHERE entity_id = ? AND merged_into_account_id IS NULL AND marketing_consent = TRUE",
                    campaignId, entityId);
        } else {
            jdbc.update("INSERT INTO crm_campaign_member (entity_id, campaign_id, account_id, account_reference, "
                            + "account_name) SELECT entity_id, ?, id, reference, name FROM crm_account "
                            + "WHERE entity_id = ? AND merged_into_account_id IS NULL AND marketing_consent = TRUE"
                            + typeFilter, campaignId, entityId, campaign.targetAccountType().name());
        }
        jdbc.update("UPDATE crm_campaign SET status = 'ACTIVE' WHERE entity_id = ? AND id = ?",
                entityId, campaignId);
        recordCampaignStatus(entityId, campaignId, CampaignStatus.DRAFT, CampaignStatus.ACTIVE, actor.id());
        audit(actor, "CRM campaign segment activated locally: " + campaign.reference()
                + " for entity " + entityId + "; no communication sent");
    }

    @Override
    public CrmPage<CrmCampaignMember> previewCampaignSegment(Actor actor, long entityId, long campaignId,
                                                              String text, int page, int size) {
        authorizeRead(actor, entityId);
        CrmCampaign campaign = requireCampaign(entityId, campaignId);
        validateSearch(text);
        validatePage(page, size);
        if (campaign.status() != CampaignStatus.DRAFT) {
            return campaignMembers(actor, entityId, campaignId, text, page, size);
        }
        String typeFilter = campaign.targetAccountType() == null ? "" : " AND account_type = ?";
        List<Object> args = new java.util.ArrayList<>(List.of(entityId, text, text));
        if (campaign.targetAccountType() != null) {
            args.add(campaign.targetAccountType().name());
        }
        args.add(size + 1);
        args.add(page * size);
        List<CrmCampaignMember> rows = jdbc.query("SELECT id AS account_id, reference AS account_reference, "
                        + "name AS account_name, CURRENT_TIMESTAMP AS added_at FROM crm_account "
                        + "WHERE entity_id = ? AND merged_into_account_id IS NULL AND marketing_consent = TRUE "
                        + "AND (LOCATE(LOWER(?), LOWER(reference)) > 0 OR LOCATE(LOWER(?), LOWER(name)) > 0)"
                        + typeFilter + " ORDER BY LOWER(name), id LIMIT ? OFFSET ?",
                (rs, row) -> new CrmCampaignMember(rs.getLong("account_id"), rs.getString("account_reference"),
                        rs.getString("account_name"), rs.getTimestamp("added_at").toInstant()), args.toArray());
        return page(rows, page, size);
    }

    @Override
    @Transactional
    public void closeCampaign(Actor actor, long entityId, long campaignId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmCampaign campaign = lockCampaign(entityId, campaignId);
        if (campaign.status() == CampaignStatus.CLOSED) {
            return;
        }
        jdbc.update("UPDATE crm_campaign SET status = 'CLOSED' WHERE entity_id = ? AND id = ?",
                entityId, campaignId);
        recordCampaignStatus(entityId, campaignId, campaign.status(), CampaignStatus.CLOSED, actor.id());
        audit(actor, "CRM campaign closed: " + campaign.reference() + " for entity " + entityId);
    }

    @Override
    public List<CrmLifecycleEvent> campaignHistory(Actor actor, long entityId, long campaignId) {
        authorizeRead(actor, entityId);
        requireCampaign(entityId, campaignId);
        return lifecycle(entityId, campaignId, "crm_campaign_status_history", "campaign_id");
    }

    @Override
    public CrmPage<CrmCampaignMember> campaignMembers(Actor actor, long entityId, long campaignId,
                                                       String text, int page, int size) {
        authorizeRead(actor, entityId);
        requireCampaign(entityId, campaignId);
        validateSearch(text);
        validatePage(page, size);
        List<CrmCampaignMember> rows = jdbc.query("SELECT account_id, account_reference, account_name, added_at "
                        + "FROM crm_campaign_member WHERE entity_id = ? AND campaign_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(account_reference)) > 0 OR "
                        + "LOCATE(LOWER(?), LOWER(account_name)) > 0) "
                        + "ORDER BY LOWER(account_name), account_id LIMIT ? OFFSET ?",
                (rs, row) -> new CrmCampaignMember(rs.getLong("account_id"), rs.getString("account_reference"),
                        rs.getString("account_name"), rs.getTimestamp("added_at").toInstant()),
                entityId, campaignId, text, text, size + 1, page * size);
        return page(rows, page, size);
    }

    @Override
    @Transactional
    public long addAccountNote(Actor actor, long entityId, long accountId, String text) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        requireUnmergedAccount(entityId, accountId);
        String normalized = requiredText(text, 2000, "account note");
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO crm_account_note "
                    + "(entity_id, account_id, author_id, note_text) VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setLong(2, accountId);
            statement.setString(3, actor.id());
            statement.setString(4, normalized);
            return statement;
        }, keyHolder);
        long id = generatedId(keyHolder);
        audit(actor, "CRM account note added: account " + accountId + " for entity " + entityId);
        return id;
    }

    @Override
    public CrmPage<CrmNote> accountNotes(Actor actor, long entityId, long accountId,
                                         String text, int page, int size) {
        authorizeRead(actor, entityId);
        requireAccount(entityId, accountId);
        validateSearch(text);
        validatePage(page, size);
        List<CrmNote> rows = jdbc.query("SELECT * FROM crm_account_note WHERE entity_id = ? AND account_id = ? "
                        + "AND LOCATE(LOWER(?), LOWER(note_text)) > 0 ORDER BY id DESC LIMIT ? OFFSET ?", NOTE_MAPPER,
                entityId, accountId, text, size + 1, page * size);
        return page(rows, page, size);
    }

    private void changeActivityStatus(Actor actor, long entityId, long activityId, ActivityStatus target) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmActivity activity = lockActivity(entityId, activityId);
        if (activity.status() == target) {
            return;
        }
        if (activity.status() != ActivityStatus.OPEN) {
            throw new IllegalArgumentException("Only an open activity can change status.");
        }
        if (target == ActivityStatus.COMPLETED) {
            jdbc.update("UPDATE crm_activity SET status = ?, completed_at = CURRENT_TIMESTAMP "
                            + "WHERE entity_id = ? AND id = ?", target.name(), entityId, activityId);
        } else {
            jdbc.update("UPDATE crm_activity SET status = ? WHERE entity_id = ? AND id = ?",
                    target.name(), entityId, activityId);
        }
        recordActivityStatus(entityId, activityId, activity.status(), target, actor.id());
        audit(actor, "CRM activity status changed: " + activityId + " to " + target + " for entity " + entityId);
    }

    private void authorizeRead(Actor actor, long entityId) {
        if (actor == null) {
            throw new IllegalArgumentException("Actor is required.");
        }
        if (entityId < 1) {
            throw new IllegalArgumentException("Invalid legal entity.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null) {
            throw new IllegalArgumentException("Actor is required.");
        }
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may change CRM records.");
        }
        authorizeRead(actor, entityId);
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private CrmLead lockLead(long entityId, long leadId) {
        return jdbc.query("SELECT * FROM crm_lead WHERE entity_id = ? AND id = ? FOR UPDATE",
                        LEAD_MAPPER, entityId, leadId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Lead not found in this entity."));
    }

    private CrmLead requireLead(long entityId, long leadId, boolean active) {
        if (leadId < 1) {
            throw new IllegalArgumentException("Invalid lead.");
        }
        CrmLead lead = jdbc.query("SELECT * FROM crm_lead WHERE entity_id = ? AND id = ?",
                        LEAD_MAPPER, entityId, leadId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Lead not found in this entity."));
        if (active && (lead.status() == LeadStatus.CONVERTED || lead.status() == LeadStatus.DISQUALIFIED)) {
            throw new IllegalArgumentException("A closed lead cannot be changed.");
        }
        return lead;
    }

    private CrmOpportunity lockOpportunity(long entityId, long opportunityId) {
        return jdbc.query("SELECT * FROM crm_opportunity WHERE entity_id = ? AND id = ? FOR UPDATE",
                        OPPORTUNITY_MAPPER, entityId, opportunityId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Opportunity not found in this entity."));
    }

    private CrmOpportunity requireOpportunity(long entityId, long opportunityId) {
        if (opportunityId < 1) {
            throw new IllegalArgumentException("Invalid opportunity.");
        }
        return jdbc.query("SELECT * FROM crm_opportunity WHERE entity_id = ? AND id = ?",
                        OPPORTUNITY_MAPPER, entityId, opportunityId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Opportunity not found in this entity."));
    }

    private CrmActivity lockActivity(long entityId, long activityId) {
        return jdbc.query("SELECT * FROM crm_activity WHERE entity_id = ? AND id = ? FOR UPDATE",
                        ACTIVITY_MAPPER, entityId, activityId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Activity not found in this entity."));
    }

    private CrmActivity requireActivity(long entityId, long activityId) {
        if (activityId < 1) {
            throw new IllegalArgumentException("Invalid activity.");
        }
        return jdbc.query("SELECT * FROM crm_activity WHERE entity_id = ? AND id = ?",
                        ACTIVITY_MAPPER, entityId, activityId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Activity not found in this entity."));
    }

    private CrmTerritory requireTerritory(long entityId, long territoryId) {
        if (territoryId < 1) {
            throw new IllegalArgumentException("Invalid territory.");
        }
        return jdbc.query("SELECT * FROM crm_territory WHERE entity_id = ? AND id = ?",
                        TERRITORY_MAPPER, entityId, territoryId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Territory not found in this entity."));
    }

    private CrmCampaign lockCampaign(long entityId, long campaignId) {
        return jdbc.query("SELECT c.*, (SELECT COUNT(*) FROM crm_campaign_member m "
                        + "WHERE m.entity_id = c.entity_id AND m.campaign_id = c.id) AS member_count "
                        + "FROM crm_campaign c WHERE c.entity_id = ? AND c.id = ? FOR UPDATE",
                        CAMPAIGN_MAPPER, entityId, campaignId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found in this entity."));
    }

    private CrmCampaign requireCampaign(long entityId, long campaignId) {
        if (campaignId < 1) {
            throw new IllegalArgumentException("Invalid campaign.");
        }
        return jdbc.query("SELECT c.*, (SELECT COUNT(*) FROM crm_campaign_member m "
                        + "WHERE m.entity_id = c.entity_id AND m.campaign_id = c.id) AS member_count "
                        + "FROM crm_campaign c WHERE c.entity_id = ? AND c.id = ?",
                        CAMPAIGN_MAPPER, entityId, campaignId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found in this entity."));
    }

    private void requireAccount(long entityId, long accountId) {
        if (accountId < 1) {
            throw new IllegalArgumentException("Invalid account.");
        }
        List<Long> mergedTargets = jdbc.query("SELECT merged_into_account_id FROM crm_account "
                        + "WHERE entity_id = ? AND id = ?",
                (rs, row) -> rs.getObject("merged_into_account_id", Long.class), entityId, accountId);
        if (mergedTargets.isEmpty()) {
            throw new IllegalArgumentException("Account not found in this entity.");
        }
    }

    private void requireUnmergedAccount(long entityId, long accountId) {
        requireAccount(entityId, accountId);
        Long mergedTarget = jdbc.queryForObject("SELECT merged_into_account_id FROM crm_account "
                        + "WHERE entity_id = ? AND id = ?",
                Long.class, entityId, accountId);
        if (mergedTarget != null) {
            throw new IllegalArgumentException("Merged account cannot be changed.");
        }
    }

    private void recordLeadStatus(long entityId, long leadId, LeadStatus from, LeadStatus to, String actorId) {
        int revision = nextRevision("crm_lead_status_history", "lead_id", entityId, leadId);
        jdbc.update("INSERT INTO crm_lead_status_history "
                        + "(entity_id, lead_id, revision, from_status, to_status, changed_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, leadId, revision, from == null ? null : from.name(), to.name(), actorId);
    }

    private void recordOpportunityStage(long entityId, long id, OpportunityStage from,
                                        OpportunityStage to, String actorId) {
        int revision = nextRevision("crm_opportunity_stage_history", "opportunity_id", entityId, id);
        jdbc.update("INSERT INTO crm_opportunity_stage_history "
                        + "(entity_id, opportunity_id, revision, from_status, to_status, changed_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                entityId, id, revision, from == null ? null : from.name(), to.name(), actorId);
    }

    private void recordActivityStatus(long entityId, long id, ActivityStatus from, ActivityStatus to, String actorId) {
        int revision = nextRevision("crm_activity_status_history", "activity_id", entityId, id);
        jdbc.update("INSERT INTO crm_activity_status_history "
                        + "(entity_id, activity_id, revision, from_status, to_status, changed_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                entityId, id, revision, from == null ? null : from.name(), to.name(), actorId);
    }

    private void recordCampaignStatus(long entityId, long id, CampaignStatus from,
                                      CampaignStatus to, String actorId) {
        int revision = nextRevision("crm_campaign_status_history", "campaign_id", entityId, id);
        jdbc.update("INSERT INTO crm_campaign_status_history "
                        + "(entity_id, campaign_id, revision, from_status, to_status, changed_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                entityId, id, revision, from == null ? null : from.name(), to.name(), actorId);
    }

    private int nextRevision(String table, String ownerColumn, long entityId, long recordId) {
        return jdbc.queryForObject("SELECT COALESCE(MAX(revision), 0) + 1 FROM " + table
                + " WHERE entity_id = ? AND " + ownerColumn + " = ?", Integer.class, entityId, recordId);
    }

    private List<CrmLifecycleEvent> lifecycle(long entityId, long recordId, String table, String ownerColumn) {
        return List.copyOf(jdbc.query("SELECT from_status, to_status, changed_by, changed_at FROM " + table
                + " WHERE entity_id = ? AND " + ownerColumn + " = ? ORDER BY revision",
                EVENT_MAPPER, entityId, recordId));
    }

    private void audit(Actor actor, String message) {
        platform.recordAuditEvent(actor, message);
    }

    private static long generatedId(KeyHolder keyHolder) {
        Object value = keyHolder.getKeyList().stream().findFirst()
                .map(keys -> keys.get("ID")).orElse(null);
        Number key = value instanceof Number number ? number : null;
        if (key == null) {
            throw new IllegalStateException("The database did not return the generated CRM record ID.");
        }
        return key.longValue();
    }

    private static boolean opportunityTransitionAllowed(OpportunityStage from, OpportunityStage to) {
        if (from == OpportunityStage.WON || from == OpportunityStage.LOST) {
            return false;
        }
        return to == OpportunityStage.WON || to == OpportunityStage.LOST
                || to.ordinal() == from.ordinal() + 1;
    }

    private static BigDecimal monetaryValue(BigDecimal value) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException("Opportunity estimate must be nonnegative.");
        }
        try {
            BigDecimal normalized = value.setScale(2, RoundingMode.UNNECESSARY);
            if (normalized.precision() > 19) {
                throw new IllegalArgumentException("Opportunity estimate exceeds the supported precision.");
            }
            return normalized;
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("Opportunity estimate allows at most two decimal places.", ex);
        }
    }

    private static String normalizeReference(String value, boolean lead) {
        if (value == null) {
            throw new IllegalArgumentException("Invalid CRM reference.");
        }
        String normalized = value.strip();
        Pattern pattern = lead ? LEAD_REFERENCE : REFERENCE;
        if (!pattern.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid CRM reference.");
        }
        return normalized;
    }

    private static String requiredText(String value, int maxLength, String label) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.isEmpty() || normalized.length() > maxLength) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return normalized;
    }

    private static String optionalText(String value, int maxLength, String label) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return normalized;
    }

    private static void validateSearch(String text) {
        if (text == null || text.length() > 100) {
            throw new IllegalArgumentException("Invalid CRM search text.");
        }
    }

    private static void validatePage(int page, int size) {
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid CRM page or page size.");
        }
    }

    private static <T> CrmPage<T> page(List<T> rows, int page, int size) {
        boolean hasNext = rows.size() > size && page < 1000;
        return new CrmPage<>(hasNext ? rows.subList(0, size) : rows, hasNext);
    }

    private static CrmLead leadRow(ResultSet rs, int row) throws SQLException {
        return new CrmLead(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("reference"),
                rs.getString("name"), rs.getString("organization_name"),
                AccountType.valueOf(rs.getString("account_type")), rs.getString("email"), rs.getString("phone"),
                rs.getString("source"), LeadStatus.valueOf(rs.getString("status")),
                rs.getObject("converted_account_id", Long.class), rs.getTimestamp("created_at").toInstant());
    }

    private static CrmOpportunity opportunityRow(ResultSet rs, int row) throws SQLException {
        return new CrmOpportunity(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("account_id"),
                rs.getString("reference"), rs.getString("name"), rs.getBigDecimal("estimated_value"),
                rs.getString("currency"), rs.getDate("expected_close_date").toLocalDate(),
                OpportunityStage.valueOf(rs.getString("stage")), rs.getTimestamp("created_at").toInstant());
    }

    private static CrmActivity activityRow(ResultSet rs, int row) throws SQLException {
        java.sql.Date due = rs.getDate("due_date");
        java.sql.Date followUp = rs.getDate("follow_up_date");
        java.sql.Timestamp completedAt = rs.getTimestamp("completed_at");
        return new CrmActivity(rs.getLong("id"), rs.getLong("entity_id"),
                rs.getObject("account_id", Long.class), rs.getObject("lead_id", Long.class),
                rs.getObject("opportunity_id", Long.class), ActivityType.valueOf(rs.getString("activity_type")),
                rs.getString("subject"), rs.getString("details"), due == null ? null : due.toLocalDate(),
                followUp == null ? null : followUp.toLocalDate(), ActivityStatus.valueOf(rs.getString("status")),
                rs.getString("created_by"), rs.getTimestamp("created_at").toInstant());
    }

    private static CrmTerritory territoryRow(ResultSet rs, int row) throws SQLException {
        return new CrmTerritory(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("reference"),
                rs.getString("name"), rs.getBoolean("active"));
    }

    private static CrmCampaign campaignRow(ResultSet rs) throws SQLException {
        String targetType = rs.getString("target_account_type");
        return new CrmCampaign(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("reference"),
                rs.getString("name"), targetType == null ? null : AccountType.valueOf(targetType),
                CampaignStatus.valueOf(rs.getString("status")), rs.getInt("member_count"),
                rs.getTimestamp("created_at").toInstant());
    }

    private static CrmNote noteRow(ResultSet rs, int row) throws SQLException {
        return new CrmNote(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("account_id"),
                rs.getString("author_id"), rs.getString("note_text"), rs.getTimestamp("created_at").toInstant());
    }
}
