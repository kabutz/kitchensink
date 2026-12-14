<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Repository-wide AGPL Licensing Migration

## 1. Objective

License the entire KitchenSink ERP project under the GNU Affero General Public License, version 3 or, at the recipient's option, any later version published by the Free Software Foundation.

The canonical SPDX license identifier is:

`AGPL-3.0-or-later`

KitchenSink ERP is an open-source, AI-generated educational application developed under the direction of Dr. Heinz M. Kabutz.

The project is intended to benefit the Java community, particularly in the areas of:

- Design patterns.
- Software architecture.
- Refactoring.
- Concurrency.
- Software testing.
- AI-assisted software development.
- Enterprise application development.

Users must be free to study, execute, modify, distribute and use the application, including for commercial purposes and third-party training courses, subject to the terms of the AGPL.

Contributions back to the original project are strongly encouraged but are not an additional licensing condition.

## 2. Responsible agent and authorization

This task is assigned to the Core and Commercial agent.

Role specification:

`specs/agents/01-core-commercial.md`

Dedicated worktree:

`kitchensink-core`

Preferred implementation model: Copilot Max.

This is an explicitly authorized repository-wide maintenance task.

The Core agent is temporarily authorized to modify licensing declarations, headers, notices and licensing-related metadata in every KitchenSink module, including modules normally owned by other agents.

This exception does not authorize changes to business functionality owned by other agents.

The normal 1,000-production-LOC planning ceiling does not apply to mechanical licensing changes.

Coordinate the maintenance issue with the planning agent and obtain the assignment through the established issue-driven workflow.

Before starting, verify that other implementation agents have reached safe development checkpoints and that their existing work has been preserved.

Do not modify other agents' worktrees.

## 3. Scope

Apply the license throughout the repository to all project-owned material that may lawfully be licensed under these terms, including:

- Java production source code.
- Java test source code.
- All Maven modules.
- Module descriptors.
- Package documentation.
- All SQL scripts.
- All existing and future Flyway migrations.
- Thymeleaf templates.
- HTML.
- CSS.
- JavaScript.
- Project-owned SVG images and icons.
- Shell scripts.
- Python scripts.
- Other development and administrative scripts.
- Application configuration.
- Maven configuration.
- GitHub Actions workflows.
- Functional specifications.
- Architectural specifications.
- Agent specifications.
- AI development instructions.
- Technical documentation.
- User documentation.
- Fictional demonstration data.
- Integration and acceptance tests.
- Build and distribution tooling.
- Future project contributions.

Third-party material must retain its original licensing and attribution.

Separately developed proprietary course materials are outside the scope of this licensing migration.

If proprietary instructor notes, exercise solutions, course slides or other separately licensed teaching materials are discovered, identify them for the project owner's decision.

Do not accidentally license private course materials under the AGPL.

## 4. Initial repository audit

Before modifying files, inspect the entire tracked repository.

Identify:

- Existing LICENSE, COPYING and NOTICE files.
- Existing copyright statements.
- Existing SPDX license identifiers.
- Maven license declarations.
- Third-party libraries and dependencies.
- Vendored JavaScript and CSS.
- Fonts, icons and images.
- Maven Wrapper files.
- Generated source code.
- AI-generated provenance statements.
- Existing Flyway migrations.
- Material with uncertain ownership or licensing.
- Previously distributed versions and known historical licensing declarations.

Use Git-tracked files as the authoritative starting inventory.

Inspect outstanding pull requests for licensing-related conflicts and inform the planning agent of any necessary follow-up work.

Do not assume that every file in the repository can be relicensed.

If existing contributions or third-party components cannot lawfully be relicensed, preserve their original terms and report the issue.

Previously granted license rights must not be represented as revoked.

## 5. Root license file

Create a root-level file named:

`LICENSE`

Obtain the complete official GNU Affero General Public License version 3 from the Free Software Foundation:

https://www.gnu.org/licenses/agpl-3.0.txt

