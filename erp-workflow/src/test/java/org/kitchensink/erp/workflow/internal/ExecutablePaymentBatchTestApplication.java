// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.assets.config.AssetsConfiguration;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.manufacturing.config.ManufacturingConfiguration;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.config.PayablesConfiguration;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.projects.config.ProjectsConfiguration;
import org.kitchensink.erp.procurement.config.ProcurementConfiguration;
import org.kitchensink.erp.receivables.config.ReceivablesConfiguration;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.config.ServiceConfiguration;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.treasury.config.TreasuryConfiguration;
import org.kitchensink.erp.subscriptions.config.SubscriptionConfiguration;
import org.kitchensink.erp.workflow.config.WorkflowConfiguration;
import org.kitchensink.erp.workforce.config.WorkforceConfiguration;
import org.mockito.Mockito;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.util.ClassUtils;

/** Focused composition with real Payables, Treasury, Platform and Workflow owners and fault injection. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, CatalogConfiguration.class,
        PricingConfiguration.class, AccountingConfiguration.class, InventoryConfiguration.class,
        ServiceConfiguration.class, ReceivablesConfiguration.class, WorkforceConfiguration.class,
        ProcurementConfiguration.class, PayablesConfiguration.class, TreasuryConfiguration.class,
        SubscriptionConfiguration.class, ProjectsConfiguration.class, WorkflowConfiguration.class,
        AssetsConfiguration.class,
        ManufacturingConfiguration.class})
public class ExecutablePaymentBatchTestApplication {
    private static final AtomicReference<String> ARMED_METHOD = new AtomicReference<>();
    private static final AtomicInteger REMAINING = new AtomicInteger();

    /** Creates the integration-test application configuration. */
    public ExecutablePaymentBatchTestApplication() {}

    /** Fails the {@code occurrence}-th successful return of a Payables, Treasury or Platform method.
     * @param method public method name on one of those owner APIs
     * @param occurrence one-based successful call to fail after it has returned
     */
    static void failAfter(String method, int occurrence) {
        REMAINING.set(occurrence);
        ARMED_METHOD.set(method);
    }

    /** Disarms any pending injected failure. */
    static void clearFault() {
        ARMED_METHOD.set(null);
    }

    /** Wraps owner APIs so a test can fail a participant after its effect was written.
     * @return bean post-processor that proxies the three participating owner APIs
     */
    @Bean
    public static BeanPostProcessor faultInjectingOwnerApis() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof PayablesService || bean instanceof TreasuryService
                        || bean instanceof PlatformService) {
                    return Proxy.newProxyInstance(bean.getClass().getClassLoader(),
                            ClassUtils.getAllInterfaces(bean), (proxy, method, args) -> {
                                Object result;
                                try {
                                    result = method.invoke(bean, args);
                                } catch (InvocationTargetException exception) {
                                    throw exception.getCause();
                                }
                                if (method.getName().equals(ARMED_METHOD.get())
                                        && REMAINING.decrementAndGet() == 0) {
                                    ARMED_METHOD.set(null);
                                    throw new IllegalStateException("Injected failure after " + method.getName());
                                }
                                return result;
                            });
                }
                return bean;
            }
        };
    }

    /** Supplies the fixed default time source required by Service web components.
     * @return clock fixed in 2030
     */
    @Bean
    @Primary
    public Clock paymentBatchClock() {
        return Clock.fixed(Instant.parse("2030-06-15T10:00:00Z"), ZoneOffset.UTC);
    }

    /** Supplies the unrelated Sales API boundary.
     * @return mocked Sales API
     */
    @Bean
    @Primary
    public SalesService paymentBatchTestSalesService() {
        return Mockito.mock(SalesService.class);
    }

    /** Supplies the unrelated Fulfillment API boundary.
     * @return mocked Fulfillment API
     */
    @Bean
    @Primary
    public FulfillmentService paymentBatchTestFulfillmentService() {
        return Mockito.mock(FulfillmentService.class);
    }
}
