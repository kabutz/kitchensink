// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.time.LocalDate;

/** Entity-scoped supplier contract header with effective dates and lifecycle. */
public record SupplierContract(long id, long supplierId, String supplierName, String reference,
                               String currency, LocalDate startsOn, LocalDate endsOn, String status) {}
