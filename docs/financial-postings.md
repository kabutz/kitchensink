# Financial postings

AI-generated educational example. Not production software.

No financial posting, ledger, tax or inventory logic is implemented. The
required integration contract and mandatory numerical reference case are in
`specs/00-architecture.md`; they must be implemented and reconciled before
financial workflows are presented as functional.

Platform exposes `PlatformService.requireOpenFiscalPeriodForPosting`, an
administrator-only guard that must run inside the same transaction as the
posting effects. It locks the matching inclusive period until commit or
rollback and rejects missing or closed periods. Future accounting and
workflow orchestration must integrate the guard rather than rely on the
informational date lookup. No posting path currently invokes it.
