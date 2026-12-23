// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import org.kitchensink.erp.fulfillment.api.ReturnCondition;

/** One returned quantity from a settled checkout's Sales order line.
 * @param salesLineNumber original Sales order line number
 * @param quantity positive partial quantity covered by the approved return
 * @param condition Fulfillment inspection outcome; only restockable or damaged is accepted
 * @param inspectionNotes nonblank observations retained on the inspected Fulfillment line
 */
public record CheckoutRefundLineRequest(int salesLineNumber, BigDecimal quantity,
                                        ReturnCondition condition, String inspectionNotes) {}