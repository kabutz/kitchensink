<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Parcel measurement column bounds

AI-generated educational example. Not production software.

PROPOSED correction to unchanged
`org.kitchensink.erp.fulfillment.api.FulfillmentService.createParcel(Actor,long,
long,String,String,BigDecimal,BigDecimal,BigDecimal,BigDecimal) -> long`.
FF-RANGE-01: positive exact parcel measurements must fit existing DECIMAL(12,3)
weight (maximum 999999999.999 kg) and DECIMAL(12,2) dimensions (maximum
9999999999.99 cm). Values at either maximum remain valid; one-past and excessive
fractional precision reject as IllegalArgumentException before persistence/audit.
No database expansion, rounding/truncation, carrier call, stock effect or journal.

Preserve entity/role/state checks, reference uniqueness and required packaging.
Verify weight and each dimension independently, maximum boundary, failed-request
reference recovery, unchanged parcels/history/stock effects and actual form errors.
Rates remain local simulation; a valid stored measurement does not waive later
representability constraints on a rate result. External acceptance remains pending.
