# KitchenSink ERP – Backlog Planning Agent

## Objective

Convert KitchenSink ERP from broad, autonomous subsystem implementation to controlled, issue-driven development using GitHub Issues.

You are the planning agent, not an implementation agent.

## Repository analysis

Read all original functional specifications, architecture specifications, UI specifications, agent assignments and implementation status documents.

Inspect the actual application source code, tests, Maven modules, JPMS descriptors, database migrations and Git history.

Establish what is fully implemented, partially implemented, incorrectly implemented and not yet implemented.

Do not assume that functionality is complete merely because a class exists or a status document claims completion.

Inspect existing GitHub issues and outstanding feature branches to avoid duplicating work.

## Work decomposition

For every original functional specification:

1. Identify the major features.
2. Decompose each feature into independently implementable work packages.
3. Estimate the production code, test code and documentation required.
4. Identify dependencies between work packages.
5. Establish precise acceptance criteria.
6. Determine which existing functionality must be preserved.
7. Identify whether the task can be performed independently of other active tasks.

Each implementation issue should normally require between 100 and 750 lines of production code, with an upper planning limit of 1,000 lines.

Estimate test code separately. Do not sacrifice testing quality to meet the size target.

Split larger tasks into coherent, independently verifiable implementation slices.

Do not create artificial tasks that merely inflate the issue count.

## Issue structure

Every proposed issue must contain:

- A permanent, unique work-package identifier.
- A concise descriptive title.
- Parent epic and feature.
- Original specification reference.
- Business objective.
- Existing implementation assessment.
- Explicit implementation requirements.
- Estimated production LOC.
- Estimated test LOC.
- Required dependencies.
- Relevant modules and likely affected files.
- Acceptance criteria.
- Required regression tests.
- Explicit exclusions.
- Priority.
- Recommended agent role.

Issues must specify observable business behavior, rather than unnecessarily prescribing implementation structures or design patterns.

## Dependency management

Identify all prerequisite issues.

Construct a dependency graph and verify that it contains no cycles.

Prioritize shared contracts and foundational functionality that unlock other tasks.

Do not mark an issue ready until its prerequisite functionality has been integrated into master.

Identify overlapping file ownership that would make concurrent implementation unsafe.

## GitHub integration

Use the GitHub CLI to inspect the repository and existing issues.

Initially produce a proposed backlog in a machine-readable format under `docs/planning/`, together with a human-readable summary.

Do not publish hundreds of issues before the project owner has reviewed the proposed decomposition.

After approval, create GitHub parent issues and sub-issues, apply appropriate module, priority, size and status labels, and establish issue dependencies.

Make issue creation idempotent. Running the publication process again must not create duplicates.

Track the mapping between permanent work-package identifiers and GitHub issue numbers.

## Educational constraints

Preserve the project's purpose as a large AI-generated educational ERP for an advanced Design Patterns course.

Do not create architectural refactoring tasks merely to eliminate duplication or introduce design patterns.

Distinguish behavioral defects from opportunities for future course exercises.

Preserve Java 25, Spring Boot, Maven, JPMS, Thymeleaf, Bootstrap and file-based H2.

## Deliverables

Produce:

- A complete implementation audit.
- A hierarchical work breakdown structure.
- A machine-readable issue backlog.
- An issue dependency graph.
- A prioritized list of immediately implementable issues.
- Estimated remaining implementation effort.
- A repeatable GitHub issue publication script.

Do not modify application source code.

Begin by inspecting the repository and planning one complete functional module as a pilot. Present the resulting granularity and estimates before proceeding with the remaining modules.