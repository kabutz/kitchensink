// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.mockito.Mockito.mock;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Provides a controlled interleaving point for the repeatable-read regression. */
@TestConfiguration(proxyBeanMethods = false)
class ReportingTestSupportConfiguration {
    @Bean
    SnapshotGate snapshotGate() {
        return new SnapshotGate();
    }

    @Bean
    RiskService reportingTestRiskService() {
        return mock(RiskService.class);
    }

    @Bean
    @Primary
    ServiceTicketService reportingTestServiceTicketService() {
        return mock(ServiceTicketService.class);
    }

    @Bean
    ReceivablesService reportingTestReceivablesService() {
        return mock(ReceivablesService.class);
    }

    @Bean
    @Primary
    FulfillmentService reportingTestFulfillmentService() {
        return mock(FulfillmentService.class);
    }


    @Bean
    WorkOrderProductionService reportingTestWorkOrderProductionService() {
        return mock(WorkOrderProductionService.class);
    }

    @Bean
    QualityService reportingTestQualityService() {
        return mock(QualityService.class);
    }

    @Bean
    ProcurementService reportingTestProcurementService() {
        return mock(ProcurementService.class);
    }

    @Bean
    PayablesService reportingTestPayablesService() {
        return mock(PayablesService.class);
    }

    @Bean
    @Primary
    SubscriptionService reportingTestSubscriptionService() {
        return mock(SubscriptionService.class);
    }

    @Bean
    @Primary
    SubscriptionBillingWorkflowService reportingTestSubscriptionBillingWorkflowService() {
        return mock(SubscriptionBillingWorkflowService.class);
    }

    @Bean
    @Primary
    AccountingService reportingTestAccountingService(@Qualifier("accountingService") AccountingService delegate,
                                                       SnapshotGate gate) {
        return (AccountingService) Proxy.newProxyInstance(AccountingService.class.getClassLoader(),
                new Class<?>[]{AccountingService.class}, (proxy, method, arguments) -> {
                    Object result;
                    try {
                        result = method.invoke(delegate, arguments);
                    } catch (InvocationTargetException exception) {
                        throw exception.getCause();
                    }
                    if (method.getName().equals("profitAndLoss")) {
                        gate.afterProfitAndLoss();
                    }
                    if (method.getName().equals("trialBalance")) {
                        gate.afterTrialBalance();
                    }
                    if (method.getName().equals("postedCogsByPeriod")) {
                        gate.afterPostedCogsByPeriod();
                    }
                    return result;
                });
    }

    @Bean
    @Primary
    InventoryService reportingTestInventoryService(@Qualifier("inventoryService") InventoryService delegate,
                                                    SnapshotGate gate) {
        return (InventoryService) Proxy.newProxyInstance(InventoryService.class.getClassLoader(),
                new Class<?>[]{InventoryService.class}, (proxy, method, arguments) -> {
                    Object result;
                    try {
                        result = method.invoke(delegate, arguments);
                    } catch (InvocationTargetException exception) {
                        throw exception.getCause();
                    }
                    if (method.getName().equals("valuationByDay")) {
                        gate.afterInventoryValuation();
                    }
                    return result;
                });
    }

    @Bean
    @Primary
    QuotationService reportingTestQuotationService(@Qualifier("quotationService") QuotationService delegate,
                                                    SnapshotGate gate) {
        return (QuotationService) Proxy.newProxyInstance(QuotationService.class.getClassLoader(),
                new Class<?>[]{QuotationService.class}, (proxy, method, arguments) -> {
                    Object result;
                    try {
                        result = method.invoke(delegate, arguments);
                    } catch (InvocationTargetException exception) {
                        throw exception.getCause();
                    }
                    if (method.getName().equals("acceptedQuotes")) {
                        gate.afterAcceptedQuotePage();
                    }
                    return result;
                });
    }

    static final class SnapshotGate {
        private final AtomicBoolean armed = new AtomicBoolean();
        private final CountDownLatch reportRead = new CountDownLatch(1);
        private final CountDownLatch postingCommitted = new CountDownLatch(1);
        private volatile boolean readOnly;
        private volatile Integer isolation;
        private volatile boolean inventoryReadOnly;
        private volatile Integer inventoryIsolation;
        private volatile String inventoryTransactionName;
        private volatile boolean accountingReadOnly;
        private volatile Integer accountingIsolation;
        private volatile String accountingTransactionName;

        void arm() {
            armed.set(true);
        }

        void afterProfitAndLoss() {
            afterSnapshotRead();
        }

        void afterAcceptedQuotePage() {
            afterSnapshotRead();
        }

        /** Pauses after the first trial-balance read when a repeatable-read regression is armed. */
        void afterTrialBalance() {
            afterSnapshotRead();
        }

        void afterInventoryValuation() {
            inventoryReadOnly = TransactionSynchronizationManager.isCurrentTransactionReadOnly();
            inventoryIsolation = TransactionSynchronizationManager.getCurrentTransactionIsolationLevel();
            inventoryTransactionName = TransactionSynchronizationManager.getCurrentTransactionName();
        }

        void afterPostedCogsByPeriod() {
            accountingReadOnly = TransactionSynchronizationManager.isCurrentTransactionReadOnly();
            accountingIsolation = TransactionSynchronizationManager.getCurrentTransactionIsolationLevel();
            accountingTransactionName = TransactionSynchronizationManager.getCurrentTransactionName();
        }

        private void afterSnapshotRead() {
            if (!armed.compareAndSet(true, false)) {
                return;
            }
            readOnly = TransactionSynchronizationManager.isCurrentTransactionReadOnly();
            isolation = TransactionSynchronizationManager.getCurrentTransactionIsolationLevel();
            reportRead.countDown();
            try {
                if (!postingCommitted.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting for the concurrent test posting.");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while awaiting the concurrent test posting.", exception);
            }
        }

        boolean awaitReportRead() {
            try {
                return reportRead.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return false;
            }
        }

        void releaseAfterPosting() {
            postingCommitted.countDown();
        }

        boolean readOnly() {
            return readOnly;
        }

        Integer isolation() {
            return isolation;
        }

        int repeatableReadIsolation() {
            return Connection.TRANSACTION_REPEATABLE_READ;
        }

        boolean inventoryReadOnly() {
            return inventoryReadOnly;
        }

        Integer inventoryIsolation() {
            return inventoryIsolation;
        }

        String inventoryTransactionName() {
            return inventoryTransactionName;
        }

        boolean accountingReadOnly() {
            return accountingReadOnly;
        }

        Integer accountingIsolation() {
            return accountingIsolation;
        }

        String accountingTransactionName() {
            return accountingTransactionName;
        }
    }
}