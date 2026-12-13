# KitchenSink backlog publication progress

AI-generated educational example. Not production software.

Live GitHub verification: master `8dada80c9d0b5e0014827f9fc43a6dc02abe8700`; 261 permanent issue mappings through issue #265.

## Published modules

| Specs | Work packages | State |
|---|---:|---|
| 19 Fixed Assets | 14 leaves, 1 epic, 4 features | Published #18–#33 and #263–#265 |
| 20 Subscriptions | 10 leaves, 1 epic, 3 features | Published #1–#14 |
Remaining functional specifications 00–18, 21–27 and 30 were audited and published in the issue range #35–#255, plus the independent QA backlog #256–#262.

## Live implementation queues

| Agent | Open leaves | Ready | Blocked | In progress | Estimated open production LOC | Estimated open test LOC |
|---|---:|---:|---:|---:|---:|---:|
| Core | 39 | 34 | 3 | 1 | 8945 | 13430 |
| UI | 5 | 5 | 0 | 0 | 1300 | 2000 |
| Junie QA | 10 | 5 | 5 | 0 | 1300 | 2900 |
| Finance | 22 | 21 | 1 | 0 | 5020 | 7780 |
| Logistics | 12 | 12 | 0 | 0 | 2880 | 4560 |
| Manufacturing | 12 | 12 | 0 | 0 | 2880 | 4560 |
| Operations | 15 | 14 | 1 | 0 | 3335 | 4390 |
| Integration | 22 | 9 | 13 | 0 | 6050 | 8290 |

The first five ready issues per role are live in GitHub and can be selected with `agent:*` plus `status:ready`. Parent epics and feature trackers are not implementation assignments.

## Graph and publication status

- Combined graph: 30 manifests, 142 leaves, acyclic in the planning publisher check.
- Publisher unit suite: 10 tests passing.
- 261 permanent ID mappings in `issue-mapping.json`.
- Fixed Assets native dependencies and Subscriptions mappings remain preserved.
- Next work is dispatcher-driven; the planning agent no longer assigns or implements issues.