Verify that the downloaded document is the authentic, complete license text.

Preserve it verbatim.

Do not:

- Rewrite or summarize the license.
- Add project-specific restrictions to the license text.
- Modify its legal provisions.
- Substitute a shortened license.
- Create a custom AGPL variant.

The `or-later` licensing election must be expressed in the project's licensing notices and SPDX identifiers, not by modifying the official license text.

Remove obsolete project-wide license declarations only after establishing that they have been superseded legitimately.

Retain all required third-party license files.

## 6. Source file license headers

Add the following SPDX identifier to every applicable project-owned source file:

`SPDX-License-Identifier: AGPL-3.0-or-later`

Use the shortest appropriate comment syntax for each file format.

Do not add unnecessarily lengthy legal boilerplate to every source file.

### 6.1 Java

```java
// SPDX-License-Identifier: AGPL-3.0-or-later
```

Apply this to:

- Classes.
- Interfaces.
- Records.
- Enumerations.
- Annotations.
- Production code.
- Test code.
- package-info.java.
- module-info.java.

Preserve existing valid copyright and AI provenance notices.

### 6.2 XML, HTML and SVG

```xml
<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
```

Preserve XML declarations, document types, namespaces and existing template behavior.

Where an XML declaration exists, insert the license comment after it.

Do not introduce visible output into Thymeleaf-rendered pages unnecessarily.

### 6.3 CSS and JavaScript

```css
/* SPDX-License-Identifier: AGPL-3.0-or-later */
```

Apply only to project-owned resources.

Do not replace licensing headers in bundled third-party libraries.

### 6.4 Shell, Python, YAML and properties files

```bash
# SPDX-License-Identifier: AGPL-3.0-or-later
```

Preserve executable shebangs as the first line.

Preserve required encoding declarations.

Preserve executable permissions.

### 6.5 SQL

```sql
-- SPDX-License-Identifier: AGPL-3.0-or-later
```

Apply this to all project-owned SQL files, including all existing Flyway migrations.

The special migration policy in Section 7 applies.

### 6.6 Markdown

For project-owned Markdown documents, use an unobtrusive HTML comment:

```html
<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
```

Preserve any required front matter and document rendering behavior.

Do not modify the official license text to add a header.

### 6.7 Other file formats

For files that cannot safely contain comments, use external licensing metadata, preferably following REUSE conventions.

Examples include:

- JSON.
- CSV.
- Binary images.
- Binary resources.
- Certain generated artifacts.

Use `.license` sidecar files or `REUSE.toml` declarations where appropriate.

Do not introduce invalid comments into structured data formats.

Prefer direct source headers wherever the format supports them safely.

## 7. Mandatory licensing of all Flyway migrations

### 7.1 Explicit exception to migration immutability

KitchenSink ERP is currently a pre-release educational application.

Its databases contain fictional, reproducible demonstration data. There are no production databases whose backward compatibility must be maintained as part of this licensing migration.

The project owner explicitly authorizes adding SPDX license headers to previously applied Flyway migrations.

This authorization supersedes all previous instructions prohibiting modifications to existing migrations for this specific licensing task.

Apply the following header to every project-owned Flyway SQL migration:

```sql
-- SPDX-License-Identifier: AGPL-3.0-or-later
```

This includes:

- Versioned migrations.
- Repeatable migrations.
- Schema creation scripts.
- Schema evolution scripts.
- Demonstration data migrations.
- Reference data migrations.
- Test database migrations.

Do not create external licensing metadata merely to avoid changing an existing migration.

### 7.2 Preservation of SQL

This exception authorizes licensing changes only.

You must not:

- Change executable SQL.
- Change database schemas.
- Change table definitions.
- Change constraints.
- Change indexes.
- Change data values.
- Change migration filenames.
- Renumber migrations.
- Change migration ordering.
- Consolidate existing migrations.
- Remove existing migrations.
- Perform opportunistic SQL refactoring.

Preserve original encoding, byte-order marks and line endings.

