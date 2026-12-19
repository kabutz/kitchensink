<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Owner requirements

AI-generated educational project. Not production software.

New overall requirements, added after the original numbered specifications. The [Architect](../agents/00-architect.md) writes them with the project owner.

- A requirement on `master` is accepted: the owner approved it by merging its PR. One that exists only on a branch or in an open PR is a proposal, and must not be planned or built.
- An accepted requirement says what is wanted. It does not authorize implementation, which still needs an issue claimed through the dispatcher.
- Files are named `REQ-nnnn-<short-slug>.md`. Take the next number after checking both `master` and open PRs, and never reuse one.
- Where a requirement changes a numbered specification, the same PR amends that specification. If the two still disagree, report it to the owner instead of choosing one.
- Keep withdrawn or replaced requirements, with a note at the top saying why and what replaces them.

## Index

- [REQ-0001](REQ-0001-visual-design.md): Make the whole application look like the approved mockups
- [REQ-0002](REQ-0002-realistic-demo-data.md): Realistic demo data for three working companies

List each requirement here by number and title. Its handoff issue is opened after the merge; find it on GitHub by searching for `[REQ-nnnn]`.

## Template

Copy [TEMPLATE.md](TEMPLATE.md) to start a new requirement.
