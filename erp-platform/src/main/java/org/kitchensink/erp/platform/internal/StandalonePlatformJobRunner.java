// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.internal;

import java.util.UUID;
import java.util.function.Supplier;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.JobExecutionException;
import org.kitchensink.erp.platform.api.PlatformJobRunner;
import org.kitchensink.erp.platform.api.PlatformJobType;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Runs monitored jobs outside an ambient transaction. */
public class StandalonePlatformJobRunner implements PlatformJobRunner {
    private static final System.Logger LOGGER = System.getLogger(StandalonePlatformJobRunner.class.getName());
    private final PlatformService platform;

    /**
     * Creates a runner around the transactional platform service.
     * @param platform transactional platform service
     */
    public StandalonePlatformJobRunner(PlatformService platform) {
        this.platform = platform;
    }

    @Override
    public void runSnapshot(Actor actor, long entityId) {
        execute(actor, entityId, PlatformJobType.CONFIGURATION_SNAPSHOT, () -> {
            platform.runConfigurationSnapshot(actor, entityId);
            return null;
        });
    }

    @Override
    public boolean runReadiness(Actor actor, long entityId) {
        return execute(actor, entityId, PlatformJobType.CONFIGURATION_READINESS,
                () -> platform.runConfigurationReadiness(actor, entityId));
    }

    private <T> T execute(Actor actor, long entityId, PlatformJobType type, Supplier<T> job) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("A standalone job cannot run inside an existing transaction.");
        }
        try {
            return job.get();
        } catch (IllegalArgumentException | SecurityException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            UUID reference = UUID.randomUUID();
            LOGGER.log(System.Logger.Level.ERROR, "Job failure reference {0}; type {1}; exception {2}",
                    reference, type, ex.getClass().getName());
            platform.recordJobExecutionFailure(actor, entityId, type, reference);
            throw new JobExecutionException(reference, ex);
        }
    }
}
