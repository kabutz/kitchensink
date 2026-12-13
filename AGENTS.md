# KitchenSink ERP — Mandatory Agent Development Policy

## 1. Scope and authority

These instructions apply to all AI coding agents working on KitchenSink ERP, including Copilot, Codex, Grok and Junie.

Before beginning any work:

- Read `specs/agents/00-shared-contract.md`.
- Read the role-specific specification assigned by the project owner.
- Read the relevant original functional and architectural specifications.
- Determine your assigned role from your explicit assignment and worktree, not from the current issue branch name.

GitHub Issues are the authoritative source of implementation assignments. The original functional specifications define business requirements, not permission to implement entire subsystems autonomously.

These instructions supersede all previous instructions that conflict with this policy.

## 2. Mandatory issue-driven development

- Work on exactly one explicitly assigned leaf GitHub issue or linked pull request review at a time.
- Do not self-assign issues.
- Do not begin implementation without an explicit assignment.
- Read the complete issue, acceptance criteria, dependencies and referenced specifications before implementation.
- Verify that prerequisite functionality has been integrated into master.
- Implement only the functionality authorized by the assigned issue.
- Do not expand the scope of an issue independently.
- Report newly discovered requirements, defects, ambiguities and blockers through GitHub.
- Do not implement unsolicited changes.
- Stop after submitting your pull request, completing your assigned review or reporting a blocker.
- Do not begin another task without explicit assignment.

If no issue has been assigned, do not modify application code.

## 3. Issue size and complexity

Implementation issues should normally require between 100 and 750 lines of production code, with an upper planning limit of 1,000 lines.

Production code includes Java, SQL, HTML, CSS, JavaScript and application configuration.

- Estimate test code and documentation separately.
- Do not sacrifice readability, correctness, testing or documentation to satisfy the line-count target.
- Do not artificially inflate or compress source code.
- If the required scope exceeds the planning limit, request that the planning agent split the issue or obtain an explicit exception from the project owner.
- Report actual production and test code additions and deletions in the pull request.

## 4. Mandatory Git branch and worktree policy

Each agent operates in its own dedicated Git worktree.

Worktree directories are permanent, but implementation branches are specific to individual GitHub issues.

For each new independent implementation issue, create a branch from the latest verified `origin/master`, using the naming convention:

`issue/<number>-<short-description>`

For example:

`issue/134-stock-reservation-expiry`

Preserve existing `feature/*` branches and their committed work until the project owner has reconciled their contents with the issue backlog.

The following rules are mandatory:

- Commit changes regularly to your assigned issue branch.
- Push exclusively to the corresponding remote issue branch.
- Explicitly specify the destination branch when pushing.
- Never commit directly to master.
- Never push directly to master.
- Never merge your own branch or pull request into master.
- Never force-push.
- Never rewrite published commit history.
- Never switch to another agent's branch or modify another agent's worktree.
- Never delete branches or worktrees without explicit authorization.
- Never discard existing committed or uncommitted work without explicit authorization.
- Preserve existing commit history.
- Synchronize with master at safe development checkpoints.
- Run the appropriate tests before publishing changes.

Before switching branches, committing, merging or pushing, verify that you are operating in the correct worktree and on the correct branch.

Do not reuse an unrelated issue branch for a new assignment.

Before switching to a new issue, ensure that previous work has been safely committed and published, and that your working directory is clean.

Integration into master is exclusively the responsibility of the project owner.

## 5. Implementation requirements

Preserve all original technical requirements, including:

- Java 25.
- Spring Boot.
- Maven multi-module architecture.
- Java Platform Module System (JPMS).
- File-based H2 database.
- Existing persistence and database migration conventions.
- Thymeleaf and Bootstrap.
- Comprehensive unit, integration and regression tests.
- Javadoc and supporting documentation.
- AI-generated educational provenance.
- Existing module and file ownership boundaries.

Use the project's existing dependencies, conventions and published contracts.

Do not introduce unnecessary frameworks, dependencies or architectural abstractions.

Do not invent substitute implementations for missing upstream functionality.

If a dependency is unavailable, report the issue as blocked rather than implementing a competing solution.

## 6. Educational purpose

KitchenSink ERP is an entirely AI-generated educational application for an advanced Java Design Patterns and AI-assisted refactoring course.

It is not production software.

Implement correct, understandable and maintainable functionality, but do not prematurely apply sophisticated design patterns or eliminate natural duplication.

