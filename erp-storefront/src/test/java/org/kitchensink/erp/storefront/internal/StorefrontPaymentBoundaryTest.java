// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.internal;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontService;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Locks the safe, non-posting Storefront payment boundary until Workflow owns payment effects. */
class StorefrontPaymentBoundaryTest {
    /** Simulated outcomes stay non-posting and Storefront exposes no refund command. */
    @Test
    void onlyDeclineAndWorkflowPendingApprovalAreExposed() {
        assertEquals(EnumSet.of(StorefrontPaymentOutcome.DECLINED, StorefrontPaymentOutcome.APPROVED),
                EnumSet.allOf(StorefrontPaymentOutcome.class));
        assertEquals(EnumSet.of(StorefrontCheckoutStatus.DECLINED,
                        StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW),
                EnumSet.allOf(StorefrontCheckoutStatus.class));
        assertFalse(Arrays.stream(StorefrontService.class.getMethods())
                        .anyMatch(method -> method.getName().toLowerCase(Locale.ROOT).contains("refund")),
                "Refund operations must remain outside Storefront until Workflow/Accounting owns them.");
    }
}