// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import java.time.LocalDate;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.loader.WorkOrderProductionLoaderService;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Transactional adapter that keeps historical release off the ordinary production-service proxy. */
public class JdbcWorkOrderProductionLoaderService implements WorkOrderProductionLoaderService {
    private final JdbcWorkOrderProductionService production;

    /** Creates the loader adapter around the shared locked Manufacturing release implementation. */
    public JdbcWorkOrderProductionLoaderService(JdbcWorkOrderProductionService production) {
        this.production = Objects.requireNonNull(production, "production");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public WorkOrder releaseAsOf(Actor actor, long entityId, long workOrderId, String reason, LocalDate releaseDate) {
        return production.releaseAsOf(actor, entityId, workOrderId, reason, releaseDate);
    }
}