Implement a programmatic verification that removing the newly inserted license header from each affected migration reproduces the original file byte for byte.

If an existing license declaration requires legitimate replacement, verify that reversing the licensing-only change reproduces the original file.

Record the number of migrations checked and the actual verification results.

### 7.3 Flyway checksum consequences

Adding license comments can change Flyway migration checksums.

Existing development databases may consequently fail migration validation, and repeatable migrations may become eligible for reexecution.

This is an accepted consequence of the licensing migration.

Backward compatibility with development databases created before this migration is not an acceptance requirement.

Document this clearly in the release and developer documentation.

### 7.4 Development database handling

The preferred recovery procedure is to recreate disposable development databases from the newly licensed migrations.

However:

- Never automatically delete an existing database.
- Never delete another agent's database.
- Never assume that all local data can safely be discarded.
- Never disable Flyway checksum validation.
- Never introduce automatic Flyway repair during application startup.
- Never manipulate the Flyway schema history table directly to conceal checksum mismatches.
- Never enable destructive migration settings merely to simplify this transition.

Provide documented instructions for recreating a development database using the repository's actual configuration.

If an owner wishes to retain a particular development database, document an explicitly authorized Flyway repair procedure after verifying that all affected migrations differ only in licensing comments.

Database repair must remain an intentional administrative operation.

### 7.5 Migration verification

Verify the entire migration sequence against a fresh, disposable H2 database.

Verify:

- Successful migration discovery.
- Successful schema creation.
- Successful execution of all migrations.
- Successful demonstration data initialization.
- Successful Flyway validation.
- Successful application startup.
- Successful application restart against the newly created database.
- Successful persistence and retrieval of representative business data.

Do not require an upgrade from a database created before this licensing migration.

Subsequent upgrades from the newly licensed baseline must continue to follow normal migration compatibility requirements.

### 7.6 Reinstatement of migration immutability

After this licensing migration is integrated, the normal rule of immutable applied versioned migrations is reinstated.

All newly created SQL migrations must contain the SPDX header from their initial creation.

Future schema changes must use appropriate new migrations.

This is a one-time exception, not a general relaxation of database migration discipline.

## 8. Copyright and AI-generated provenance

KitchenSink ERP is intentionally an AI-generated educational application.

Preserve existing accurate provenance statements.

Where appropriate, use a project-level provenance notice such as:

"KitchenSink ERP is an AI-generated educational software project developed under the direction of Dr. Heinz M. Kabutz."

Do not:

- Attribute AI-generated source code to Heinz as its human author.
- Invent contributors.
- Invent copyright holders.
- Invent copyright dates.
- Remove valid existing copyright notices.
- Claim copyright ownership over third-party material.
- Assert that every AI-generated file necessarily qualifies for copyright protection.
- Replace accurate provenance statements with misleading authorship claims.

Apply the AGPL license to material to the extent that the project has the legal rights to license it.

Preserve existing accurate provenance headers alongside the SPDX identifier.

Report uncertain copyright and ownership questions for owner review rather than fabricating answers.

## 9. Maven licensing metadata

Update the parent Maven POM to declare the project license.

Use the following metadata:

```xml
<licenses>
    <license>
        <name>GNU Affero General Public License v3.0 or later</name>
        <url>https://www.gnu.org/licenses/agpl-3.0.html</url>
        <distribution>repo</distribution>
    </license>
</licenses>
```

Ensure all project-owned Maven modules inherit the correct licensing metadata.

Avoid unnecessary duplication in child POMs.

Inspect:

- Parent POM.
- Child POMs.
- Effective POMs.
- Generated artifact metadata.
- Distribution configuration.

Remove contradictory project-owned license declarations where legitimately superseded.

Do not change third-party dependency licensing metadata.

Do not change Maven dependency versions merely as part of this licensing migration.

Preserve the Maven reactor and JPMS module architecture.

## 10. README.md

Add or update the licensing section of the root README.md.

Use substantially the following wording:

### License

