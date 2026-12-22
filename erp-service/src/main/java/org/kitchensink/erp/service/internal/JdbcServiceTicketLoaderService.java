// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import java.time.LocalDate;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.service.api.ServiceBillableWork;
import org.kitchensink.erp.service.api.ServiceBillableWorkRequest;
import org.kitchensink.erp.service.api.ServiceBillableWorkService;
import org.kitchensink.erp.service.api.ServicePartConsumption;
import org.kitchensink.erp.service.api.ServicePartConsumptionRequest;
import org.kitchensink.erp.service.api.ServicePartConsumptionService;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketOpenRequest;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.kitchensink.erp.service.api.ServiceTicketWorkNoteRequest;
import org.kitchensink.erp.service.loader.ServiceTicketLoaderService;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Transactional facade for explicit historical dates used by Demo Data only. */
public class JdbcServiceTicketLoaderService implements ServiceTicketLoaderService {
    private final ServiceTicketService tickets;
    private final ServicePartConsumptionService parts;
    private final ServiceBillableWorkService billingEvidence;

    /** Creates the loader facade over the existing transactional Service coordinators.
     * @param tickets ticket history and state owner
     * @param parts Service-to-Inventory issue coordinator
     * @param billingEvidence completed-work coordinator
     */
    public JdbcServiceTicketLoaderService(ServiceTicketService tickets, ServicePartConsumptionService parts,
                                          ServiceBillableWorkService billingEvidence) {
        this.tickets = Objects.requireNonNull(tickets, "tickets");
        this.parts = Objects.requireNonNull(parts, "parts");
        this.billingEvidence = Objects.requireNonNull(billingEvidence, "billingEvidence");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceTicket openTicketAsOf(Actor actor, long entityId, ServiceTicketOpenRequest request,
                                        LocalDate openedOn) {
        return tickets.openTicketAsOf(actor, entityId, request, openedOn);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceTicket transitionAsOf(Actor actor, long entityId, long ticketId,
                                        ServiceTicketTransitionRequest request, LocalDate businessDate) {
        return tickets.transitionAsOf(actor, entityId, ticketId, request, businessDate);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceTicket addWorkNoteAsOf(Actor actor, long entityId, long ticketId,
                                         ServiceTicketWorkNoteRequest request, LocalDate businessDate) {
        return tickets.addWorkNoteAsOf(actor, entityId, ticketId, request, businessDate);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServicePartConsumption consumePartsAsOf(Actor actor, long entityId, long ticketId,
                                                   ServicePartConsumptionRequest request) {
        return parts.consumePartsAsOf(actor, entityId, ticketId, request);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceBillableWork recordCompletionAsOf(Actor actor, long entityId, long ticketId,
                                                    ServiceBillableWorkRequest request, LocalDate performedOn) {
        return billingEvidence.recordCompletionAsOf(actor, entityId, ticketId, request, performedOn);
    }
}