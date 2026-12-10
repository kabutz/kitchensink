# Business rules

AI-generated educational example. Not production software.

| ID | Rule | Evidence |
| --- | --- | --- |
| PL-001 | Viewer is the default session persona. Only the fixed viewer and administrator personas may be selected. | `DistributionIT.localWorkflowPersistsAcrossRestart` |
| PL-002 | Only the local administrator can rename the organization or read its audit trail. | `DatabaseTest.authorizationAndValidation`, `DistributionIT.localWorkflowPersistsAcrossRestart` |
| PL-003 | Organization names are trimmed, nonblank and at most 200 characters. | `DatabaseTest.authorizationAndValidation`, `DatabaseTest.acceptsAndTrimsMaximumLengthName` |
| PL-004 | Rename and its audit event occur in one transaction. | `DatabaseTest.transactionalRenameRollsBackBothEffects` |
| PL-005 | Write requests require a CSRF token. | `DistributionIT.localWorkflowPersistsAcrossRestart` |
| PL-006 | Successful changes and audit records survive restart. | `DistributionIT.localWorkflowPersistsAcrossRestart` |

Financial business rules are not implemented. See the mandatory reference
case in the master specification; no statutory policy is represented here.
