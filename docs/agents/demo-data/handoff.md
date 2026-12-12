# Demo data handoff

AI-generated educational example. Not production software.

User explicitly redirected this branch to spec 25. Contract proposal contract.md
preceded implementation; module source and minimal root/app wiring are separate
review units. New migration V25001; coordinate future lower-numbered migrations.
No existing migration edited, database deleted, outOfOrder/repair enabled, or
other module's tables written by seed code. API uses public commands in one shared
transaction, no financial posting shortcut. Root/app registration adds the named
module, explicit configuration, migration location, opt-in loader and home links.

Use `/demo-data` as ADMIN or explicit --erp.demo.profile=SMALL at named-module launch.
Same profile/date is repeat safe. Storefront catalog and retail books are real;
physical/purchasing fixture states are pending accounting. No UI/data claim that
missing invoice/journal/manufacturing/service/large transaction histories exist.

Remaining integration: complete scale and scenario families through actual public
contracts; financial Workflow coupling; migration ordering/upgrade across future
modules; full spec25 reconciliation/coverage gates. Preserve new fictional DEMO
entities and existing data; a different profile needs a separate database.