KitchenSink ERP is licensed under the GNU Affero General Public License, version 3 or, at your option, any later version.

SPDX identifier: `AGPL-3.0-or-later`

KitchenSink ERP is an AI-generated educational application intended for learning, experimentation, software architecture, design patterns and refactoring.

You are welcome to use KitchenSink ERP in your own courses, workshops, research and software projects, subject to the terms of the AGPL.

The software is provided without warranty. It has not been validated or certified for production use.

If you improve the application, fix defects or develop new functionality, we encourage you to contribute your improvements back to the original project.

See LICENSE for the complete license terms.

Project repository:

https://github.com/kabutz/kitchensink

### Restrictions on wording

Do not describe any of the following as prohibited:

- Production use.
- Commercial use.
- Third-party training.
- Commercial training courses.
- Modification.
- Redistribution.

The AGPL permits these activities subject to its conditions.

A warning that the application is unsuitable for production is appropriate. A prohibition on production use is not.

Do not claim that every private modification must be published.

Do not claim that the AGPL requires contributors to submit pull requests to the original repository.

Clearly distinguish licensing permissions from recommendations concerning appropriate use.

## 11. Third-party dependencies and assets

Audit all direct and transitive Maven dependencies and all bundled third-party resources.

Pay particular attention to:

- Spring Boot.
- Spring Framework.
- H2.
- Flyway.
- Thymeleaf.
- Bootstrap.
- JavaScript libraries.
- Icons.
- Fonts.
- JUnit.
- JaCoCo.
- Maven Wrapper.
- Other build tools.
- Distributed runtime components.

Determine the actual licenses of the versions used by the repository.

Distinguish between:

- Runtime dependencies.
- Test-only dependencies.
- Build-time dependencies.
- Optional dependencies.
- Bundled dependencies.
- Separately distributed components.
- Vendored source files.

Do not assume license compatibility solely because a dependency is open source.

Consider the actual manner in which each component is used, combined and distributed.

Preserve all applicable copyright notices, attribution requirements and license texts.

Create or update:

`THIRD-PARTY-NOTICES.md`

For each relevant component, record:

- Component name.
- Version.
- License.
- SPDX identifier or license expression.
- Original project URL.
- Required attribution.
- Dependency scope.
- Whether it is distributed with KitchenSink.
- Compatibility assessment.
- Supporting licensing evidence.
- Outstanding licensing questions.

Generate the dependency inventory from the actual Maven configuration rather than maintaining an invented or incomplete dependency list.

Flag incompatible, unknown or ambiguous licensing for owner review.

Do not silently remove or replace dependencies to resolve licensing questions.

Do not claim that legal compatibility has been conclusively established solely from an automated dependency report.

## 12. AI provenance and project notices

Create or update:

`NOTICE.md`

Document:

- The educational purpose of KitchenSink ERP.
- Its AI-generated nature.
- The direction and supervision of Dr. Heinz M. Kabutz.
- The project's licensing choice.
- References to third-party notices.
- The absence of production suitability guarantees.
- The distinction between the software project and separately licensed course materials.

Do not introduce additional restrictions beyond those permitted by the AGPL.

## 13. Contribution policy

Create or update:

`CONTRIBUTING.md`

Explain that contributions are welcome and encouraged.

Contributors should:

- Report defects through GitHub Issues.
- Follow the issue-driven development workflow.
- Respect AGENTS.md and applicable agent specifications.
- Include appropriate tests and documentation.
- Preserve existing license and provenance notices.
- License their contributions under `AGPL-3.0-or-later`.
- Confirm that they have the right to submit their contributions under these terms.
- Identify externally sourced material and its license.
- Avoid introducing incompatible third-party material.

Encourage contributors to submit improvements upstream.

Explain that publishing improvements in the original repository helps other developers, educators and students.

Do not introduce:

- Mandatory upstream contribution requirements.
- Copyright assignment.
- Mandatory Contributor License Agreements.
- Additional restrictions on legitimate AGPL use.

