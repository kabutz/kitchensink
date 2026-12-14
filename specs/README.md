<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Copilot implementation prompt pack

An independent AI-generated educational ERP baseline for an advanced Java design patterns course. These are specifications for an implementation agent, not application source. No ERP has been built or tested by this pack. The objective is to produce a large, working, imperfect-but-correct application with a strong behavioral safety net for subsequent AI-assisted refactoring.

## How to use
1. Create an empty Git repository, put this folder into the repository as `specs/`, and open it in Copilot agent mode. Start with `00-architecture.md` verbatim. Ask Copilot to implement, not summarize. Keep the master specification available in every session.
2. Check that the walking skeleton runs on the actual JPMS module path and that `./mvnw clean verify` passes. Do not start feature expansion if this is not true.
3. Feed numbered prompts 01–25 in order. They are separate implementation backlogs, not necessarily single-agent-session tasks. Use prompt 28 as often as needed until each module is genuinely complete. Review the status doc and test results between prompts. Keep Git checkpoints after green builds.
4. Execute 26–27 for cross-module acceptance and freeze. Prompt 29 is optional and belongs only to post-baseline instructor/student refactoring sessions. Never run it during generation.
5. Students get a known-good source baseline and local distribution with synthetic data. Each refactoring exercise begins on an independent branch. The tests are the safety net, not a guarantee that every conceivable regression is covered.

## Prompt index
- [00-architecture.md](00-architecture.md)
- [01-platform.md](01-platform.md)
- [02-crm.md](02-crm.md)
- [03-catalog.md](03-catalog.md)
- [04-pricing.md](04-pricing.md)
- [05-accounting.md](05-accounting.md)
- [06-inventory.md](06-inventory.md)
- [07-procurement.md](07-procurement.md)
- [08-quotations.md](08-quotations.md)
- [09-sales.md](09-sales.md)
- [10-fulfillment.md](10-fulfillment.md)
- [11-receivables.md](11-receivables.md)
- [12-payables.md](12-payables.md)
- [13-treasury.md](13-treasury.md)
- [14-manufacturing.md](14-manufacturing.md)
- [15-quality.md](15-quality.md)
- [16-service.md](16-service.md)
- [17-projects.md](17-projects.md)
- [18-workforce.md](18-workforce.md)
- [19-assets.md](19-assets.md)
- [20-subscriptions.md](20-subscriptions.md)
- [21-storefront.md](21-storefront.md)
- [22-risk.md](22-risk.md)
- [23-workflow.md](23-workflow.md)
- [24-reporting.md](24-reporting.md)
- [25-demo-data.md](25-demo-data.md)
- [26-end-to-end.md](26-end-to-end.md)
- [27-documentation-and-freeze.md](27-documentation-and-freeze.md)
- [28-continuation.md](28-continuation.md)
- [29-instructor-refactoring-session.md](29-instructor-refactoring-session.md)

## Decisions and limitations
The company, JDBC/Flyway, local persona selector, module graph, fictional dataset and numerical quality targets are proposed defaults, not user-imposed specifics. Java 25, Spring Boot, Thymeleaf, Bootstrap, Maven, JPMS, H2 and educational purpose are core requirements. The scope is ambitious; several Copilot runs per module are expected. The requested source size is a target rather than a guarantee. A module-path Spring Boot stack requires empirical compatibility verification before expansion; no implementation/build has been performed here. The specification uses a single legal-entity-aware database with cross-module local transactions rather than microservices. Financial and payroll policies are simulations, not compliant production accounting. The project is licensed under AGPL-3.0-or-later; third-party notices must be reviewed before distributing.
