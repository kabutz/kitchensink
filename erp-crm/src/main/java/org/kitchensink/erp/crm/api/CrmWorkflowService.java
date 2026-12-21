// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** CRM workflows beyond account maintenance, all scoped to one legal entity. */
public interface CrmWorkflowService {
    /** Search leads by literal reference, name, organization or email with an optional status filter. */
    CrmPage<CrmLead> searchLeads(Actor actor, long entityId, String text, LeadStatus status, int page, int size);
    /** Read one entity-owned lead. */
    CrmLead lead(Actor actor, long entityId, long leadId);
    /** Create a new prospect. */
    long createLead(Actor actor, long entityId, String reference, String name, String organizationName,
                    AccountType accountType, String email, String phone, String source);
    /** Move a NEW lead to QUALIFIED or DISQUALIFIED. */
    void qualifyLead(Actor actor, long entityId, long leadId, boolean qualified);
    /**
     * Converts a qualified lead to one account and contact, assigning a stable entity-unique customer identifier.
     * The default is {@code LEAD-<leadId>}; a numeric suffix is added when that identifier is already in use.
     * Exact retries return the converted account without creating additional records or audit events.
     * @param actor administrator performing the conversion
     * @param entityId owning legal entity
     * @param leadId qualified lead to convert
     * @return the existing or newly created entity-owned account ID
     * @throws IllegalArgumentException if the lead is not qualified or account/contact creation is invalid
     * @throws SecurityException if the actor cannot mutate CRM in this entity
     */
    long convertLead(Actor actor, long entityId, long leadId);
    /** Read immutable lead status transitions, oldest first. */
    List<CrmLifecycleEvent> leadHistory(Actor actor, long entityId, long leadId);

    /** Read immutable account credit-state transitions, oldest first. */
    List<CrmLifecycleEvent> creditHistory(Actor actor, long entityId, long accountId);

    /** Search entity opportunities by literal reference/name with an optional pipeline stage. */
    CrmPage<CrmOpportunity> searchOpportunities(Actor actor, long entityId, String text,
                                                OpportunityStage stage, int page, int size);
    /** Create a pipeline estimate in the entity's functional currency. */
    long createOpportunity(Actor actor, long entityId, long accountId, String reference, String name,
                           BigDecimal estimatedValue, LocalDate expectedCloseDate);
    /** Read one opportunity. */
    CrmOpportunity opportunity(Actor actor, long entityId, long opportunityId);
    /** Advance an opportunity through the documented forward-only stage lifecycle. */
    void changeOpportunityStage(Actor actor, long entityId, long opportunityId, OpportunityStage stage);
    /** Amend an open pipeline estimate and retain its previous amount/date snapshot. */
    void amendOpportunity(Actor actor, long entityId, long opportunityId,
                         BigDecimal estimatedValue, LocalDate expectedCloseDate);
    /** Read immutable pipeline-stage transitions, oldest first. */
    List<CrmLifecycleEvent> opportunityHistory(Actor actor, long entityId, long opportunityId);
    /** Read immutable opportunity estimate revisions, newest first. */
    List<CrmOpportunityRevision> opportunityRevisions(Actor actor, long entityId, long opportunityId);

    /** Search an entity activity timeline, optionally filtered by account and status. */
    CrmPage<CrmActivity> searchActivities(Actor actor, long entityId, String text, Long accountId,
                                          ActivityStatus status, int page, int size);
    /** Record a local activity or follow-up linked to exactly one CRM record. */
    long recordActivity(Actor actor, long entityId, Long accountId, Long leadId, Long opportunityId,
                        ActivityType type, String subject, String details,
                        LocalDate dueDate, LocalDate followUpDate);
    /** Complete an open activity or follow-up. */
    void completeActivity(Actor actor, long entityId, long activityId);
    /** Cancel an open activity or follow-up. */
    void cancelActivity(Actor actor, long entityId, long activityId);
    /** Read immutable activity status transitions. */
    List<CrmLifecycleEvent> activityHistory(Actor actor, long entityId, long activityId);

    /** Search entity-owned territories by literal reference/name and optional active filter. */
    CrmPage<CrmTerritory> searchTerritories(Actor actor, long entityId, String text,
                                            Boolean active, int page, int size);
    /** Create an active territory. */
    long createTerritory(Actor actor, long entityId, String reference, String name);
    /** Change territory active state. */
    void setTerritoryActive(Actor actor, long entityId, long territoryId, boolean active);
    /** Read territory active-state transitions. */
    List<CrmLifecycleEvent> territoryHistory(Actor actor, long entityId, long territoryId);
    /** Assign or clear an account's territory. */
    void assignTerritory(Actor actor, long entityId, long accountId, Long territoryId);
    /** Read account territory assignment, returning null when unassigned. */
    CrmTerritory accountTerritory(Actor actor, long entityId, long accountId);
    /** Read account territory assignments, newest first. */
    List<CrmLifecycleEvent> territoryAssignmentHistory(Actor actor, long entityId, long accountId);

    /** Search campaigns by literal reference/name and optional lifecycle state. */
    CrmPage<CrmCampaign> searchCampaigns(Actor actor, long entityId, String text,
                                         CampaignStatus status, int page, int size);
    /** Create a draft campaign with an optional account-type segment restriction. */
    long createCampaign(Actor actor, long entityId, String reference, String name, AccountType targetType);
    /** Read a campaign with the materialized member count. */
    CrmCampaign campaign(Actor actor, long entityId, long campaignId);
    /** Activate a draft by snapshotting matching, consented accounts; sends nothing. */
    void activateCampaign(Actor actor, long entityId, long campaignId);
    /** Preview the current segment before activation; this query creates no campaign members. */
    CrmPage<CrmCampaignMember> previewCampaignSegment(Actor actor, long entityId, long campaignId,
                                                      String text, int page, int size);
    /** Close a draft or active campaign; terminal and no external effect. */
    void closeCampaign(Actor actor, long entityId, long campaignId);
    /** Read immutable campaign lifecycle transitions. */
    List<CrmLifecycleEvent> campaignHistory(Actor actor, long entityId, long campaignId);
    /** Search the campaign's immutable activated account snapshot. */
    CrmPage<CrmCampaignMember> campaignMembers(Actor actor, long entityId, long campaignId,
                                               String text, int page, int size);

    /** Append an account note. Notes cannot be edited or deleted. */
    long addAccountNote(Actor actor, long entityId, long accountId, String text);
    /** Read newest account notes first with bounded pagination. */
    CrmPage<CrmNote> accountNotes(Actor actor, long entityId, long accountId,
                                  String text, int page, int size);
}