These would require separate owner approval.

## 14. Application license and source availability

Provide a visible, unobtrusive license and source-code reference in the application's shared footer or About page.

Display:

- KitchenSink ERP.
- AI-generated educational software.
- GNU AGPL v3 or later.
- License link.
- Source code link.

Preserve the existing UI design system.

Provide access to the complete license text from the running application.

Provide a configurable corresponding-source URL so modified deployments can identify and provide the source corresponding to their deployed version.

Use the original KitchenSink repository as the upstream project reference:

https://github.com/kabutz/kitchensink

Distinguish the upstream project link from the corresponding-source link where they differ.

The corresponding-source link must not misleadingly point to an upstream revision when a different modified version is deployed.

Where practical, identify the application version and source revision in the generated distribution.

Document the obligations under AGPL Section 13 for modified versions supporting remote network interaction.

Explain that the applicable source must be offered to remote users under the conditions of the AGPL.

Where source-code archives are distributed, include the source code, build scripts and other material required to constitute Corresponding Source.

Preserve applicable interactive legal notices.

Do not introduce unrelated visual changes or domain refactoring.

Coordinate shared presentation changes with the UI agent.

## 15. Distribution artifacts

Ensure the generated KitchenSink distribution contains:

- LICENSE.
- NOTICE.md.
- THIRD-PARTY-NOTICES.md.
- Applicable third-party license texts.
- Appropriate licensing documentation.
- Instructions for obtaining the corresponding source.

Where applicable, include the project license and notices in JAR metadata and distribution archives.

Verify the contents of actual generated artifacts rather than merely inspecting Maven configuration.

Ensure that source-distribution procedures include the necessary build and installation material.

Do not include:

- Credentials.
- Secrets.
- Local database files.
- Private instructor notes.
- Local IDE configuration.
- Unrelated private material.

Preserve the existing named-module application distribution and startup mechanism.

## 16. Automated license verification

Create an idempotent verification script:

`scripts/check-licenses.sh`

The script must:

- Inspect Git-tracked project files.
- Include newly staged files.
- Inspect relevant new source files during local verification.
- Verify that applicable project-owned files have the correct SPDX identifier or external licensing metadata.
- Verify SPDX headers in all project-owned SQL migrations.
- Detect contradictory project-wide license declarations.
- Detect duplicate or malformed licensing identifiers.
- Recognize documented third-party licensing exceptions.
- Recognize file formats that cannot safely contain comments.
- Verify the presence of required licensing documents.
- Produce a clear summary.
- Produce actionable failure messages identifying affected files.
- Return a nonzero exit status when verification fails.

Maintain documented exceptions rather than silently ignoring unlicensed files.

Do not exempt Flyway migrations from direct licensing headers.

Do not add blanket exceptions for entire application modules.

Prefer established standards such as SPDX and REUSE over inventing a proprietary licensing metadata format.

The script must work on macOS and Linux using the project's documented prerequisites.

Do not introduce a paid service or mandatory external network dependency into ordinary local builds.

Include automated tests or reproducible test cases for the verification script, covering:

- Correctly licensed files.
- Missing headers.
- Incorrect identifiers.
- Duplicate identifiers.
- Third-party exceptions.
- SQL migrations.
- XML declarations.
- Executable shebangs.
- Files requiring external metadata.

Integrate license verification into the existing GitHub Actions build workflow, if present.

Do not create a mechanism that automatically rewrites source files during normal verification.

Verification should detect problems, not silently modify the working tree.

## 17. Agent development policy

Update the following files where applicable:

- AGENTS.md.
- `.github/copilot-instructions.md`.
- `.junie/AGENTS.md`.
- `specs/agents/00-shared-contract.md`.
- `specs/agents/01-core-commercial.md`.
- `specs/agents/02-ui.md`.
- `specs/agents/03-junie-qa.md`.
- `specs/agents/04-finance.md`.
- `specs/agents/05-logistics.md`.
- `specs/agents/06-manufacturing.md`.
- `specs/agents/07-operations.md`.
- `specs/agents/08-integration.md`.
- The planning agent specification.
- Any additional repository-specific AI instruction files.