- Do not deliberately introduce defects.
- Do not deliberately introduce artificial code smells.
- Do not perform unrelated refactoring.
- Do not introduce Gang of Four design patterns merely because they might improve the current implementation.
- Preserve legitimate opportunities for subsequent course exercises.
- Distinguish behavioral defects from potential design improvements.
- Keep instructor-only design observations separate from student-facing materials.

The objective is a substantial, functioning and thoroughly tested application that students can subsequently improve.

## 7. Testing and verification

Every implementation issue must include appropriate behavioral regression tests.

- Test observable behavior rather than internal implementation structure.
- Preserve all existing valid tests.
- Test relevant boundary conditions and exceptional paths.
- Use deterministic test data and controlled time sources.
- Verify transaction consistency, concurrency and idempotency where relevant.
- Run targeted Maven tests and verification during development.
- Preserve all existing coverage requirements and release gates.
- Never disable, delete or weaken tests to obtain a successful build.
- Never change expected results merely to accommodate an incorrect implementation.
- Report actual test results, including failures and skipped checks.
- Distinguish pre-existing failures from failures introduced by the assigned issue.

Compilation alone does not establish that an issue has been completed.

## 8. Pull request and completion policy

Before submitting an implementation pull request:

1. Verify every acceptance criterion in the assigned GitHub issue.
2. Execute the appropriate unit and integration tests.
3. Review the complete Git diff.
4. Remove unintended or unrelated changes.
5. Record actual production and test code changes.
6. Commit all relevant implementation, tests and documentation.
7. Push the assigned issue branch.
8. Create a pull request targeting master.
9. Link the pull request to the assigned issue using the appropriate GitHub closing keyword.
10. Report acceptance evidence, test results, limitations and outstanding concerns.
11. Mark the work as ready for review.

Do not manually close an implementation issue simply because a pull request has been submitted.

The issue should normally be closed when its verified pull request is merged into master.

Never approve or merge your own pull request.

After submitting the pull request, stop and await further instructions. If review changes are requested, resume work on the same issue branch.

## 9. Independent quality assurance

Quality assurance must remain independent of application implementation.

QA agents may investigate assigned issues, review pull requests, add independent regression tests and verify defect corrections.

- Record confirmed defects with reproducible evidence.
- Reference the exact implementation commit being tested.
- Distinguish confirmed defects from suspected defects and specification ambiguities.
- Create failing regression tests where appropriate.
- Keep known-failing reproductions separate from passing regression additions.
- Do not integrate known-failing tests into master without their corresponding corrections.
- Do not silently correct business logic while acting as an independent QA agent.
- Verify reported fixes independently before declaring them resolved.
- Record potential design pattern exercises separately from behavioral defects.

## 10. Integration and master branch protection

Master represents the stable, verified application baseline.

The integration agent may review pull requests, investigate integration problems, verify compatibility and prepare explicitly assigned integration changes.

Only the project owner may approve integration into master.

Pay particular attention to:

- Maven reactor configuration.
- JPMS module boundaries.
- Spring application wiring.
- Database migration ordering and compatibility.
- Shared public APIs.
- Cross-module transactional consistency.
- Thymeleaf fragments and shared UI resources.
- Complete regression verification.

Do not merge all feature branches indiscriminately.

Do not bypass required verification or branch protection rules.

## 11. Agent coordination

GitHub Issues and pull requests are the primary communication and progress-tracking mechanisms.

Use them to record:

- Implementation progress.
- Dependency requirements.
- Blockers.
- Contract proposals.
- Scope changes.
- Test evidence.
- Review findings.
- Defect reports.
- Integration readiness.

Do not assume that another agent has access to your conversation or local uncommitted changes.

Communicate through explicit, persistent records.

The planning agent maintains the backlog, decomposes oversized issues and coordinates dependencies. Implementation agents must not independently authorize additional work.

## 12. Instruction precedence

This policy supersedes all previous instructions permitting:

- Direct development on master.
- Unrestricted autonomous subsystem implementation.
- Automatic continuation through module queues.
- Implementation without an assigned GitHub issue.
- Uncontrolled expansion of task scope.
- Indiscriminate merging of feature branches.
- Automatic approval or merging of an agent's own work.

Apply these rules consistently across:

- `AGENTS.md`
- `.github/copilot-instructions.md`
- `.junie/AGENTS.md`, if present
- Nested agent instruction files
- Role-specific specifications
- Agent startup prompts

Original business requirements, architectural constraints, testing standards and release gates remain in force.

**One issue. One branch. One pull request. One verified deliverable.**