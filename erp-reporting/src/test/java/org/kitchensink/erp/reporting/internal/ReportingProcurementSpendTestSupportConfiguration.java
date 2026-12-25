// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.mockito.Mockito;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Supplies one unqualified Clock and unrelated Reporting source mocks for the Procurement integration test. */
@TestConfiguration(proxyBeanMethods = false)
class ReportingProcurementSpendTestSupportConfiguration {
    @Bean
    @Primary
    Clock procurementSpendTestClock() {
        return Clock.fixed(Instant.parse("2032-01-01T00:00:00Z"), ZoneOffset.UTC);
    }

    @Bean
    RiskService procurementSpendTestRiskService() {
        return Mockito.mock(RiskService.class);
    }

    @Bean
    ProjectsService procurementSpendTestProjectsService() {
        return Mockito.mock(ProjectsService.class);
    }

    @Bean
    WorkforceService procurementSpendTestWorkforceService() {
        return Mockito.mock(WorkforceService.class);
    }

    @Bean
    QuotationService procurementSpendTestQuotationService() {
        return Mockito.mock(QuotationService.class);
    }

    @Bean
    SalesService procurementSpendTestSalesService() {
        return Mockito.mock(SalesService.class);
    }

    @Bean
    ReceivablesService procurementSpendTestReceivablesService() {
        return Mockito.mock(ReceivablesService.class);
    }

    @Bean
    @Primary
    FulfillmentService procurementSpendTestFulfillmentService() {
        return Mockito.mock(FulfillmentService.class);
    }


    @Bean
    ServiceTicketService procurementSpendTestServiceTicketService() {
        return Mockito.mock(ServiceTicketService.class);
    }

    @Bean
    WorkOrderProductionService procurementSpendTestWorkOrderProductionService() {
        return Mockito.mock(WorkOrderProductionService.class);
    }

    @Bean
    QualityService procurementSpendTestQualityService() {
        return Mockito.mock(QualityService.class);
    }

    @Bean
    @Primary
    SubscriptionService procurementSpendTestSubscriptionService() {
        return Mockito.mock(SubscriptionService.class);
    }

    @Bean
    @Primary
    SubscriptionBillingWorkflowService procurementSpendTestSubscriptionBillingWorkflowService() {
        return Mockito.mock(SubscriptionBillingWorkflowService.class);
    }
}