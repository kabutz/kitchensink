<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Fulfillment page arithmetic

AI-generated educational example. Not production software.

PROPOSED correction to unchanged FulfillmentService.searchPickWaves,
searchShipments, searchReturns and searchExceptions. FF-READ-VALID-01: every
accepted page uses exact long arithmetic for next-page detection. Existing filter
and page validation allows a nonnegative page whose page × size fits signed int;
therefore page Integer.MAX_VALUE with size 1 is valid. An empty page there must
report hasNext false. Widen before adding 1, not after int overflow. No API,
paging policy, ordering, schema, registration or physical/journal changes.

Test all four families independently, real document counts and normal pages,
maximum accepted offset, rejected overflowed offset/invalid size, literal filters,
entity access and immutable public document/history/stock-effect reads. External
owner acceptance remains pending.