Require future agents to:

1. License new project-owned source files under `AGPL-3.0-or-later`.
2. Include the appropriate SPDX identifier from initial file creation.
3. Preserve existing licensing and AI provenance notices.
4. Preserve third-party licensing.
5. Avoid introducing incompatibly licensed material.
6. Include licensing headers in every new SQL migration.
7. Preserve applied versioned migrations after the licensing baseline has been established.
8. Run `scripts/check-licenses.sh` before submitting pull requests.
9. Report unresolved licensing questions.

Remove previous instructions that contradict the new licensing policy.

Preserve all existing architectural, technical, testing and educational requirements.

Preserve the automatic issue assignment workflow and the use of:

`scripts/assign-issue.sh`

Agents must continue to work in their dedicated worktrees and individual issue branches.

The project owner retains final merge authority.

## 18. Safety and change isolation

This is a repository-wide licensing migration, not an application refactoring exercise.

Do not:

- Change business logic.
- Change public APIs unnecessarily.
- Modify database schemas.
- Change executable migration SQL.
- Change test expectations.
- Reformat unrelated source code.
- Introduce design patterns.
- Perform opportunistic cleanup.
- Change dependency versions.
- Rewrite Git history.
- Force-push.
- Commit directly to master.

Preserve file encodings, line endings, executable permissions and existing documentation.

Use deterministic, idempotent bulk-editing tools rather than manually editing thousands of files.

Avoid repeated or duplicated licensing headers.

Review the complete Git diff.

For mechanical changes, verify programmatically wherever practical that removing the licensing changes reconstructs the original content.

Keep mechanical licensing changes separate from functional source-availability changes.

Ensure that no unrelated changes enter the licensing migration.

## 19. GitHub issue and integration strategy

Create or identify the corresponding GitHub maintenance issue.

Recommended title:

"Apply AGPL-3.0-or-later licensing across KitchenSink ERP"

Recommended labels:

- `agent:core`
- `type:maintenance`
- `priority:p0`

Use the repository's existing label conventions where they differ.

The planning agent must recognize this as an authorized exception to the usual issue-size ceiling.

Use a dedicated issue branch created from the latest verified `origin/master`.

Separate the work into independently reviewable commits or dependent issues.

Recommended commit structure:

1. Add official AGPL license and project licensing metadata.
2. Apply SPDX headers throughout project-owned source and documentation, including all Flyway migrations.
3. Add third-party license inventory and notices.
4. Update Maven and distribution licensing metadata.
5. Add application license and corresponding-source information.
6. Add automated license verification and CI integration.
7. Update agent specifications and contribution policies.
8. Document the development database transition and verification results.

The application source-availability functionality may be delivered through a separate dependent issue if this provides cleaner ownership or review boundaries.

Before publication:

- Verify that the issue branch contains only authorized changes.
- Execute all applicable verification.
- Commit the completed changes.
- Push the assigned issue branch.
- Submit a pull request targeting master.
- Link the pull request to the corresponding GitHub issue.
- Mark the issue as ready for review.

Do not merge the pull request.

The project owner retains final approval and merge authority.

Do not resume unrelated automatic issue assignment during the coordinated licensing migration until the owner releases the maintenance hold.

## 20. Verification and acceptance criteria

The licensing migration is complete only when:

1. The root LICENSE contains the complete, unmodified AGPL v3 license.
2. The project clearly elects `AGPL-3.0-or-later`.
3. All applicable project-owned files are covered by appropriate licensing declarations.
4. All project-owned Flyway SQL migrations contain direct SPDX headers.
5. All existing migration SQL is preserved exactly apart from authorized licensing changes.
6. Migration filenames, versions and ordering remain unchanged.
7. Migration preservation has been verified programmatically.
8. Existing third-party licenses and notices are preserved.
9. The dependency licensing audit has been completed.
10. Unresolved licensing and ownership questions are explicitly documented.
11. Maven metadata consistently declares the intended project license.
12. The README accurately explains the licensing terms.
13. Contribution guidelines encourage upstream contributions without introducing additional restrictions.
14. The running application provides appropriate license and source information.
15. Distribution artifacts contain the necessary licensing materials.
16. The automated license verification script passes.
17. Every applicable agent specification reflects the new licensing policy.
18. The complete Flyway migration sequence succeeds against a fresh H2 database.
19. Flyway validation succeeds against the newly created database.
20. Application startup and restart succeed.
21. Existing application functionality remains intact.
22. All applicable existing tests pass.
23. The complete Maven verification build passes.
24. The Git diff contains no unintended changes.

Execute:

```bash
./scripts/check-licenses.sh
./mvnw clean verify
git diff --check
```

Also verify:

- Generated JAR metadata.
- Generated distribution archives.
- Named-module application startup.
- License and source links.
- Fresh database initialization.
- Application restart.
- Migration content preservation.
- License checker failure cases.

Backward compatibility with development databases created before this licensing migration is explicitly excluded from the acceptance criteria.

Do not weaken other verification requirements.

Report actual results. Do not invent test counts, coverage figures or compatibility findings.

## 21. Independent review

Request independent verification by the Junie QA and Integration agents.

### Junie QA

Verify:

- No unintended behavioral changes.
- All project-owned source files are appropriately licensed.
- Existing Flyway executable SQL remains unchanged.
- The license checker correctly detects violations.
- Existing regression tests remain valid.
- No tests have been disabled or weakened.

### Integration

Verify:

- Maven reactor consistency.
- JPMS runtime compatibility.
- Third-party licensing inventory.
- Distribution contents.
- Fresh H2 initialization.
- Application startup and restart.
- License and corresponding-source availability.
- Integration compatibility with current master.

Neither reviewing agent may merge the pull request.

## 22. Post-integration transition

After the project owner merges the licensing migration:

- Establish the merged revision as the new licensing baseline.
- Update the planning branch with master at a safe checkpoint.
- Ensure all implementation agents read the updated instructions.
- Ensure newly assigned issue branches originate from the licensed baseline.
- Identify existing outstanding pull requests requiring licensing updates.
- Update outstanding branches at safe checkpoints through their responsible agents.
- Reexecute appropriate tests after synchronization.
- Document development database recreation requirements.
- Obtain owner authorization before resuming the normal development schedule.

Do not rewrite existing issue branch history.

Do not discard unmerged implementation work.

The project owner decides when existing development databases may be recreated.

## 23. Final implementation report

Provide a comprehensive report containing:

- License selected.
- Total files inspected.
- Files updated, grouped by file type.
- SPDX headers added.
- Files covered by external licensing metadata.
- SQL migration files updated.
- Migration preservation verification results.
- Third-party components identified.
- Dependency compatibility findings.
- Licensing exceptions.
- Unresolved copyright or ownership questions.
- Documentation changes.
- Maven metadata changes.
- Distribution verification results.
- Fresh database verification results.
- Application startup and restart results.
- Test and build results.
- Existing pull requests requiring licensing updates.
- Recommended development database transition procedure.
- GitHub issue numbers.
- Commit SHAs.
- Pull request URLs.

Do not report legal compliance as conclusively established when questions remain unresolved.

## 24. Execution

Implement this specification in the actual KitchenSink ERP repository.

Do not merely produce a licensing proposal or recommend commands.

Perform the repository audit, apply the authorized licensing changes, implement verification tooling, execute the tests, commit the changes and submit the pull request for owner review.

The resulting repository must consistently identify KitchenSink ERP as an open-source project licensed under:

`AGPL-3.0-or-later`

Every project-owned SQL migration must contain its SPDX license header.

The resulting licensed revision establishes the new development and educational baseline.

Thereafter, all agents must preserve and enforce these licensing requirements.