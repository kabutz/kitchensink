<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Workflow recurring-job operator screens — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-23-004B / issue #1008, under #210.
- **Status:** **PROPOSED only.** No operator routes or screens are included here or available from this contract.
- **Baseline:** integrated `origin/master` `2a5cf7265c65785811dc2b5b3ecc3161badc6476`.
- **Scope:** operator preview, run, per-job history/detail and recovery for Subscription billing and fixed-asset depreciation jobs.

## 1. Integrated boundary and availability

`SubscriptionBillingJobService` is integrated in Workflow. Its public contract is
`previewBatch`, `executeBatch(requestKey, items)`, `billingJob(jobId)` and
`recoverBillingJob(jobId)`. `SubscriptionBillingJob` returns the persisted job,
items and append-only event history. Preview is read-only; execution creates or
replays a durable job and processes its items before returning; recovery retries
unfinished items. The current service has no cross-job search/list operation.

The fixed-asset job is **not integrated**: issue #1007 / PR #1027 is open and
unmerged at `acee7615f2a504683c56a69ae7de96756735da93`. Until it is integrated,
the asset screen requires a Workflow-owned service shape equivalent to
`previewBatch`, `executeBatch(requestKey, items)`, `job(jobId)` and
`recoverJob(jobId)`, returning read-only readiness and persisted per-item,
charge, journal and history evidence. Do not treat the PR branch as an available
dependency or call `FixedAssetPostingWorkflowService.postDepreciation` directly
from a screen.

Neither family currently provides a query to enumerate old jobs. A history view
can therefore display the `history` returned for a known `jobId`, including the
job ID returned after a run. A searchable or paged cross-job history requires a
separate entity-scoped public query contract; do not read Workflow tables from a
controller or present a fabricated job list.

## 2. Proposed screen and operation contract

Use the same small interaction for each job family. Route names below are
proposals, not registered endpoints:

| Screen/action | Proposed route | Public operation and behavior |
| --- | --- | --- |
| Job entry and preview | `GET /workflow/jobs/{family}`; `POST /workflow/jobs/{family}/preview` | Select explicit source previews; call the family’s read-only `previewBatch`; show readiness and exact source facts without creating a job, invoice, journal or charge. |
| Run | `POST /workflow/jobs/{family}/run` | Submit the same normalized selection and stable entity-scoped request key to `executeBatch`; redirect to the returned job detail. The initial operation is synchronous, not a background queue. |
| Job detail/history | `GET /workflow/jobs/{family}/{jobId}` | Call the entity-scoped `billingJob` or required-shape `job`; display persisted summary, item outcomes and that job’s ordered history. |
| Recover | `POST /workflow/jobs/{family}/{jobId}/recover` | Require an explicit confirmation, call `recoverBillingJob` or required-shape `recoverJob`, then redirect to the updated detail. Posted/invoiced and no-charge items are never resubmitted. |

`family` is `subscription-billing` or `fixed-asset-depreciation`. Source
selectors may use Subscription and Assets public read APIs; the batch preview
service remains authoritative. Never accept caller-supplied amounts, journal
IDs, actor IDs or a different entity as trusted form data.

### Subscription billing data

- Preview input is a unique set of persisted `previewId`s with explicit
  `countryCode` and `taxCategoryCode`; tax inputs may be absent only for a
  zero-charge preview. Display the source amount, currency, due date, readiness
  (`READY`, `NO_CHARGE`, `ALREADY_PROCESSED`, `INPUT_CONFLICT` or
  `TAX_RULE_REQUIRED`) and any actionable detail returned by the API.
- A run returns `SubscriptionBillingJob` with `PENDING`, `RUNNING`,
  `COMPLETED`, `PARTIAL` or `FAILED` state; item results distinguish `INVOICED`,
  `NO_CHARGE` and `FAILED`. Show stored invoice IDs and the returned event
  history, not an inferred result from the preview.

### Fixed-asset depreciation data (required shape until #1007 merges)

- Preview input is a unique set of entity-owned `(assetId, previewId)` pairs.
  Show the Assets-owned approved amount, functional currency and period-end
  date, with `READY`, `NOT_APPROVED`, `ZERO_CHARGE` or `NOT_FOUND` readiness.
- The persisted job must expose overall and per-item state, attempts, failure
  detail, timestamps and ordered history. Posted items must retain the exact
  Workflow charge ID, amount/currency/date, Accounting journal ID/reference,
  source reference and Assets evidence ID. A run or recovery must not let the
  screen recreate or edit those financial results.

For both families, keep the exact returned job as the source of truth. A
`PARTIAL` or `FAILED` job is not a successful full batch; show each item’s
persisted outcome and expose recovery only while unfinished work remains.

## 3. Identity, permissions, replay and errors

- All four operations require `Actor.Role.ADMIN` in the integrated Subscription
  service; the asset required shape is also administrator-only, including job
  reads. Do not grant `VIEWER` access to preview, job history or recovery just
  because a call is read-only.
- Derive `Actor` and the selected `entityId` from the existing local session.
  Revalidate entity access through the public service on every request. If the
  selected entity changes after preview, require a fresh preview rather than
  silently executing it in another entity. Preserve the existing CSRF-protected
  POST and POST/redirect/GET conventions.
- Bind a server-generated stable request key to one run intent and preserve it
  with the normalized preview selection across a transport retry. An exact
  same-entity key/payload retry returns the saved job; changed inputs with that
  key are a conflict, not a new job. Generate a new key only for a genuinely
  new run intent. Recovery addresses the saved `jobId`, not a new run key.
- Screen-level error vocabulary: invalid/duplicate/oversized selections and
  changed-key payloads are **input/conflict** errors; missing or foreign jobs
  are **not found**; `SecurityException` is **access denied**; an expected
  `IllegalStateException` or unavailable owner operation is a **state/service**
  error. Persisted item failures appear as `PARTIAL`/`FAILED` plus the bounded
  item detail. Render messages as escaped text; do not expose stack traces or
  turn an item failure into a false success banner.
- Preview readiness is not a posting result. `NO_CHARGE` is a completed
  Subscription outcome; `ZERO_CHARGE` is not a successful depreciation post.
  Show existing, failed and recoverable states distinctly and retain the job’s
  event order and timestamps.

## 4. Web placement and implementation ownership

**Recommended placement:** put feature-specific controllers and templates in
`erp-workflow`, under its `web` package and `templates/workflow/jobs/...`.
Workflow owns the integrated Subscription batch service and is the proposed
owner of the asset batch service after #1007 integrates. It can call only the
public Subscription, Assets, Platform and Accounting contracts. Keeping the
screens beside that orchestration avoids a reverse `subscriptions`/`assets` →
`workflow` dependency and avoids moving business behavior into the composition
root.

`erp-workflow` currently has no web package, web/Thymeleaf dependencies or
Spring MVC JPMS requirements. A later screen implementation must add only the
needed direct MVC/view dependencies, matching `spring.web`/`spring.webmvc`
module requirements, and a narrow `opens org.kitchensink.erp.workflow.web` for
Spring reflection. Register the web configuration through Workflow’s existing
auto-configuration; do not broaden module opens or add root component scanning
without Core review. Templates should use the existing local Thymeleaf and
Bootstrap resources.

Alternative: place the controllers in `erp-app` only if Core explicitly accepts
composition-root ownership; that avoids new Workflow web edges but couples
Workflow-specific forms to Core-owned files. Do not place these screens in
`erp-subscriptions` or `erp-assets`, whose modules must not depend back on
Workflow. The UI role owns shared presentation resources, not these
Workflow-owned commands. **Integration should implement the feature-specific
controllers/templates; UI should review accessibility, shared fragments and
visual consistency.**

## 5. Open decisions and review handoff

- Core must confirm Workflow web placement, the exact Spring/JPMS dependency
  and `opens` set, and auto-configuration discovery before implementation.
- UI reviews the screen flow, error wording and shared components. Integration
  owns the Workflow feature screens if the recommended placement is accepted.
- Planning must publish exact-blob UI and Core reviews after this proposal
  merges. No API, route, screen, permission expansion or behavior becomes
  `AVAILABLE` by accepting this document.
- Cross-job history search remains out of scope until both job families have an
  accepted, entity-scoped and bounded query contract. The accepted report page
  for one known job is still available through its job lookup API.

This documentation-only proposal creates no migration or runtime change. Any
future persisted job state remains owned by Workflow and must follow its
coordinated migration sequence; PR #1027’s `V23008` is not integrated yet.